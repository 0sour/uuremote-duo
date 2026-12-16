# 文件传输

> 状态：协议、状态机、单测与 RP Duo + Windows 电脑端的目录浏览、单/多文件上下传、文件夹
> 上下传已验收；新流程（首页三入口 + 队列/历史 + 两步选文件/选位置）已在 Duo 真机完成小文件
> 下载/上传端到端、路径跳转与历史清空验证，多任务并发/取消/重试/大文件仍待复测。
> 范围：远端目录浏览、单/多文件上传、单/多文件下载、文件夹递归上传与下载、多任务顺序队列、
> 最近历史记录。拖放、剪贴板文件、下载断点续传不在本版。
>
> 本机文件选择为 **app 内自建浏览页**：申请“所有文件访问权限”后按存储卷（本机存储 / SD 卡 / U 盘）
> 浏览，不再区分应用目录与单独授权的文件夹，也不启动系统文件管理器。
>
> 新流程设计稿：`原型/文件传输/文件传输-v2.html`。

## 入口与布局

- 串流本地菜单 / 设备管理 → **文件传输**。
- 文件传输首页提供三个入口：**传输队列 / 历史**、**从远程下载**、**从本地上传**。
- 从远程下载：远程目录选择文件/文件夹（行尾勾选，名称/图标点击进入文件夹）→ 本机目录选择保存位置 → 加入队列。
- 从本地上传：本机目录选择文件/文件夹 → 远程目录选择目标文件夹 → 加入队列。
- 双屏：上屏只读显示当前流程概览、已选数量/大小与当前任务进度；下屏负责所有操作。
- 队列同一时间只执行一个任务，其余按顺序等待；可取消当前或等待任务；历史持久化最近 30 条，
  支持筛选（全部/已完成/失败取消）、打开已完成下载文件、重试、删除与清空。
- 单屏：整个屏幕是文件页；手柄焦点在卡片、列表行与操作按钮（Y 多选、方向右键聚焦勾选框）。
- 「仅观看」开启时入口禁用；若在文件页开启，会取消当前任务并退回。
- 设备管理中的“文件传输”对离线设备禁用；自动连接使用 `CT_FILETRANSFER` 的文件专用会话，
  不请求桌面采集、不启动直连手柄，协议握手完成后直接进入文件页；返回时断开该专用会话。

## 协议路径

五条 SCTP 通道在会话建立时已经创建。本功能使用：

| 用途 | 通道 | 帧类型 |
| --- | --- | --- |
| SimpleAction 握手 | `CONTROL_DATA_CHANNEL` | binary |
| 文件 FTP RPC | `TEXT_DATA_CHANNEL` | 官方 PPID 51（非 binary 帧，payload 仍是原始 protobuf） |
| 现有文字/剪贴板 | `TEXT_DATA_CHANNEL` | binary |

`ConnectOptions` 的 field 11 声明 `FeatureFlag`：

```text
1 ff_capture_setting = 4
2 ff_simple_action  = 3
3 ff_system_metrics = 3
6 ff_file_transfer_ftp  = 2   # 文件列表压缩
7 ff_file_transfer_ftp2 = 2   # resumable / speedy
8 ff_clipboard = 3
9 ff_qos_stat  = 1
```

握手使用 `Main.Message.simple_action` (field 3)：客户端发 action 0，收到 echo 后回 action 1 +
`FeatureFlag`。文件 RPC 使用 `Main.Message` 的 field 21/22：

```text
Main.Message
  1 seq
  2 timestamp
  21 RpcRequest
      1 RequestHeader { 1 request_id }
      8 FileTransferFtpRequest
  22 RpcResponse
      1 ResponseHeader { 1 request_id }
      4 FileTransferFtpResponse
```

`request_id` 对客户端发出的文件 RPC 取 `TaskId.task_id`；对 host 发来的请求，响应原样回传
host 的 `request_id`。

### FileTransferFtpRequest oneof

| field | 消息 | 用途 |
| --- | --- | --- |
| 1 | `FileTransferReceiveRequest` | 上传：声明目标目录与文件列表 |
| 2 | `FileTransferSendRequest` | 下载：请求远端发送文件 |
| 3 | `FileTransferAsk` | 上传：询问文件大小/续传点 |
| 4 | `FileTransferBlock` | 文件块 |
| 9 | `FileTransferComplete` | 结束/取消 |
| 10 | `ReadDir` | 列目录 |

### FileTransferFtpResponse oneof

| field | 消息 | 用途 |
| --- | --- | --- |
| 1 | `FileTransferReceiveResponse` | 上传请求确认 |
| 2 | `FileTransferSendResponse` | 下载文件元数据 |
| 3 | `FileTransferConfirm` | 上传确认/续传点 |
| 4 | `FileTransferBlockConfirm` | 文件块确认 |
| 6 | `FileTransferResult` | 任务结果 |
| 7 | `FileDirectory` | 目录列表（`dir_data` 为 zlib 压缩的 `DirectoryData`） |

文件列表 `list_data` 是 zlib 压缩的 `FileList`；单文件上传时同时带 `files` 和 `list_data`。
块大小 64 KiB，上传逐块等待确认；下载按 host 的块序号确认。

## 上传

```mermaid
sequenceDiagram
  participant D as DuoRemote
  participant P as 被控 PC
  D->>P: ReceiveRequest(id, path, FileList, skip)
  P-->>D: ReceiveResponse(err=1)
  D->>P: FileAsk(file_size)
  P-->>D: FileConfirm(resume_point)
  loop 每个 64 KiB 块
    D->>P: FileBlock(block_id, data)
    P-->>D: BlockConfirm(block_id, len)
  end
  D->>P: Complete(file, error=1)
  D->>P: Complete(task, error=1)
  P-->>D: Result(file_error=1)
```

- 同名文件策略为 `FOS_SKIP`；host 返回 `skip=true` 时页面显示“已跳过同名文件”。
- `resume_point > 0` 时跳过已上传字节后继续；没有实现暂停/续传 UI。

## 文件夹上传

```mermaid
sequenceDiagram
  participant D as DuoRemote
  participant P as 被控 PC
  D->>P: DirCreate(path=父目录)
  P-->>D: OperationResult(path=父目录\新建文件夹)
  D->>P: Rename(path=新建文件夹, new_name=完整目标路径)
  P-->>D: OperationResult(path=完整目标路径)
  Note over D,P: 每个子目录重复一次 DirCreate/Rename
  loop 每个文件
    D->>P: ReceiveRequest(path=目标目录, FileList)
    P-->>D: ReceiveResponse(err=1)
    D->>P: FileAsk(file_size)
    P-->>D: FileConfirm
    loop 64 KiB 块
      D->>P: FileBlock(block_id 从 0)
      P-->>D: BlockConfirm
    end
    D->>P: Complete(file)
    D->>P: Complete(task)
    P-->>D: Result
  end
```

- host 的 `DirCreate` 会先在父目录创建一个“新建文件夹”，并在 `OperationResult.path` 返回
  临时路径；随后 `Rename` 的 `new_name` 传完整目标路径，而不是仅传新名称。
- app 先按本地目录树创建远端所有目录（包括空目录），再按文件逐个走现有单文件上传状态机；
  每个文件的 `ReceiveRequest.path` 是它所属的远端子目录，文件名用 basename。
- 本机扫描在 IO 线程完成，最多 64 层、5000 个文件；超过时提示失败，不会开始创建目录。
- 文件夹上传/下载已通过 app 文件页与全机文件权限接入队列；队列执行结果记入历史。

## 下载

```mermaid
sequenceDiagram
  participant D as DuoRemote
  participant P as 被控 PC
  D->>P: SendRequest(path=父目录\, FileList)
  P-->>D: SendResponse(file size)
  P->>D: FileAsk(file_size)
  D-->>P: FileConfirm(resume_point=0)
  loop 每个 host 文件块
    P->>D: FileBlock(block_id, data)
    D-->>P: BlockConfirm(block_id, len)
  end
  P->>D: Complete(error=1)
  D-->>P: Result(file_error=1)
```

- 下载块序号从 **1** 开始；上传块序号从 **0** 开始。
- 写入目标由 app 内本机文件页选择；失败/取消时尽量删除未完成的空文件，已写入的部分文件可能保留。
- 下载续传、暂停未实现；文件夹下载见下节。

## 多文件批量

- 本机页上传模式每个文件行有复选框；可以跨目录选中多个文件，按钮显示「上传已选 N 个」，
  也支持手柄 `Y` 对当前行多选。
- 远端页文件行同样有复选框；`L2` 对当前行多选，`Y`/「下载已选 N 个」把选中的文件加入下载队列。
- 批量不是并发传输：仍由同一个 `FileTransferEngine` 顺序执行，一个文件收到 `Result` 后再开始
  下一个；队列显示「第 x/y 个」，最终提示“批量上传/下载完成（N 个文件）”。
- 上传文件在轮到它时才打开流；下载目标在轮到它时才创建，避免一次占用大量文件描述符。
- 任一文件失败会停止整个队列并保留错误；已完成的文件不会回滚。下载重名按
  `name (1).ext` 生成新文件。

## 文件夹下载

```mermaid
sequenceDiagram
  participant D as DuoRemote
  participant P as 被控 PC
  D->>P: SendRequest(path=文件夹路径, list_data=empty)
  P-->>D: SendResponse(files/folder_name/list_data+task_id)
  loop 清单中的每个文件
    P->>D: FileAsk(file_index=1..N, file_size)
    D-->>P: FileConfirm(resume_point=0)
    loop 文件块
      P->>D: FileBlock(block_id 从 1, data)
      D-->>P: BlockConfirm
    end
    P->>D: Complete(file_index)
    D-->>P: Result(file_error=1)
  end
  P->>D: Complete(file_index=-1)
  D-->>P: Result(file_error=1)
```

- 请求 `SendRequest` 的 `path` 是文件夹完整路径，`list_data` 为空；host 扫描目录后返回
  `SendResponse`，清单可能放在 `files` 字段，也可能放在 zlib 压缩的 `list_data`。
- 清单里的相对路径（如 `sub/b.txt`）逐级落到本机目标文件夹；子目录在轮到该文件时才创建。
- 应用目录用 `File.mkdirs()`；一次性授权文件夹用 `DocumentsContract.createDocument` 逐级
  建目录，再创建文件。应用目录内的文件夹下载已在 RP Duo 真机验收；授权 SAF 目录内的
  子目录创建尚未真机验证。
- 同名文件/文件夹自动改为 `name (1)`。空文件夹会立即完成并提示“文件夹为空”。
- 传输中失败会关闭当前文件，但已经写入的部分文件会保留；需要时手动删除目标文件夹。
- `FileTransferEngine.downloadFolder` 一次只处理一个文件夹；仍受“单任务”限制，批量文件
  下载和文件夹下载不能同时进行。

## 本机文件（app 内浏览）

文件页的「上传」「下载」不再调用系统文件选择器，而是打开 app 自建的本机文件页：

- **所有文件访问权限**：Android 11+ 申请 `MANAGE_EXTERNAL_STORAGE`（系统设置页手动开启），
  Android 10 及以下申请旧版读写权限。未授权时本机页显示「授予全机文件权限」，返回应用后自动加载。
- **存储卷左栏**：用 `StorageManager.storageVolumes` 枚举已挂载卷，按盘符式列表显示
  「本机存储 / SD 卡 / U 盘」，与远端文件页的左栏布局一致；切换卷或进入子目录共用一套路径条。
- 上传：在本机页选中文件 → `FileInputStream` → 现有上传状态机。
- 下载：在本机页进入目标文件夹 → 按远端文件名创建文件（重名自动改为 `name (1).ext`，
  大小写不敏感）→ `FileOutputStream` → 现有下载状态机；下载文件通过 FileProvider URI 打开。
- 支持进入子目录、返回上一级（恢复选中刚才离开的文件夹）、刷新（同时刷新存储卷）；
  手柄 B 打开/确认、A 返回、Y 多选、L1/R1 切换卷。
- 下载文件名会经过路径分隔符/`..` 清洗；`FileProvider` 只暴露 `/storage` 下的存储卷路径。
- 旧的 SAF `ACTION_OPEN_DOCUMENT_TREE` / `localTreeUri` / 应用目录 / Download/DuoRemote 逻辑已移除。

## 目录浏览

- 默认从 `C:\` 开始；进入文件夹、上一级。
- `ReadDir` → `FileDirectory`；`FileEntry.entry_type` 0/2/3 视为目录，4/5 视为文件。
- 目录列表 15 秒无响应会提示超时；传输 30 秒无进展会失败并发送取消。

## 隐私与安全

- 本机文件访问依赖用户显式授予的“所有文件访问权限”；不记录文件内容、token、签名 key 或远端路径日志。
- 「仅观看」下入口禁用，避免在只读会话中修改远端文件。
- 远端文件仍由被控端权限约束；本功能不是提权工具。

## 验证

```bash
./gradlew :app:testDebugUnitTest
```

覆盖：

- `FileTransferCodecTest`：Main/RPC 包络、目录/文件列表、zlib、块确认、feature flags。
- `FileTransferEngineTest`：目录排序、上传逐块确认与双 Complete、下载块/回执 request_id、文件夹清单/逐文件写入、DirCreate+Rename 建目录、超时、路径边界。
- `LocalFilesUiStateTest`：本机页打开/根切换、进入/上一级、选择、过期目录结果丢弃、授权提示。

2026-11-19 RP Duo + Windows 电脑端实测：`C:\` 与 `C:\Users\Public` 目录浏览；应用目录
上传/下载 27 B 文件；一次授权 `Documents/DuoRemoteTest` 后，从授权文件夹上传及下载到该文件夹
均为 27 B；重名自动改为 `grant-test (1).txt`；授权页关闭后串流保持连接。文件夹下载验收：
远端 `duo-folder-test`（`a.txt` 16 B、`sub/b.txt` 20 B）下载到应用目录，目录结构与内容一致。
文件夹上传验收：本机 `upload-src`（`a.txt` 16 B、`sub/b.txt` 21 B）上传到 `C:/upload-src`，
电脑端目录结构与内容一致。尚未实测 >100 MB 文件、取消/失败清理、15/30 秒超时、空目录以及
授权 SAF 目录的文件夹上下传。真机验收项见 [v1-checklist.md](v1-checklist.md) 第 9 节。
