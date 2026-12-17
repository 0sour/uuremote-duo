# DuoRemote 功能实现表

> 更新：2026-12-16
> 目的：对照官方 UU 远程与开源主控端，明确 v1 需要什么、现在做到哪、下一步先做什么。
> 状态口径偏严格：**只有真机走通才算 ✅**；“有 UI/有设置但没有协议效果”一律标 🟡。
> 官方/第三方逐页功能与选项位置见 [feature-parity.md](feature-parity.md)。
>
> **2026-12-15 记录（v0.4.0 测试版准备）：**
> - 串流页 v2 重做：下屏工具箱、480px 左侧栏两级串流设置；上屏输入模式（关闭/触屏/触摸板，双屏默认关闭）；原生 `touch_native`；主机合成光标 + 隐藏本地虚拟光标；串流时手柄始终直通。
> - 串流左侧栏一级入口：串流设置 / 文件传输 / 屏幕 / 超级屏 / 复制诊断 / 断开；**旧 v1 控制中心与旧文件页死代码已删除**，全局设置现为 8 类（新增超级屏）。
> - 屏幕：Main 7 屏幕列表切换（`CaptureSetting.screen_id`）、本地旋转 0/90/180/270（180° EGL 镜像）、切屏/退超级屏后恢复原生采集；超级屏进入/退出/分辨率/缩放（100/125/150/175/200，无刷新率）；虚拟屏创建/删除 RPC 12/13（单测通过，待真机复测）。
> - 文件传输新流程：首页三入口、队列/历史持久化、两步选文件/位置、本机按存储卷浏览（所有文件访问权限）；协议与队列已实现，真实主机端到端待复测。
> - H.264 SDP 手工加 RTX 已修复周期性 ~3s 卡顿；设置与串流设置亮度调整、内置拼音键盘已移除。
> - 已知未完成项（截至 12-15）：多视频轨道、拖放/剪贴板文件、断点续传、H.265/HDR、关机/终端/端口映射、更新/多语言/指标；WOL 暂不做（12-16 已补齐剪辑板文件/暂停继续/H.265/HDR/真彩等，见下方记录）。
>
> **2026-12-16 记录（安全设置补齐 + 实机复测）：**
> - 断开后锁屏：全局设置「安全 → 断开后锁屏」与串流设置「安全 → 断开后锁屏」共用 `DuoSettings.lockOnDisconnect`；协议为 SimpleAction 19 `SET_AUTO_LOCK`（CONTROL binary，params 字段 5 = 2 开 / 1 关），握手就绪时按保存值下发（默认也发 1 清残留），切换时重发。
> - 防窥屏：串流设置「安全 → 防窥屏」支持 关闭 / 隐私保护 / 关闭显示屏（RPC 7 `PrivateScreenSetting`，TEXT PPID51；主机 ack 字段 3 + Main 15 `private_screen_state`，10s 超时，状态以主机确认的回退结果为准）；全局设置安全页移除「指纹确认」占位，防窥屏改为指向串流内设置的说明行。
> - Duo 实机复测：文件传输新流程小文件下载与上传端到端成功（内容校验通过、历史/清空正常）；虚拟屏创建（主机按自身分辨率创建并自动切换）与删除（恢复物理屏）成功。
> - 主机操作：串流设置 → 主机新增显示桌面(2)/任务管理器(13)/锁定电脑(10)/重启电脑(9)/关机(12)（确认后发送 SimpleAction），以及本机倒计时定时关机（30 分钟/1 小时/2 小时，需保持连接）；设备管理里的关机已接真实控制 RPC（SimpleAction 12，临时无采集会话握手后发送并释放），重启仍走账号 API。
> - 更新检查：全局设置 → 关于 → 检查更新（GitHub Releases API 比较版本，打开下载页）。
> - 剪贴板图片：RPC 9 `FormatList`/`FormatDataAsk`/`DataBlock` 与响应字段 5、DIB↔ARGB、Android
>   FileProvider 剪贴板图片读写；单测覆盖编解码与 DIB 转换，真实主机双向同步待复测。
> - 剪贴板文件/拖放：RPC 9 字段 4/5/6/7/8（FileDescList/FileContents/Cancel/DescSegment/AutoSaveComplete）；PC→Duo 剪贴板文件 150KB SHA-256 一致、文件夹递归保存成功；Android 剪贴板文件 URI→PC 发送端已接入。
> - 下载暂停/继续：下载暂停挂起 BlockConfirm，上传暂停停在已确认块，队列 UI 增加暂停/继续；取消后的跨任务断点续传未支持。
> - 多轨/主机指标：SendVideoTrackRequest（RPC 15）按当前屏 video_track_index 发送；Main 13 SystemMetrics 通用指标解析并在主机信息行显示。
> - 新协议尚未在真实主机触发防窥屏/断开锁屏/重启/关机/剪贴板图片/文件发送/下载暂停长时间效果，待用户复测。
>
> **2026-12-16 记录（H.265 / HDR / 真彩）：**
> - 设置：`DuoSettings.codec`（h264/h265）、`trueColor`、`hdr` 持久化；全局设置 → 画面与串流设置 → 画面均可选 H.264/H.265、真彩 4:4:4、HDR（标注重连后生效），恢复默认还原为 H.264/SDR/4:2:0。
> - 协议：`ConnectOptions` 发送 `CaptureParams.chroma_format`（7=3/1）、`enable_hdr`（9）与按编码/色度展开的重复 `DecoderCap`（2=codec_type 1/2、5=chroma_format 1/3）；`CaptureSettingRequest` 同步发送 7/11/13（codec_type 1=H264/2=H265）；`CaptureSettingSync` 解析色度/码率/DPI。
> - 信令：`streamer_data` 的 `frame_quality_capability` 按所选编码补充 H.265 行，真彩/HDR 补充 4:4:4 与 10-bit 能力行并保留 4:2:0/8-bit 回退；启用 HDR 时显示 `hdr=1`。
> - RTC：H.265 优先 offer + H.265 RTX，同时在 offer 中保留 H.264 + RTX 作为回退；SDP 规范化 H.265 fmtp（Main/SRST）；answer 校验 H.265 参数/视频 m-line=0，H.264 回退可继续；`DefaultVideoDecoderFactory` 使用 MediaCodec 硬解。
> - 单测覆盖 ConnectOptions/StreamerCapability/VideoCodecPreferences/H264RtxSdp/VideoAnswerSdp/SuperScreenCodec/CaptureSettingSync/串流设置同步；真实主机 H.265/HDR/真彩效果待复测（取决于电脑编码器与 Duo 硬解/屏幕能力）。
>
> **2026-12-16 记录（应用内更新 + 国内下载站，v0.5.0 / versionCode 5）：**
> - 清单/客户端：`data/update/UpdateModels.kt` 严格校验 versionCode、HTTPS 下载源、size>0、64 位 SHA-256；`UpdateClient` 独立 OkHttpClient（不携带 UU Cookie/签名），依次请求 `https://duo-remote.sourden.xyz/update-beta.json` 与 GitHub raw，minSdk 过高时直接失败不切备用源。
> - 下载/安装：`UpdateDownloader` 流式下载 + SHA-256 进度（150ms）、取消删除临时文件、HTTP 长度/文件大小/SHA-256/包名/APK 内 versionCode/签名证书（API 28+ GET_SIGNING_CERTIFICATES，26/27 GET_SIGNATURES）校验；FileProvider `${applicationId}.fileprovider`；`REQUEST_INSTALL_PACKAGES` 与未知来源授权页，返回后自动继续安装。
> - UI：`UpdateViewModel` 状态机（Idle/Checking/Latest/Available/Downloading/Ready/NeedsPermission/Installing/Error）；`UpdateOverlay` 为 Compose 内嵌 overlay（非 Dialog），左说明右操作，双源手动选择、进度/速度/取消/重试、B 关闭；设置 → 关于新增检查更新与「打开应用时自动检查更新」开关（默认开，进程内只自动检查一次）；左侧栏底部显示可选中「新版本」胶囊，确认打开更新页；R8 保留 `data.update` 包。
> - 下载站：`web/index.html`、`web/icon.svg`（DuoRemote 图标）、`web/update-history.json` 已改为 DuoRemote 青色主题与 `0sour/uuremote-duo` 链接；历史版本只给更新说明与 GitHub 链接。
> - 验证：239 JVM 单测通过、lintDebug 通过、release 0.5.0 构建成功，签名与 0.4.0 一致（SHA-256 `7045f324…`，同 release keystore）；DEX 已确认保留 `versionCode/downloads/sha256/publishedAt` 字段。服务器部署与真实更新闭环待确认后执行。
> - staging 更新闭环（2026-12-16）：下载站 `https://duo-remote.sourden.xyz`（站点 30，证书 20）已上线；`/test/` 清单 + 0.5.0 APK 实测旧 `versionCode 4` debug-staging（同 release 签名）→ 自动发现 v0.5.0 → 国内源下载（~8.8 MB/s）→ 大小/SHA-256/包名/versionCode/签名校验 → 未知来源授权 → 系统安装器确认 → 安装成功（versionCode 5）。期间修复两个真机问题：nginx 的 APK MIME/no-cache 规则改为匹配子路径；新增独立 `UpdateFileProvider` 子类（避免与 `.files` 共用 FileProvider 类冲突）并在安装 Intent 附加 ClipData + 显式 URI 授权。最终 release 已在 Duo 安装，GitHub Release 尚未创建。
>
> **2026-12-16 记录（自制键盘 v3 + 系统输入法展开态）：**
> - 自制键盘 v3：5 行无方向键布局，新增 Esc/Tab/Caps/Del/Win、Fn 层（数字→F1–F12、Esc→`` ` ``）、长按退格/Del 连发、中/英 Ctrl+Space；右下角 2.5 格×2 行小型触控板（单指拖动相对移动、轻点左键、左右键按钮、双指滚动；`Vibrator` 12ms 短震 + 可选按键音；键帽真实按下动画 4dp 下沉/94% 缩放/150ms 回弹）。紧凑系统输入法左上角提供可点的「自制键盘」切换按钮。
> - 系统输入法展开态：检测 IME/可用高度后自动切换紧凑布局——隐藏模式行，输入框压成单行（保留同一 BasicTextField 焦点），触控板占满键盘上方全宽，右侧大号左/右/中键；收起后恢复原左右布局；对 Presentation 未自动 resize 的情况按 IME 高度预留底部空间。已在 Duo debug preview 真机目视验证布局与 Gboard 展开态、Fn 层切换；真实震动与打字发送待用户复测。

**2026-12-16 记录（全面代码审查与整理，v0.5.0 同版本重建）：**
- 死代码清理：删除旧单屏设置/账号/设备页、旧主页/旧键盘/旧控件、旧流式焦点状态、旧单/批下载 API、`OpsTrace`/`MainFieldProbe` 诊断空转、未用资源与依赖/权限（保留 WebRTC 网络监测所需的 `ACCESS_NETWORK_STATE`）；删除陈旧测试并更新 live 逻辑测试（237 JVM 单测）。
- 功能接线：文件专用会话（`CT_FILETRANSFER`）完整停在文件页且不请求桌面采集/手柄；诊断统计开关接入详情页（关闭隐藏详情，OSD/状态胶囊始终显示）；上屏输入统一为持久化设置（双屏/单屏共用，旧 `direct_touch` 迁移）；主题入口（深色/浅色/跟随系统）与全应用亮色适配；手柄模式四选一（直连/桌面/FPS/模拟器）；文件传输弹窗返回键/焦点闭环/点遮罩关闭；超级屏/隐私/屏幕切换补全仅观看与会员门控；多视频轨道选择与 RPC 错误提示；登录过期提示覆盖全部页面；设备管理离线设备禁用文件传输；主机会话事件（采集异常/安全桌面/画面权限/分辨率同步）写入共享提示。
- 设置一致性：新增 `SettingOptions` 共享选项源（画质含原画、灵敏度 0.6–2.5×、码率/OSD/方向）；全局与串流设置补齐常亮、三指键盘、自动重连、Y 轴反向、触感反馈、显示方向、诊断开关；串流恢复默认补齐 OSD/重连/触感/反向；移除误导固定行（上屏方向/键盘高度）；详情页去除硬编码自适应/局域网/P2P。
- 主题/焦点/动画：Luma 调色板改为 `LocalLumaColors` 随主题切换（视频/OSD/自制键盘键帽固定深色）；三套焦点环统一为共享 `duoFocusRing`（外环 2dp 间隙+2dp 环、圆角跟随控件、辉光遵循风格），`OutlinedTextField` 补齐焦点环，`LumaFocusable`/登录/APK 选择/本地菜单统一 90ms 按压缩放；补齐详情、OSD 位置/透明度、单屏工具箱、上屏页面、文件上屏概览、设备详情、设置开关/分段/工具条、更新页状态/进度/源按钮、弹窗入场等基础动画；抽屉/弹窗宽度自适应。
- 文档：同步 README、gamepad-emulation、file-transfer、icon、tokens、ui 历史参考与下载站更新说明；服务器部署与 Duo 覆盖安装验证见复测清单。

- 2026-12-16 后续修复：详情页关闭诊断时提前 return 导致 Compose 槽位崩溃改为 if/else，并把诊断统计默认开启（旧默认 false 自动迁移）；串流下屏右上角改为本机电量百分比+电池图标；本地菜单/屏幕/超级屏/串流设置抽屉宽度从 0.72 屏宽修正为 `widthIn(max=240dp).fillMaxWidth()` 紧凑布局。
- 2026-12-17 音频/H.265/超级屏/延迟修复：① 远端无声根因是握手未发 `SimpleAction 25 (SPEAKER_OPENED)`，补 25/26 订阅与静音同步，Duo 真机确认音频 RTP 到达且 AudioTrack 播放；② H.265 原生解码不支持导致 `libjingle_peerconnection_so` SIGSEGV，取消合成 H.265 能力，连接时自动回退 H.264 并提示/写回设置；③ 连接时主机已处于超级屏则自动应用保存的超级屏分辨率与缩放；④ RTT 改为读取 transport `selectedCandidatePairId` 对应 candidate-pair，修复卡顿后延迟停在 823/2055ms 不恢复。
- 2026-12-16 多屏切换修复：`ScreenSources.current_screen_id` 按 proto3 默认值处理（缺省为 0，主屏 id 0 不编码在 wire 上）；修复初始不凸显当前屏、切回主屏后因解析为 -1 导致一直“正在切换屏幕”并 15 秒超时卡住的问题。真机验证 DP↔屏幕 2 切换与高亮均正常。
- 2026-12-16 设备列表真实数据修复：在线判断改为 `status == CONNECTED && controllable != false`（修复 `DISCONNECTED` 被当成在线），兼容嵌套 `device`；主页设备详情移除假的「最近在线 / 上次画面」，改为真实平台与 `version_name` 客户端版本；返回前台及每 15 秒自动刷新设备列表。
- 2026-12-16 设备管理关机接通：主页设备管理「关机」不再占位，在线设备确认后若已有同设备会话则直接发送 SimpleAction 12，否则建立临时无采集 CT_FILETRANSFER 控制会话，握手就绪后发送并释放；离线/跨设备占用/仅观看会阻止。未在测试中真实触发关机。
- 2026-12-16 手柄风格首次弹窗：首次启动/覆盖安装后弹出一次，选择系统「手柄风格」Xbox / Retro（可稍后设置保持当前，默认 Xbox）；选择即保存并生效，之后可在 全局设置 → 外设 或串流设置修改。两种模式的实体按键与界面提示保持一致（B 确认 · A 返回，实体丝印左 Y · 上 X · 下 B · 右 A），仅输入入口归一化 Retro 键码。

## 0. 参考项目

| 项目 | 平台/形态 | 主要参考价值 |
| --- | --- | --- |
| [Antman2023/UURemote-ns](https://github.com/Antman2023/UURemote-ns) | C++ / Switch | 扫码/短信登录、设备列表、WebRTC H.264/Opus、Joy-Con 与触屏键鼠，最小主控链路 |
| [doke69/YOUYOU-Remote-ns](https://github.com/doke69/YOUYOU-Remote-ns) | C++ / Switch | H.265/NVDEC、画质/码率档位、Xbox 手柄直连、剪贴板文本兜底 |
| [Antman2023/UURemote-web](https://github.com/Antman2023/UURemote-web) | Node + 浏览器 | `docs/protocol.md`、Protobuf、信令/control/soac、输入 JSON 的最完整文字资料 |
| [hanakokoizumi/uux](https://github.com/hanakokoizumi/uux) | Rust / Linux | 现代协议细节：多显示器、剪贴板、文件、终端、`text_input`、`streamer_data` |
| [GaryOAO/UUWay](https://github.com/GaryOAO/UUWay) | Linux 被控端 | 官方 Windows 被控端在 Wine 下运行；验证 Unicode 文本注入路径 |
| bili-duo（同系列 Android 双屏项目） | Android 双屏 | Duo Presentation、单焦点树、手柄风格、IME 门控、亮暗主题、更新检查 |
| 官方 UU 远程 | Windows/Android/TV | 4K/144、文件传输、远程开机、按键映射、无线副屏、多会话接管 |

状态图例：

- ✅ 已实现且真机验证
- 🟢 已实现，未做完整真机验收
- 🟡 部分实现：只有 UI/设置/半条链路
- ⬜ 未开始

---

## 1. 账号与设备

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| 官方 TV APK 导入并本地提取签名 key | UURemote-ns | ✅ | P0 | 指纹校验；key 加密保存，不写日志 |
| 二维码登录 | UURemote-ns / web | ✅ | P0 | 生成、轮询、过期、刷新、确认已走通 |
| 短信验证码登录 | UURemote-ns | 🟢 | P0 | UI/API 已实现；未真实发短信验收 |
| token 持久化 / 自动登录 | 全部 | ✅ | P0 | EncryptedSharedPreferences |
| 设备列表 / 在线状态 | 全部 | ✅ | P0 | 真实账号数据 |
| 设备详情（系统/分辨率/上次连接） | 官方 | 🟢 | P1 | 安全读取 resolution；Unix 秒/毫秒时间格式化为 MM-dd HH:mm，缺失显示“—” |
| 手动刷新设备 | 全部 | ✅ | P0 | Y / 刷新按钮 |
| 账号页 / 切换账号 / 退出登录 | 官方 | 🟢 | P1 | 上屏只读摘要（真实昵称/在线数/版本）+ 下屏操作；刷新/二次确认退出/返回，清 token 保留签名材料 |
| 远程开机（WOL） | 官方 | — | 暂不做 | **没有可唤醒的测试硬件/被控端条件，暂不排期**；设备详情入口也不做 |
| 重启 / 关机 / 定时关机 | 官方 | 🟡 | P2 | 重启接账号 API `/device/{id}/reboot`；关机与定时关机走被控端 SimpleAction 12（设备管理关机已接临时无采集控制会话）；真实主机效果待复测 |
| 设备重命名 / 删除 | 官方 | 🟢 | P2 | 设备管理页：`PUT /device/{id}` 改别名、离线设备 `POST /device/{id}/unbind`；确认弹层；未对真实账号执行 |
| 设备搜索 / 排序 / 最近连接 | 官方 | 🟡 | P2 | 排序（在线优先/名称/最近连接）与最近 8 台记录已完成；搜索尚未做 |

## 2. 串流与媒体

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| 加入房间 → Engine.IO 信令 → control → SOAC | UURemote-ns / web | ✅ | P0 | 真机 1080p 桌面已出画 |
| H.264 硬解 + SurfaceViewRenderer | UURemote-ns | ✅ | P0 | MediaCodec |
| 视频等比铺满 / 黑边 | 全部 | ✅ | P0 | `SCALE_ASPECT_FIT` |
| Opus 远端音频 | UURemote-ns | 🟢 | P0 | 已创建音频 transceiver/ADM；实际出声未验收 |
| 静音 / 音量开关 | 官方 | ✅ | P0 | 工具栏静音 |
| 连接阶段 / 首帧状态 | 全部 | ✅ | P0 | “正在等待画面…” |
| 统计面板（FPS/码率/RTT/丢包/编码/时长） | YOUYOU / uux | ✅ | P0 | `framesDecoded` 差值兜底 FPS |
| 分辨率 / 帧率 / 画质设置 | YOUYOU | ✅ | **P0** | 720p30 与 1080p60 真机切换验证（状态页 1280×720/30FPS）；画质档位与码率上限尚未逐档切换 |
| 码率上限 | YOUYOU | 🟢 | P1 | `max_custom_bitrate` field 8 已随设置下发 |
| 手动重新连接 | 全部 | ✅ | P0 | 状态页按钮；复用当前画质设置 |
| 自动重连（3 次/退避） | 官方 | 🟢 | **P0** | 2/4/8 秒退避；5 秒断线看门狗；远端主动释放不重连 |
| ICE restart / 网络切换恢复 | uux | 🟡 | P1 | v1 用整链自动重连覆盖；WebRTC ICE restart 留 P2 |
| 屏幕切换 / 本地旋转 | uux | ✅ | P1 | 串流菜单→屏幕：Main 7 屏幕源列表、按 `CaptureSetting.screen_id` 切屏、切屏/退出超级屏后 follow-remote 恢复完整采集；本地旋转 自动/0/90/180/270（180° EGL 水平+垂直镜像），触屏/触摸板/光标坐标补偿；RP Duo 复测无半屏/方向 bug |
| 超级屏 | 官方 | ✅ | P1 | 串流菜单→超级屏独立面板（总开关 + 分辨率完整 picker + 缩放 100/125/150/175/200，无刷新率）；全局设置新增「超级屏」分页；Enter/Quit RPC 26/14 + CaptureSetting，TEXT PPID51；缩放直接发 `dpi_scale` 百分比；RP Duo 复测通过 |
| 虚拟屏创建 / 删除 | 官方 | 🟢 | P2 | 屏幕面板：创建 1920×1080（RPC 12）、按行删除（RPC 13）；虚拟屏 ≤3、物理+虚拟 ≤5；超级屏/仅观看禁用；编解码与状态机单测通过，真实主机待复测 |
| 多视频轨道 / 多屏页签 | 官方 / uux | ⬜ | P2 | 单轨道切屏已可用；多 `video_track_index` / `SendVideoTrackRequest` 与独立窗口未接 |
| H.265 / HEVC | YOUYOU | 🟢 | P2 | 设置/ConnectOptions/streamer 能力/SDP H.265+RTX/answer 校验/回退 H.264 已实现并单测；MediaCodec 硬解；真实主机待复测 |
| AV1 | 官方 | ⬜ | P2 | 未接 |
| 4K / 144Hz | 官方 | ⬜ | P2 | 协议档位 + 解码/带宽 |
| 直接触摸视频（绝对鼠标） | 官方 | ✅ | P1 | 设置开启后：单指点按左键、拖动移动、长按拖拽、双指滚动/轻点右键；按 FIT 黑边裁掉。真机已验证移动+点击打开窗口，并同步触摸板光标位置 |
| 观看模式（仅观看） | 官方 | ✅ | P1 | 客户端门控：开启时释放并拦截键鼠/触屏/手柄/文字，暂停剪贴板；控制中心与设置均可切换。RP Duo 真机验证：触摸板滑动前后上屏 0 像素变化；非被控端强制 |
| 画面缩放 / 1:1 | 官方 | ✅ | P1 | 适应/铺满/原始三档；本地即时生效、不重连。RP Duo 4:3 下屏验证 fit 上下黑边、fill 左右裁切。按帧尺寸计算 SurfaceView 尺寸，避免 fillMaxSize 覆盖缩放模式 |
| 真彩 4:4:4 / HDR | 官方 / uux | 🟢 | P2 | 设置/ConnectOptions chroma_format+enable_hdr/CaptureSetting 7+11+13/能力协商/解码器能力行已实现并单测；需电脑与设备支持，真机待复测 |
| 小窗模式 | 官方 | 🟢 | P2 | 单屏串流按 Home 进入画中画，隐藏工具箱只保留视频；Duo 真机验证 |
| 多屏页签 / 独立窗口 | 官方 / uux | ⬜ | P2 | 顶部屏页签、拖出独立窗口；依赖多显示器 RPC |
| 麦克风 / 语音 | 官方 | ⬜ | P2 | v1 明确不采集 |
| 首帧耗时 / 卡顿诊断 | uux | 🟡 | P2 | 状态页已有首帧、累计丢帧、FPS、码率、RTT、丢包；仍无持久化诊断日志 |

## 3. 键鼠与文本输入

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| 触摸板相对/绝对移动 | 全部 | ✅ | P0 | `mouse_absolute` |
| 左/中/右键、单击、拖拽锁定 | 全部 | ✅ | P0 | `mouse_button` / 点击 |
| 双指滚动 | 官方 | ✅ | P0 | 双指平均位移 |
| 双指点击右键 | 官方 | 🟢 | P0 | 双指轻点（<320ms、无滚动）发右键 |
| 长按拖拽 | 官方 | 🟢 | P0 | 单指按住 500ms 后按下左键，抬手释放；拖拽锁定时不重复按键 |
| 英文 VK / 修饰键粘滞 | UURemote-ns | ✅ | P0 | Ctrl/Alt/Shift/Win |
| 内置拼音 + 候选条 | 官方 / bili-duo | — | — | 已移除（2026-12 重构）；当前使用系统 IME |
| 系统输入法（Gboard/搜狗） | 官方 | ✅ | P0 | 下屏 Presentation 实测可弹；需先点输入框获得焦点 |
| 长按 Backspace / 方向键连发 | bili-duo | 🟢 | P1 | 500ms 后 55ms 连发，内置键盘与 IME 浮层均生效 |
| 键盘符号/功能第二页 | 官方 | 🟢 | P2 | `?123`/`ABC` 切换；ASCII 符号走 Shift+VK，货币/数学符号走 text_input |
| 快捷键面板（复制/粘贴/任务管理器…） | 官方 | ✅ | P1 | 顺序发送并释放 |
| 文本输入兜底 `SendToRom{RomMsg_Text}` | web / uux | 🟢 | P1 | CONTROL 的 `text_input` 发送失败时，改走 TEXT 通道二进制 `Main.SendToRom` |
| 剪贴板同步（文字） | uux / YOUYOU | 🟢 | P1 | 默认关闭；TEXT 通道 RPC，双向 ≤2048 字，回写后抑制回声 |
| 剪贴板图片 / 文件 | 官方 / uux | ⬜ | P2 | 官方支持移动端与 Windows 互传图片/文件；我们仅文字 |
| 文件传输（目录浏览 + 单/多文件上下传） | uux / 官方 | 🟢 | P1 | 串流菜单/设备管理进入；新流程（首页三入口、两步选文件/位置、顺序队列、持久化历史）；app 内按存储卷浏览（本机/SD/U 盘，所有文件访问权限）；TEXT PPID 51 + FTP protobuf，64 KiB 块、15/30 秒超时；协议/文件夹上下传已真机验收，新流程端到端待复测 |
| 文件夹上传/下载（含子目录） | uux / 官方 | 🟢 | P2 | 下载走 `SendRequest(list_data=empty)` + 清单；上传先 `DirCreate`→`Rename` 建目录，再逐文件 `ReceiveRequest`；应用目录双向已真机验收，授权 SAF 目录待验证 |
| 拖放 / 剪贴板文件 | uux / 官方 | 🟡 | P2 | 文件夹与多文件顺序传输已做；Android 拖放与剪贴板文件协议未做 |
| 终端 / 端口映射 | 官方 / uux | ⬜ | P2 | 官方 PC 控制中心工具；需要被控端 RPC/终端通道 |
| 中文词典扩容 | 官方 | 🟡 | P1 | 现有 asset 很小，候选覆盖不足 |
| 默认输入（内置/系统）设置 | 官方 | 🟢 | P1 | 选中键盘 Tab 时按设置打开系统 IME 或停留内置键盘 |
| 触感 / 按键音 | 官方 | 🟢 | P2 | 键盘/触摸板/账号/工具条按键接入 HapticFeedback + 系统 CLICK 音效，受设置控制 |

## 4. 手柄

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| 手柄直通 `gpd_connect/update/disconnect` | UURemote-ns / YOUYOU | ✅ | **P0** | 真机用 Windows `XInputGetState` 验证：连接/断开、全部按键位、轴、扳机、D-pad |
| 60Hz 节流 / 轴 / 扳机 / D-pad | 两者 | ✅ | **P0** | 16ms 循环；A/B/X/Y、LB/RB、L3/R3、Start/Back、D-pad、LT/RT、双摇杆逐项核对 |
| 震动反馈 | 官方 | 🟢 | P1 | 解析 `gpd_vibration` 的 left/right_motor，按振幅驱动马达；未在支持震动的游戏里验收 |
| 串流手柄直通 | 官方 | ✅ | **P0** | 2026-12-14 起串流页本地手柄导航暂停，手柄始终直连远端；本地菜单打开时暂停直通/释放按键，关闭后恢复 |
| 本地 UI 导航 | bili-duo | 🟢 | P1 | Tab 行 + 内容行两级：触摸板 5 键、快捷键 12 卡、状态页 2 键 |
| Xbox/Retro 归一化 | bili-duo | ✅ | **P0** | 设置实时写入 `InputRouter.style`；真机切换 Retro 后实体 B 即返回 |
| 死区 / 轴反向 | bili-duo | 🟢 | P1 | 16% 死区的缩放已在真机轴值上核对；8/25% 与 Y 反向未逐项真机切换 |
| 实体手柄 → 键鼠模拟 | 官方 / uux | 🟢 | P2 | 本地输入层转换，内置桌面/FPS/模拟器模板，无需被控端配合；单测覆盖映射与释放，远端实际输入待真机验收 |
| 触屏虚拟按键 / 轮盘 / 宏编辑器 | 官方移动端 | — | 不做 | Duo 一体手柄常驻，屏幕按键遮挡画面、轮盘被物理摇杆取代；仅保留设计参考 |
| 手柄当键鼠（左摇杆鼠标等） | UURemote-ns | 🟢 | P2 | 「桌面」模板：左摇杆鼠标、右摇杆滚轮、A/B/X 三键、Y/START 回车 |
| 断开 release-all | 官方 | 🟢 | P0 | 键盘 heldKeys + 鼠标 heldButtons + 手柄零值；切 Tab 释放键盘 |

## 5. 双屏 / 单屏

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| Presentation 双屏宿主 | bili-duo | ✅ | P0 | 下屏 640×480dp |
| 双屏主页 / 设置 / 串流 / 登录 | bili-duo | 🟢 | P0 | 上屏只读、下屏操作；主页动作条、8 类设置（含超级屏）、串流页 v2 已接入；旧控制中心页面已删除 |
| 单屏上屏 Activity / 下屏 Presentation | bili-duo | ✅ | P0 | 横屏 |
| 单屏抽屉拖拽 / 收起 / 悬浮按钮 | 官方 | ✅ | P0 | 上屏 58%、下屏 62% 默认 |
| 焦点环 / 首帧即显示 | bili-duo | ✅ | P0 | 白环 + 柔光；亮色墨环 |
| 系统 IME 在副屏显示 | bili-duo | ✅ | P0 | Gboard 实测；需点输入框 |
| 串流本地菜单（左侧栏） | 官方 | ✅ | P0 | 6 项：串流设置/文件传输/屏幕/超级屏/复制诊断/断开；触摸优先；手柄说明一级按钮已摘掉；串流设置/屏幕/超级屏打开独立抽屉 |
| 下屏拔插 / failover 不丢会话 | bili-duo | 🟢 | P1 | 会话在 Activity 作用域；display 增减只重建 Presentation，切 SINGLE_TOP/DUAL |
| 上屏 OSD 最小化 | 官方 | ✅ | P0 | 上屏状态胶囊始终显示实时分辨率/FPS/RTT+解码；支持位置（左上/右上/左下/右下）与透明度（100/80/60/40%）设置并持久化 |
| 双屏亮度 / 待机联动 | bili-duo | — | — | 设置/串流设置中的上下屏亮度调整已移除（易误触，系统自带控制栏可调）；串流时 `FLAG_KEEP_SCREEN_ON` 保留 |
| 覆盖层关闭后焦点恢复 | bili-duo | ✅ | P0 | 菜单/IME/确认框 |
| 单焦点树 / 上屏只读 | bili-duo + 本项目 | ✅ | P0 | 上屏只读，下屏/单屏唯一焦点树；主页/设置/账号/设备管理/文件页已接入 L1/R1、L2/R2、START 说明；串流页改触摸优先、手柄直通远端。RP Duo 真机验证；双屏帮助只画下屏 |
| 单屏版全页面 | 本项目 | 🟡 | P1 | 主页/串流/账号/设置/控制中心/登录/文件传输已落地；多屏/工具仅有设计稿，等待协议 |

## 6. 设置与系统

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| DataStore 持久化 | 全部 | ✅ | P0 | 屏幕/播放/手柄/外观/仅观看/画面缩放等 |
| 串流内设置（左侧栏） | 官方 | ✅ | P0 | 480px 左侧栏两级分类：画面/显示/手柄/触摸板与键盘/声音/安全；1280×960 设计；恢复默认与「应用并重连」二次确认；不再保留旧控制中心 |
| 全局设置 8 类重组 | 官方 | 🟢 | P0 | 画面/屏幕/超级屏/外设/安全/网络/外观/关于；640 顶部页签、832 左侧分类；L1/R1 与左右调整 |
| 暗色/亮色/跟随系统 | bili-duo | ✅ | P1 | 上下屏都生效 |
| 焦点环样式（白/青） | bili-duo | ✅ | P2 | 设置已驱动主题：纯青色无柔光；上下屏真机验证 |
| 恢复默认 | 官方 | ✅ | P0 | 保留登录态/签名材料/设备 |
| 诊断统计开关 | 官方 | ✅ | P2 | 控制详情/状态页诊断统计；上屏状态胶囊与下屏工具栏实时胶囊始终显示实时分辨率/FPS/延迟；下屏右侧「本机点亮」胶囊切换常亮 |
| 非官方声明 / GPL-3.0 | 官方 | ✅ | P0 | 关于页 |
| 应用内更新 | bili-duo / 官方 | 🟢 | P2 | 双源清单（国内源 + GitHub raw）、versionCode 比较、下载进度/取消、大小/SHA-256/包名/versionCode/签名校验、未知来源授权、系统安装器；双屏内嵌 overlay；239 单测通过，待部署后真机闭环 |
| 多语言 | 官方 | ⬜ | P2 | 目前中文硬编码 |
| 错误矩阵 / 空态 / 重试 | 官方 | 🟢 | P1 | DNS/超时/拒连/TLS/断网统一中文文案；登录、设备列表、串流共用；重试沿用刷新/自动重连 |
| 安全：key/二维码/SDP/账号不落日志 | 全部 | ✅ | P0 | 构建文档约束 |
| Release 签名 / CI / 可复现构建 | bili-duo | 🟢 | P1 | `keystore.properties`/环境变量签名、GitHub Actions 单测+debug APK、`docs/RELEASING.md` |
| 构建/协议/UI 文档 | 项目自身 | ✅ | P0 | `docs/` |

## 7. 平台与性能

| 功能 | 参考 | 状态 | 优先级 | 说明 |
| --- | --- | --- | --- | --- |
| Retroid Pocket Duo 真机 | bili-duo | ✅ | P0 | 双/单屏、IME、手柄已验 |
| MuMu / AYN Thor 兼容 | bili-duo | 🟡 | P2 | MuMu 1280×960 登录页已渲染验证；登录后页面/串流未在模拟器复测；AYN Thor 无设备 |
| 720p/30 性能档 | 官方 | ✅ | P1 | 真机切到 720p/30 后重连，状态页显示 1280×720、30 FPS、1.2 Mbps、5 ms |
| 发热/功耗策略 | bili-duo | ⬜ | P2 | 降码率优先于降输入 |
| 前后台会话保持 | 官方 | ✅ | P1 | Home 后静音并 release-all + `gpd_disconnect`，XInput 消失；返回后画面恢复且重新 `gpd_connect` |

---

## 8. 建议实施顺序

### P0 — 让“能用”变成“完整”

> 2026-11-12 已全部落地代码；2026-11-18 补上路由/单焦点树/控制中心/7 类设置。标 🟢 的项因远端电脑使用约束尚未做完整串流验收。

1. **手柄直通**：`gpd_connect` + 60Hz `gpd_update` + 零值/`gpd_disconnect`，轴/扳机/D-pad/震动。🟢
2. **画质档位下发**：`resolution/fps/quality/bitrate` 已接入 `ConnectOptions`，连接前读取设置。🟢
3. **自动重连**：3 次退避（2/4/8 秒）+ 5 秒断线看门狗 + 状态提示；与手动重连共用状态机。🟢
4. **快修设置项**：`gamepadStyle` 已写入 `InputRouter.style`；`keyboardDefault` 驱动键盘 Tab；`focusRingStyle` 驱动主题（真机验证）。✅
5. **触摸板补全**：双指点击右键、长按拖拽。🟢
6. **工具箱内容级焦点**：Tab 行 + 内容行；触摸板 5 键、快捷键 12 卡、状态页 2 键。🟢
7. **release-all 收口**：断线/切页/本地菜单统一释放键盘、鼠标按键 + 手柄零值。🟢

### P1 — 日常使用完整度

- 剪贴板文字同步（已做）
- `text_input` 失败回退 `SendToRom`（已做）
- 文件传输单/多文件与文件夹上下传（已做并真机验收）；拖放/剪贴板文件待做
- 多显示器切换（已完成：串流菜单→屏幕、超级屏、虚拟屏 RPC 12/13）
- 多视频轨道切换（待做）
- 长按连发（已做）、键盘第二页
- 诊断统计开关 + 脱敏日志
- 下屏拔插 failover
- 更新检查（待确定公开仓库地址）、release 签名/CI（已做）

### P2 — 对标官方/增强

- 4K/144、AV1（H.265 已接）
- 拖放、剪贴板文件
- 实体手柄 → 键鼠模拟（内置模板）；触屏虚拟按键/轮盘/宏编辑器不做
- 手柄当键鼠模式
- 麦克风、多语言、双屏亮度联动

---

## 9. 参考项目功能对照（选型依据）

| 能力 | 首选参考 | 原因 |
| --- | --- | --- |
| 登录/设备/信令最小链路 | UURemote-ns | Switch 主控端，链路最短、代码可读 |
| 协议字段/JSON/Protobuf | UURemote-web | `docs/protocol.md` 最完整 |
| 手柄直通/画质档位/剪贴板 | YOUYOU-Remote-ns | 在 ns 版上补了 H.265、Xbox、clipboard |
| 多屏/文件/现代输入 | uux | Rust 实现，覆盖较新协议 |
| 双屏 Presentation/焦点/IME | bili-duo | 同设备、同系统、已踩完 Duo 的坑 |
| 被控端 Unicode 注入验证 | UUWay | Wine 下验证官方被控端行为 |

> 结论：v1 不追求官方 4K/文件/远开的全部能力；先把 **手柄直通 + 画质档位 + 自动重连 + 设置真实生效** 四条 P0 补齐，产品才从“能连”变成“能日常用”。

---

## 10. 信息架构结论（2026-11-18，历史记录；当前 UI 以 2026-12-15 摘要为准）

对照官方 Android 4.46.0、TV 3.5.0、官方帮助页和第三方主控端后，确认三条规律：

1. **画质/帧率/分辨率不是只在全局设置里。** 官方移动端在串流内
   `操作 → 显示`，PC 在 `控制中心 → 画质`，TV 在 `功能菜单 → 画面设置`；
   全局设置只保存默认值。DuoRemote 目前只有 `设置 → 播放`，缺少串流内快捷入口，
   这是最明显的“不熟悉感”来源。
2. **外设与安全各有独立分组。** 官方把“手柄/鼠标/键盘/麦克风”合为外设，把
   “同步剪贴板/仅观看/锁屏/防窥”合为安全；两处在串流内和全局设置各有一份。
3. **文件传输/显示器/小窗既是连接前动作，也是串流内工具。** 官方不会只放一处。

因此下一步 UI 工作的 P0 是新增**串流内控制中心**（画面与显示/外设/安全/更多），
与全局设置共享状态，并在设备详情补“连接偏好”摘要；详细页面树、选项矩阵和术语对齐见
[feature-parity.md](feature-parity.md)。

**设计稿（2026-11-18）**：`docs/ui/index.html` 总览（含“页面流”入口表与单屏画廊）；控制中心 `duo-control-center.html`，
文件 `duo-files.html`，多屏 `duo-display.html`，按键映射 `duo-keymap.html`，工具 `duo-tools.html`，
账号 `duo-account.html`，设置 `duo-settings.html`。交互规格 `docs/ui/spec.md` 第 15 节。

---

## 11. 决策记录

| 日期 | 决策 | 理由 |
| --- | --- | --- |
| 2026-11-18 | 双屏统一为“上屏只读 + 下屏单一焦点树”，不提供上下屏焦点切换；L1/R1 改切页签/分类 | 文件页上下都有控件，手柄没有切屏键就无法使用；参考 bili-duo 的单输入所有者契约，把动作全部收进操作屏。规格见 `docs/ui/focus.md`。 |
| 2026-11-18 | 每个页面新增独立单屏版（832×468 / 640×480） | 单屏也要手柄可用；页面内切换宿主，L1/R1 只切页签。 |
| 2026-11-18 | 不做触屏虚拟按键 / 轮盘 / 宏编辑器；“按键映射”收敛为实体手柄→键鼠模拟（P2，内置模板） | Duo 一体式手柄常驻，屏幕上再画一层按键只会遮挡画面；轮盘本质是触屏摇杆，物理摇杆手感更好。官方 300+ 方案库与拖拽编辑工作量与收益不成比例。若以后要做差异化，宏入口放在下屏快捷键面板，而不是视频覆盖层。设计稿 `docs/ui/duo-keymap.html` 保留为官方形态参考，不代表排期。 |
| 2026-11-19 | 远程开机（WOL）暂不排期 | 当前没有可唤醒的测试硬件或被控端条件，无法做真机验收；先不做入口和半条链路，避免出现“能点但不可验证”的功能。重启/关机/定时关机仍保留为 P2，等被控端 RPC 条件具备后再评估。 |
| 2026-12-15 | 删除旧 v1 控制中心与旧文件页；当前 UI 仅为全局设置（8 类）+ 串流左侧栏（串流设置/文件传输/屏幕/超级屏/复制诊断/断开） | ControlCenter 长期无真实入口，是旧设计残留；功能已迁入串流左侧栏的独立面板，避免重复与死代码。 |
| 2026-12-15 | 串流页暂停本地手柄导航，手柄始终直通远端 | 本地焦点导航与远端游戏输入冲突；串流页改为触摸操作，其他页面保留手柄焦点树。 |
| 2026-12-15 | debug 与 release 统一使用 `keystore.properties` 中的同一签名 | 测试版需要覆盖安装保留登录/签名材料，发布前避免签名不一致。 |
