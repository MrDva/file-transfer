## MODIFIED Requirements

### Requirement: 跨平台蓝牙文件发送

系统 SHALL 根据运行时操作系统选择合适的方式向已配对设备推送 OBEX 文件；Linux 保持现有 Python D-Bus 脚本路径不变，Windows 通过 JNA 调用 Win32 `BluetoothSendFile` Shell API 推送，macOS 返回明确的"暂不支持"错误；公共 `TransferTask` 模型与 REST API 契约 SHALL 与本变更之前完全一致。

#### Scenario: Linux 主机发送文件
- **WHEN** 系统运行在 Linux 主机且 `isAdapterAvailable` 为 true，用户调用 `sendFile(macAddress, filePath)`
- **THEN** 系统 SHALL 调用 Python D-Bus 脚本 `scripts/obex-send.py`，传参 `<target_mac> <source_mac> <file_path>`
- **AND** 脚本 SHALL 通过 `dbus.SessionBus()` 连接 session 总线
- **AND** 脚本 SHALL 在调用 `org.bluez.obex.Client1.CreateSession` 时传入 `{'Source': <本机 MAC>, 'Target': 'opp'}`
- **AND** 系统 SHALL 先获取本机蓝牙适配器 MAC 地址（解析 `bluetoothctl show` 输出）
- **AND** 脚本 SHALL 在 `SendFile` 调用成功后保持 D-Bus 连接 60 秒，期间 SHALL NOT 关闭 session、SHALL NOT 轮询 transfer 对象
- **AND** 脚本退出时 SHALL 输出 `{"status": "complete"}` 到 stdout

#### Scenario: Windows 主机发送文件
- **WHEN** 系统运行在 Windows 主机且 `isAdapterAvailable` 为 true，用户调用 `sendFile(macAddress, filePath)`
- **THEN** 系统 SHALL 通过 JNA 调用 Win32 Shell API `BluetoothSendFile`
- **AND** 系统 SHALL 异步执行调用（不阻塞 HTTP 请求线程）
- **AND** 调用成功后 `TransferTask.status` 设置为 `"done"`、`progress` 设置为 100
- **AND** 调用失败后 `TransferTask.status` 设置为 `"error"`、`errorMessage` 包含具体错误描述
- **AND** 系统 SHALL NOT 调用 `bluetoothctl` / `obexctl` / `scripts/obex-send.py` 等 Linux 工具

#### Scenario: macOS 主机发送文件
- **WHEN** 系统运行在 macOS 主机，用户调用 `sendFile(macAddress, filePath)`
- **THEN** `TransferTask.status` SHALL 被设置为 `"error"`
- **AND** `TransferTask.errorMessage` SHALL 为 "macOS 上蓝牙文件发送暂不支持"
- **AND** 系统 SHALL NOT 抛出未捕获异常

### Requirement: 错误处理

系统 SHALL 处理所有平台上的蓝牙发送错误并使用合适的错误消息更新任务状态。

#### Scenario: Linux 本机 MAC 获取失败
- **WHEN** Linux 上系统无法获取本机蓝牙适配器 MAC 地址
- **THEN** 系统 SHALL 设置任务状态为 `"error"`
- **AND** 系统 SHALL 返回错误信息 "无法获取本机蓝牙适配器地址"

#### Scenario: Linux CreateSession 失败（设备不支持 OBEX）
- **WHEN** Linux 上 D-Bus CreateSession 调用返回错误
- **THEN** 系统 SHALL 设置任务状态为 `"error"`
- **AND** 系统 SHALL 返回错误信息 "该设备不支持蓝牙文件传输（OBEX）。"

#### Scenario: Linux CreateSession 超时
- **WHEN** Linux 上 D-Bus CreateSession 调用超时
- **THEN** 系统 SHALL 设置任务状态为 `"error"`
- **AND** 系统 SHALL 返回错误信息 "无法与设备建立蓝牙 OBEX 会话，请确保设备支持蓝牙文件接收。"

#### Scenario: Linux python3 或 dbus 模块不可用
- **WHEN** Linux 上系统检测到 `python3` 或 `dbus` 模块不可用
- **THEN** 系统 SHALL 设置任务状态为 `"error"`
- **AND** 系统 SHALL 返回错误信息 "蓝牙文件传输失败: <具体错误>"

#### Scenario: Windows BluetoothSendFile 接收方拒绝
- **WHEN** Windows 上接收方用户在 Shell 对话框中拒绝接收
- **THEN** `TransferTask.status` SHALL 为 `"error"`
- **AND** `TransferTask.errorMessage` SHALL 包含"接收方拒绝"或对应 Win32 错误码说明

#### Scenario: Windows BluetoothSendFile 失败（适配器被关闭 / 驱动异常）
- **WHEN** Windows 上 `BluetoothSendFile` 调用返回非零错误码
- **THEN** `TransferTask.status` SHALL 为 `"error"`
- **AND** `TransferTask.errorMessage` SHALL 包含具体 Win32 错误描述

### Requirement: Linux SendFile 成功

系统 SHALL 在 Linux 上脚本 SendFile 调用成功（无异常）时正确更新任务状态。

#### Scenario: Linux 脚本 SendFile 成功
- **WHEN** Python 脚本 SendFile 调用返回成功
- **THEN** 系统 SHALL 设置任务状态为 `"done"`
- **AND** 系统 SHALL 设置进度为 100%

