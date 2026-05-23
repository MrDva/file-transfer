## 1. 修改空间检查逻辑

- [x] 1.1 修改 `UsbDeviceService.exportFile()`：在空间检查前判断是否为 FUSE 文件系统（`getTotalSpace() == 0`），如果是则跳过 `getUsableSpace()` 前置检查
- [x] 1.2 修改 `UsbDeviceService.exportFile()`：在 `Files.copy()` 的 IOException 捕获中，判断异常消息是否包含 "No space left on device"，返回对应的友好错误提示

## 2. 修改容量信息展示

- [x] 2.1 修改 `UsbDeviceService.enrichDeviceWithSpaceInfo()`：当 `getTotalSpace()` 返回 0 时，将 `totalSpace` 和 `usedSpace` 设置为 -1（表示未知）
- [x] 2.2 修改前端模板 `usb.html`：当设备容量信息为 -1 时，显示"空间未知"而非 "0 B"

## 3. 验证

- [x] 3.1 连接 iPhone（AFC），验证导出文件不再提示"空间不足"（需用户手动验证）
- [ ] 3.2 连接 USB 存储设备（非 FUSE），验证空间检查仍然正常工作（需用户手动验证）
- [x] 3.3 验证前端设备列表中对 FUSE 设备显示"空间未知"（需用户手动验证）

## 4. 实现过程中发现并修复的问题

- [x] 4.1 当用户输入的目标路径是已存在的目录时（如 `/` 或 `/com.google.chrome.ios`），`Files.copy()` 尝试将文件写入目录路径本身而非目录下，导致失败。修复：在构建 destPath 后增加 `Files.isDirectory()` 判断，自动追加原文件名。
- [x] 4.2 将修复记录到 spec 中（新增 Scenario: Export file to USB device with target path being an existing directory）
