<p align="center">
  <img src="docs/ui/duoremote-icon-512.png" width="112" alt="DuoRemote 图标" />
</p>

<h1 align="center">DuoRemote</h1>

<p align="center">
  面向双屏 Android 掌机的非官方 UU 远程客户端<br />
  <sub>Unofficial UU Remote client for dual-screen Android handhelds</sub>
</p>

<p align="center">
  <b>Status: beta</b> · v0.5.0 (versionCode 10) · Android 8.0+ · GPL-3.0
</p>

> **v0.5.0 首个公开测试版。** 当前代码已在 Retroid Pocket Duo 上完成串流、双屏/单屏、屏幕切换与超级屏、串流设置和文件传输新流程的主要验收，并新增应用内更新（国内源 + GitHub 双源）与国内精简下载站；尚未实现或未完整验收的边界功能见[功能与边界](#功能与边界)与[路线图](#路线图)。
>
> 本项目是非官方第三方客户端，与网易 / UU 远程无隶属关系。请自行确认账号与目标电脑的使用授权。源码仓库不提交 APK 二进制，请从下方发布渠道获取。

**下载与更新**

- **国内下载站（主源）**：[duo-remote.sourden.xyz](https://duo-remote.sourden.xyz/)
- **GitHub Releases（备用源）**：[v0.5.0 首个公开测试版](https://github.com/0sour/uuremote-duo/releases/tag/v0.5.0)
- **应用内更新清单**：[update-beta.json](https://duo-remote.sourden.xyz/update-beta.json)（备用：[GitHub raw](https://raw.githubusercontent.com/0sour/uuremote-duo/main/update-beta.json)）
- **当前发布**：`0.5.0` / `versionCode 10`，`duo-remote-0.5.0-release.apk`

---

## 目录

- [这是什么](#这是什么)
- [当前状态](#当前状态)
- [功能与边界](#功能与边界)
- [技术栈](#技术栈)
- [架构](#架构)
- [连接流程](#连接流程)
- [项目结构](#项目结构)
- [构建与运行](#构建与运行)
- [签名、隐私与安全](#签名隐私与安全)
- [设计资料](#设计资料)
- [路线图](#路线图)
- [许可证与免责声明](#许可证与免责声明)

## 这是什么

DuoRemote 是一个 Kotlin / Jetpack Compose 写的 Android 远程桌面客户端，目标设备是 **Retroid Pocket Duo、AYN Thor** 这类上下双屏、带实体手柄的 Android 掌机。

它直接实现 UU 远程的主控协议与标准 Android WebRTC，不依赖官方 Android 客户端，也不使用官方 `libstreamer.so`：

- **双屏**：上屏只读视频/摘要/流程概览，下屏是唯一操作面；单屏时整个屏幕是唯一操作面。
- **串流**：UU 信令 + WebRTC H.264/H.265/Opus；支持分辨率、帧率、画质、码率、编码（H.264/H.265）、真彩 4:4:4、HDR、画面缩放、主机光标合成、屏幕切换/本地旋转、超级屏与虚拟屏。
- **串流内左侧栏**：串流设置、文件传输、屏幕、超级屏、复制诊断、断开串流；触摸优先，串流时实体手柄直通远端。
- **本地优先**：设置、文件传输、屏幕与超级屏面板都能在不退出串流的情况下操作。
- **手柄优先**：主页/设置/账号/设备管理/文件页等本地页面保留焦点环与实体手柄导航（方向键/左摇杆移动、B 确认、A 返回、L1/R1 分类、L2/R2 子页）。

## 当前状态

| 项目 | 状态 |
| --- | --- |
| 版本 | `0.5.0`（首个公开测试版，versionCode 10，2026-12-17 更新） |
| 主要验证设备 | Retroid Pocket Duo（双屏 1920×1080 + 1280×960，Android 掌机） |
| 开发范围 | **当前聚焦双屏**（上屏只读 + 下屏操作）；单屏布局保留代码，暂不作为近期验收重点 |
| 自动测试 | 237 个 JVM 单测通过（CI 执行） |
| 构建 | debug / R8 release 通过；lint 通过；本地配置 keystore 后 debug 与 release 使用同一签名 |
| 发布 | 国内精简下载站 `duo-remote.sourden.xyz` 为主源，GitHub Release `v0.5.0` 为备用源，双源清单已上线且一致；国内源 v5→v9 应用内更新已在 Duo 真机走通；**源码仓库不提交 APK** |
| 网络验收 | 1080p60 / 720p30、H.264 RTX 卡顿修复、主机合成光标、超级屏开关与缩放、屏幕切换与本地旋转、文件传输协议/文件夹上下传已真机验证；设备管理关机确认、切屏高亮/切换、更新页双源布局已真机验证 |
| 会员适配 | 已按 UU 4.50.1 的 `member_type` / 试用 / 到期字段展示免费、VIP、SVIP；免费档连接时收敛到 30 帧 / 高清 / 自动码率 |
| 尚未复测 | 防窥隐私/关闭显示屏与断开锁屏真实效果；断网自动重连、剪贴板文字往返、Duo→PC 图片/文件、手柄震动、双屏热插拔、码率逐档、GitHub 备用源下载 |

## 功能与边界

### 已可用

| 模块 | 内容 |
| --- | --- |
| 登录 | 扫码登录、短信登录、token 持久化；登录页支持单屏二维码；短信验证码使用应用内数字键盘、不唤醒系统输入法；焦点环与手柄数字键盘导航已适配；登录过期提示覆盖全部页面 |
| 界面 | LumaDuo 风格壳层（左侧导航 + 顶栏 + 模式栏）；全局设置 8 类（画面/屏幕/超级屏/外设/安全/网络/外观/关于）；串流内设置紧凑左侧栏两级分类；主题支持深色/浅色/跟随系统，列表、详情、设置、文件、更新全应用适配亮色（视频画布、自制键盘键帽与视频 OSD 保持深色高对比） |
| 设备 | 设备列表按生产接口 `status == CONNECTED && controllable != false` 判定在线，兼容嵌套 `device`；返回前台及每 15 秒自动刷新；详情展示真实平台与 `version_name` 客户端版本（不再显示假的最近在线/上次画面占位）；设备管理支持改名、重启、删除、在线设备真实关机（SimpleAction 12，临时无采集控制会话）与二次确认；在线优先/按名称/最近连接排序 |
| 串流 | 加入房间、信令、control、WebRTC H.264/H.265/Opus；30 / 60 / 90 / 144 FPS、流畅 / 清晰 / 高清 / 原画、自动或 20–500 Mbps、H.264/H.265、真彩 4:4:4、HDR；H.264/H.265 SDP 手工协商 RTX 修复周期性 ~3s 卡顿；设备不支持 H.265 解码时自动回退 H.264 并提示 |
| 会员 | 读取昵称、`member_type`、试用状态与到期时间；免费版连接时按 30 帧 / 高清 / 自动码率收敛，VIP / SVIP 保留保存值；不做客户端校验绕过 |
| 双屏/单屏 | 上屏 Activity 只读视频/摘要；下屏 Presentation 承载完整 UI；单屏由上屏或下屏作为唯一宿主 |
| 屏幕切换 | 串流左侧栏「屏幕」列出 Main 7 屏幕源，高亮当前屏（proto3 缺省 `current_screen_id` 按主屏 0 处理），按 `CaptureSetting.screen_id` 切屏；连接时若主机已处于超级屏会自动应用保存的分辨率/缩放；切屏/退出超级屏后按 follow-remote 恢复原生完整采集 |
| 本地旋转 | 屏幕面板支持 自动 / 0° / 90° / 180° / 270° 本地旋转；180° 用 EGL 水平+垂直镜像，触屏/触摸板/光标输入坐标同步补偿 |
| 超级屏 | 串流左侧栏「超级屏」独立面板：总开关 + 分辨率（跟随当前屏 / 1920×1080 / 2560×1440 / 3840×2160）+ 缩放（100/125/150/175/200%），无刷新率选项；全局设置提供同一组默认值；`dpi_scale` 直接发送缩放百分比 |
| 虚拟屏 | 屏幕面板可创建 1920×1080 虚拟屏（RPC 12）并按行删除（RPC 13）；上限 3 个虚拟屏、物理+虚拟最多 5 个；超级屏开启或仅观看时禁用 |
| 输入模式 | 上屏输入模式：关闭 / 触屏 / 触摸板（双屏默认关闭防误触，单屏同样生效并持久化，旧 `direct_touch` 自动迁移）；触屏走原生 `touch_native`；始终由主机合成光标并隐藏本地虚拟光标 |
| 输入 | 触摸板相对/绝对移动、双指滚动/右键、长按拖拽、快捷键；自制键盘 v3（5 行布局、Fn 层、长按连发、右下迷你触控板、深/浅两套键帽随主题切换）；系统输入法页左侧输入 + 右侧 16:9 迷你触控板；上屏输入关闭/触屏/触摸板持久化；剪贴板同步（文字 + 图片 + 文件，默认关；RPC 9 格式列表/64 KiB 分块，图片 CF_DIB 转换，文件接收保存到 `Download/DuoRemoteDrop`，含拖放 AutoSave） |
| 手柄 | 手柄模式：直连电脑（默认）/ 桌面 / FPS / 模拟器，全局设置外设页与串流设置手柄页共用；直连走 XInput 位掩码、16ms `gpd_update`、零值释放、`gpd_disconnect`，其余模式在本机转成键鼠 RPC；串流本地手柄导航已暂停，其他本地页面保留手柄焦点树；首次启动弹出一次「手柄风格」选择（系统 Xbox / Retro / 稍后保持当前，默认 Xbox），实体键位提示固定 B 确认 · A 返回（左 Y · 上 X · 下 B · 右 A），不随模式改动 |
| 文件传输 | 串流左侧栏/设备管理进入；新流程：首页三入口（队列/历史、从远程下载、从本地上传）、两步选文件与选位置、顺序队列、持久化历史、任务暂停/继续（下载暂停时挂起块确认，上传暂停时停在已确认块）；本机文件为 app 内按存储卷（本机/SD 卡/U 盘）浏览页（所有文件访问权限）；远端目录浏览、单/多文件与文件夹递归上下传；上屏只读流程概览 |
| 观看模式 | 仅观看：客户端侧释放并拦截手柄/键鼠/触摸/文字，暂停剪贴板，禁用文件/屏幕切换等写操作；非被控端强制 |
| 安全 | 防窥屏：串流设置 → 安全可切换 关闭 / 隐私保护 / 关闭显示屏（RPC 7，显示主机确认状态）；断开后锁屏：SimpleAction 19 SET_AUTO_LOCK，全局设置与串流设置共用 |
| 主机操作 | 串流设置 → 主机：显示桌面、任务管理器、锁定电脑、重启电脑、关机（SimpleAction 2/13/10/9/12，危险操作二次确认）；定时关机为本机倒计时（30 分钟/1 小时/2 小时，需保持连接）；主机信息（Main 13 SystemMetrics 的 Windows 版本码/触屏/声音支持） |
| 多屏/多轨 | Main 7 多屏切换与虚拟屏 RPC 12/13；多个 `video_track_index` 时按当前屏发送 `SendVideoTrackRequest`（RPC 15），>1 条视频轨道时可在屏幕面板手动选择轨道并显示主机错误码 |
| 应用内更新 | 全局设置 → 关于 → 检查更新 + 自动检查开关；主源 `https://duo-remote.sourden.xyz/update-beta.json`，备用 GitHub raw；只比较 versionCode；清单校验 HTTPS/versionCode/下载源/size/SHA-256；双源按钮手动选择（国内源失败不静默切 GitHub）；当前国内源与 GitHub Release `v0.5.0` 均已上线；下载进度/速度/取消/重试；安装前校验 HTTP 长度、文件大小、SHA-256、包名、APK 内 versionCode 与当前签名证书；未知来源授权后拉起系统安装器；双屏内嵌 overlay（非 Dialog） |
| 画面缩放 | `fit` / `fill` / `original`；触屏坐标映射同步；本地即时生效，不重连 |
| 声音 | 远端音频：握手发送 `SimpleAction 25/26` 订阅/关闭主机扬声器；WebRTC Opus 播放走 `USAGE_MEDIA` 媒体音量/扬声器通路；静音开关与切后台自动释放/恢复 |
| 诊断 | 全局/串流设置「诊断统计」开关控制详情页是否显示 FPS/码率/RTT/丢包/事件流（关闭时显示提示）；上屏 OSD 与下屏实时状态胶囊始终显示；RTT 取 transport 当前选中 candidate-pair 并随网络切换恢复；本地菜单同步主机协议事件（采集异常/锁屏安全桌面/画面权限/分辨率变化）；支持复制诊断信息 |
| 品牌 | A1 双屏手柄 adaptive icon；应用内品牌位使用 512 图标；扁平双色双屏语言 |

### 部分可用 / 未完整验收

| 模块 | 说明 |
| --- | --- |
| 文件传输新流程 | 小文件下载/上传、路径跳转、文件选择、队列、历史与清空历史已在 Duo + 真实主机验证；多任务并发、取消/重试、>100MB、5000 文件上限待复测 |
| 虚拟屏 | RPC 12/13、状态机与面板已实现；Duo + 真实主机创建/删除成功（主机实际按自身分辨率创建虚拟屏并自动切换，删除后恢复物理屏）；3 个上限与多屏并发待复测 |
| 防窥屏 / 断开后锁屏 | 协议编解码、状态机与 UI 已接入并通过单测；防窥「关闭」RPC 已在真实主机确认，隐私保护/关闭显示屏与断开锁屏效果待复测 |
| 剪贴板图片/文件 | 图片：PC→Duo 实机验证（64×32 像素一致）；文件：PC→Duo 剪贴板文件列表实机验证（150 KB 文件 SHA-256 一致、文件夹递归保存成功），拖放 AutoSave 协议同路径已接入；Duo→PC 图片/文件 URI 发送路径待复测 |
| 下载暂停/继续 | 引擎单测覆盖：下载暂停挂起 BlockConfirm、上传暂停停在已确认块，继续后恢复；队列 UI 增加暂停/继续按钮；真实主机长时间下载暂停待复测（取消后的跨任务断点续传未支持，需重新开始） |
| 断网自动重连 | 2/4/8 秒退避 + 5 秒看门狗已实现，未做真实断网故障注入 |
| 剪贴板文字 | 文字 TEXT 通道与回声抑制已实现，单测覆盖；文字双向往返待复测（图片剪贴板已单独验证） |
| 手柄震动 | `gpd_vibration` 协议已接，未逐游戏/逐强度验证 |
| SendToRom 兜底 | `text_input` 失败回退 TEXT 通道，未做真机故障注入 |
| 双屏热插拔 | Presentation 随 display 增减重建，未做完整拔插压力测试 |
| 码率逐档 | 自动 / 20 / 50 / 100 / 200 / 500 Mbps 选项存在，未逐档长期观察 |
| H.265 / HDR / 真彩 | 全局设置「画面」与串流设置「画面」可选 H.264/H.265、真彩 4:4:4、HDR（重连后生效）；ConnectOptions/CaptureSetting/能力协商/H.265+RTX offer/answer 校验已实现并单测；H.265 保留 H.264 回退；需电脑与设备硬解/显示支持，真实主机效果待复测 |
| 应用内更新 / 下载站 | 清单解析、双源请求、下载校验与内嵌 overlay 已实现并单测；下载站 `https://duo-remote.sourden.xyz` 与 GitHub Release `v0.5.0` 已上线，根 `update-beta.json` 双源清单与服务器/raw 一致；Duo 真机完成 v5→v9 国内源自动发现、下载、校验与系统安装器覆盖安装；GitHub 备用源下载路径待目标网络环境复测 |
| 会员字段 | 解析按 UU 4.50.1 字段实现；旧版响应缺少 `member_type` 时视为未知并保留 VIP 画质 |

### 首个发布版范围之外 / 后续版本规划

> 以下项目不阻塞首个测试版复测；按后续版本继续推进。

| 功能 | 说明 |
| --- | --- |
| AV1 / 4K / 144Hz | AV1 未接；4K/144Hz 档位未完整验证（H.265/HDR/真彩已接入，见上） |
| 终端 / 端口映射 | 需被控端终端通道/端口映射 RPC 与独立页面 |
| 多语言 | 当前中文界面 |
| 指纹确认 | 未在参考主机协议中找到实现，安全设置中的占位入口已移除；不伪装成可用 |
| 静默安装 / 自动下载安装 | 更新必须由用户选择下载源并经系统安装器确认；不实现静默安装或后台自动安装 |
| 远程开机（WOL） | **暂不做**：没有可唤醒的测试硬件/被控端条件，无法验收 |
| 麦克风 / 语音 | 当前不采集 |
| 触屏虚拟按键 / 宏 / 轮盘 | 不做；实体手柄直通为主 |

## 技术栈

| 层 | 选型 |
| --- | --- |
| 语言 | Kotlin `1.9.23`，JDK 17 |
| UI | Jetpack Compose BOM `2024.04.01`，Material 3，自定义 Luma 双屏主题/焦点环/动效 |
| 宿主 | 单 Activity + `Presentation` 副屏；Activity 作用域共享状态，不用导航图 |
| 构建 | AGP `8.4.0`，Gradle `8.7`，compileSdk/targetSdk 34，minSdk 26 |
| 网络 | OkHttp `4.12.0`，Gson `2.10.1`，Kotlin Coroutines `1.8.0` |
| 实时 | `io.github.webrtc-sdk:android:125.6422.07`（H.264 / H.265 / Opus，SDP 手工加 RTX） |
| 存储 | DataStore Preferences；EncryptedSharedPreferences / Android Keystore 保存敏感材料 |
| 二维码 | ZXing core `3.5.3` |
| 测试 | JUnit 4，MockWebServer；JVM 单测由 CI 执行 |
| CI | GitHub Actions：单测 + debug APK artifact |

## 架构

```mermaid
flowchart TB
  subgraph APP["DuoRemote · Android"]
    A["MainActivity<br/>上屏 Activity"] --> R["路由与共享状态"]
    P["DuoPresentation<br/>下屏 Presentation"] --> R
    R --> H["主页 / 设备"]
    R --> S["设置 · 8 类"]
    R --> AC["账号"]
    R --> F["文件传输新流程"]
    H --> SC["SessionController"]
    F --> SC
    S --> DS["SettingsStore<br/>DataStore"]
    SC --> GP["手柄 / gpd_*"]
    SC --> RTC["WebRTC<br/>H.264/H.265 + Opus"]
    SC --> PROTO["Main 21/22 RPC<br/>CaptureSetting / 超级屏 / 虚拟屏 / 防窥 / 自动锁屏"]
  end
  SC --> API["UU API / 信令"]
  RTC --> PC["Windows 被控端"]
  GP --> PC
```

关键设计：

- **上屏只读**：上屏不放可聚焦控件；下屏/单屏是唯一焦点树。
- **路由在 Activity 作用域**：`Home / Settings / Account / Files` 由 Activity 持有，Presentation 重建不会丢状态；设备管理为设备页内弹层，不再有独立 `Devices` 路由；旧 v1 控制中心、旧文件页与旧单屏设置/账号/设备页面已删除。
- **串流 v2 工具箱**：串流中的本地菜单为触摸优先的左侧栏；串流设置、屏幕、超级屏为独立抽屉/面板，互不重复。
- **串流时手柄模式**：本地手柄导航在串流页暂停；直连电脑模式发往远端原生手柄，桌面/FPS/模拟器模式在本机转成键鼠 RPC；输入打开本地菜单/IME/仅观看时释放并抑制；其他页面仍保留焦点树。
- **主机合成光标**：`CursorSetting{cursor_capture:true}` 始终开启，客户端不再绘制本地虚拟光标，避免双光标不同步。
- **超级屏/虚拟屏 RPC 走 TEXT PPID 51**：与官方运行时设置通道一致；`screen_id=-1` 作为超级屏切换后的单活屏哨兵。
- **输入抑制**：本地菜单、输入法、设置、帮助打开时暂停直通并释放按键，关闭后恢复。

## 连接流程

```mermaid
sequenceDiagram
  participant U as 用户
  participant D as DuoRemote
  participant S as UU 服务
  participant P as 被控 PC
  U->>D: 扫码 / 短信登录
  D->>S: 登录、拉取设备列表
  D->>S: 加入房间、交换信令
  S->>P: 建立会话
  D->>P: WebRTC 视频 + 手柄/键鼠输入
  P-->>D: H.264/H.265 视频 / Opus 音频
  D->>P: TEXT PPID51 RPC（采集/屏幕/超级屏/虚拟屏/文件）
```

## 项目结构

```text
uuremote-duo/
├── app/
│   └── src/main/
│       ├── java/com/sour/duoremote/
│       │   ├── MainActivity.kt        # 路由、双屏宿主、集中按键分发
│       │   ├── data/                 # SettingsStore、update 清单/下载/校验等本地状态
│       │   ├── protocol/             # UU API / 信令 / WebRTC / QR / proto 编解码
│       │   ├── session/              # SessionController、文件传输引擎与队列
│       │   └── ui/
│       │       ├── streaming/        # 串流页 v2、设置、屏幕、超级屏、触摸板/键盘
│       │       ├── files/            # 文件传输新流程、浏览器、上屏概览
│       │       ├── settings/         # 全局设置（含超级屏分页）
│       │       ├── shell/            # 主页/设备/账号壳层页
│       │       ├── update/           # UpdateViewModel + 内嵌更新 overlay
│       │       ├── components/       # 共享焦点环、按压缩放、手柄风格首启弹窗
│       │       └── luma/             # Luma 主题、焦点环、动效
│       └── res/                      # adaptive icon、主题、字符串、file_paths
├── 原型/                             # 串流页 v2、文件传输 v2、登录页与首次使用 HTML 设计稿
├── docs/
│   ├── BUILDING.md                   # 构建、真机调试、签名与排查
│   ├── RELEASING.md                  # 发布构建与签名
│   ├── feature-matrix.md             # 功能矩阵与边界
│   ├── feature-parity.md             # 官方/第三方对照
│   ├── file-transfer.md              # 文件传输协议、队列与限制
│   ├── device-management.md          # 改名/重启/关机/移除与真实设备状态
│   ├── gamepad-emulation.md          # 手柄映射
│   ├── protocol-map.md               # UU 协议字段、RPC 与踩坑记录
│   ├── remote-desktop-practices.md   # 第三方远控做法与调研
│   ├── research-touchpad-keyboard.md # 触摸板/屏幕键盘调研
│   ├── v1-checklist.md               # 验收清单
│   └── ui/                           # HTML 设计稿、图标、规范
├── .github/workflows/android.yml     # 单测 + debug 构建
├── LICENSE                           # GPL-3.0
└── README.md
```

## 构建与运行

### 环境

- JDK 17
- Android SDK 34（compileSdk/targetSdk）
- Gradle Wrapper 8.7（仓库自带）
- Android 设备/模拟器：API 26+

```bash
# Linux / macOS / Git Bash
export JAVA_HOME=/path/to/jdk-17
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

```bat
:: Windows
gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

APK 输出：

```text
app/build/outputs/apk/debug/app-debug.apk
app/build/outputs/apk/release/app-release.apk   # 配置签名后
```

更细的环境、中文路径/测试 argfile 排查、双屏 display id 和 adb 命令见 [docs/BUILDING.md](docs/BUILDING.md)。

### CI

GitHub Actions 在 `push` / `pull_request` 时运行 `:app:testDebugUnitTest` 与 `:app:assembleDebug`，并上传 debug APK artifact；不创建 Release。

### 签名（统一签名）

- 本地通过根目录 `keystore.properties`（已被 `.gitignore` 排除）或环境变量提供签名材料。
- **配置签名后，debug 与 release 共用同一把 key**：测试包可覆盖安装并保留登录状态，后续测试版也使用同一签名。
- 未配置 `keystore.properties` 时，debug 使用 Android 默认 debug key，release 产出未签名 APK（便于 CI/混淆检查）。
- `keystore.properties`、`signing/`、`*.keystore`、`*.jks` 均不进入仓库。

## 签名、隐私与安全

这个仓库刻意不包含：

- 官方 APK、提取出的签名 key、keystore、token、二维码内容
- 账号昵称、手机号、设备主机名、SDP、IP、连接日志
- 真机测试截图、设计稿渲染截图（`docs/ui/shots/` 已忽略）
- 构建产物、`local.properties`、`.tmp/`、`research/`、`androguard.db`

提交 issue / PR 时请不要粘贴 token、二维码、SDP、IP、账号或完整日志。日志中的敏感字段应在应用侧脱敏。

## 设计资料

- 设计规范：[docs/ui/spec.md](docs/ui/spec.md)、[docs/ui/tokens.md](docs/ui/tokens.md)、[docs/ui/focus.md](docs/ui/focus.md)
- 图标定稿：[docs/ui/icon.md](docs/ui/icon.md)
- 页面设计稿：[docs/ui/](docs/ui/)；串流页 v2：[原型/串流页/串流页-v2.html](原型/串流页/串流页-v2.html)；文件传输 v2：[原型/文件传输/文件传输-v2.html](原型/文件传输/文件传输-v2.html)
- 触摸板/屏幕键盘调研：[docs/research-touchpad-keyboard.md](docs/research-touchpad-keyboard.md)
- 官方协议地图与排查手册：[docs/protocol-map.md](docs/protocol-map.md)
- 应用内更新与发布流程：[docs/RELEASING.md](docs/RELEASING.md)
- 国内精简下载站静态页：[web/](web/)（`index.html` / `icon.svg` / `update-history.json`）
- 第三方 UU 客户端/远控做法与踩坑：[docs/remote-desktop-practices.md](docs/remote-desktop-practices.md)
- 壳层前端参考 LumaDuo（GPL-3.0）：沿用其侧栏/顶栏/模式栏结构、焦点环与 `LumaTheme` 令牌，按 UUYC 的青色品牌色重绘；版权与来源见 [NOTICE](NOTICE)。
- 最终图标：A1「双屏手柄」，与 Bili-Duo 同一套扁平双屏语言；黑底、白描上屏、青描下屏。

## 路线图

| 阶段 | 内容 |
| --- | --- |
| 当前（v0.5.0 首个公开测试版，已双源发布） | 串流 v2 界面、串流内设置重做、超级屏、屏幕切换与本地旋转、虚拟屏创建/删除、文件传输新流程、H.264/H.265 RTX、H.265/HDR/真彩、全面审查与死代码清理、浅色主题与紧凑布局、统一焦点环/按压反馈/页面动画、手柄风格首启弹窗、设备管理真实关机与设备状态修复、切屏高亮/超时修复、应用内更新（国内源 + GitHub 双源 + 校验）与下载站；Duo 真机 v5→v9 更新闭环通过 |
| 下一步 | 真机复测 H.265/HDR/真彩/安全项/剪贴板/下载暂停/虚拟屏并发；GitHub 备用源下载路径；取消后的断点续传与大文件/并发传输 |
| 后续 | 终端/端口映射、多语言、AV1、4K/144Hz 完整验证 |
| 明确暂缓 | 远程开机（WOL）；单屏模式完善与验收；触屏虚拟按键/宏/轮盘 |

## 许可证与免责声明

- 代码以 **GNU General Public License v3.0** 发布，见 [LICENSE](LICENSE)。
- 本项目为**非官方**第三方客户端，与网易、UU 远程及其关联公司无隶属或背书关系。
- “UU 远程”、“网易”等名称/商标归其各自权利人所有。
- 本项目按“现状”提供，不附带任何明示或暗示担保；使用前请确认账号、设备和远程控制授权，风险自负。
