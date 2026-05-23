## Context

当前 `UsbDeviceService.exportFile()` 在导出文件到 USB 设备前，使用 `java.io.File.getUsableSpace()` 检查目标设备可用空间。但 GVFS/AFC（iPhone）、MTP（Android）等 FUSE 文件系统未实现 `statvfs()` 系统调用，导致 `getUsableSpace()` 始终返回 0，使得任何文件导出都触发"USB 设备空间不足"的错误。

实际验证结果：
- `stat -f` 命令在 AFC 挂载点上返回"输入/输出错误"
- Java `File.getUsableSpace()` 在 AFC 挂载点上返回 0
- 系统根目录（ext4）正常工作，返回正确值

## Goals / Non-Goals

**Goals:**
- 修复 FUSE 文件系统（GVFS/AFC/MTP）上导出文件时因空间检查误报而失败的问题
- 对非 FUSE 文件系统（如直接挂载的 USB 存储设备）保留原有的空间检查逻辑
- 前端展示的 USB 设备容量信息对 FUSE 设备标记为"未知"而非显示错误的 0

**Non-Goals:**
- 不改变非 FUSE 文件系统的空间检查行为
- 不实现通过其他方式获取 FUSE 文件系统真实空间信息（如调用 iOS 的 AFC 扩展命令）
- 不修改导入（import）逻辑（导入是复制到服务器本地 ext4 文件系统，不受此问题影响）

## Decisions

### 1. 空间检查策略：按文件系统类型区分处理

| 决策 | 选择 | 理由 |
|------|------|------|
| FUSE 文件系统 | 跳过 `getUsableSpace()` 前置检查，依赖 `Files.copy()` 失败时的 IOException | `getUsableSpace()` 对 FUSE 始终返回 0，前置检查无意义 |
| 非 FUSE 文件系统 | 保留原有 `getUsableSpace()` 前置检查 | 对 ext4/vfat/ntfs 等真实文件系统，空间检查有效且能提前给出友好提示 |

**判断依据**：通过 `java.io.File` 的 `getTotalSpace()` 返回值是否为 0 来判断是否为 FUSE 文件系统。如果 `getTotalSpace() == 0`，说明 `statvfs` 不可用，跳过空间检查。

### 2. 容量信息展示：FUSE 设备标记为"未知"

修改 `enrichDeviceWithSpaceInfo()` 方法，当 `getTotalSpace()` 返回 0 时，将 `totalSpace` 和 `usedSpace` 设置为 -1（表示未知），前端据此显示"空间未知"而非"0 B"。

### 3. 错误处理：区分"空间不足"和"其他写入错误"

当 `Files.copy()` 抛出 IOException 时，通过异常消息判断是否为空间不足（如 `No space left on device`），返回对应的友好错误提示。

## Risks / Trade-offs

| 风险 | 缓解措施 |
|------|----------|
| 跳过空间检查后，用户可能在空间不足时导出大文件，复制到一半才失败 | 这是 FUSE 文件系统的固有限制，无法避免。`Files.copy()` 失败时会抛出 IOException，仍能捕获并提示用户 |
| `getTotalSpace() == 0` 的判断方式可能误判某些特殊情况 | 对于正常文件系统，`getTotalSpace()` 不可能返回 0（最小也是块大小）。此判断方式安全可靠 |
| 某些非 FUSE 但空间极小的设备也可能 `getTotalSpace() == 0` | 不存在这种情况，任何真实文件系统都有正数的总空间 |
