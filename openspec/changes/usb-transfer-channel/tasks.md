## 1. 数据模型扩展

- [ ] 1.1 在 FileMeta 实体中扩展 source 字段枚举值，增加 USB 类型（当前已有 WEB/BLUETOOTH）
- [ ] 1.2 创建 UsbDevice 模型类（id, name, mountPoint, deviceType, totalSpace, usedSpace, fileSystem, isMounted）
- [ ] 1.3 更新 FileMetaRepository，确保按 source 查询支持 USB 类型

## 2. USB 配置与基础设施

- [ ] 2.1 在 application.yml 中新增 USB 配置项（enabled, mount-points, temp-dir, scan-interval）
- [ ] 2.2 创建 UsbConfig 配置类，读取 USB 配置并注入到 UsbDeviceService
- [ ] 2.3 实现 USB 系统工具检测（检查 lsusb、mount 等系统工具是否可用）
- [ ] 2.4 实现 USB 功能启用/禁用开关（usb.enabled=false 时关闭 USB 功能，不影响其他功能）

## 3. USB 设备检测功能

- [ ] 3.1 实现 UsbDeviceService.detectDevices() 方法，调用 lsusb 获取 USB 设备列表
- [ ] 3.2 实现挂载点发现逻辑，解析 /proc/mounts 查找 USB 存储设备挂载点（/media/, /mnt/, /run/media/）
- [ ] 3.3 实现 MTP 设备检测逻辑（检查 /run/user/*/gvfs/ 等路径）
- [ ] 3.4 实现设备容量信息获取（通过 df/stat 命令获取总容量和可用空间）
- [ ] 3.5 实现 UsbController 的设备检测和列表 API（GET /api/usb/devices, POST /api/usb/devices/scan）

## 4. USB 文件浏览功能

- [ ] 4.1 实现 UsbDeviceService.listFiles(mountPoint, path) 方法，列出指定目录的文件和子目录
- [ ] 4.2 实现文件/目录信息封装（文件名、大小、最后修改时间、是否为目录）
- [ ] 4.3 实现路径导航支持（根目录、子目录、父目录、指定路径）
- [ ] 4.4 实现 UsbController 的文件浏览 API（GET /api/usb/devices/{deviceId}/files?path=...）

## 5. USB 文件导入功能

- [ ] 5.1 实现 UsbDeviceService.importFile(deviceId, filePath) 方法，将 USB 文件复制到 uploads 目录
- [ ] 5.2 实现导入时的 FileMeta 记录创建（source=USB, deviceName=设备名称）
- [ ] 5.3 实现导入进度跟踪（基于文件大小计算复制进度百分比）
- [ ] 5.4 实现导入取消功能（中断文件复制，清理部分文件）
- [ ] 5.5 实现 UsbController 的导入 API（POST /api/usb/import）

## 6. USB 文件导出功能

- [ ] 6.1 实现 UsbDeviceService.exportFile(fileId, deviceId, targetPath) 方法，将文件复制到 USB 设备
- [ ] 6.2 实现导出前的空间检查（验证 USB 设备有足够可用空间）
- [ ] 6.3 实现导出进度跟踪（基于文件大小计算复制进度百分比）
- [ ] 6.4 实现导出取消功能（中断文件复制，清理部分文件）
- [ ] 6.5 实现 UsbController 的导出 API（POST /api/usb/export）

## 7. USB 管理 Web 页面

- [ ] 7.1 创建 USB 管理页面模板（usb.html），包含设备列表、文件浏览器、导入导出操作区域
- [ ] 7.2 实现 USB 管理页面 Controller（GET /usb）
- [ ] 7.3 实现设备列表的前端展示（设备卡片/列表 + 设备信息 + 扫描按钮）
- [ ] 7.4 实现 USB 文件浏览器的前端界面（目录树/列表 + 导航面包屑）
- [ ] 7.5 实现导入操作的前端界面（文件选择 + 导入按钮 + 进度条）
- [ ] 7.6 实现导出操作的前端界面（目标设备选择 + 路径输入 + 导出按钮 + 进度条）
- [ ] 7.7 在首页导航栏中添加 USB 管理入口链接

## 8. 文件列表扩展（来源筛选与标识）

- [ ] 8.1 修改文件列表 API 支持 source=USB 参数筛选
- [ ] 8.2 修改首页模板，在文件列表来源筛选标签页中增加 USB 选项
- [ ] 8.3 在文件列表每个条目中添加 USB 来源标识徽章
- [ ] 8.4 修改 FileService 支持按 USB 来源查询文件

## 9. 测试与验证

- [ ] 9.1 验证 USB 设备检测功能（有/无 USB 设备两种场景）
- [ ] 9.2 验证 USB 文件浏览和目录导航功能
- [ ] 9.3 验证 USB 文件导入功能（含进度显示）
- [ ] 9.4 验证 USB 文件导出功能（含进度显示）
- [ ] 9.5 验证文件来源标识和筛选功能（USB 标签 + 筛选）
- [ ] 9.6 验证 USB 功能关闭时（usb.enabled=false）不影响 Web 和蓝牙核心功能
- [ ] 9.7 验证系统工具缺失时的优雅降级提示
- [ ] 9.8 验证导入/导出取消功能
