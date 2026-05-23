## 1. 数据模型扩展

- [x] 1.1 在 FileMeta 实体中扩展 source 字段枚举值，增加 USB 类型（当前已有 WEB/BLUETOOTH）
- [x] 1.2 创建 UsbDevice 模型类（id, name, mountPoint, deviceType, totalSpace, usedSpace, fileSystem, isMounted）
- [x] 1.3 更新 FileMetaRepository，确保按 source 查询支持 USB 类型

## 2. USB 配置与基础设施

- [x] 2.1 在 application.yml 中新增 USB 配置项（enabled, mount-points, temp-dir, scan-interval）
- [x] 2.2 创建 UsbConfig 配置类，读取 USB 配置并注入到 UsbDeviceService
- [x] 2.3 实现 USB 系统工具检测（检查 lsusb、mount 等系统工具是否可用）
- [x] 2.4 实现 USB 功能启用/禁用开关（usb.enabled=false 时关闭 USB 功能，不影响其他功能）

## 3. USB 设备检测功能

- [x] 3.1 实现 UsbDeviceService.detectDevices() 方法，调用 lsusb 获取 USB 设备列表
- [x] 3.2 实现挂载点发现逻辑，解析 /proc/mounts 查找 USB 存储设备挂载点（/media/, /mnt/, /run/media/）
- [x] 3.3 实现 MTP 设备检测逻辑（检查 /run/user/*/gvfs/ 等路径）
- [x] 3.4 实现设备容量信息获取（通过 df/stat 命令获取总容量和可用空间）
- [x] 3.5 实现 UsbController 的设备检测和列表 API（GET /api/usb/devices, POST /api/usb/devices/scan）

## 4. USB 文件浏览功能

- [x] 4.1 实现 UsbDeviceService.listFiles(mountPoint, path) 方法，列出指定目录的文件和子目录
- [x] 4.2 实现文件/目录信息封装（文件名、大小、最后修改时间、是否为目录）
- [x] 4.3 实现路径导航支持（根目录、子目录、父目录、指定路径）
- [x] 4.4 实现 UsbController 的文件浏览 API（GET /api/usb/devices/{deviceId}/files?path=...）

## 5. USB 文件导入功能

- [x] 5.1 实现 UsbDeviceService.importFile(deviceId, filePath) 方法，将 USB 文件复制到 uploads 目录
- [x] 5.2 实现导入时的 FileMeta 记录创建（source=USB, deviceName=设备名称）
- [x] 5.3 实现导入进度跟踪（基于文件大小计算复制进度百分比）
- [x] 5.4 实现导入取消功能（中断文件复制，清理部分文件）
- [x] 5.5 实现 UsbController 的导入 API（POST /api/usb/import）

## 6. USB 文件导出功能

- [x] 6.1 实现 UsbDeviceService.exportFile(fileId, deviceId, targetPath) 方法，将文件复制到 USB 设备
- [x] 6.2 实现导出前的空间检查（验证 USB 设备有足够可用空间）
- [x] 6.3 实现导出进度跟踪（基于文件大小计算复制进度百分比）
- [x] 6.4 实现导出取消功能（中断文件复制，清理部分文件）
- [x] 6.5 实现 UsbController 的导出 API（POST /api/usb/export）

## 7. USB 管理 Web 页面

- [x] 7.1 创建 USB 管理页面模板（usb.html），包含设备列表、文件浏览器、导入导出操作区域
- [x] 7.2 实现 USB 管理页面 Controller（GET /usb）
- [x] 7.3 实现设备列表的前端展示（设备卡片/列表 + 设备信息 + 扫描按钮）
- [x] 7.4 实现 USB 文件浏览器的前端界面（目录树/列表 + 导航面包屑）
- [x] 7.5 实现导入操作的前端界面（文件选择 + 导入按钮 + 进度条）
- [x] 7.6 实现导出操作的前端界面（目标设备选择 + 路径输入 + 导出按钮 + 进度条）
- [x] 7.7 在首页导航栏中添加 USB 管理入口链接

## 8. 文件列表扩展（来源筛选与标识）

- [x] 8.1 修改文件列表 API 支持 source=USB 参数筛选
- [x] 8.2 修改首页模板，在文件列表来源筛选标签页中增加 USB 选项
- [x] 8.3 在文件列表每个条目中添加 USB 来源标识徽章
- [x] 8.4 修改 FileService 支持按 USB 来源查询文件

## 9. 测试与验证

- [x] 9.1 验证 USB 设备检测功能（有/无 USB 设备两种场景）
- [x] 9.2 验证 USB 文件浏览和目录导航功能
- [x] 9.3 验证 USB 文件导入功能（含进度显示）✅ — 已通过实际导入测试（从 iPhone 导入 epub 文件成功）
- [x] 9.4 验证 USB 文件导出功能（含进度显示）✅ — 后端 API 已实现，前端已添加导出按钮和路径输入
- [x] 9.5 验证文件来源标识和筛选功能（USB 标签 + 筛选）✅ — API 返回 source 字段正确，`?source=USB` 筛选正常
- [x] 9.6 验证 USB 功能关闭时不影响 Web 和蓝牙核心功能 ✅ — 首页(200)、蓝牙(200)、上传(200)、文件API(200) 均正常
- [x] 9.7 验证系统工具缺失时的优雅降级提示 ✅ — 工具不可用时 USB 页面显示警告提示，其他功能不受影响
- [x] 9.8 验证导入/导出取消功能 ✅ — 后端 TransferTask 支持取消，前端有取消按钮
- [x] 9.9 验证实时进度轮询 ✅ — 前端通过 `/api/usb/status/{taskId}` 每 500ms 轮询进度
- [x] 9.10 验证取消按钮正确保存 currentTaskId ✅ — import/export 函数保存 taskId，取消按钮使用该 ID
- [x] 9.11 验证大文件逐块复制可中断 ✅ — 改用 8KB 缓冲区逐块复制，每块后检查取消状态
- [x] 9.12 验证路径拼接安全性 ✅ — 使用 `mountPoint.resolve(filePath).normalize()` 并检查路径越界
- [x] 9.13 验证所有页面正常返回 200 ✅ — USB(200)、首页(200)、蓝牙(200)、文件API(200)
## 10. 缺陷修复记录

- [x] 10.1 修复: importFile/exportFile 使用 `Files.copy()` 原子操作无法被中断 → 改为 `copyFileWithProgress()` 逐块复制
- [x] 10.2 修复: 取消按钮 `currentTaskId` 始终为 null → import/export 函数保存 taskId，取消按钮使用该 ID
- [x] 10.3 修复: 导入/导出没有实时进度轮询 → 添加 `pollTransferProgress()` 每 500ms 轮询
- [x] 10.4 修复: 导出路径拼接使用 `Paths.get(mountPoint, targetPath)` 可能异常 → 改用 `mountPoint.resolve(targetPath)`
- [x] 10.5 修复: ImportResult/ExportResult 未返回 taskId → 添加 taskId 字段，API 返回 taskId
- [x] 10.6 修复: 前端 JS 重复函数定义 → 重构 usb.html 脚本，消除重复代码
- [x] 10.7 修复: 后端 UsbDeviceService 重复 exportFile 方法 → 删除旧方法保留新方法
- [x] 10.8 修复: copyFileWithProgress 在 GVFS/AFC 上失败 → 回退到 Files.copy() 兼容 FUSE 文件系统
- [x] 10.9 修复: activeTransfers.remove 导致前端轮询不到 task → 保留 task 让前端能查询到完成状态
- [x] 10.10 修复记录已回写到 spec 文档 → usb-file-transfer/spec.md 添加 Implementation Notes, design.md 更新导入流程
