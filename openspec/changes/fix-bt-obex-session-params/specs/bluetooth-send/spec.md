## ADDED Requirements

### Requirement: D-Bus Session 创建（带 Source/Target 参数）
The system SHALL use a Python D-Bus script for OBEX file transfer that includes Source and Target parameters in CreateSession.

#### Scenario: Python D-Bus 脚本发送文件
- **WHEN** 系统调用 sendFile() 进行蓝牙文件发送
- **THEN** 系统 SHALL 调用 Python D-Bus 脚本 scripts/obex-send.py
- **AND** 脚本 SHALL 通过 dbus.SessionBus() 连接 session 总线（obexd 在 --session 总线运行）
- **AND** 脚本 SHALL 在调用 org.bluez.obex.Client1.CreateSession 时传入 {'Source': <本机MAC>, 'Target': 'opp'} 参数
- **AND** 系统 SHALL 先获取本机蓝牙适配器 MAC 地址（通过解析 bluetoothctl show 输出）

#### Scenario: D-Bus 连接保持 60 秒
- **WHEN** 脚本成功调用 SendFile 后
- **THEN** 脚本 SHALL 保持 D-Bus 连接存活 60 秒
- **AND** 脚本 SHALL NOT 在传输期间关闭 session
- **AND** 脚本 SHALL NOT 轮询 transfer 对象的 Properties（避免干扰 obexd 状态机）

#### Scenario: 保持结束后输出 JSON
- **WHEN** 60 秒保持时间结束后脚本退出
- **THEN** 脚本 SHALL 输出 {"status": "complete"} 到 stdout
- **AND** 此时手机端应已完成传输

### Requirement: 错误处理
The system SHALL handle all OBEX transfer errors with appropriate error messages and task status updates.

#### Scenario: 本机 MAC 获取失败
- **WHEN** 系统无法获取本机蓝牙适配器 MAC 地址
- **THEN** 系统 SHALL 设置任务状态为 "error"
- **AND** 系统 SHALL 返回错误信息 "无法获取本机蓝牙适配器地址"

#### Scenario: CreateSession 失败（设备不支持 OBEX）
- **WHEN** D-Bus CreateSession 调用返回错误（设备不支持或拒绝连接）
- **THEN** 系统 SHALL 设置任务状态为 "error"
- **AND** 系统 SHALL 返回错误信息 "该设备不支持蓝牙文件传输（OBEX）。"

#### Scenario: CreateSession 超时
- **WHEN** D-Bus CreateSession 调用超时
- **THEN** 系统 SHALL 设置任务状态为 "error"
- **AND** 系统 SHALL 返回错误信息 "无法与设备建立蓝牙 OBEX 会话，请确保设备支持蓝牙文件接收。"

#### Scenario: python3 或 dbus 模块不可用
- **WHEN** 系统检测到 python3 或 dbus 模块不可用
- **THEN** 系统 SHALL 设置任务状态为 "error"
- **AND** 系统 SHALL 返回错误信息 "蓝牙文件传输失败: <具体错误>"

#### Scenario: SendFile 成功
- **WHEN** Python 脚本 SendFile 调用返回成功（无异常）
- **THEN** 系统 SHALL 设置任务状态为 "done"
- **AND** 系统 SHALL 设置进度为 100%

#### Scenario: SendFile 失败
- **WHEN** Python 脚本 SendFile 调用抛出异常
- **THEN** 系统 SHALL 设置任务状态为 "error"
- **AND** 系统 SHALL 返回包含具体错误信息的消息

## MODIFIED Requirements

### Requirement: Send file to paired Bluetooth device
The system SHALL use a Python D-Bus script instead of obexctl for Bluetooth file sending, with proper Source/Target parameters and extended timeout.

#### Scenario: 改用 Python D-Bus 脚本发送
- **WHEN** 底层发送实现从 obexctl 交互式命令改为 Python D-Bus 脚本（scripts/obex-send.py）
- **THEN** 在 CreateSession 时传入 Source（本机蓝牙 MAC 地址）和 Target（'opp'）参数
- **AND** 通过保持 D-Bus 连接存活确保 obexd 不会取消 session
- **AND** Java 调用超时改为 150 秒（原 30 秒超时不足）
