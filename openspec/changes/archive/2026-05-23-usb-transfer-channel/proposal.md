## Why

当前文件传输应用已支持 HTTP Web 和蓝牙两种传输通道，但在实际使用场景中，USB 连线传输是一种更高速、更稳定的文件交换方式。当设备通过 USB 数据线连接到同一台电脑时（如 Android 手机通过 USB 调试模式连接、USB 存储设备挂载），用户可以直接通过 USB 通道传输文件，速度远快于蓝牙且无需网络环境。增加 USB 连线传输通道，让用户在有线连接场景下也能便捷地传输文件，进一步扩展应用的使用场景。

## What Changes

- 新增 USB 设备检测与挂载点发现功能，自动识别通过 USB 连接的设备（Android MTP、USB 存储设备等）
- 新增 USB 文件浏览功能，在 Web 界面中浏览已连接 USB 设备上的文件目录
- 新增 USB 文件导入功能，将 USB 设备上的文件导入到应用的 uploads 存储目录
- 新增 USB 文件导出功能，将应用中的文件导出到 USB 设备
- 在 Web 界面中集成 USB 管理入口，展示已连接的 USB 设备列表和文件浏览界面
- USB 传输状态在 Web 界面中实时展示（进度、完成、失败）
- 新增 USB 配置项（挂载点、自动检测开关、文件操作临时目录）

## Capabilities

### New Capabilities
- `usb-device-detection`: USB 设备检测与挂载发现，自动识别通过 USB 连接的设备并获取挂载点
- `usb-file-browser`: USB 文件浏览，在 Web 界面中浏览已连接 USB 设备上的文件目录结构
- `usb-file-transfer`: USB 文件导入导出，支持从 USB 设备导入文件到应用，以及从应用导出文件到 USB 设备

### Modified Capabilities
- `file-management`: 扩展文件管理功能，支持按传输通道（Web/蓝牙/USB）筛选和标识，增加 USB 导入文件的来源标识

## Impact

- 新增 `UsbDeviceService` 核心服务类，管理 USB 设备检测、挂载点发现和文件操作
- 新增 `UsbController` REST API，提供 USB 设备列表、文件浏览、导入导出接口
- 新增 USB 配置项到 `application.yml`
- 新增 Web 页面：USB 设备管理、USB 文件浏览、USB 传输进度
- 修改 `FileMeta` 模型，扩展 `source` 字段枚举值增加 `USB` 类型
- 修改 `FileService` 支持按来源查询文件（已支持 WEB/BLUETOOTH，扩展 USB）
- 修改首页模板，在文件列表来源筛选标签页中增加 USB 选项
- 在 Linux 系统上依赖 `lsusb`、`mtp` 工具和 `/media`、`/mnt`、`/run/media` 等挂载点检测
- 在 Android 设备场景下依赖 `jmtpfs` 或 `simple-mtpfs` 工具挂载 MTP 设备
