# 手柄模式（直连电脑 / 桌面 / FPS / 模拟器）

> 状态：四种手柄模式已接入全局设置与串流设置，单测覆盖模式归一化与映射；真实主机各模式效果待复测。
> 目标：需要手柄原生输入时直连电脑；需要桌面点击、FPS 移动或模拟器按键时在本机把实体手柄转成键鼠 RPC。
> 不做虚拟按键、宏编辑器和轮盘。

## 入口

- 全局设置 → 外设 → 手柄模式。
- 串流设置 → 手柄 → 手柄模式。
- 取值：**直连电脑（默认）/ 桌面 / FPS / 模拟器**。
- 直连电脑：保持 XInput 直通（`gpd_*`），不启动键鼠模拟。
- 其它模式：关闭 `gpd_connect`，把按键/摇杆/扳机在本机转成 `key` / `mouseButton` / `mouseRelative` / `scroll` RPC。
- 旧版本保存的“本地操作”（`passthrough=false, emulation=off`）读取时自动归一化回直连电脑，避免输入无响应。

## 实现

- `GamepadMode`（`ui/input/GamepadEmulation.kt`）集中描述模式、存储值与 `passthrough/emulation` 映射；
  `GamepadEmulationMode` 与 `GamepadEmulation` 保持无 Android 依赖的纯映射，便于 JVM 单测。
- `SessionController.configure(member, gamepadPassthrough, gamepadEmulation, ...)` 统一应用模式：
  切换模式时 `releaseAll()` 释放旧模式持有的键鼠动作；直连模式才启动 `gpd_connect`。
- `SessionController.handleGamepadKey/Motion` 根据模式分发到 XInput 状态或 `GamepadEmulation`；
  串流页打开本地菜单、串流设置、屏幕/超级屏面板、系统输入法、帮助或进入仅观看时释放并抑制输入，关闭后恢复。
- 仅观看模式 `handleGamepadKey/Motion` 直接返回 false 并释放所有输入。
- 文件传输专用会话（设备管理“文件传输”自动连接）不启动直连手柄，也不请求桌面采集。
- 摇杆死区使用设置项 `gamepadDeadzone`（默认 16%，可选 8/16/25%）；Y 轴反向分别作用于左右摇杆直连。
- 鼠标速度沿用模板常量（约 16 px/事件），滚轮约 1.5 格/事件。

## 桌面模板

| 输入 | 动作 |
| --- | --- |
| 左摇杆 | 鼠标移动 |
| 右摇杆 | 滚轮 |
| A / B / X | 左键 / 右键 / 中键 |
| Y、START | 回车 |
| LB / RB | 浏览器后退 / 前进 |
| 十字键 | 方向键 |
| SELECT | Esc |

## FPS 模板

| 输入 | 动作 |
| --- | --- |
| 左摇杆 | W / A / S / D |
| 右摇杆 | 鼠标移动 |
| LT / RT | 右键（瞄准）/ 左键（开火） |
| A / B / X / Y | 空格 / Ctrl / R / E |
| LB / RB | Shift / Tab |
| L3 / R3 | Ctrl / Shift |
| 十字键 | 1 / 2 / 3 / 4 |
| START / SELECT | Esc / Tab |

## 模拟器模板

| 输入 | 动作 |
| --- | --- |
| A / B / X / Y | Z / X / A / S |
| LB / RB | Q / W |
| 十字键、左摇杆 | 方向键 |
| START / SELECT | 回车 / Shift |

## 限制

- 映射是按键与相对鼠标事件，不模拟 XInput 手柄；需要手柄原生输入的游戏请选择「直连电脑」。
- 没有连发、宏、按键组合录制；组合键请用触摸板快捷键或自制键盘。
- 摇杆鼠标速度没有独立设置项，后续可加入灵敏度滑杆。
