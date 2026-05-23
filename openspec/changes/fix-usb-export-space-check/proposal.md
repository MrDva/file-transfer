## Why

当用户通过 USB 连接 iPhone（AFC 协议）并尝试将文件导出到 iPhone 时，系统始终提示"USB 设备空间不足"，即使 iPhone 上还有充足空间。这是因为 GVFS/AFC 是 FUSE 文件系统，`java.io.File.getUsableSpace()` 底层依赖的 `statvfs()` 系统调用在 FUSE 上不可靠，始终返回 0，导致空间检查永远失败。

## What Changes

- 修改 `UsbDeviceService.exportFile()` 中的空间检查逻辑，对 FUSE 文件系统（GVFS/AFC/MTP）跳过 `getUsableSpace()` 空间检查，改为在复制失败时通过 IOException 捕获实际的空间不足错误
- 修改 `UsbDeviceService.enrichDeviceWithSpaceInfo()` 中的容量获取逻辑，对 FUSE 文件系统标记容量信息为"未知"，避免前端展示错误的 0 容量
- 更新 `usb-file-transfer` spec，增加对 FUSE 文件系统空间检查不可靠的处理场景

## Capabilities

### New Capabilities
- (无新能力)

### Modified Capabilities
- `usb-file-transfer`: 修改"导出文件到 USB 设备"的空间检查行为，对 FUSE 文件系统（GVFS/AFC/MTP）不再依赖 `getUsableSpace()` 进行前置检查，改为在复制失败时通过异常判断空间不足

## Impact

- `UsbDeviceService.java` — 修改 `exportFile()` 和 `enrichDeviceWithSpaceInfo()` 方法
- `openspec/changes/archive/2026-05-23-usb-transfer-channel/specs/usb-file-transfer/spec.md` — 更新空间不足场景的描述
