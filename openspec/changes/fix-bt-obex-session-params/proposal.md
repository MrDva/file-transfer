# 蓝牙 OBEX Session 参数修复 — 提案

## 问题描述

当前系统使用 `obexctl` 交互式命令进行蓝牙文件发送。`obexctl` 的 `connect` 命令在内部调用 D-Bus `org.bluez.obex.Client1.CreateSession` 时，不支持传入 `Source`（本机蓝牙 MAC 地址）和 `Target`（'opp'）参数，导致 Android 设备拒绝 OBEX 连接。

另外，`gdbus call` 方式每次调用开一个新进程，进程退出后 D-Bus 断开连接，`obexd` 自动移除该连接关联的所有 session，导致第二次 `SendFile` 调用时 session 已不存在。

## 解决方案

改用 Python D-Bus 脚本（`scripts/obex-send.py`），使用 `python3-dbus` 库建立单个 D-Bus session 连接，在该连接上依次调用 `CreateSession`（带 Source/Target 参数）和 `SendFile`，并在传输期间保持连接活跃，防止 obexd 关闭 session。

## 改动范围

| 文件 | 改动 |
|------|------|
| `scripts/obex-send.py` | **新增** Python D-Bus 脚本，替代 gdbus 命令行方式 |
| `BluetoothCommandExecutor.java` | 替换 gdbus 方法为 Python 脚本调用；增加长超时支持 |
| `BluetoothService.java` | 重写 `sendFile()` 适配新的单连接调用方式 |

## API 兼容性

Controller API 和前端接口保持不变，对用户透明。
