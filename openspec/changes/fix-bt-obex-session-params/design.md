# 蓝牙 OBEX Session 参数修复 — 设计文档

## Context

本项目是一个 Spring Boot 3.x Web 应用，提供局域网内的文件传输功能，其中蓝牙传输通道通过 Linux BlueZ 协议栈实现。当前蓝牙发送功能使用 `obexctl` 交互式命令进行文件传输（OBEX Object Push Profile）。

**问题1**：`BluetoothService.sendFile()` 通过 `obexctl` 发送文件时，`obexctl` 内部调用 D-Bus `CreateSession` 方法时不传递 `Source`（本机蓝牙 MAC 地址）和 `Target`（'opp'）参数，导致 Android 设备拒绝 OBEX 连接。

**问题2**：`gdbus call` 每次调用开一个新进程，进程退出后 D-Bus 连接断开，`obexd` 自动清理该连接的所有 session，导致下一次 `SendFile` 调用时 session 已消失。

**问题3**：如果 Python 脚本在 `SendFile` 后退出（即使看到 complete 状态），D-Bus 连接断开 → obexd 关闭 session → 手机显示"用户取消了传输"。因此脚本必须保持连接存活。

**最终方案**：Python D-Bus 脚本（`scripts/obex-send.py`），使用 `python3-dbus` 库维持单个 session 连接，完成发送后保持连接 60 秒让手机有足够时间接收。

## Goals / Non-Goals

### Goals
- 修复蓝牙发送到 Android 设备的兼容性问题
- 在 CreateSession 时正确传入 `Source`（本机蓝牙 MAC 地址）和 `Target`（'opp'）参数
- 用 Python D-Bus 脚本维持单个连接，确保 obexd session 存活
- 保持现有 API 接口不变（Controller 和前端不受影响）

### Non-Goals
- 不改变设备发现逻辑（仍用 `bluetoothctl`）
- 不改变已配对设备获取逻辑（仍用 `bluetoothctl`）
- 不改变文件接收逻辑（仍用 obexd 接收目录轮询）
- 不改变 Controller API 接口
- 不改变前端 HTML 模板

## Decisions

### 1. 技术方案：Python D-Bus 脚本

| 方案 | 描述 | 选择 |
|------|------|------|
| ~~方案一：gdbus 命令行~~ | 每次 `gdbus call` 新进程，无法保持 session | 未选择：连接断开导致 session 被清理 |
| ~~方案二：Java D-Bus 绑定~~ | 用 dbus-java 库直接调用 | 未选择：引入新依赖，复杂度高 |
| **方案三：Python D-Bus 脚本（选中）** | 用 python3-dbus 维持单个连接 | **选择**：可保持连接，已验证可行 |

### 2. Python 脚本设计

```
scripts/obex-send.py <target_mac> <source_mac> <file_path>

流程：
  1. dbus.SessionBus() — 连接 session 总线（obexd 在 --session 总线）
  2. CreateSession(target_mac, {'Source': source_mac, 'Target': 'opp'})
  3. SendFile(file_path)
  4. time.sleep(60) — 保持连接存活，让手机完成接收
  5. 输出 JSON 到 stdout
```

### 3. 关键发现：D-Bus 连接必须在传输期间保持活跃

- Python 脚本退出 → D-Bus 连接关闭 → obexd 清理该连接的 session → 手机显示"已取消"
- **必须**保持 Python 进程运行直到手机完成接收
- 脚本不轮询 `Properties.Get`（可能干扰 obexd 状态机）
- 只做 `time.sleep()` 保持连接，不碰 transfer 对象

### 4. 架构改动

```
改动前：
  BluetoothService.sendFile()
    → commandExecutor.executeObexctl("connect <mac>", "send <file>")
      → obexctl 内部调用 CreateSession (缺 Source/Target) → Android 拒接

改动后（最终）：
  BluetoothService.sendFile()
    → commandExecutor.getLocalAdapterMac()              # 获取本机 MAC
    → commandExecutor.executeObexSend(target, source, filePath)
      → python3 scripts/obex-send.py <target> <source> <file>
        → D-Bus CreateSession (带 Source/Target) + SendFile
        → 保持连接 60 秒 → 退出
```

### 5. 改动范围

| 文件 | 改动类型 | 说明 |
|------|----------|------|
| `scripts/obex-send.py` | **新增** | Python D-Bus 脚本，替代 gdbus 命令行方式 |
| `BluetoothCommandExecutor.java` | **重写** | 移除 gdbus 方法，新增 `executeObexSend()` 调用 Python 脚本；增加 150 秒超时 |
| `BluetoothService.java` | **重写 sendFile()** | 适配新的单连接调用方式 |

### 6. 不变部分

- `BluetoothController.java` — API 接口不变
- `bluetooth.html` — 前端不变
- `BluetoothConfig.java` — 配置不变
- `BluetoothReceiveWatcher.java` — 接收逻辑不变
- `scanDevices()` / `getPairedDevices()` — 继续用 `bluetoothctl`

## Data Flow

### 发送流程（修复后）

```
前端 POST /api/bluetooth/send {fileId, macAddress}
  ↓
BluetoothController.sendFile()
  ↓ 获取文件路径
BluetoothService.sendFile(macAddress, filePath)
  ↓ 1. 获取本机蓝牙 MAC
BluetoothCommandExecutor.getLocalAdapterMac()
  → bluetoothctl show | grep Controller
  ↓ 返回 sourceMac
  ↓ 2. 调用 Python D-Bus 脚本
BluetoothCommandExecutor.executeObexSend(targetMac, sourceMac, filePath)
  → python3 scripts/obex-send.py <targetMac> <sourceMac> <filePath>
    1) dbus.SessionBus()
    2) CreateSession(target, {'Source': source, 'Target': 'opp'})
    3) SendFile(file)
    4) sleep(60)  # 保持连接
    5) 输出 JSON: {"status": "complete"}
  ↓ 返回 ObexSendResult
  设置 task status (done/error)
  ↓
前端轮询 GET /api/bluetooth/status/{taskId} → 显示结果
```

### 错误处理

| 异常场景 | 处理方式 | 错误信息 |
|----------|----------|----------|
| 本机 MAC 获取失败 | `getLocalAdapterMac()` 抛出 IOException | "无法获取本机蓝牙适配器地址" |
| CreateSession 失败（设备不支持） | dbus.DBusException | "该设备不支持蓝牙文件传输（OBEX）" |
| CreateSession 失败（连接超时） | dbus.DBusException | "无法与设备建立蓝牙 OBEX 会话" |
| SendFile 失败 | dbus.DBusException | "蓝牙文件传输失败: <具体错误>" |
| python3 或 dbus 模块不可用 | IOException/异常 | "蓝牙文件传输失败: 命令执行异常" |
| 传输超时 | Java 侧 150s 超时 | "蓝牙文件传输失败: 命令超时" |

## Risks / Trade-offs

| 风险 | 缓解措施 |
|------|----------|
| python3-dbus 模块未安装 | 回退检查 `isPythonAvailable()` 可检测 |
| 60 秒保持连接期间用户不能取消 | 可接受：手机端即可拒绝；后续可加 D-Bus RemoveSession |
| Android 设备 OBEX 实现差异 | 已验证 `CreateSession` 带 Source/Target 可工作 |
| 脚本退出时机和手机接收时序 | 当前 60 秒保持 + `SendFile` 成功即返回，覆盖正常场景 |

## 测试策略

1. **单元测试**：测试 `getLocalAdapterMac()` 解析逻辑（mock `bluetoothctl show` 输出）
2. **单元测试**：测试 `executeObexSend()` 返回解析（mock Python 脚本输出）
3. **集成测试**：`BluetoothService.sendFile()` 各分支（成功/失败/异常）
4. **手动验证**：连接 Android 设备发送文件验证修复生效
