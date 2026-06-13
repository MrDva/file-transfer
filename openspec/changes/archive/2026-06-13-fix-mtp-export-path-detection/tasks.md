# Tasks: MTP 导出路径检测修复

## Task 1: 重构 exportFile() 路径处理逻辑

**文件**: `src/main/java/com/filetransfer/service/UsbDeviceService.java`
**改动量**: ~25 行（修改 8 行，新增 15 行）

### 具体变更

1. **修改 isDirectory 判断逻辑**：移除 `Files.isDirectory(destPath)` 判断，改为始终追加文件名

   **修改前（~502 行）**：
   ```java
   destPath = mountPointPath.resolve(resolvedTarget).normalize();
   // 如果目标路径是一个已存在的目录，则将文件名追加到路径后
   if (Files.isDirectory(destPath)) {
       destPath = destPath.resolve(meta.getOriginalName()).normalize();
   }
   ```

   **修改后**：
   ```java
   Path destDir = mountPointPath.resolve(resolvedTarget).normalize();
   Path destPath = destDir.resolve(meta.getOriginalName()).normalize();
   ```

2. **新增路径存在性检查**（在 createDirectories 之前）

   ```java
   // 检查目标目录是否存在
   if (!Files.exists(destDir)) {
       if (createDirs) {
           try {
               Files.createDirectories(destDir);
           } catch (IOException e) {
               return new ExportResult(false, "无法创建目标目录: " + e.getMessage(), "DIR_CREATE_FAIL", null);
           }
       } else {
           return new ExportResult(false, "目标目录不存在: " + resolvedTarget, "DIR_NOT_FOUND", destDir.toString());
       }
   }
   ```

3. **修改 `exportFile()` 方法签名**：增加 `boolean createDirs` 参数

4. **扩展 ExportResult**：增加 `code` 和 `path` 字段用于区分不同错误类型（可使用 Map 或新增字段）

### 验收标准
- [x] 用户输入已有目录路径，文件正确写入该目录下
- [x] 用户输入不存在的目录路径且 `createDirs=false`，返回 `DIR_NOT_FOUND` 错误码
- [x] 用户输入不存在的目录路径且 `createDirs=true`，自动创建目录并写入文件
- [x] iPhone (AFC) 导出功能不受影响

---

## Task 2: 新增 validateTargetPath() 方法

**文件**: `src/main/java/com/filetransfer/service/UsbDeviceService.java`
**改动量**: ~40 行

### 具体变更

1. 在类中定义非法字符常量：
   ```java
   public static final Set<Character> MTP_INVALID_CHARS = Set.of('\\', ':', '?', '*', '"', '<', '>', '|');
   ```

2. 新增 `validateTargetPath(String targetPath)` 方法，返回 `String`（null=合法，非空=错误信息）：
   - 检查空路径
   - 检查各段中是否含 `MTP_INVALID_CHARS`
   - 检查各段是否以 `.` 或空格结尾
   - 检查最后一段是否有文件扩展名
   - 返回 `null` 表示合法

3. 在 `exportFile()` 开头调用 `validateTargetPath()`，失败时返回错误（带 `INVALID_PATH` 错误码）

### 验收标准
- [x] 路径 `abc/def` → 合法（返回 null）
- [x] 路径 `abc/def:` → 返回非法字符提示
- [x] 路径 `abc/def.jpg` → 返回文件名提示
- [x] 路径空字符串 → 视为合法（根目录）

---

## Task 3: 修改 export API 支持 createDirs 参数

**文件**: `src/main/java/com/filetransfer/controller/UsbController.java`
**改动量**: ~15 行

### 具体变更

1. 修改 `UsbApiController.exportFile()`：
   - 从 request body 中提取 `createDirs` 参数（boolean，默认 false）
   - 传递到 `usbDeviceService.exportFile(fileId, deviceId, targetPath, createDirs)`
   - 当后端返回 `code` 字段时，在 response 中带上 code 和 path

### 验收标准
- [x] 导出请求不带 `createDirs` 参数，默认 false，行为不变
- [x] 导出请求带 `createDirs: true`，后端正确处理
- [x] 后端返回 `DIR_NOT_FOUND` 时，前端能获取到 `path` 字段
- [x] 后端返回 `INVALID_PATH` 时，前端能获取到错误信息

---

## Task 4: 前端 USB 页面交互增强

**文件**: `src/main/resources/templates/usb.html`
**改动量**: ~80 行

### 具体变更

1. **一键复制路径按钮**：
   - 在 USB 文件浏览器的每个目录项右侧加 📋 按钮
   - 点击调用 `navigator.clipboard.writeText(path)`
   - 显示短暂 "已复制" toast

2. **路径不存在确认对话框**：
   - 监听 `DIR_NOT_FOUND` 错误码
   - 弹出对话框："目录 'xxx' 不存在，是否创建？"
   - 用户确认 → 携带 `createDirs: true` 重新调用 export API
   - 用户取消 → 关闭对话框

3. **路径校验前端提示**：
   - 在 targetPath 输入框下方显示实时校验提示
   - 非法字符：红色提示
   - 检测到文件名：黄色警告

### 验收标准
- [x] 点击 📋 按钮复制路径到剪贴板
- [x] 目录不存在时弹出确认对话框
- [x] 用户确认后自动创建目录并完成导出
- [x] 非法字符输入时有明确提示

---

## Task 5: 更新 usb-file-transfer delta spec

**文件**: `openspec/changes/fix-mtp-export-path-detection/specs/usb-file-transfer/spec.md`
**状态**: 已完成

此 task 已创建完成（delta spec artifacts）。
