## Why

当前文件传输应用仅支持通过 HTTP Web 页面进行局域网文件传输，但在实际使用场景中，许多设备（如手机、平板、笔记本电脑）都支持蓝牙功能。蓝牙传输无需 Wi-Fi 网络环境，在无网络或网络不稳定的场景下（如户外、会议室、临时聚会）仍可进行文件交换。增加蓝牙传输通道，让用户在同一设备上既能通过 Web 上传/下载，也能通过蓝牙接收和发送文件，扩展应用的使用场景。

## What Changes

- 新增蓝牙传输通道，支持通过蓝牙发现附近设备并发送文件
- 新增蓝牙接收服务，自动接收来自其他蓝牙设备的文件并存入系统
- 在 Web 界面中集成蓝牙文件管理入口，查看通过蓝牙接收的文件
- 支持从 Web 界面选择文件并通过蓝牙发送到附近设备
- 蓝牙传输状态在 Web 界面中实时展示（进度、完成、失败）
- 新增蓝牙配置项（蓝牙名称、接收目录、自动接收开关）

## Capabilities

### New Capabilities
- `bluetooth-discovery`: 蓝牙设备发现与配对，扫描附近蓝牙设备并建立连接
- `bluetooth-send`: 通过蓝牙向已配对设备发送文件，支持进度跟踪
- `bluetooth-receive`: 蓝牙文件接收服务，自动接收并存储传入的文件
- `bluetooth-management`: 蓝牙文件管理，在 Web 界面中查看/下载/删除通过蓝牙接收的文件

### Modified Capabilities
- `file-upload`: 扩展上传来源标识，区分 Web 上传和蓝牙接收的文件
- `file-management`: 扩展文件列表，支持按传输通道（Web/蓝牙）筛选和标识

## Impact

- 新增 Java 蓝牙库依赖（bluecove 或直接使用 Linux BlueZ D-Bus API）
- 新增 `BluetoothService` 核心服务类，管理蓝牙适配器、设备发现、连接和传输
- 新增 `BluetoothController` REST API，提供蓝牙设备扫描、发送、状态查询接口
- 新增蓝牙接收后台线程/服务，持续监听传入文件
- 新增蓝牙配置项到 `application.yml`
- 新增 Web 页面：蓝牙设备列表、蓝牙发送、蓝牙接收文件管理
- 修改 `FileMeta` 模型，增加 `source` 字段标识传输通道（WEB/BLUETOOTH）
- 修改 `FileService` 支持按来源查询文件
- 蓝牙功能在 Linux 系统上依赖 BlueZ 协议栈，需确保系统已安装蓝牙支持
