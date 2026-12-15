# 第三方 UU 客户端与远控软件：做法、踩坑记录

> 目的：把 doke69、Antman、uux 等 UU 第三方客户端，以及主流远控/串流软件的公开做法与坑，
> 汇总成我们实现和排查时的参考。新增功能前先看这里和 [protocol-map.md](protocol-map.md)。
> 日期：2026-12-14。
> 本地参考仓库在 `research/src/`（git 排除），路径简写：
> `doke69/` = doke69_YOUYOU-Remote-ns，`antman-ns/`、`antman-web/`、`uux/` 同理。
> 标记：【验】源码/文档直接证据；【真机】作者实机确认；【推】推断，未真机验证。

## 0. 对我们最有用的结论

1. **采集源与采集参数是会话中的可变状态**。官方有 `CaptureChange`（Main 8）、
   `ReportError`（Main 12）、`CaptureSettingSync`（Main 25）；忽略它们就会把“主机切采集/重配”
   误判成网络卡顿。见 [protocol-map.md](protocol-map.md) §2/§5。
2. **关键帧请求是接收端的责任**。doke69 与 uux 都不是“等主机自觉发 IDR”：连接后立刻请求、
   丢参考帧请求、1.5s 无新帧请求、周期性请求，并做最小间隔限流。我们的 Android WebRTC SDK
   没有公开 PLI API，这是硬限制；只能靠主机侧设置（固定画质/帧率）和重启采集兜底。
3. **输入要合并 + 有 backpressure 优先级**。三家都用绝对坐标；鼠标移动按帧/16ms 合并；
   CONTROL 积压 >64KiB 时只丢 move/scroll，**release/key 必须放行**。
4. **光标有两条路**：主机把光标烧进视频（`cursor_capture=1`），或客户端自绘。
   官方/第三方都没有可靠的“主机光标位置”通道；uux 完全依赖画面里的光标，doke69 自己画准星，
   antman-web 没隐藏本地光标（可能双光标）。我们的“PNG 形状 + 本地虚拟位置”是第三条路，
   只适合触摸板模式。
5. **文件/大消息不要挤 CONTROL**。uux 明确把文件分片放 TEXT，避免一个文件块把键鼠消息一起堵住；
   还给 SDP 补 `a=max-message-size:2097152`，否则 libwebrtc 按 64KiB 静默拒绝 200KiB 的 FTP 块。
6. **分辨率变化往往要重建采集会话**。doke69 注释：PC 4.42 会 ACK `ResolutionSetting`，但在重建
   capture 前不生效，所以它直接重连；不要假设 ACK 就等于已应用。

## 1. UU 第三方客户端

### 1.1 通道分工

| 项目 | CONTROL | TEXT | STREAMER | FILE | BINARY |
| --- | --- | --- | --- | --- | --- |
| doke69 | 键鼠 JSON + 二进制 Main | 剪贴板/文件 RPC | 创建，未用 | 创建，未实现文件 | 创建，未用 |
| antman-web | 键鼠 JSON；控制积压 256KiB | 未适配 | 未适配 | 未适配 | 未适配 |
| uux | 键鼠 JSON（PPID 53）+ 默认 Protobuf | 原始 Protobuf（PPID 51）+ 文件分片 | 主机统计/事件 JSON | 仅创建，无发送 | 终端 `TERM` 帧 |

证据：`uux/src/core/session.rs:1214-1251`、`antman-web/public/lib/streamer.js:113`、
`doke69/source/client.cpp:482-484`。

### 1.2 连接与信令

- 【验】`app_data` 必须是 **`0x04 + ConnectOptions`** 的 Socket.IO 二进制附件。antman-web 显式拼
  `0x04`；doke69 在 options 前插 4；uux 所有出站附件插 4、入站剥 4。
  `antman-web/public/lib/streamer.js:63-69`、`doke69/source/client.cpp:381-383`、
  `uux/src/core/signal.rs:277-279`。
- 【验】`ConnectOptions` 外层字段：1 capture_type、2 type_value、3 capture_params、4 decoder_cap、
  8 client_type、9 device_id、10 control_connect_type、11 feature_flag、12 client_version
  （`uux/proto/connect.proto:53-64`）。
- 【验】`streamer_data` 两种玩法：antman/doke69 发空串；uux 发
  `control_id + device_capability{display_info, video_codec_capability, ice_id}`，并从主机回包
  解析能力。这可能是 uux 能谈 H265、而另两家只能 H264 的原因【推】。
  `uux/src/core/wire.rs:196-203`、`uux/src/core/session.rs:431-457`。
- 【验】远端 SDP 可能是 **`gzip_sdp` 二进制附件**；uux 会解 gzip，antman/doke69 只读 `data.sdp`。
  遇到压缩 SDP 时另两家会失败【推】。`uux/src/core/signal.rs:322-334`。
- 【验】Candidate 原生格式是嵌套 `data.candidate`；先于 SDP 到达要暂存（doke69 上限 128、
  uux 256）。`doke69/include/rtc_signaling.hpp:39-51`、`uux/src/core/session.rs:1152-1159`。
- 【验】`restart_ice` 要处理；uux 只处理 answer/offer/candidate，缺 restart_ice，主机 ICE restart
  时可能断流【推】。`antman-web/public/lib/streamer.js:144-148`。

### 1.3 视频、关键帧、丢包

**doke69（自研严格接收器，最细）：**

- 【验】PLI 条件：连接建立立即一次；解码器丢参考帧；最后解码帧龄 >1500ms；周期
  `keyframe_interval_ms=4000`。统一 **700ms** 最小间隔。
  `doke69/source/client.cpp:584-605`、`1265-1279`。
- 【验】严格接收器另有 PLI 额度：waitingIdr 400ms、普通探针 700ms；帧龄 ≥120ms 先发探针。
  `doke69/source/strict_video_receiver.cpp:555`、`568-582`。
- 【验】waitingIdr 时只接受 IDR 且必须带 SPS/PPS（H265 另需 VPS）；CRA/RASL 不能当恢复锚点；
  参考链断后禁止非 IDR 进解码。`strict_video_receiver.cpp:383-385`、`503-507`、`532-540`。
- 【验】NACK：每 10ms 最多扫一次；重试间隔 = 修复 RTT×1.25+5（20..400ms）；每序号最多 4 次；
  预计超期直接跳过，避免重试风暴。`strict_video_receiver.cpp:605-671`。
- 【验】接收缓存上限：单帧 4MB、总 16MB、最多 90 帧；解码队列 32 帧/8MB，溢出清空并请求 IDR。
  `strict_video_receiver.cpp:255-273`、`doke69/source/media.cpp:1144-1157`。
- 【验】“坏关键帧比没有帧更糟”：关键帧丢包 >10% 直接丢弃并请求新 IDR，否则参考帧会一直脏到
  下个 IDR。`doke69/source/video_assembler.cpp:192-197`。
- 【验】解码器：NVDEC 单线程 / 软解 3 线程 / `AV_CODEC_FLAG_LOW_DELAY`；NVDEC 初始化失败自动软解。
  `doke69/source/media.cpp:735-770`。
- 【验】没有动态 ABR；0.2.3–0.2.5 的自适应 REMB 已明确放弃，不要恢复。
  `doke69/docs/project-status.md:35`。

**uux（Rust/webrtc-rs）：**

- 【验】同时 offer H264 PT102、RTX103、H265 PT104、RTX105、Opus111（`useinbandfec=1`）；
  注册 NACK（含 pli）与 TWCC，视频无 FEC。`uux/src/core/session.rs:501-554`。
- 【验】RTX 是踩坑点：webrtc-rs 0.17 只把 RTX 用于 TWCC，uux 在拦截器里截获 RTX、剥 2 字节 OSN、
  还原原 seq/SSRC 再与主视频合并；主 SSRC 在协商阶段就记下，保证首个关键帧丢失也能发 PLI。
  `uux/src/core/repair.rs:1-2`、`39-54`、`103-116`。
- 【验】PLI：丢包数增长、尚未解出任何帧、1.5s 无新帧、内部 request；最小间隔 500ms。
  `uux/src/core/session.rs:768-808`。
- 【验】解码前必须见 IDR+SPS/PPS（H265 为 32/33/34）；首个关键帧前丢包帧直接跳过并计数
  `skipped_until_idr`。`uux/src/core/media.rs:485-504`。
- 【验】解码队列 32 帧且保留参考链，渲染只取最新帧；作者注明 8 帧队列曾引发无谓 IDR 恢复。
  `uux/src/core/media.rs:415-418`。
- 【验】重排器 220ms/512 包后放弃缺口；每 40ms 对缺失 seq 发 NACK。
  `uux/src/core/media.rs:152-169`、`uux/src/core/session.rs:706-733`。
- 【验】启动无画面恢复：桌面已请求、握手完成且 2s 无视频时，**配对发 stop(7)/restart(8) 采集，
  只做一次**。`uux/src/core/startup_recovery.rs:28-54`。

**antman / NS：**

- 【验】antman-web 只协商 H264；NS 只注册 H264 PT96/profile 42e01f/5Mbps。
  `antman-web/public/lib/streamer.js:108-112`、`antman-ns/source/client.cpp:456-463`。
- 【验】NS 队列 ≥8 帧直接清空并 flush 解码器，显示线程只取最新帧；README 明确没有完整 RTP 重传。
  `antman-ns/source/media.cpp:205-208`、`antman-ns/README.md:89`。

### 1.4 输入

- 【验】三家都用 0–1 绝对坐标并排除黑边：antman-web 用 `min(rect/video)` 并拒绝区域外点；
  NS 先判 inside；uux 用画布/帧尺寸算 rect 再 clamp。
  `antman-web/public/lib/protocol.js:30-39`、`doke69/source/main.cpp:363-377`、
  `uux/src/input.rs:53-61`。
- 【验】合并/节流：antman-web 用 `requestAnimationFrame`，一帧只发最后一点；uux 在 egui 帧内合并；
  doke69 鼠标 16ms、滚轮 80ms。`antman-web/public/app.js:298-303`、`uux/src/input.rs:316-329`、
  `doke69/source/main.cpp:329-338`。
- 【验】backpressure：CONTROL 积压 >64KiB 时只丢 `mouse_move`/`scroll`，**release/key 必须放行**；
  antman-web 的 sendControl 阈值 256KiB。`antman-web/public/lib/streamer.js:167-177`、
  `doke69/source/client.cpp:1924-1926`。
- 【验】按键顺序：doke69 先发 press/release 再发移动；短点 ≤300ms 且未移动才补 tap；带按键拖动不补 tap。
  `doke69/source/phone_mouse.inc:63-97`。
- 【验】触摸板拖拽：移动 >10px 或按住 ≥500ms 才发 press，且 press 在 move 之前；
  双指手势后不留残余点击。`doke69/source/touch_gestures.inc:37-77`。
- 【验】原生触摸：稳定逻辑 id、最多 10 点、无变化 250ms 心跳、移动 16ms 最小间隔；type 1/2/3/4；
  move 在 buffer >64KiB 时丢弃但 start/end 不丢。`doke69/source/native_touch.inc:24-44`、
  `doke69/source/client.cpp:1909-1922`。
- 【验】焦点丢失/切菜单统一释放；输入准入按连接代次门控，旧代次事件丢弃。
  `doke69/source/main.cpp:378-395`、`doke69/include/input_admission.hpp:20-50`。

### 1.5 采集、设置、错误

- 【验】doke69 的 ConnectOptions 实际字段：外层 1=1、2=maxuint64、3=capture、4=decoder、8=2；
  capture 内 1=fps、2=quality、3=1、4=ChooseType=4、5/6=分辨率、**10=0、11=fps**、8=自定义码率。
  `doke69/source/protocol.cpp:140-180`。
- 【验】`ChooseType`：1 DEFAULT、2 FOLLOW_LOCAL、3 FOLLOW_REMOTE、4 RESOLUTION；doke69 用 4。
  `p237qb/N.java`（官方 APK）。
- 【验】doke69 没有处理 `capture_change`/安全桌面/UAC；只处理屏幕列表（`Main 7`）与尺寸变化。
  `doke69/source/client.cpp:712-721`、`2260-2261`。
- 【验】质量 RPC：5s ACK 超时；ACK 后再等 5s 的 `capture-setting-sync` 证据；header-only ACK 只算受理，
  不算应用；FPS/Quality 专用 RPC 被拒后降级一次；分辨率变化 PC 4.42 需要重建 capture，doke69 直接重连。
  `doke69/source/client.cpp:832-838`、`878`、`935-999`。
- 【验】uux 会话中通过 `CaptureSetting`/`ResolutionSetting` 改参数，并监听主机
  `CaptureSettingSync`；尺寸/SSRC 变化会请求关键帧并清旧输入。
  `uux/src/core/session.rs:1600-1612`、`2720-2796`、`1668-1671`。
- 【验】官方客户端把 `ReportError` 当错误提示弹给用户（`error_code + error_msg`），不会静默；
  安全桌面 + 窗口采集时会主动发 `CaptureDesktop`。`ScreenActivity.java:357-373`、`773`。

### 1.6 光标

- 【验】doke69 全仓没有主机光标 PNG/位置/虚拟光标协议；只有本地 cursorX/Y + 绝对坐标，
  主机光标应是画面内容。`doke69/source/main.cpp:643`、`875-878`。
- 【验】antman-web 没有 `cursor:none`，NS 又自绘准星，若主机光标也烧进画面会出现双光标【推】。
  `antman-web/public/styles.css:4`、`antman-ns/source/main.cpp:488-491`。
- 【验】uux 不绘制远程光标，只送坐标，完全依赖 `cursor_capture=1`。
  `uux/src/views.rs:2917-2919`。
- 【验】官方有 `CursorSettingRequest{cursor_capture}`，可关掉主机光标改客户端自绘；三家都没发。
  `uux/proto/rpc_message.proto:42-44`。
- 【验】`VirtualMouseSwitchRequest` 与 `ff_virtual_mouse_device` 存在，但三家都没发开关，
  uux 也未置 FeatureFlag 位。`uux/proto/rpc_main.proto:28`、`uux/src/core/session.rs:1100`、`1648`。

### 1.7 文件、剪贴板、音频

- 【验】文件分片走 TEXT 而不是 CONTROL，避免一个文件块把键鼠消息队头阻塞；这是 uux 注释里明确写的。
  `uux/src/core/session.rs:1224-1228`。
- 【验】SCTP 大消息坑：webrtc-rs 不写 `max-message-size` 时 libwebrtc 按 64KiB 处理，而 UU 的 FTP 块
  约 200KiB，会被静默拒绝；uux 在 SDP 补 `a=max-message-size:2097152`。
  `uux/src/core/wire.rs:8-30`、`uux/src/core/session.rs:571-574`。
- 【验】剪贴板：doke69 在 TEXT 发 RPC10，UTF-8 ≤2048 字节；只有 ACK status=1 才在 CONTROL 发一次
  Ctrl+V，绝不重试以免粘贴两次；不记录文本内容。`doke69/source/quality_rpc.cpp:115-149`。
- 【验】音频：doke69 SDL 队列 >200ms 丢当前帧；NS 同样；uux 队列上限 120ms。音频暂存/补偿不等于
  完整音画同步。`doke69/source/media.cpp:1186-1228`、`uux/src/core/playback.rs:100-210`。

### 1.8 主机侧细节（openuuyc / uuRc-web 逆向）

- 【验】Echo 是**就绪握手**不是永久心跳：主控连上后每 100ms 发 `SendEchoRequest`，收到
  `RecvEchoResponse` 就停；主机发 `RecvEchoRequest` 时回 `SendEchoResponse`。
  `Ib/d.java`、`Ib/h.java:297`、`browserRemoteSession.ts:247`。
- 【验】uuRc-web 的真实事故：每个 pointermove 触发全应用重渲染，主线程饿死 100ms Echo 循环，
  被控端判离线并停推流。输入热路径不要 setState/深拷贝。
  `mcpol-studio_uurc-web/OPTIMIZATION.zh-CN.md:11`。
- 【验】Echo 的 `send()` 抛错不能永久停心跳；只有 channel 确实不是 open 才能停。
  `OPTIMIZATION.zh-CN.md:21`。
- 【验】`ConnectOptions.device_id` 是**主控自己**的 16 位小写字母数字 ID；主机用它做
  “每主控显示布局”键，发被控端 ID 会重放旧显示器模式。`moaeiou_openuuyc-linux/src/session/negotiation.rs:72、233`。
- 【验】`local_resolution`（CaptureParams 5）是主控真实物理尺寸；缺失时主机回退 1920x1080 并送入
  display layout 初始化。`negotiation.rs:143`。
- 【验】`feature_flag` 是等级；初始 ConnectOptions 与两个方向的 ECHO 必须一致，
  主机在 display initialization 阶段就会读 `private_screen`。`negotiation.rs:241`。
- 【验】`ControlConnectType`：1=NORMAL、2=ASSISTANCE；assistance 会影响主机是否改显示。
  `negotiation.rs:28-31`。
- 【验】主机平台决定输入格式：Windows/Mac 桌面收 CONTROL 裸 JSON；移动端/MuMu 收
  `sendToRom` protobuf。不要把桌面 JSON 再包一层 protobuf。`browserRemoteSession.ts:1057`。
- 【验】桌面文本优先 `{"action":"text_input","content":...}`（整段输入），剪贴板文本走
  TEXT 的 `RomMsg_Text`；逐键输入容易触发自动重复。`browserRemoteSession.ts:435、488`。
- 【验】鼠标键位码 1/2/4/8/16；滚轮 `delta_x/delta_y`；相对移动 `mouse_move_relative + mousetype=2`。
  `streamerProtocol.ts:1421、1652`。
- 【验】Windows 键事件带 `interrept:true`（拼写按被控端原样），Caps/Num 用
  `lockkeysstatus/status_key_value`。`streamerProtocol.ts:1571、1696`。
- 【验】输入队列：被控端 64 条即作废整个 generation、释放 hold；主控端 512 条触发恢复；
  只合并连续移动，不跨按键/滚轮/换屏。`moaeiou_openuuyc-linux/src/features/host/input/mod.rs:302`。
- 【验】光标 `CursorShape`：pos_x/y 是热点、width/height、PNG、`cursor_type=-1` 隐藏、
  `coordinate_x/y_scale` 形状变化时采样、`screen_id` 标屏。主机把光标烧进视频时必须隐藏本地指针；
  Windows 打字会反复隐藏/显示，隐藏要加持续时间门槛，避免闪烁。
  `moaeiou_openuuyc-linux/src/features/remote_cursor.rs:100`、`linux_presenter.rs:2428`。
- 【验】多路视频时不能取第一个 `<video>`，要按 `data-active` 那一路的显示矩形换算坐标。
  `remoteControlUiModel.ts:345`。
- 【验】官方统计每 30s 在 STREAMER 通道发 `connection_period_stats_event`；
  `frame_total_delay=处理+发送+RTT`，不是端到端。`statistics.rs:20、152`。
- 【验】不干净关闭会留下约 40s keepalive 锁，重连可能被“设备正在被其他设备使用”拒绝；
  退出要正常关数据通道。`viewing.rs:83`。
- 【验】时间戳单位两个参考实现不一致（uuRc-web 秒、openuuyc 毫秒）；Android 端不要混用，
  以真机抓包为准。`browserRemoteSession.ts:300`、`wire.rs:44`。

## 2. 其他远控/串流软件

> 这一节由公开资料汇总，无法核实的标【经验】。不要把营销数字当协议能力。

**Moonlight / Sunshine（游戏串流，协议公开）**
- 【验】控制流与视频/音频 RTP 分离；客户端可显式请求 IDR（`REQUEST_IDR`），主机编码器立即出关键帧；
  丢包靠 FEC + 重传，客户端抖动缓冲很小。参考 `moonlight-common-c` 的 control stream 与
  `Sunshine` 的 `video.cpp`。
- 【验】主机采集的是“桌面/显示器画面”，Windows 光标由系统合成进画面；客户端另有本地光标，
  相对鼠标模式下隐藏本地光标。**没有独立的“主机光标坐标”消息**。
- 【经验】最常见的卡顿不是解码，而是主机显示模式切换/独占全屏/分辨率变化导致采集重建；
  Sunshine 会记录 `display` 变化并重建编码器。

**RustDesk（自研协议，开源）**
- 【验】自研 protobuf + zstd，TCP/UDP 双通道；采集 DXGI/GDI，视频帧带关键帧标记；
  输入事件与画面分离。
- 【验】光标以 `CursorData`（形状、热点、尺寸、像素）单独发送；位置是否单独发随版本/平台不同，
  **不能假设一定有**。客户端通常本地绘制光标，或直接看画面里合成的光标。
- 【经验】“卡一下再恢复”多与关键帧请求/编码器重配有关；RustDesk 的日志里能看到
  `request keyframe` 与编码器重建。

**Parsec（闭源，低延迟商业串流）**
- 【经验】UDP + FEC，主机端自绘/虚拟显示器，光标默认烧进视频；自适应码率与帧率；
  客户端不做协议级开放。它的“丝滑”主要来自主机侧采集/编码管线和网络调度，不是某个魔法消息。

**ToDesk / 向日葵（闭源商业远控）**
- 【经验】虚拟显示器驱动 + 桌面复制；光标通常合成进画面；提供“流畅/高清”档位；
  真实协议与关键帧策略不可核实。不要拿它们的营销延迟数字当协议能力。

**Chrome Remote Desktop（WebRTC）**
- 【验】主机用 WebRTC + 桌面采集，输入走 data channel；PLI/NACK/FEC 由 libwebrtc 内部处理；
  光标通常由采集器合成进帧，客户端不依赖主机坐标。
- 【经验】CRD 的卡顿排查同样先看“主机是否还在出帧”，而不是先怀疑解码器。

**RDP（T.128 / GFX）**
- 【验】指针形状用 `Pointer Update` PDU 单独发，客户端按热点本地绘制；慢路径可发
  `Pointer Position Update`，但常规体验仍是本地指针。画面是位图/GFX 增量，不是关键帧模型。
- 【验】输入是绝对坐标的 `Pointer Event`；多显示器用屏幕 ID + 坐标映射。

**VNC（RFB）**
- 【验】`RichCursor`/`XCursor` 伪编码发形状 + 热点，位置由客户端指针决定；
  服务端没有常规的“光标坐标”消息。画面是 damage rectangle 增量，无 GOP/关键帧概念。
- 【经验】VNC 的“卡”通常是更新区域过大/编码慢，不是等关键帧。

**共同结论**：主流远控把“光标形状”和“光标位置”分开处理；位置要么由客户端本地维护，
要么由主机把光标合成进视频。**没有一家把“主机绝对光标坐标”当作通用管线**。这解释了为什么
官方 UU 的 `CursorShape` 只有热点、没有位置，也解释了换核心不会凭空得到鼠标位置。

## 3. 卡顿/黑屏定位表

| 现象 | 更可能层 | 先看 |
| --- | --- | --- |
| 整屏停 2–5s，恢复时关键帧 +1，`packetsLost=0`，`nack=0` | 主机采集暂停/重配/发 padding | `Main 12 report_error`、`Main 8 capture_change`、`Main 25 capture_setting_sync` |
| 停顿时 `rxp` 也停 | 网络断/发送端停 | WebRTC `packetsReceived`、RTT、丢包、`ssrc` |
| `packetsLost`/`nack` 涨，`rxf` 停 | 丢包后等关键帧/重传 | RTX/FEC 是否协商；PLI 是否有 API |
| `rxf` 涨、`framesDecoded` 停 | 解码器等待/重置 | 解码器日志、分辨率/编码变化、关键帧 |
| `framesDecoded` 涨、`fps` 掉 | 渲染/合成 | 渲染层、SurfaceView、全屏 Canvas、120Hz |
| 黑屏但连接正常 | 安全桌面/权限/隐私屏/窗口采集 | `Main 15` 的 sd_state/permission/private_screen、`Main 8` |
| 光标不动/双光标 | 光标路径不一致 | `cursor_capture`、本地是否自绘、虚拟鼠标 |

## 4. 我们的取舍

- 输入：保持 60Hz 合并；后续补“积压 >64KiB 只丢 move/scroll，release 必过”。
- 视频：**H.264 RTX 已通过 SDP munging 协商成功**（`H264RtxSdp`），3 秒队头阻塞消失；
  不再依赖 `RestartCapture` 兜底。ConnectOptions 10/11 和采集源纠正保留。
- 光标：**始终开主机光标合成（`CursorSetting(true)`），本地不再画虚拟光标**，避免双光标；
  触摸板/鼠标移动都会反映到主机画面。Win11 触摸期间会隐藏指针，触屏下“暂时看不到光标”是系统行为。
- 采集：连上显式 `CaptureDesktop`，解析 `CaptureChange`；下一步补 `ReportError`/`CaptureSettingSync`。
- 文件：继续 TEXT PPID 51；若出现大块被拒，再评估 `max-message-size` 修补（Java SDK 不易改 SDP 时可
  降块大小）。
- 手柄：**串流页本地手柄焦点导航暂停**（方向键/ABXY 操作下屏设置、菜单、弹窗），因为会与远端
  游戏的手柄输入冲突；当前固定「始终直连远程」，下屏只用触屏。以后恢复前先设计输入抢占/
  切换规则（专用本地键或暂停直通），再改 UI。主页/文件页等非串流页的手柄焦点不受影响。

## 5. 核心选型与许可矩阵（2026-12-14 调研）

官方 Android 4.46.0 的核心不是开源 WebRTC，而是 `libstreamer.so`（16 MB、已 strip）+
`libstreamer-jni.so`。字符串里有 513 处 `webrtc`、PLI/FIR/NACK/keyframe、FFmpeg，说明是
**网易自编译的 WebRTC + FFmpeg 媒体栈**；JNI 只暴露
`AndroidStreamerController`/`AndroidStreamerControlled` 的房间、收发、渲染、统计接口，
**没有任何光标坐标回调**。官方光标仍是 Java 侧 `PointerMouseView` 本地绘制，形状来自
`CursorShape`。

| 核心 | 栈 | 许可 | 能提供什么 | 不能解决/代价 |
| --- | --- | --- | --- | --- |
| 官方 `libstreamer.so` 4.46.0 | C++ WebRTC fork + FFmpeg | **闭源/专有** | PLI/FIR/NACK/RTX、官方采集/编码管线 | **不能复用/不能分发**；JNI 绑官方 app；仍无光标坐标；逆向接口违法且脆弱 |
| doke69 YOUYOU-Remote-ns | C++ libdatachannel + FFmpeg/SDL | **GPL-3.0** | 严格接收器：PLI 700ms 限流、NACK 重试、IDR gating、RTX/FEC、完整 UU 协议 | 不是官方二进制；Android 需 JNI + MediaCodec/AAudio 移植；主机采集停顿时同样无帧可解 |
| Antman2023 UURemote-ns | C++ libdatachannel | **GPL-3.0** | 基本收发、较简单 | 无严格丢包/关键帧恢复，不如 doke69 |
| hanakokoizumi/uux | Rust webrtc-rs + FFmpeg/egui | **无 LICENSE** | RTX 拦截、500ms PLI、启动 stop+restart | **默认保留所有权利，不能复用代码**；只能读协议 |
| moaeiou/openuuyc-linux | Rust | **自定义限制许可** | 协议字段、device_id/local_resolution 经验 | **不能复用**；仅文档参考 |
| mcpol-studio/uurc-web | TypeScript + 浏览器 WebRTC | **MIT** | 协议映射、前端/输入模型 | 浏览器栈，不是 Android 原生核心 |
| GaryOAO/UUWay | Wine/主机侧 | **AGPL-3.0** | 主机端思路 | 不是客户端核心 |
| 当前 `io.github.webrtc-sdk:android` | Java/Kotlin WebRTC | BSD-3 | 现成 Android 编解码/渲染/数据通道；PLI 自动发 | 无公开 PLI/FIR API；H264 无 RTX；不能强制关键帧 |

**结论**：

1. **不要试图把官方 `libstreamer.so` 塞进我们的 APK**。它是专有二进制，许可证不允许；
   JNI 与官方 `com.remote.streamer.*` 类绑定，脱离官方 app 也不可用；而且它同样不提供光标位置。
2. 官方“数据管线”里我们能合法补的是 **RPC**：`CursorSetting{cursor_capture}`、
   `CaptureSetting{screen_id, cursor_capture, ...}`、`VirtualMouseSwitch{enable}`。
   这三个都在 `Main 21` 的 `T5` oneof 里，字段分别是 5、2、11；我们已接 `CursorSetting`。
3. 若卡顿最终证明是接收端（丢包/等关键帧），再考虑 **doke69 的 GPL 接收器**移植到 Android；
   这是唯一许可兼容、且实现完整的“换核心”路线，工作量以周计。当前 trace 更像主机采集停采，
   换核心的收益要先打问号。
4. `VirtualMouseSwitch` 需要主机驱动（响应枚举有 `InstallDriverFailed`/`SystemNotSupport`），
   不应默认开启；等 `CursorSetting` 实测无效后再做实验开关。

## 6. 参考仓库与证据位置

- 官方 APK 反编译：`/tmp/jadx_full`（本机临时目录，不入库）；native 库在
  `research/apk/native/android_all/`（`research/` 已从 git 排除）。
- 官方光标：`com/remote/proto/CursorShapeNotify.java`、`p237qb/C2049h1.java`（pos_x/y 为热点）、
  `Y4/b.java:540`（`cursor_change` JSON 只有 `cursor_type/obsoleted`）、
  `com/remote/app/ui/view/PointerMouseView.java`（本地绘制）。
- 官方 RPC：`p237qb/T5.java`（oneof）、`p237qb/S5.java`（字段 5/11）、
  `p237qb/C2031f1.java`（`CursorSettingReqeust{cursor_capture}`）、
  `p237qb/y7.java`（`VirtualMouseSwitchRequest{enable}`）、
  `p237qb/C.java`（`CaptureSetting` 字段 1–18）。
- 第三方：`research/src/doke69_YOUYOU-Remote-ns`、`.../Antman2023_UURemote-ns`、
  `.../hanakokoizumi_uux`、`.../moaeiou_openuuyc-linux`、`.../mcpol-studio_uurc-web`。

