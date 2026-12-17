# 官方 UU 远程协议地图与排查手册

> 用途：新增远控功能、排查黑屏/卡顿/输入异常前，先在这里查字段、通道和已知雷区。
> 依据：官方 Android 4.46.0 APK 反编译（`research/apk`，`com.remote.proto`、`p237qb`、`B9/b0`、
> `com.remote.app.ui.activity.ScreenActivity`、`p000a.a` 的分发器）、开源客户端
> doke69/YOUYOU-Remote-ns、Antman2023/UURemote-ns/web、hanakokoizumi/uux，以及本项目真机抓包。
> 最后核对：2026-12-14。

## 0. 一句话结论

官方协议不是“连上就完事”。**采集源、采集参数、系统状态、光标、权限、编码协商都是会话中可变的状态**，
主机通过 `Main` 的多个字段主动通知；忽略这些通知，就会出现“能连上、能出画面，但过几秒卡住/黑屏/光标不对”
这类看起来像网络问题的故障。

## 1. 五条数据通道

| 通道 | 我们目前 | 官方/参考用途 | 备注 |
| --- | --- | --- | --- |
| `CONTROL_DATA_CHANNEL` | 输入 JSON（鼠标/键盘/手柄）、二进制 `Main`（触摸 20、握手/采集动作 3、光标 15、采集变化 8） | 控制类消息、SimpleAction、输入、光标、系统状态 | 主通道，最不能忽略 |
| `TEXT_DATA_CHANNEL` | 剪贴板、文件 FTP RPC（PPID 51） | 剪贴板、文件传输 RPC、部分 ROM 文本 | 官方很多 protobuf 用非 binary 帧（PPID 51） |
| `STREAMER_DATA_CHANNEL` | 只创建、消息转给通用解析，未主动使用 | 媒体/采集相关的业务消息 | 早期探针为空，但不能假定永远为空 |
| `FILE_DATA_CHANNEL` | 只创建 | 文件内容/文件传输数据 | 当前文件传输走 TEXT 的 FTP RPC 已可用 |
| `BINARY_DATA_CHANNEL` | 只创建 | 二进制 ROM/文件数据 | 未使用 |

## 2. `Main.Message` 字段总表

官方反编译的分发器 `p000a.a.G(L3)` 与 `L3` 的 oneof 列表一致；字段号按 1–28 顺序。
“方向”以主控端（手机）视角：C→H 客户端发主机，H→C 主机发客户端。

| # | 字段 | 方向 | 我们的状态 | 说明/风险 |
| --- | --- | --- | --- | --- |
| 1 | `seq` | 双向 | 已用 | 请求序号 |
| 2 | `timestamp` | 双向 | 已用 | 毫秒时间戳 |
| 3 | `simple_action` | 双向 | 部分 | 握手 0/1；采集切换 4/5/6/7/8；系统动作 9/10/12…19。见 §4 |
| 4 | `launch_app` | C→H | 未用 | 远程启动应用 |
| 5 | `show_app` | C→H | 未用 | 显示/切换应用 |
| 6 | `mumu_operate` | 双向 | 未用 | MuMu 模拟器操作 |
| 7 | `screens` | H→C | 未用 | 屏幕源列表（doke69 已解析，用于多屏/选择源） |
| 8 | `capture_change` | H→C | 已加解析（待构建） | 采集源变化：0 桌面、1 窗口、2 MuMu、3 Hook、99 无。**重要雷区** |
| 9 | `capture_config` | 双向 | 未用 | 采集配置（字段含枚举/布尔/尺寸/时间） |
| 10 | `rom_message` | 双向 | 未用 | ROM 消息：`ime`、`active_display`、`renderer_info`、`snapshot`、`mumu_close` |
| 11 | `send_to_rom` | 双向 | 部分 | 我们只用 `SendToRom` 发文本；完整 ROM 消息未接 |
| 12 | `report_error` | H→C | 已加解析（待构建） | 主机采集失败报告：动作枚举（桌面/窗口/MuMu/Hook）、错误码、错误文本、type_value。**排查黑屏必看** |
| 13 | `system_metrics` | 双向 | 未用 | 主机请求/返回系统指标（CPU/GPU/内存等）；官方也用来做状态页 |
| 14 | `report_qos_stats` | H→C | 未用 | 主机上报网络/QoS 统计，官方网络状态页用它；不是“客户端上报” |
| 15 | `system_state_change` | H→C | 部分 | 见 §3；光标已处理，sd_state/permission 已加探针（待构建） |
| 16 | `query_system_state` | C→H | 未用 | 主动查询系统状态（安全桌面、权限、隐私屏等） |
| 17 | `clipboard_change` | 双向 | 未用 | 官方剪贴板同步的另一条路径；我们走 RPC 10 |
| 18 | `codec_negotiation` | 双向 | 未用 | 会话中编码协商/切换。2026-12-16 起 offer 可选 H.265（保留 H.264 回退），收到仍记录 |
| 19 | `capture_config_response` | 双向 | 未用 | 对 `capture_config` 的应答 |
| 20 | `input_event` | C→H | 已用 | 触摸：`InputEvent { 1: TouchEvent }`，原生触摸快照 |
| 21 | `rpc_request` | 双向 | 部分 | 见 §6；我们只实现文件 FTP、剪贴板 |
| 22 | `rpc_response` | 双向 | 部分 | `1: header{1 request_id}`；body 字段随请求类型：3=隐私屏、4=文件 FTP、6=文本；body 字段 1 = 状态码 |
| 23 | `active_window_change` | H→C | 未用 | 当前前台窗口信息；官方用于“检测到应用，是否窗口采集”提示 |
| 24 | `launch_cloud_pc_app` | C→H | 未用 | 云电脑 |
| 25 | `capture_setting_sync` | H→C | 已加探针（待构建） | 主机当前 fps/画质/chroma/码率/分辨率类型/宽高/方向。官方只用来显示，不自动改 |
| 26 | `remote_download_path` | 双向 | 未用 | 远端下载路径 |
| 27 | `port_mapping_frame` | 双向 | 未用 | 端口映射帧 |
| 28 | `terminal_session_changed` | 双向 | 未用 | 终端会话 |

### 2.1 光标的实际线格式

真机抓包与 `CursorShapeCodec` 一致：

```text
Main { 15: SystemStateChange { 2: Cursor { 2: Image {
  1: hotspotX, 2: hotspotY, 3: width, 4: height, 5: PNG
} } } }
```

官方 `CursorShape`（`p237qb.C2049h1`）的完整字段是：

| 字段 | 含义 |
| --- | --- |
| 1/2 | `pos_x/pos_y`：**热点**，不是屏幕坐标 |
| 3/4 | 位图宽高 |
| 5 | PNG 字节 |
| 6 | `cursor_type`（32512=系统箭头，-1=隐藏） |
| 7/8 | `coordinate_x_scale/y_scale`：形状变化时的采样缩放 |
| 9 | `screen_id` |

官方还有一条 **CONTROL 文本 JSON**（`onReceiveControlData` → `Y4.b.y`）：
`{"action":"cursor_change","cursor_type":32512,"obsoleted":false}`。它只通知光标类型变化，
**同样没有坐标**。官方客户端用 `PointerMouseView`（本地 `AppCompatImageView`）按热点绘制，
位置来自本地输入，不是主机下发。结论：**任何核心都不提供“主机鼠标绝对位置”**。

### 2.2 采集类通知的字段

```text
CaptureChange (Main 8)
  1 capture_type   0=桌面 1=窗口 2=MuMu 3=Hook 99=无
  2 type_value     HWND / 模拟器 index
  3 desc           窗口标题（可能敏感，不要写日志）

ReportError (Main 12)
  1 action         0=桌面采集 1=窗口采集 2=MuMu 3=Hook
  2 error_code
  3 error_msg      错误文本（可能含路径/标题，只记长度）
  4 type_value     HWND / 模拟器 index

CaptureSettingSync (Main 25)
  1 fps            1=30 2=60 3=90 4=144
  2 frame_quality  1=Fast 2=General 3=HD 4=Bluray 5=Auto 6=Custom
  3 chroma_format
  4 max_custom_bitrate
  5 resolution_width
  6 resolution_height
  7 resolution_type  1=DEFAULT 2=FOLLOW_LOCAL 3=FOLLOW_REMOTE 4=RESOLUTION
  8 dpi_scale
  9 resolution_pixel_width
 10 resolution_pixel_height
 11 screen_orientation  0=未指定 1=横屏 2=竖屏
```

## 3. `system_state_change`（Main 15）子消息

| # | 字段 | 官方类 | 说明 | 我们的状态 |
| --- | --- | --- | --- | --- |
| 1 | `sd_state` | `SecureDesktopState` | UAC/安全桌面是否激活；画面可能暂停/黑屏 | 已加探针（待构建） |
| 2 | `cursor_shape` | `CursorShapeNotify` | 光标形状/热点/缩放 | 已处理形状 |
| 3 | `permission_state` | `PermissionStateNotify` | 屏幕采集权限状态 | 已加探针（待构建） |
| 4 | `remote_assist_file_transfer_state` | — | 远程协助文件传输状态 | 未处理 |
| 5 | `private_screen_state` | — | 隐私屏状态 | 未处理 |
| 6 | `client_ui_ready_state` | `ClientUiReadyState{is_ready}` | 客户端 UI 就绪；主机可能等待 | 未处理 |

**雷**：UAC 安全桌面、锁屏、隐私屏、权限被拒时，视频可能完全没有帧。只看 WebRTC 统计会误判为“网络卡”；
必须结合本节状态。官方在安全桌面激活且当前是窗口采集时，会主动发 `CaptureDesktop`。

## 4. `SimpleAction`（Main 3）

官方枚举 `p237qb.E6`，值即枚举值：

| 值 | 动作 | 用途 | 我们 |
| --- | --- | --- | --- |
| 0 | `ACTION_TYPE_ECHO_REQUEST` | 握手/心跳请求 | 已用 |
| 1 | `ACTION_TYPE_ECHO_RESPONSE` | 握手/心跳应答 | 已用 |
| 2 | `ACTION_TYPE_SHOW_DESKTOP` | 显示桌面 | **已接**（串流设置→主机） |
| 3 | `ACTION_TYPE_SHOW_WINDOWS` | 显示窗口 | 未用 |
| 4 | `ACTION_TYPE_CAPTURE_DESKTOP` | **切到桌面采集** | 新加（连上/收到窗口通知时） |
| 5 | `ACTION_TYPE_CAPTURE_WINDOW` | 切到窗口采集（args 带 hwnd） | 未用 |
| 6 | `ACTION_TYPE_CAPTURE_MUMU` | 切到 MuMu | 未用 |
| 7 | `ACTION_TYPE_STOP_CAPTURE` | 停止采集 | 未用 |
| 8 | `ACTION_TYPE_RESTART_CAPTURE` | 重启采集 | 新加（卡顿看门狗） |
| 9 | `REBOOT_SYSTEM` | 重启 | **已接**（确认后发送） |
| 10 | `LOCK_SYSTEM` | 立即锁定被控端（uux 在断开时发送） | **已接**（确认后发送） |
| 11 | `KEY_TOGGLE` | 按键开关 | 未用 |
| 12 | `SHUTDOWN_SYSTEM` | 关机 | **已接**（确认后发送；定时关机由客户端倒计时） |
| 13 | `SHOW_TASKMGR` | 任务管理器 | **已接**（串流设置→主机） |
| 14/16/17/18 | 静音/恢复/永久/临时 | 系统音量 | 未用 |
| 15 | `AUTO_UNLOCK_SYSTEM` | 自动解锁 | 未用 |
| 19 | `SET_AUTO_LOCK` | 断开后锁屏：`SimpleAction.value`（字段 5）= 2 开 / 1 关 | **已接**（2026-12-16） |
| 20 | `STOP_ACQUIRE_UPDATE` | 停止获取更新 | 未用 |
| 21 | `QUIT_CAPTURE` | 退出采集 | 未用 |
| 22 | `ACQUIRE_SYSTEM_INFO` | 获取系统信息 | 未用 |
| 23–27 | 麦克风/扬声器状态、需要重启 | 扬声器订阅：25 开 / 26 关（控制器握手后发送，主机才开始推送音频）；23/24/27 状态通知 | **25/26 已接**；23/24/27 未用 |

编码：`Main { 1: seq, 2: now, 3: SimpleAction { 1: action, 4?: FeatureFlag, 5?: value } }`（binary，CONTROL）。
`CaptureWindow` 的 `args` 是 JSON `{"hwnd":...}`；`CaptureDesktop` 没有额外参数。
`SET_AUTO_LOCK`（19）用字段 5 的 uint32：2=开启、1=关闭（doke69 与 Linux SET_AUTO_LOCK 解析交叉确认）。
客户端在 SimpleAction 握手就绪后按保存值下发一次（默认也发 1，清除主机上次残留），设置切换时再发。

## 5. `CaptureChange`（Main 8）

```text
CaptureChange { 1: capture_type, 2: type_value, 3: desc }
```

| type | 含义 | type_value |
| --- | --- | --- |
| 0 | 桌面 | — |
| 1 | 窗口 | HWND |
| 2 | MuMu | 模拟器 index |
| 3 | Hook | — |
| 99 | 无 | — |

官方客户端在以下场景主动发 `CaptureDesktop`：
- 安全桌面状态变为激活，而当前采集类型是 `CT_WINDOW`；
- MuMu/窗口采集出错，用户确认“切回桌面采集”。

**推断（待验证）**：采集源可能在主机侧跨会话保留，`ConnectOptions.capture_type=1` 只是“期望值”，
连上后仍应显式发一次 `CaptureDesktop`。这也是我们下一步要抓 `capture_change` 的原因。

## 6. RPC（Main 21/22）

官方 `p237qb.T5` 是 `Main 21` 的 oneof，`Main 22` 的响应是 `V5`。字段号已从
`p237qb.S5`（请求解析/写入）和 `p237qb.V5`（响应）核对：

| 字段 | 消息 | 用途 |
| --- | --- | --- |
| 2 | `CaptureSetting`（`p237qb.D`） | 会话中改采集，见下表 |
| 3 | `FpsSetting` | body 字段 1 = FPS 枚举（30=1、60=2） |
| 4 | `VideoQualitySetting` | body 字段 1 = 画质 1–6 |
| 5 | `CursorSettingRequest` | body 字段 1 = `cursor_capture`（bool） |
| 7 | `PrivacyScreenSetting` | 防窥屏/屏幕保护：`1` enable（mode != off），`2` privacy_type（1 关 / 2 隐私保护 / 3 关闭显示屏）；已接 |
| 8 | `FileTransferFtpRequest` | 文件浏览/传输 |
| 9 | `ClipboardRequest` | 格式列表/图片/文件（oneof 字段 1..8，见下） |
| 10 | `ClipboardTextChangeReq` | 剪贴板文本 |
| 11 | `VirtualMouseSwitchRequest` | body 字段 1 = `enable`（bool） |
| 12 | `CreateVirtualDisplayRequest` | 创建虚拟屏：`1` repeated `ScreenResolution{1 width,2 height}`，`2` count |
| 13 | `RemoveVirtualDisplayRequest` | 删除虚拟屏：`1` repeated `screen_id` |
| 14 | `QuitSuperScreenRequest` | 退出超级屏（空 body） |
| 15 | `SendVideoTrackRequest` | 多视频轨道：`1` repeated `video_track_index`（int32） |
| 26 | `EnterSuperScreenRequest` | 进入超级屏：`1` reason=1 手动，`2` `ScreenResolution{1 width,2 height}`，`3` `dpi_scale`（百分比） |

`Main 22` 的 `RpcResponse`：`1: header{1 request_id}`；body 字段随请求类型变化：
`2` CaptureSetting、`3` PrivateScreenSetting（`1` error_code、`2` req_privacy_type、`3` cur_privacy_type）、
`4` FileTransferFTP、`5` ClipboardResponse、`8` CreateVirtual、`9` RemoveVirtual、`10` QuitSuper、
`11` SendVideoTrackResponse（`1 error_code`）、`18` FlipScreen、`22` EnterSuper；body 字段 `1` = `error_code`（0 成功）。
请求/响应都使用 `Main 21/22` 信封；`CaptureSetting` 的 body 字段 `18` = `fpsCount`（新增）。

`CaptureSetting`（字段 2）的 body：

| 字段 | 含义 | 字段 | 含义 |
| --- | --- | --- | --- |
| 1 | fps 枚举 | 10 | resolution_type |
| 2 | frame_quality | 11 | enable_hdr |
| 3 | `cursor_capture` | 12 | auto_frame_quality |
| 4 | `screen_id` | 13 | codec_type |
| 5/6 | 宽/高 | 14/15 | max_scale_width/height |
| 7 | chroma_format | 16/17 | resolution_pixel_width/height |
| 8 | max_custom_bitrate |  |  |
| 9 | dpi_scale |  |  |

2026-12-16 起 `CaptureSetting` 随画质/超级屏/切屏请求携带 `7=chroma_format`（3 或 1）、
`11=enable_hdr`（仅 HDR 开启时写 1）、`13=codec_type`（1=H264、2=H265）；`Main 25` 同步消息
也解析 3=chroma、4=bitrate、8=dpi。

`CaptureSetting` 与 `ConnectOptions` 里的 `CaptureParams` **不是同一个消息**：前者是 RPC，可带
`screen_id`、在会话中重新指定采集屏；后者只在申请控制权时发一次。官方客户端在会话中改画质/
帧率/光标/屏幕走的是前者。我们的 `FileTransferCodec` 已有 `Main 21` 信封和 request_id 机制，
可以复用；2026-12-14 已新增 `RemoteSettingsCodec`，先接 `CursorSetting`。

**`VirtualMouseSwitchRequest`（字段 11）**：官方设置里的“虚拟鼠标”开关，响应枚举
`Success/InstallDriverFailed/ConnectDriverFailed/SystemNotSupport`，说明它依赖主机驱动；
不要在默认路径开启，等 `CursorSetting` 实测无效后再做实验开关。

### 超级屏 / 虚拟屏 / 屏幕切换（2026-12-15）

- **通道**：超级屏、虚拟屏、CaptureSetting 相关 RPC 必须走 `TEXT_DATA_CHANNEL` 的非 binary
  protobuf text 帧（PPID 51，`sendProtobufText`），不是 CONTROL；客户端两个通道都监听。
- **Main 7 `ScreenSources`**：`current_screen_id=2`；repeated `Screen` 字段：
  `id=1`、`fps=2`、`resolutions=3`、`current_resolution=4`（`WinRect{width=3, height=4}`）、
  `screen_type=5`（0 物理、1 虚拟、2 超级）、`primary=7`、`dpi_scale=9{current_dpi=1}`、
  `display_name=10`、`resolution_type=11`、`video_track_index=12`、`builtin=13`。
- **超级屏**：`EnterSuperScreen`（26，reason=1 manual）→ 响应 error=0 → Main 7 出现
  `screen_type=2` 的屏幕；`QuitSuperScreen`（14）空请求。`dpi_scale` 是**缩放百分比**
  （100..300），不是绝对 DPI；分辨率由 `EnterSuperScreenRequest.2` 指定。
- **缩放**：缩放只发 `CaptureSetting` 的 `dpi_scale`，不再发 `screen_id`/resolution 改动
  （`resolution_type=0` 不变更分辨率）；旧逻辑按物理 DPI 换算导致只有重连后才生效，已修。
- **屏幕切换**：`CaptureSetting` 只带 `screen_id`、`resolution_type=0` 切采集屏；
  `resolution_type`：0 不改变、1 default、3 follow remote、4 explicit。切屏或退出超级屏后
  再发一次完整快照 `resolution_type=3`（follow-remote），恢复物理屏原生完整采集，避免画面裁切。
- **哨兵 screen_id=-1**：官方单活屏哨兵；当超级屏 RPC ack 已到但 Main 7 列表尚未刷新时，
  用 `-1` 定位新的活动屏。ack 即置 active，超时 20s。
- **虚拟屏**：创建 RPC 12（默认 1920×1080，count=1）、删除 RPC 13（按 screen_id）；
  上限：虚拟屏 ≤3、物理+虚拟 ≤5；超级屏与虚拟屏互斥（主机要求先退出超级屏）；请求 pending
  直到 Main 7 出现/移除对应 virtual 屏（15s 超时），仅观看模式禁止。
- **本地旋转**：不走主机 FlipScreen RPC；客户端本地 0/90/180/270 旋转，180° 用 EGL
  水平 + 垂直镜像实现，并补偿触屏/触摸板/光标坐标。FlipScreen（请求 22/响应 18）字段仍保留在
  协议表中供调研，当前流程不用。

### 防窥屏 / 断开后锁屏（2026-12-16）

- **防窥屏**：`PrivateScreenSettingRequest`（RPC 7）走 TEXT PPID 51：
  `1: enable = (mode != 1)`，`2: privacy_type = 1 关闭 / 2 隐私保护 / 3 增强隐私（关闭被控端显示屏）`。
  响应 `Main 22` 字段 3：`{1 error_code, 2 req_privacy_type, 3 cur_privacy_type}`；另有
  `Main 15` 的 `SystemStateChange` 字段 5 `PrivateScreenState {1 error_code, 2 req, 3 cur}` 异步通知。
  UI 在串流内「串流设置 → 安全 → 防窥屏」；请求 pending 10s 超时，状态以主机确认的
  `cur_privacy_type` 为准。关闭显示屏未生效时主机会回退到隐私保护（`3 → 2`）。
- **断开后锁屏**：官方设置 AutoLockScreen 对应 `SimpleAction 19 SET_AUTO_LOCK`，params 字段 5
  `2=开启 / 1=关闭`，走 CONTROL 的 binary Main 3；每次控制握手就绪时按保存值下发一次
  （关闭也发，避免沿用主机残留），切换设置时再发。全局设置「安全 → 断开后锁屏」与
  串流设置「安全 → 断开后锁屏」共用 `DuoSettings.lockOnDisconnect`。
- **指纹确认**：未在参考实现中找到主机协议，当前从安全设置移除占位入口；不伪装成可用。

### 剪贴板图片 / 格式列表（2026-12-16）

- **通道**：RPC 请求 `Main 21` 字段 `9`（`ClipboardRequest`），响应 `Main 22` 字段 `5`
  （`ClipboardResponse`），走 `TEXT_DATA_CHANNEL` PPID51 protobuf text 帧。
- **格式列表**：`ClipboardRequest` oneof：`1` `FormatList`（repeated `ClipboardFormat{1 id,2 name}`，
  `2 has_action` 等）、`2` `FormatDataAsk{1 format_id,2 block_key,3 format_name}`、
  `3` `DataBlock{1 block_key,2 block_id,3 data}`；响应 oneof：`1` `FormatListResponse{}`、
  `2` `FormatDataConfirm{1 err,2 block_key,3 block_count}`、`3` `DataBlockConfirm{1 block_key,2 block_id,3 err}`。
  `err`：1 成功、2 失败；块大小 ≤64 KiB，块号 1..512，图片总大小上限 34 MiB、文字上限 2 MiB。
- **格式 id**：`8` = CF_DIB，`17` = CF_DIBV5，`13` = CF_UNICODETEXT（UTF-16LE）。远端剪贴板变化时主机发
  `FormatList`；客户端回 `FormatListResponse`，若没有文字格式则对 17/8 发 `FormatDataAsk`，收齐
  `DataBlock` 后把 DIB 转成 Android Bitmap 并写入剪贴板（FileProvider `cache/clipboard/remote-clipboard.png`）。
- **本机发出**：Android 剪贴板为图片 URI 时解码为 ARGB、转 32 位 BI_BITFIELDS BITMAPV4HEADER DIB，
  发送 `FormatList{17}`；主机 `FormatDataAsk` 后回 `FormatDataConfirm` 并按 `DataBlockConfirm` 逐块发送。
- 文本旧路径 `ClipboardTextChangeReq`（RPC 10）保留；图片路径与文本路径互不覆盖，`viewOnly`/关闭同步时禁用。
- **剪贴板文件 / 拖放**：`ClipboardRequest` / `ClipboardResponse` 还包含 `4` `FileDescList`、
  `5` `FileContents`（`flags=1` 查询大小 8 字节小端；`flags=2` 按 `pos_offset/requested_len`
  读取 ≤64 KiB）、`6` `Cancel`、`7` `DescSegment`（`1 task_id,2 segment_id,3 repeated{1 file_name,2 attributes,3 last_write_time,4 file_size}`）、`8` `AutoSaveComplete`。
  `FileGroupDescriptorW`(0xc001)/`FileContents`(0xc002) 的 `FormatList{has_action=0}` 是剪贴板文件；
  `has_action=1` + `drag_drop_action=AutoSave{dest_path=1}` 是拖放自动保存。接收端把安全相对路径写到
  `Download/DuoRemoteDrop/`，完成后发 `AutoSaveComplete`（拖放）与 `CancelRequest`；发送端在 Android
  剪贴板含文件 URI 时提供文件列表并响应描述符/内容读取。已在真实主机验证 PC→Duo 文件（150 KB 哈希一致）与文件夹。
- **多视频轨道**：`SendVideoTrackRequest`（RPC 15）在 Main 7 屏幕出现多个不同 `video_track_index`
  或当前屏轨道号非 0 时发送当前屏轨道号；响应字段 11 `SendVideoTrackResponse{error_code}`。
- **主机系统指标**：协议就绪后发送 `Main 13 SystemMetrics{metrics=[1 GENERAL,2 SETTING]}`；响应
  `GeneralMetric{1 support_touch,2 system_sound_support,3 win_os_ver}` 解析并在串流设置→主机→主机信息显示。

## 7. `ConnectOptions`（申请控制权附件）

| 字段 | 我们 | 说明 |
| --- | --- | --- |
| 1 capture_type | 1（桌面）/5（仅文件） | 采集类型 |
| 2 type_value | -1 / 0 | 窗口 hwnd / MuMu index；-1 默认 |
| 3 capture_params | 见下 | 帧率、画质、ChooseType、分辨率、码率 |
| 4 decoder_cap | 已发 | fps + H264 + 宽高 |
| 8 client_type | 2 | 手机主控（iOS=1、Android=2、Windows=3、Mac=4） |
| 9 device_id | 已加 | **主控自己的**设备 ID，不是被控端 ID；主机用它做“每主控显示布局”的键 |
| 10 control_connect_type | 已加 =1 | 1=NORMAL、2=ASSISTANCE；assistance 会影响主机是否改显示 |
| 11 feature_flags | 已发 | 采集设置/SimpleAction/系统指标/文件/剪贴板/QoS |
| 12 client_version | 已加 "4.46.0" | 官方/参考客户端都发；用于主机兼容分支 |

`CaptureParams` 关键字段（官方类 `p237qb.B`，就是我们 `ConnectOptions` field 3 的 schema）：

| 字段 | 含义 | 我们 | 备注 |
| --- | --- | --- | --- |
| 1 | fps 枚举（30=1、60=2、90=3、144=4） | 已用 | |
| 2 | 画质 1–6（Fast/General/HD/Bluray/Auto/Custom） | 已用 | |
| 3 | `cursor_capture` | 已用 =1 | 让主机把光标画进视频 |
| 4 | `ChooseType`：1 DEFAULT、2 FOLLOW_LOCAL、3 FOLLOW_REMOTE、4 RESOLUTION | **2026-12-14 改为 4** | 2 会让主机跟随客户端显示自行决定尺寸/重配 |
| 5 | `local_resolution` | 已用 | 本地显示能力 |
| 6 | `choose_resolution` | 已用 | 请求输出尺寸 |
| 7 | `chroma_format` | 已发 | 1=4:2:0、3=4:4:4（真彩）；默认发 1 |
| 8 | `max_custom_bitrate`（bps） | 可选 | 画质 6 时用 |
| 9 | `enable_hdr` | 已发 | 仅开启 HDR 时发 true |
| 10 | `auto_frame_quality` | **未发** | 参考客户端显式发 0，避免主机进入自动画质模式 |
| 11 | `fpsCount` | **未发** | 参考客户端显式发目标 fps，固定帧计数 |

> doke69 的注释：显式发 10=0、11=fps 是为了“不让主机进入自动帧质量模式，并从第一帧起固定请求帧率”。
> 2026-12-14 已按此发送 10=0、11=fps，仍需真机确认是否减少主机重配。

`ChooseType=2`（FOLLOW_LOCAL）会让主机跟随客户端显示自行决定尺寸/重配；参考客户端明确用 4
（RESOLUTION）并把目标尺寸放在 5/6。我们此前的 1080p 路径用的是 2，是本次重点验证项。

`DecoderCap`（ConnectOptions field 4，repeated）：字段 1=fps、2=codec_type（1=H264/2=H265）、
3/4=宽高、5=chroma_format（1=420/3=444）。2026-12-16 起按所选编码展开：H.265 时先发 H265
再保留 H264 回退，真彩时每个编码同时带 3 与 1 两个色度行。

`ConnectOptions` 里的 `cursor_capture=1` 不是最终裁决：官方在控制会话建立后还会发
`CursorSetting{cursor_capture:true}`（`Main 21` 字段 5）。2026-12-14 最终采用：
**始终 `true`，客户端不再画本地虚拟光标**。这样只有一个主机光标，触摸板移动也能让主机画面
产生变化，不会出现“主机真实光标 + 本地虚拟光标”两个不同步的鼠标。

> Win11 在触摸输入期间会隐藏指针，只有鼠标移动时才重新显示；所以触屏模式下“摸的时候看不到
> 光标”是系统行为，不是 `cursor_capture` 失败。

## 8. 已知雷区（按优先级）

1. **采集源会被主机切换**：窗口/MuMu/安全桌面都会改变采集源，`Main 8` 会通知；忽略就表现为周期性卡住。
2. **`ConnectOptions` 不是采集源的最终裁决**：官方在会话中仍会发 `CaptureDesktop`；连上后应显式发一次。
3. **H.264/H.265 默认没有 RTX，但可以手工加**：SDK 的 receiver capabilities 只有 VP8 的 `rtx@97`，
   `VideoCodecPreferences` 加不了 H264/H265 RTX；但在 `setLocalDescription` 前把 offer 的
   `m=video` 加上 `a=rtpmap:<pt> rtx/90000` + `a=fmtp:<pt> apt=<primary-pt>`，主机 answer 会回
   `rtx=1`。2026-12-14 实测：加完后 3 秒停帧消失，最大 gap 146ms，`nack` 开始工作，
   `lost` 涨但被重传消化，`pli=0`。2026-12-16 起 `H264RtxSdp.prepareOffer` 同时为 H.265 与
   H.264 补 RTX，并把 H.265 fmtp 规范为 `profile-id=1;tier-flag=0;level-id=123;tx-mode=SRST;sprop-max-don-diff=0`；
   H.265 请求优先 offer H.265，同时保留 H.264 作为回退，answer 为 H.264 时仍可正常播放。
4. **`packetsLost=0` 不等于没丢包**：长 gap 期间 `rxf` 停、`rxp` 涨、`nack=0`、`pli` 在恢复时 +1，
   是“单包丢失 + 无 RTX + 队头阻塞”的典型表现，不是主机停采。加 H264 RTX 后同一主机的
   `lost=115`、`nack=3`、最大 gap 146ms，证实了这一点。
5. **`report_error`（Main 12）是黑屏/采集失败的第一现场**：桌面/窗口/MuMu/Hook 哪一路失败、错误码都在里面；
   我们完全没接。官方只是把它当错误提示弹给用户，不会静默；我们忽略后，用户只会看到卡住。
6. **`CaptureParams` 的 10/11 已补**：2026-12-14 起显式发 `auto_frame_quality=0`、`fpsCount=fps`；
   若仍周期性重配，下一层要看主机 `CaptureSetting`/`CaptureChange`，不要把 10/11 当唯一解。
7. **`capture_setting_sync`（Main 25）会告诉主机真实 fps/画质/分辨率**：我们忽略后，设置页显示可能与主机实际不一致；
   会话中改设置也不能只靠重连。
8. **`codec_negotiation`（Main 18）**：会话中可能切换编码；2026-12-16 起 offer 可选 H.265（含 H.264
   回退），若主机拒绝 H.265 会返回 H.264 或 m=video 0；客户端的 `VideoAnswerSdp` 会校验并把不兼容
   参数转成可操作的错误提示，收到 Main 18 仍必须记录。
9. **安全桌面/权限/隐私屏**（§3 的 1/3/5）：UAC、锁屏、采集权限被拒时可能直接没有帧，不能当网络问题查。
10. **没有“主机光标坐标”这条管线**：官方 `CursorShape` 的 `pos_x/y` 是热点，`cursor_change` JSON
    只有 `cursor_type`；官方自己用 `PointerMouseView` 本地画。`VirtualMouseSwitchReq` 是主机虚拟鼠标
    开关（依赖驱动，响应有 `InstallDriverFailed`/`SystemNotSupport`），不是坐标通道。
11. **官方核心不可复用**：`libstreamer.so` 是闭源 WebRTC+FFmpeg，JNI 只暴露房间/收发/渲染/统计，
    没有光标位置回调；详见 §10。换核心只能选 GPL 的 doke69 一类，解决的是丢包/关键帧，不是光标坐标。
11. **主机可能发 `active_window_change`（Main 23）**：官方据此提示“检测到应用，是否窗口采集”；
    我们忽略不会卡，但会让用户失去窗口采集入口。
12. **`screens`（Main 7）已接屏幕切换/超级屏/虚拟屏（见 §6）；`query_system_state`（Main 16）仍未接**：
    官方收到屏幕源列表后会主动查询安全桌面状态；我们不查，就收不到初始 `sd_state`，
    UAC/锁屏时没有提示。多显示器源现从 Main 7 解析。
13. **QoS/系统指标（Main 13/14）**：官方客户端会回主机请求并在网络状态页展示；我们忽略不影响出图，
    但排查主机行为时要想到它们仍在收发。
14. **`STREAMER_DATA_CHANNEL` 目前空**：不能据此认为它永远不用；官方五通道里它承载业务消息。
15. **`device_id`（ConnectOptions 9）容易发错**：它是**主控自己**的设备 ID，不是被控端 ID；
    主机用它做“每主控显示布局”的键。发错或缺失可能让主机重放旧显示器模式，进而触发采集重配。
16. **`feature_flag` 是等级不是布尔**：初始 ConnectOptions 与两个方向的 ECHO 必须一致；
    主机在 display initialization 阶段就会读 `private_screen`，后期替换来不及。
17. **EchoRequest（SimpleAction 0）必须带 `FeatureFlag`**：参考客户端 uux 在 action 0 的
    params 里带同一份 features；我们 2026-12-14 之前没带，这台主机整场不回 action 1，
    `protocolReady` 永远 false，`CaptureDesktop`/`RestartCapture` 全部被跳过。trace 里表现为
    一条 `capture_action` 都没有。已补 `flags = FeatureFlags()`；若主机仍不回，再查 ECHO 的
    发送时机/通道。

## 9. 当前卡顿的排查记录（2026-12-14）

已确认：

- 长 gap 期间 `rxf`（framesReceived）完全停止，`rxp`（packetsReceived）仍以每秒 600–1000 包增长；
- `lost` 始终为 0，`nack=0`；恢复时 `pli` 恰好 +1，`kf` 恰好 +1；
- `ssrc` 不变，分辨率不变，`pause=0`；
- 因此不是“丢包后等 RTX/关键帧”那么简单，而是**接收端收不到完整帧，主机仍在发填充/后续包**；
- 换 `ChooseType=4` 后仍复现。

**2026-12-14 第二轮探针（已实测）：**
- 已发 `CaptureParams 10=0 / 11=fps`、`device_id`、`control_connect_type=1`、`client_version=4.46.0`，
  并在连上时发 `CaptureDesktop`；**卡顿仍复现**。
- 长 gap 从 ~3s 降到 **2.0–2.2s**；每次 gap 前 1.8–2.0s 看门狗发 `RestartCapture`（action 8），
  gap 在 action 后约 0.4s 结束。说明**主机采集确实被卡住，重启采集能救**。
- 长 gap 期间**没有** `report_error`、`capture_change`、`capture_setting_sync`；
  `secure_desktop locked=false`。主机没有给出采集源切换/失败/参数变化的通知。
- 长 gap 期间码率反而升到 8–15 Mbps，`rxp` 每秒 +~1000，`rxf` 不动 → 更像主机在发 padding
  （编码器暂停/采集中断），不是网络丢包。
- 720p60 / 720p30 都卡；720p 会话前 8 秒仍是 1920×1080，卡一下后才切到 1280×720。
  这是 `CaptureParams field 5` 填了“请求串流尺寸”而不是“主控物理屏”造成的（已修）。
- `Main 7 screens` 每次都是 `ids=1/2; current=2`，**不变**；它只在启动和每次
  `RestartCapture` 后出现，是采集重启后的状态重发，不是显示器切换。
- 我们发的 `CaptureDesktop(4)` / `RestartCapture(8)` **收不到 SimpleAction 应答**；但
  `RestartCapture` 后主机会重发 `screens`，说明重启动作实际生效。
- 主机采集约每 **6–7 秒**自己重启一次，2–3 秒恢复；`RestartCapture` 能救当前一次，但挡不住下一次。
- 下一步：测 **1080p / 30fps** 长会话。若 30fps 稳定，默认/自适应降到 30fps；
  若仍每 6–7 秒重启，就是主机采集管线（DXGI/WGC）问题，需查主机采集实现或主机设置。

**2026-12-14 最终结论（已修复）：**
- 真实根因是 **H.264 没有协商 RTX**：单个 RTP 包丢失后，接收端帧组装器一直等缺失的序号，
  后续帧被队头阻塞；约 3 秒后超时发 PLI，主机回关键帧才恢复。期间输入（CONTROL）不受影响，
  所以鼠标能正常动；主机也在继续发后续 P 帧，`rxp` 才持续上涨。
- `packetsLost=0` 是统计滞后/口径问题，不代表没丢包；`nack=0` 是因为 H264 没 RTX 时 SDK
  根本不发 NACK。
- 修复：在 `setLocalDescription` 前给 H264 手工加 `rtx/90000` + `apt=<h264-pt>`（`H264RtxSdp`）。
  实测 `sdp_offer rtx=1`、`sdp_answer rtx=1`，最大 gap **146ms**，`lost=115`、`nack=3`、
  `pli=0`，看门狗一次未触发。此前所有“主机停采/重启采集/光标管线”的判断都是被这个现象误导。
- 教训：`rxf` 停 + `rxp` 涨 + 低 RTT，不等于主机停采；先确认 RTX/NACK 是否真的协商。

## 10. 官方核心与“换成官方核心”的可行性

官方 Android 4.46.0 的媒体核心：

| 文件 | 大小/状态 | 说明 |
| --- | --- | --- |
| `lib/arm64-v8a/libstreamer.so` | 16 MB，ELF aarch64，**stripped** | 网易自编译 WebRTC + FFmpeg；字符串含 PLI/FIR/NACK/keyframe、`webrtc.*` 调优项 |
| `lib/arm64-v8a/libstreamer-jni.so` | 1 MB | JNI：`com.remote.streamer.controller.AndroidStreamerController` / `controlled` 的房间、收发、渲染、统计 |
| `com.remote.streamer.controller.StreamerControllerCallback` | Java 接口 | 只有连接状态、帧变化、音视频轨、RPC、文本/控制/二进制数据；**没有光标位置** |

结论：

1. **不能复用**：`libstreamer.so` 是专有二进制，没有源码/许可；把它打进 GPL 的 UUYC-Duo 属于
   再分发闭源库，许可与合规都过不去。JNI 还绑定 official `com.remote.streamer.*` 类和官方
   `StreamerController` 生命周期，脱离官方 APK 不可用。
2. **拿不到光标位置**：官方核心的回调面没有坐标；官方 Java 侧也是本地 `PointerMouseView` +
   主机 `CursorShape` 热点。换核心不会凭空多出一条位置管线。
3. **能合法补的“官方实现”是 RPC**：`CursorSetting`、`CaptureSetting`（含 `screen_id`）、
   `VirtualMouseSwitch`。这三条已在 §6 记录；`CursorSetting` 已接入。
4. 若必须换核心（例如确认接收端丢包/关键帧恢复是瓶颈），许可兼容的候选是 **doke69
   （GPL-3.0，libdatachannel + FFmpeg，严格接收器）**；Android 移植需要 JNI + MediaCodec/AAudio，
   工作量以周计，且解决不了主机采集停采。详见
   [remote-desktop-practices.md](remote-desktop-practices.md) §5。

## 11. 新增协议功能前的检查清单

1. **先反编译定位类**：`research/apk/jadx_*` 或重新跑 jadx（APK 里有一个坏 dex，jadx 会报错但其余类可出）。
2. **在 `L3` 的 oneof 列表和 `p000a.a.G` 分发器里确认字段号/方向**，不要只凭字符串猜。
3. **抓一次真实 wire**：记录 `Main` 字段号、子字段、触发时机；把原始 hex 只留在本机，不进仓库/日志。
4. **写 codec + 单测**（参考 `CursorShapeCodec`、`CaptureChangeCodec`），未知字段要能安全跳过。
5. **在本文补一行**：字段、方向、状态、风险；未验证的明确标“待验证”。
6. **再做 UI/行为**：先只记录/展示，确认不会破坏已有输入和渲染，再接入自动动作。

> 安全：抓包/日志里可能含 SDP、IP、账号、窗口标题。只在本机分析，不提交、不外传；诊断结束后删除
> `ops-trace.log` 等临时文件。
