## Why

USB 导出文件到 vivo 等 Android MTP 设备时，如果用户指定的目标路径（如 `内部存储设备/abc`）与之前错误写入的同名文件发生冲突，`Files.isDirectory()` 在 MTP 上会返回 `false`，导致文件被直接写入到错误的位置（覆盖了目录名的文件），而用户期望的文件并没有出现在正确的目录中。实测验证表明，MTP/gvfs 在"同名目录+文件"冲突场景下，Java 路径解析会优先选择文件条目，导致 `isDirectory()` 判断不可靠。

用户反馈在 vivo 设备上导出会"显示成功但文件不存在"，而 iPhone (AFC) 导出正常。

## What Changes

- **修复 isDirectory() 不可靠问题**：目标路径始终视为目录路径，始终追加原文件名，移除 `Files.isDirectory()` 的判断依赖
- **新增路径合法性校验**：禁止 MTP 不支持的字符（`\ : ? * " < > |`），违反时返回明确错误提示
- **新增路径存在性检查**：目标目录不存在时，返回提示信息让用户确认是否创建，确认后自动创建目录再写入（通过 `createDirs` 参数）
- **新增路径误含文件名检测**：检测目标路径最后一段是否有文件扩展名（如 `.jpg`），若有则提示用户
- **新增一键复制路径功能（前端）**：USB 文件浏览器的每个目录项增加"复制路径"按钮，点击复制当前目录路径到剪贴板
- **修改导出 API 参数**：增加 `createDirs: boolean` 参数

## Capabilities

### Modified Capabilities
- `usb-file-transfer`: 修改导出功能的路径处理逻辑，增加路径校验、存在性检查和自动创建目录的能力

## Impact

- **后端**: `UsbDeviceService.exportFile()` 方法需要重构路径处理逻辑，新增路径校验方法
- **后端**: `UsbController.UsbApiController.exportFile()` 需要接受新参数 `createDirs`
- **前端**: `usb.html` 需要增加一键复制路径按钮、路径不存在时的确认对话框、路径校验提示
- **测试**: 需要更新导出测试用例以覆盖路径冲突、路径不存在、非法字符等场景
- **API**: Export API 新增 `createDirs` 参数（非破坏性，向后兼容）
