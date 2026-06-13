# Design: MTP 导出路径检测修复

## 问题分析

### 根因

`UsbDeviceService.exportFile()` 第 502-504 行使用 `Files.isDirectory(destPath)` 判断用户输入的路径是否为目录：
```java
if (Files.isDirectory(destPath)) {
    destPath = destPath.resolve(meta.getOriginalName()).normalize();
}
```

在 MTP/gvfs 上，如果用户指定的目录（如 `内部存储设备/abc`）之前因错误写入导致同时存在"目录 abc"和"文件 abc"两个条目，Java 路径解析会解析到文件版本的 abc。此时：
- `Files.isDirectory(destPath)` → `false`（因为解析到的是文件）
- `Files.exists(destPath)` → `true`（文件确实存在）
- 最终导致文件被写入到错误位置而不报错

### 实测验证结果

| 测试项 | 结果 |
|--------|------|
| 正常 MTP 目录 `Files.isDirectory()` | ✅ 可靠（`下载` 目录测试通过） |
| 冲突状态下 `Files.isDirectory()` | ❌ 返回 `false` |
| `Files.copy()` 到 MTP 目录 | ✅ 正常工作 |
| 含中文路径的 MTP 写入 | ✅ 正常工作 |
| `Files.createDirectories()` 在冲突路径 | ❌ 抛出 `FileAlreadyExistsException` |

## 修复方案

### 核心变更：移除 isDirectory() 依赖

**修改前**：
```java
destPath = mountPointPath.resolve(resolvedTarget).normalize();
// 如果目标路径是一个已存在的目录，则将文件名追加到路径后
if (Files.isDirectory(destPath)) {
    destPath = destPath.resolve(meta.getOriginalName()).normalize();
}
```

**修改后**：
```java
// 始终将 targetPath 视为目录路径，追加原文件名
Path destDir = mountPointPath.resolve(resolvedTarget).normalize();
Path destPath = destDir.resolve(meta.getOriginalName()).normalize();
```

### 新增功能设计

#### 1. 路径合法性校验 (`validateTargetPath`)

在 `UsbDeviceService` 中新增方法，校验 targetPath 各段：

```java
public static final Set<Character> MTP_INVALID_CHARS = Set.of('\\', ':', '?', '*', '"', '<', '>', '|');

/**
 * 校验目标路径是否合法
 * @return null 表示合法，非空字符串表示错误信息
 */
public String validateTargetPath(String targetPath) {
    if (targetPath == null || targetPath.trim().isEmpty()) {
        return "目标路径不能为空";
    }
    // 检查路径各段中的非法字符
    String[] segments = targetPath.split("/");
    for (String seg : segments) {
        if (seg.isEmpty()) continue;
        for (char c : MTP_INVALID_CHARS) {
            if (seg.indexOf(c) >= 0) {
                return "路径包含非法字符 '" + c + "'，MTP 设备不支持该字符";
            }
        }
        // 检查是否以 . 结尾或全是空格
        if (seg.endsWith(".") || seg.endsWith(" ")) {
            return "路径段不能以空格或点号结尾";
        }
    }
    // 检查最后一段是否看起来像文件名（含扩展名）
    String lastName = segments[segments.length - 1];
    if (lastName.contains(".") && !lastName.startsWith(".")) {
        return "目标路径的最后一段看起来像文件名（含扩展名 '" + 
               lastName.substring(lastName.lastIndexOf('.')) + "'），请输入目录路径";
    }
    return null; // 合法
}
```

#### 2. 路径存在性检查 + 创建目录

修改 `exportFile()` 逻辑：

```java
// 检查目标目录是否存在
Path destDir = mountPointPath.resolve(resolvedTarget).normalize();
if (!Files.exists(destDir)) {
    // 目录不存在，检查是否有 createDirs 权限
    // ...返回专门的状态码让前端处理
}
```

**API 协议**：新增两个 API 响应码

| 场景 | HTTP 状态码 | body |
|------|------------|------|
| 路径包含非法字符 | 400 | `{ success: false, code: "INVALID_PATH", message: "..." }` |
| 目标目录不存在 | 400 | `{ success: false, code: "DIR_NOT_FOUND", path: "...", message: "..." }` |

**createDirs 参数**：用户确认后，前端重新调用 export API，带上 `createDirs: true`

#### 3. 创建目录处理

当 `createDirs = true` 时：
```java
if (createDirs) {
    try {
        Files.createDirectories(destDir);
        log.info("已创建目标目录: {}", destDir);
    } catch (IOException e) {
        return new ExportResult(false, "无法创建目标目录: " + e.getMessage());
    }
}
```

注意：`createDirectories` 在 MTP 上若某段路径已存在（作为文件而非目录）会抛出 `FileAlreadyExistsException`；此时返回具体错误提示用户手动处理。

#### 4. 一键复制路径（前端）

在 `usb.html` 的 USB 文件浏览器中，每个目录项右侧增加一个小按钮：

```html
<button class="copy-path-btn" data-path="当前目录路径">
  📋
</button>
```

点击后调用 `navigator.clipboard.writeText(path)` 复制路径到剪贴板，并短暂显示"已复制"提示。

## 变更文件清单

| 文件 | 变更类型 | 说明 |
|------|---------|------|
| `src/main/java/com/filetransfer/service/UsbDeviceService.java` | 修改 | 重构 `exportFile()` 路径处理逻辑，新增 `validateTargetPath()` 方法 |
| `src/main/java/com/filetransfer/controller/UsbController.java` | 修改 | `exportFile()` API 增加 `createDirs` 参数 |
| `src/main/resources/templates/usb.html` | 修改 | 增加一键复制路径按钮、路径不存在确认对话框、路径校验提示 |
| `openspec/specs/usb-file-transfer/spec.md` | 修改 | 增加新需求的场景描述（delta） |

## 边界情况

1. **路径包含尾部空格**：MTP 允许创建但可能导致问题 → 提示用户去除
2. **路径以 `/` 开头或结尾**：代码内部已处理（`startsWith("/") ? substring(1) : targetPath`）
3. **路径为空字符串**：视为根目录，使用原文件名
4. **中文字符路径**：MTP 正常支持，无需特殊处理
5. **路径包含当前/父目录引用**：如 `./abc` 或 `../abc`，`normalize()` 会正确解析
6. **路径各段存在混合目录/文件冲突**：`createDirectories` 会失败，需返回明确错误

## 回退策略

如果修复引入新问题，可以回退到 `destPath` 直接构建（不追加文件名）+ 通过遍历父目录检测目录的传统方式。但当前方案（始终追加文件名）与 iPhone (AFC) 的现有行为一致（已在 `spec.md` 第 53-55 行声明目标路径为目录时自动追加文件名），本质上只是将 "检测目录 → 追加" 改为 "始终追加"，行为一致且更可靠。
