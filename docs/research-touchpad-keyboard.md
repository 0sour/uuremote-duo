# 触摸板与屏幕键盘调研（2026-12-13）

面向 Retroid Pocket Duo 这类“双屏 + 实体手柄 + 下屏触摸”的掌机，调研远程控制/串流软件的触摸板、触摸模式、屏幕键盘，作为后续输入重构的参考。

调研分四路并行：游戏串流（Moonlight / Steam Link / Parsec）、国外远控（RustDesk / TeamViewer / AnyDesk / Windows App / Chrome Remote Desktop）、国产远控（向日葵 / ToDesk / UU 远程 / RayLink）、键盘专项。四路均已完成；键盘专项补充了 Jump Desktop、Splashtop、TeamViewer、Steam Link 等细节。

> 说明：公开资料无法确认的细节写“未找到”，不做推测。来源见文末。

## 1. 结论速览

| 产品 | 连桌面的默认输入 | 可切换模式 | 键盘方案 |
| --- | --- | --- | --- |
| Moonlight | **触摸板**（`touchscreenTrackpad=true`） | 触摸板 / 直接触摸 | 系统 IME + UTF-8 上屏；无内置中文键盘 |
| Steam Link | Touch Controller（虚拟手柄层） | Touch Controller / Mouse / 直接触摸控件 | 串流内自绘 scancode 键盘 + Paste；中文弱 |
| Parsec | **直接触摸**（无触摸板模式） | 无 | 物理键盘/系统 IME；移动端键盘未完善 |
| RustDesk | 鼠标模式（相对） | Mouse / Touch / 相对鼠标 | 系统 IME + 自带修饰键/功能键条 |
| TeamViewer | iOS/平板鼠标模式；Android 手机连 PC 仅鼠标模式 | Touch / Mouse | 官方细节未找到 |
| AnyDesk | Android→桌面默认鼠标模式 | Mouse / Touchpad / Touch-to-touch | 系统键盘 + Special keyboard |
| Windows App | 官方未写默认 | Direct touch / Mouse pointer | 系统 IME；Scancode/Unicode 两种模式 |
| Chrome Remote Desktop | **Trackpad** | Trackpad / Touch | 系统 IME + 原始按键；无修饰键条 |
| 向日葵 | 未找到默认 | 触控 / 指针（绝对/相对） | 系统 IME + 快捷键 + 游戏键盘；无内置中文 |
| ToDesk | 未找到默认 | 触屏 / 指针（触摸板/方向杆）/ 3D | 系统 IME / 电脑键盘 / 安全键盘；组合键、剪贴板 |
| UU 远程 | 未找到默认 | 屏幕触控 / 鼠标指针 / 平板触控 | 输入法 / 快捷键 / 电脑键盘三页签；组合键≤4、宏 |
| RayLink | 未找到默认 | 触控 / 指针 / 多点触控 | 系统键盘 / 快捷键 / 虚拟键盘；组合键模式 |

## 2. 触摸模式与手势

### 2.1 模式语义

行业里“鼠标模式”和“触摸板模式”经常混用，但可归为三类：

- **直接触摸**：手指位置 = 远端位置；点按左键，拖动拖内容。
- **绝对指针/鼠标**：显示光标，手指把光标移到对应位置；点按在光标处；拖动只移动光标。
- **相对触摸板**：手指位移决定光标位移；点按在光标处；可抬手反复滑。

多数桌面远控默认“相对触摸板/鼠标模式”（Moonlight、Chrome Remote Desktop、AnyDesk、TeamViewer、RustDesk）；Parsec Android 只有直接触摸，是用户反复抱怨的反例。

### 2.2 已确认手势

**Moonlight**

| 手势 | 触摸板（默认） | 直接触摸 |
| --- | --- | --- |
| 单指点按 | 左键（按住 100ms 再松开） | 左键（绝对位置） |
| 单指拖动 | 相对移动光标 | 移动超过阈值后按住左键拖 |
| 长按 650ms | 按住左键进入拖拽 | 右键；继续移动为右键拖拽 |
| 双指点按 | 右键 | — |
| 双指同向滑 | 垂直滚动 | 滚动 |
| 三指点按 | 切换系统软键盘 | 切换系统软键盘 |
| 捏合 | 未实现 | 未实现 |

**Chrome Remote Desktop**：单指左键、双指右键、三指中键、双指滚动、捏合本地缩放、三指上下滑呼出工具条/键盘。

**AnyDesk**：单指移动光标；双指滑动缩放；三指滑动滚动；轻点左键、按住右键、三指轻点中键。

**Windows App**：Direct touch 点按左键、按住右键；Mouse pointer 拖动移光标、点按左键、双指右键、双指滚动、捏合本地缩放；拖拽用双击后按住拖。

**RustDesk**：单指轻点左键、长按右键、三指上下滚轮；Mouse mode 双指轻点右键；双击后移动拖拽。

**ToDesk**：单指单击左键、双击左键双击、长按右键、双指点击右键、双指上下/左右滚动、捏合缩放、长按进入拖拽锁。

**UU 远程**：单指点击左键、双指缩放/滚动；右键模式键 + 点击屏幕；虚拟鼠标有左/中/右键与滑动区。

### 2.3 工具条

- Moonlight：没有鼠标键/滚动/拖拽锁/键盘按钮，全靠手势；键盘靠三指点按，可发现性差。
- Steam Link：Controller overlay 顶部有 Paste/Record/Play/Mouse mode/Mouse speed/Keyboard/Move mouse off-screen；布局可拖动、缩放、导入导出。
- RustDesk：`KeyHelpTools` 是覆盖在远程画面上（默认顶部）的全宽键条，不是键盘上方固定行；Ctrl/Alt/Shift/Win、Fn→F1–F12、Esc/Tab/方向键、Ctrl+C/V/S，可图钉固定；方向键在 More 层是横排。
- AnyDesk：长按 logo 出可拖动 Session Menu，Input 磁贴里选 Special keyboard / 系统键盘。
- Chrome Remote Desktop：自动隐藏 Action bar，菜单里 Trackpad/Touch、键盘、断开、Ctrl+Alt+Del。
- 向日葵：虚拟鼠标浮层（中心移动、左右条左/右键、上下圆中键/滚动）+ 底部工具栏。
- ToDesk：底部五入口“操作/键鼠/互动/屏幕/键盘”，可固定；虚拟鼠标浮层。
- UU：侧边控制中心 + 底部键盘 dock（输入法/快捷键/电脑键盘），键盘左侧有迷你触摸板。

## 3. 屏幕键盘

### 3.1 系统 IME vs 自绘键盘

- **系统 IME**：Moonlight、RustDesk、Chrome Remote Desktop、AnyDesk（可选）、Windows App、向日葵、ToDesk、UU、RayLink。
- **自绘键盘**：Steam Link（串流内 scancode 键盘，中文输入吃亏）、向日葵/ToDesk/UU/RayLink 的“电脑键盘/虚拟键盘”作为补充，不替代系统 IME。
- 共识：**中文输入交给系统 IME；Ctrl/Alt/Shift/Win、F 键、方向键等由独立的按键条/PC 键盘提供。**

### 3.2 修饰键与快捷键

- RustDesk 的 KeyHelpTools 最完整：修饰键粘滞、Fn 展开 F1–F12、Esc/Tab/Home/End/Ins/Del/PgUp/PgDn/方向键、Ctrl+C/V/S；可固定。
- 向日葵：快捷键含 Ctrl+A/C/S/V/X/Z、Ctrl+Alt+Del、Ctrl+Shift+Esc、Alt+F4、Alt+PrtScr、Win+D/E/L/Q/R/Tab、Esc；游戏键盘组合键最多 3 个。
- ToDesk：手机键盘/电脑键盘/安全键盘；组合键依次点击；常用快捷键可自定义（至少保留 6 个）。
- UU：输入法/快捷键/电脑键盘三页签；组合键最多 4 个；宏按键；可把右 Alt 映射为 Esc、右 Ctrl 映射为 Win。
- RayLink：系统键盘/快捷键/虚拟键盘；勾选组合键模式后依次点按键；V6.5.0 起有 Ctrl/Alt/Shift/Win 状态。
- Moonlight：系统 IME 处理中文；物理键盘走 VK；客户端保留 Ctrl+Alt+Shift+Z/Q/C 组合。
- Chrome Remote Desktop：只依赖系统 IME，唯一特殊组合是 Ctrl+Alt+Del，Windows 快捷键体验弱。
- Windows App：Scancode 模式适合快捷键，Unicode 模式适合 IME；`Ctrl+Alt+End` 代替 `Ctrl+Alt+Delete`。

### 3.3 中文、组合文本与剪贴板

- RustDesk 用隐藏输入框拿系统 IME，组合文本用 `sessionInputString` 整段发送，删除发 `VK_BACK`；处理中/日/韩退格差异与成对标点自动补全。
- Moonlight 把 IME 已上屏文本走 UTF-8 文本通道，不处理预编辑/候选窗。
- ToDesk/UU 有剪贴板同步；向日葵/RayLink 未找到明确说明。
- Steam Link 有 Paste text 按钮，中文可走“本机输入 → 粘贴”，但不是串流内中文输入。


### 3.4 键盘专项补充（Jump / Splashtop / TeamViewer / Steam Link）

- **Jump Desktop**：**完整自绘键盘**（不是系统键盘 + 键条）。主 QWERTY 页无方向键；顶部 extra row 常驻 Esc/Tab 和**粘滞** Shift/Ctrl/Alt/Win（连 Mac 为 Cmd）；123 页放符号；F1 页有 F1–F12 4×3 网格、PrtSc/ScrLk/Pause/Break，右下角是**倒 T 方向键**。extra row 横滑可出 Ctrl+Alt+Del、剪贴板文本等；支持浮动键盘；`Resize Screen for Keyboard` 可在键盘弹出时缩小主机画面。
- **Splashtop**：系统虚拟键盘，Android 可在“虚拟键盘 / Function keys”间切换；Key Mode（发按键）与 Text Mode（本地联想词后发文本）双模式；支持自动弹键盘（仅标准 Windows 编辑框）；剪贴板可当按键输入。
- **TeamViewer**：系统 IME + 专用键盘（`TVSpecialKeyboard`）+ 预定义快捷键面板；接口有 `SendVirtualKey` / `SendUnicode` / `SendCtrlAltDel`，可发 Win+E、Ctrl+P 等组合；剪贴板可按按键输入。
- **Steam Link**：串流内 `COverlayKeyboard` 是明确的“手柄方向键选键”方案：方向键在键位网格移动、A 输入、B 关闭，肩键切换层；键盘可由主机流控制消息请求显示，也可三指点按或手柄按键呼出。中文仍建议交系统 IME。
- **RustDesk**：`KeyHelpTools` 是覆盖在远程画面上的全宽键条（默认顶部），不是键盘上方的固定行；修饰键点击粘滞、active 高亮，Fn→F1–F12，More→Esc/Tab/Home/End/Ins/Del/PgUp/PgDn/方向键/Ctrl+C/V/S，可 pin；方向键是横排，不是倒 T。文本上屏用长度 diff，官方注释承认“光标在成对括号中间”会出错；iOS 额外处理 composing。
- **UU 远程**：官方截图显示下屏键盘三页签“输入法 / 快捷键 / 电脑键盘”，输入法页有中文候选与拼音键；快捷键页 + 电脑键盘页负责组合键与完整 PC 键位。是最接近掌机下屏键盘的产品形态。
- **Windows App**：Scancode（发按键，适合快捷键/方向键）与 Unicode（发字符，支持本地 IME 中文）两种模式，是中文输入决策最清晰的模型。

**横向结论：**
- 移动端共识是“系统 IME 负责文本 + 自绘键条负责修饰键/功能键”，不要自研中文输入法。
- 修饰键用“点击粘滞、下一次按键后释放、长按锁定”，不要要求按住。
- 特殊键分两层：常驻 Esc/Tab/方向键/Ctrl/Alt/Shift/Win；Fn/More 或横滑放 F1–F12、Ins/Del/Home/End/PgUp/PgDn。
- 中文走“本地 IME 组合 → 提交文本/Unicode”；按键模式留给游戏、快捷键和必须由主机 IME 处理的场景。
- 剪贴板要双向同步，并保留“剪贴板文本转按键”作为密码框/游戏输入框的后备。
- 手柄选键只有 Steam Link 的 overlay 做得明确；中文候选仍建议触摸选择。

## 4. 手柄 / 电视 / 掌机

- **Moonlight**：手柄鼠标模式默认开启，长按 Start 750ms 切换；左摇杆移动、右摇杆滚动、A 左键、B 右键、十字键滚动；另有可编辑虚拟手柄（OSC）。
- **UU 远程**：TV 版 + 手柄方案最完整；“手柄直连/映射键鼠”长按 Start 切换；桌面映射时左摇杆当鼠标、A/B 选择/返回；L+R 解锁；按键映射 300+ 云方案、组合键≤4、宏、虚拟摇杆。
- **ToDesk**：支持 Xbox/PS 手柄映射，移动端映射需游戏操控插件；TV APK 有，但公开文档未写遥控器/手柄导航。
- **向日葵/RayLink**：有手柄映射/游戏键盘，但未找到掌机或 TV 导航细节。
- **Parsec/Steam Link**：Parsec Android 手柄兼容性差；Steam Link 的 Touch Controller 是虚拟手柄层，不是实体手柄鼠标方案。
- 没有一家提供“双屏掌机”专门方案；UU TV + Moonlight 手柄鼠标最接近。

## 5. 本项目的决定（2026-12-13 讨论定稿）

### 5.1 模式

删除“鼠标/指针模式”，只保留两种屏幕输入模式：

- **触屏**：绝对，点哪点哪；拖动 = 按住拖内容；长按 = 右键；双指滚动/右键；三指点按开键盘。
- **触摸板**：相对，滑动距离移动光标；点按在光标处；拖动 = 移动光标；长按进入拖拽；双指滚动/右键；三指点按开键盘；拖拽锁、灵敏度。

上屏：`关闭 | 触屏 | 触摸板`，双屏默认**关闭**防误触。
下屏：固定**触摸板**。
单屏：默认**全屏触摸板**，可切**触屏**。

### 5.2 实现

- 抽 `RemotePointerController`，统一现有 `RemoteVideo.directTouch` 与 `Toolkit` 触摸板两套手势。
- `TOUCH`：绝对坐标，拖动走按键按下；`TOUCHPAD`：相对增量，拖动只移动光标。
- 手势判定、长按、双击、滚动抑制、拖拽锁共用；上屏/下屏/单屏复用。
- 触摸板模式绘制本地光标；触屏模式不画常驻光标。
- 上屏模式开关放在下屏触摸板顶部；单屏用悬浮 chip。
- 键盘打开时触摸板暂停；键盘面板放迷你触摸板。

### 5.3 信息架构

一级页签建议 3 个：`触摸板 | 输入 | 详情`。

- **输入** 二级：`键盘 | 快捷键`
  - 键盘：**自制键盘（默认主方案）** + 系统输入法备用 + 修饰键/快捷键条
  - 快捷键：顶部 Ctrl/Alt/Shift/Win（粘滞）、Fn→F1–F12、Esc/Tab/方向键；下方快捷键卡片
- **详情**：状态（FPS/码率/RTT/丢包/首帧/丢帧）+ 连接信息 + 重连；入口为底部状态 chip、本地菜单、“详情”页签
- 控制中心仍负责“调”，详情负责“看”
- 单屏沿用同一套一级/二级结构

### 5.4 键盘

> **2026-12-14 决策反转：** 用户明确要求 **自制键盘作为主要输入方案，系统输入法只作备用**，
> 并选定 **B：自制键盘只发按键给电脑，中文候选由电脑端输入法显示在上屏**，不做本地拼音、
> 不恢复已删除的拼音词库。下文“中文交给系统 IME”是 2026-12-13 的调研结论，已被这条产品
> 决策覆盖；系统 IME 仅在备用模式使用。当前串流页设计稿按此呈现。

- 自制键盘只发按键，中文候选由电脑端输入法显示在上屏；系统 IME 仅作备用，不在本机做拼音候选。
- 修饰键：Ctrl/Alt/Shift/Win 点击粘滞、下一次按键后释放、长按锁定；**不再做顶部小条**，改为键盘底排全尺寸键，和 Fn/Esc/Tab 同排；方向键单独放在右下角，按正常倒 T 排列；数字行用于选电脑端候选。输入框只在系统 IME 备用模式出现。
- 快捷键页可自定义、排序；预设 picker 优先，不要求用户用软键盘“录制”（RustDesk 的录制依赖物理键盘）。
- 文本：系统 IME 备用模式走 UTF-8；自制键盘走按键通道，候选/预编辑由电脑端输入法负责；保留“系统 IME 文本模式”应对特殊输入框。
- 组合文本、候选、退格同步只在系统 IME 备用模式沿用现有实现，仍要做文本 diff 的边界处理（成对标点、光标位置）。
- 剪贴板双向同步，并提供“剪贴板文本转按键”后备。
- 键盘弹出时画面避让：优先平移/缩放（Jump / Windows App 的做法），至少不能只把键盘盖上去。
- “自制键盘”完整布局为本期主方案；系统 IME + 修饰键/快捷键条作为备用与补充。

## 6. 待办 / 未确认

- 单屏全屏触摸板的实际手感、手指遮挡需真机验证。
- 三指点按开键盘与 Android 系统三指手势可能冲突，需要实测。
- 手柄鼠标模式（左摇杆/右摇杆/A/B）列为 P1，尚未实现。
- 各产品默认模式多为“未找到官方说明”，本项目的默认值按双屏防误触/单屏触摸板优先自行确定。

## 7. 键盘布局专项（2026-12-14）

三路补充调研：国外远控、国产远控、串流键盘。这里只统计**应用自己绘制的键位**；
系统 IME 的 QWERTY 由输入法决定，不计入“布局”。

### 7.1 对照表

| 产品 | 键盘形态 | 主键区 | 修饰键 | 方向键 | 第二层/特殊键 | 中文候选 |
|---|---|---|---|---|---|---|
| UU 远程 | `输入法 / 快捷键 / 电脑键盘`；电脑键盘为全自绘 raw key | 10 列：`1–0` / `Q–P` / `A–L + Back` / `Z–M + Space + Enter` | 顶部常驻 Ctrl/Shift/Alt/Win + 组合键模式 | 主键盘没有；功能页右下**倒 T** | 功能页：符号、F1–F12、PrtSc/ScrLk/Pause、Ins/Home/PgUp/Del/End/PgDn | 输入法本机；电脑键盘主机候选；无专门中英键 |
| ToDesk | `手机键盘 / 电脑键盘 / 安全键盘`；电脑键盘为全自绘 raw key | 10 列字符页（数字/QWERTY/ASDF/ZXCV） | 顶部横向特殊键条：Tab/Ctrl/Shift/Alt/Win/Esc/方向键/常用键 | 顶部条 + 功能页；倒 T | 功能页 F1–F12、PrtSc/ScrLk/Pause、Ins/Home/PgUp/Del/End/PgDn | 手机键盘本机；电脑键盘主机；无专门中英键 |
| Jump Desktop | 完整自绘键盘，默认就是它 | 10 列 QWERTY，**无数字行**；Enter/Shift 在字母区 | 顶部 extra row：Esc/Tab + 粘滞 Shift/Ctrl/Alt/Win | 主键盘没有；F1 页右下**倒 T** | 123 符号页；F1 页 4×3 F1–F12 + PrtSc/ScrLk/Pause/Break；Home/End 等未找到 | 可选 This iPad / Remote Computer；屏幕键盘候选未找到 |
| AnyDesk | 系统 IME + Special（无字母） | 特殊键 9 列 × 4 行 | Caps/Shift/AltGr/Ctrl/Win/Alt 全 toggle | 右下**倒 T**；Home/End/PgUp/PgDn/Ins/Del 在中间列 | F1–F12、Esc/Tab、导航 | 系统 IME 本机；Special 无字母 |
| TeamViewer | 系统 IME + TVSpecialKeyboard | 特殊键 5 行 | 独立 extra toolbar Shift/Ctrl/Alt/Win | 右下**倒 T**；导航键分列 | F1–F12、PrtSc/ScrLk/Pause、Ins/Home/PgUp/Del/End/PgDn | 系统 IME 本机；Special 无字母 |
| RustDesk | 系统 IME + KeyHelpTools 覆盖条 | 无自绘字母 | 键条 Ctrl/Alt/Shift/Win 粘滞 | More 层**横排**，不是倒 T | Fn→F1–F12；More→Esc/Tab/Home/End/Ins/Del/PgUp/PgDn/Ctrl+C/V/S | 系统 IME 本机 |
| Windows App / Moonlight / Parsec / Chrome Remote Desktop | 系统 IME | 无自绘 | 无/仅菜单 Ctrl+Alt+Del | 无自绘 | 无自绘 | 本机 IME |
| Steam Link | 自绘 overlay 键盘（手柄焦点） | 539.5×125 矮条，键位由主机 keymap 下发 | 未找到粘滞修饰键 | 未找到具体形状 | Paste/Record/性能浮层/Controller/Mouse | 未找到；主机 keymap |

### 7.2 对本项目的结论

- 大多数远控不是全键盘，而是“系统 IME + 特殊键条/面板”；全自绘只有 Jump，UU/ToDesk 把全自绘放在“电脑键盘”第二入口。我们把电脑键盘提为主方案、系统 IME 降为备用，是按 B 决策做的合理变体。
- **10 列是主流全键盘宽度**（UU/ToDesk/Jump），不要做 15 列 PC 全键盘；我们 10 列 + 右下倒 T 方向键，键宽/触摸目标比 12 列更稳。
- **数字行必须常驻**：UU/ToDesk 有，Jump 没有；主机候选用 1–9 选词，所以保留数字行是对的。
- **方向键**：AnyDesk/TeamViewer/Jump/UU 功能页都用右下倒 T；RustDesk 横排是反例。当前设计的方向键位置正确，不用再改。
- **修饰键**：UU/ToDesk/Jump 放顶部条/extra row，AnyDesk/TeamViewer 放左列；我们把 Ctrl/Alt/Shift/Win/Fn/Esc/Tab 放底排全尺寸，是为了解决顶部小条不好按的问题，保留。
- **最大缺口是第二层**：UU/ToDesk/Jump 都有 F1–F12/导航/符号页。下一步应把 `?123` 和 `Fn` 做成真正的层：
  - `?123`：符号页，保留 `，。` 和常用标点；
  - `Fn`：F1–F12 4×3、PrtSc/ScrLk/Pause、Ins/Home/PgUp/Del/End/PgDn、Caps；方向键仍常驻。
- **标点不要全藏第二层**：UU 横屏主键盘没有标点，聊天/代码要频繁翻页；我们的 `，。` 留在主键盘是对的，符号页补 `; ' - = [ ] \` 等。
- **中文**：UU/ToDesk 都没有专门中英键，靠主机 IME；我们的 `中/英` 发 `Ctrl+Space`，是额外便利；快捷键页再放 Shift（中英）、Win+Space（键盘布局）两个宏。
- **命名**：UU/ToDesk 把这种模式叫“电脑键盘”；建议把“自制键盘”改名为“电脑键盘”，系统输入法保持“系统输入法/备用”。
- **候选可见性**：UU 在键盘弹出时平移主机画面，避免候选被键盘挡住；我们是上屏/下屏分离，主机候选窗在上屏，下屏键盘不遮，天然占优。

## 8. 主要来源

- Moonlight：<https://github.com/moonlight-stream/moonlight-android>（`Game.java`、`RelativeTouchContext.java`、`AbsoluteTouchContext.java`、`PreferenceConfiguration.java`、`ControllerHandler.java`）
- Steam Link：官方 APK 1.4.9 字符串/布局；<https://store.steampowered.com/steamlink/about/>
- Parsec：<https://support.parsec.app/hc/en-us/articles/32381582866452>、<https://support.parsec.app/hc/en-us/articles/32381827815188>、<https://support.parsec.app/hc/en-us/articles/32381778420372>
- RustDesk：<https://rustdesk.com/docs/en/client/android/>、<https://github.com/rustdesk/rustdesk>（`gesture_help.dart`、`remote_page.dart`）
- TeamViewer：<https://www.teamviewer.com/en/global/support/knowledge-base/teamviewer-classic/mobile/ios/interaction-methods-on-ios/>、<https://www.teamviewer.com/en/global/support/knowledge-base/teamviewer-classic/mobile/android/touch-interactions-vs-mouse-interactions-on-android/>
- AnyDesk：<https://support.anydesk.com/docs/anydesk-for-android>、<https://support.anydesk.com/docs/anydesk-for-ios-ipados-tvos>
- Windows App：<https://learn.microsoft.com/en-us/windows-app/input-keyboard-mouse-touch-pen>
- Chrome Remote Desktop：<https://support.google.com/chrome/answer/1649523>；Chromium 旧 Android 源码 `Desktop.java` / `TouchInputHandler.java` / `TrackpadInputStrategy.java`
- 向日葵：<https://sunlogin.oray.com/news/5820.html>、<https://service.oray.com/question/1409.html>、<https://service.oray.com/question/11656.html>
- ToDesk：<https://www.todesk.com/helpcenter/solo-329.html>、<https://www.todesk.com/special_peripheralmapping.html>
- UU 远程：<https://uuyc.163.com/help/20241203/40220_1197649.html>、<https://uuyc.163.com/help/20241203/40221_1197716.html>、<https://uuyc.163.com/blog/guide-controlbar-20250701.html>
- RayLink：<https://www.raylink.live/helpcenter/support-1039.html>、<https://www.raylink.live/helpcenter/support-1046.html>、<https://www.raylink.live/helpcenter/support-1022.html>
- 键盘布局专项补充（2026-12-14）：
  - UU 远程：<https://apps.apple.com/cn/app/id1642306791>、<https://uuyc.163.com/help/20241203/40220_1197649.html>、<https://uuyc.163.com/features/keyboard/>（截图与 4.46.0 APK 资源）
  - ToDesk：<https://apps.apple.com/cn/app/id1519407428>、<https://www.todesk.com/helpcenter/questions-281.html>、<https://www.todesk.com/helpcenter/questions-329.html>、<https://www.todesk.com/helpcenter/questions-393.html>（5.5.0 APK 资源）
  - Jump Desktop：<https://docs.jumpdesktop.com/viewer/session/keyboard/>、主键盘图 <https://docs.jumpdesktop.com/assets/imported/viewer.session.keyboard/216423643-image-1.png>、F1 页图 <https://is1-ssl.mzstatic.com/image/thumb/Purple123/v4/fc/78/8d/fc788d7b-b069-8b46-0466-babdc6a90c43/pr_source.png/1200x900bb.png>
  - AnyDesk：<https://support.anydesk.com/docs/anydesk-for-android>（9.1.0 APK 的 `keyboard_special_extended.xml`）
  - TeamViewer：<https://www.teamviewer.com/en/download/android/>（15.84.340 APK 的 `keyboard.xml` / `TVSpecialKeyboard.java`）
  - RustDesk：<https://github.com/rustdesk/rustdesk/blob/master/flutter/lib/mobile/pages/remote_page.dart#L720-L787>、<https://github.com/rustdesk/rustdesk/blob/master/flutter/lib/mobile/pages/remote_page.dart#L1003-L1205>
  - Steam Link：<https://help.steampowered.com/en/faqs/view/7112-CD02-7B57-59F8>（官方 APK 的 `COverlayKeyboard`）
