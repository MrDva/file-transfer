## Purpose

让蓝牙传输通道在不同操作系统上都能协商出合适的实现方式：Linux 继续走 BlueZ + D-Bus OBEX 路径，Windows 通过 JNA 调用 Win32 蓝牙 API 提供适配器检测、已配对设备枚举和 OBEX 文件推送，macOS 给出明确的"暂不支持"提示，所有平台都不影响 Web 核心功能。

## ADDED Requirements

### Requirement: 平台感知适配器抽象层

系统 SHALL 提供一个 SPI 抽象层，根据运行时 `os.name` 注入对应的蓝牙适配器实现（Linux / Windows / macOS），并 SHALL 对外暴露统一的 `isAdapterAvailable` / `getPairedDevices` / `sendFile` 行为契约。

#### Scenario: Linux 平台注入 BlueZ 实现
- **WHEN** 应用运行在 Linux 主机（`os.name` 包含 `linux` / `nix` / `nux`）
- **THEN** 系统 SHALL 注入 Linux BlueZ 实现，复用现有的 `bluetoothctl` / `obexctl` / `scripts/obex-send.py` 路径
- **THEN** Linux 上的现有行为 SHALL 与本变更之前完全一致（API 契约、TransferTask 生命周期、错误消息不变）

#### Scenario: Windows 平台注入 JNA 实现
- **WHEN** 应用运行在 Windows 主机（`os.name` 包含 `win`）
- **THEN** 系统 SHALL 注入 Windows 实现，通过 JNA 调用 `bluetoothapis.dll` 检测蓝牙适配器、枚举已配对设备，并通过 Win32 Shell API `BluetoothSendFile` 推送文件给已配对设备

#### Scenario: macOS 平台注入降级实现
- **WHEN** 应用运行在 macOS 主机（`os.name` 包含 `mac` / `darwin`）
- **THEN** 系统 SHALL 注入 macOS 降级实现：适配器检测可通过 `system_profiler SPBluetoothDataType` 完成（`isAdapterAvailable` 返回 true 或 false，取决于系统是否有可用适配器）
- **THEN** 系统 SHALL 在调用 `getPairedDevices` 或 `sendFile` 时返回明确的"暂不支持"错误

### Requirement: 蓝牙适配器可用性探测

系统 SHALL 在应用启动时探测当前平台的蓝牙适配器可用性，并将结果以 `bluetoothctlAvailable` / `adapterAvailable` 语义模型暴露给前端和服务层；探测失败 SHALL NOT 抛出未捕获异常。

#### Scenario: Linux 主机未安装 bluetoothctl
- **WHEN** Linux 主机上没有 `bluetoothctl` 二进制
- **THEN** `isAdapterAvailable` SHALL 返回 false
- **THEN** `isBluetoothctlAvailable` SHALL 返回 false
- **THEN** `/bluetooth` 页面 SHALL 显示"未检测到 bluetoothctl 工具，请确保已安装 BlueZ 蓝牙协议栈"提示（保留现有 Linux 文案）

#### Scenario: Linux 主机已安装 bluetoothctl 但适配器关闭
- **WHEN** Linux 主机上有 `bluetoothctl` 但蓝牙适配器当前未开启
- **THEN** `isBluetoothctlAvailable` SHALL 返回 true
- **THEN** `isAdapterAvailable` SHALL 返回 false
- **THEN** `/bluetooth` 页面 SHALL 显示"未检测到蓝牙适配器，请确保蓝牙已开启"提示

#### Scenario: Windows 主机无蓝牙适配器
- **WHEN** Windows 主机没有可识别的蓝牙适配器（`BluetoothFindFirstRadio` 返回 null 或抛错）
- **THEN** `isAdapterAvailable` SHALL 返回 false
- **THEN** `/bluetooth` 页面 SHALL 显示"未检测到 Windows 蓝牙适配器"提示，并 SHALL NOT 调用 `BluetoothSendFile`

#### Scenario: Windows 主机有蓝牙适配器但无已配对设备
- **WHEN** Windows 主机有蓝牙适配器但 `BluetoothFindFirstDevice` 未枚举到任何已配对设备
- **THEN** `isAdapterAvailable` SHALL 返回 true
- **THEN** `getPairedDevices` SHALL 返回空列表（不是错误）

### Requirement: 已配对设备枚举

系统 SHALL 在 Linux 和 Windows 上枚举当前账号下已配对的蓝牙设备，并以统一的 `BluetoothDevice` 列表暴露。

#### Scenario: Windows 枚举已配对设备成功
- **WHEN** Windows 主机的蓝牙控制面板中存在已配对设备
- **THEN** `getPairedDevices` SHALL 通过 `BluetoothFindFirstDevice` / `BluetoothFindNextDevice` / `BluetoothGetDeviceInfo` 枚举设备
- **THEN** 每个返回的 `BluetoothDevice` SHALL 包含 `macAddress`（48 位 MAC 字符串）、`name`（设备友好名称，若 API 不可读则使用 "Bluetooth Device"）、`paired = true`

#### Scenario: Windows 枚举已配对设备失败
- **WHEN** JNA 调用 `BluetoothFindFirstDevice` 抛出异常（驱动缺失、权限不足等）
- **THEN** `getPairedDevices` SHALL 返回空列表（不是错误）
- **THEN** 系统 SHALL 记录 WARN 级别日志，不抛出未捕获异常

### Requirement: 已配对设备发送

系统 SHALL 支持向已配对设备推送 OBEX 文件，发送在后台线程执行，调用方通过 `TransferTask` 异步追踪状态。

#### Scenario: Windows 通过 BluetoothSendFile 推送成功
- **WHEN** 用户在 `/bluetooth` 页面选择文件并点击"发送"，目标 MAC 是已配对设备
- **THEN** 系统 SHALL 在后台线程调用 Win32 `BluetoothSendFile` API
- **THEN** 调用成功后 `TransferTask.status` SHALL 被设置为 `"done"`，`progress` 设置为 100
- **THEN** Windows 接收端 SHALL 弹出系统 Shell 接收对话框；用户接受后文件落地到 `${user.home}\.file-transfer\bluetooth-received`

#### Scenario: Windows 接收方拒绝
- **WHEN** Windows 接收方用户在 Shell 对话框中点击"拒绝"
- **THEN** `TransferTask.status` SHALL 被设置为 `"error"`
- **THEN** `TransferTask.errorMessage` SHALL 包含"接收方拒绝"或对应 Win32 错误码说明

#### Scenario: Windows 适配器不可用时禁止发送
- **WHEN** `isAdapterAvailable` 为 false 且用户尝试触发发送
- **THEN** 系统 SHALL 立即返回 `TransferTask.status = "error"`，`errorMessage` 包含"蓝牙适配器不可用"，不调用 `BluetoothSendFile`

#### Scenario: macOS 调用 sendFile
- **WHEN** 用户在 macOS 主机上尝试调用发送接口
- **THEN** 系统 SHALL 立即返回 `TransferTask.status = "error"`，`errorMessage` 包含"macOS 上蓝牙文件发送暂不支持"
- **THEN** 系统 SHALL NOT 抛出未捕获异常

### Requirement: macOS 优雅降级

系统 SHALL 在 macOS 上对所有不被支持的蓝牙操作返回明确的、可在前端展示的错误文案，并 SHALL NOT 隐藏底层"暂不支持"事实。

#### Scenario: macOS 列出设备
- **WHEN** macOS 主机调用 `getPairedDevices`
- **THEN** 系统 SHALL 返回空列表（macOS 没有公开 API 枚举已配对设备）
- **THEN** `/bluetooth` 页面 SHALL 显示"macOS 上设备枚举暂不支持"

#### Scenario: macOS 发送文件
- **WHEN** macOS 主机调用 `sendFile`
- **THEN** 系统 SHALL 返回"macOS 上蓝牙文件发送暂不支持"错误

