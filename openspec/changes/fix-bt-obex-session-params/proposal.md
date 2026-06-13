# 蓝牙 OBEX Session 参数修复 — 提案

## Why

当前蓝牙发送功能使用 `obexctl` 交互式命令和 `gdbus call` 命令行调用 OBEX 服务。`obexctl` 的 `connect` 命令在内部调用 D-Bus `org.bluez.obex.Client1.CreateSession` 时，不支持传入 `Source`（本机蓝牙 MAC 地址）和 `Target`（'opp'）参数，导致 Android 设备拒绝 OBEX 连接。同时，`gdbus call` 每次调用开一个新进程，进程退出后 D-Bus 连接断开，`obexd` 自动移除 session，导致后续操作失败。需将实现改为 Python D-Bus 脚本方案，维持单个连接完成 CreateSession（带正确参数）和 SendFile。

## What Changes

- 新增 `scripts/obex-send.py`：Python D-Bus 脚本，使用 `python3-dbus` 库维持单个 session 连接
- 脚本依次调用 `CreateSession`（带 Source/Target 参数）→ `SendFile` → 保持连接 60 秒
- `BluetoothCommandExecutor.java`：新增 `getLocalAdapterMac()` 和 `executeObexSend()` 方法
- `BluetoothService.java`：重写 `sendFile()` 适配新的 Python 脚本调用流程
- Java 调用超时改为 150 秒（原 30 秒超时不足）
- Controller API 和前端接口保持不变，对用户透明

