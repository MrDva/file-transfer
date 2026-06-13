---
comet_change: fix-mtp-export-path-detection
role: technical-design
canonical_spec: openspec
archived-with: 2026-06-13-fix-mtp-export-path-detection
status: final
---

# MTP 导出路径检测修复 — 技术设计

## 问题

### 根因

`UsbDeviceService.exportFile()` 第 502-504 行使用 `Files.isDirectory(destPath)` 判断用户输入的路径是否为目录。在 MTP/gvfs 上，如果用户指定的目录（如 `内部存储设备/abc`）之前因错误写入导致同时存在"目录 abc"和"文件 abc"两个条目，Java 路径解析会解析到文件版本的 abc。此时 `Files.isDirectory(destPath)` 返回 `false`，文件被直接写入到错误位置而不报错。

### 实测验证

| 测试项 | 结果 |
|--------|------|
| 正常 MTP 目录 `Files.isDirectory()` | ✅ 可靠（`下载` 目录测试通过） |
| 冲突状态下 `Files.isDirectory()` | ❌ 返回 `false` |
| `Files.createDirectories()` 在冲突路径 | ❌ 抛出 `FileAlreadyExistsException` |

## 方案

### 核心变更：移除 isDirectory() 依赖

**MTP 和 AFC 统一处理**，不区分设备类型：

```java
// 旧代码
destPath = mountPointPath.resolve(resolvedTarget).normalize();
if (Files.isDirectory(destPath)) {
    destPath = destPath.resolve(meta.getOriginalName()).normalize();
}

// 新代码 — 始终将 targetPath 视为目录路径
Path destDir = mountPointPath.resolve(resolvedTarget).normalize();
Path destPath = destDir.resolve(meta.getOriginalName()).normalize();
```

对 AFC (iPhone) 无影响：AFC 没有 MTP 的"同名目录+文件"冲突问题，且现有 spec 已描述 targetPath 为目录时自动追加文件名的行为。

### 新增模块

#### 1. ExportResult 扩展（方案 A）

给 `ExportResult` 内部类新增 `code` 和 `path` 字段。保留旧构造器实现向后兼容。

```java
public static class ExportResult {
    private final boolean success;
    private final String message;
    private final String taskId;
    private final String code;  // INVALID_PATH, DIR_NOT_FOUND, DIR_CREATE_FAIL
    private final String path;  // 目标路径（用于前端提示）

    public ExportResult(boolean success, String message) { /* ... */ }
    public ExportResult(boolean success, String message, String taskId) { /* ... */ }
    // 新增全参构造器
    public ExportResult(boolean success, String message, String taskId, String code, String path) { /* ... */ }
}
```

| code | HTTP 状态码 | 场景 |
|------|------------|------|
| `INVALID_PATH` | 400 | 路径含非法字符或最后一段像文件名 |
| `DIR_NOT_FOUND` | 400 | 目标目录不存在且 `createDirs=false` |
| `DIR_CREATE_FAIL` | 500 | `createDirs=true` 但创建失败（文件/目录冲突）|

#### 2. validateTargetPath() 方法

```java
public static final Set<Character> MTP_INVALID_CHARS = Set.of('\\', ':', '?', '*', '"', '<', '>', '|');

public String validateTargetPath(String targetPath) {
    if (targetPath == null || targetPath.trim().isEmpty()) {
        return "目标路径不能为空";
    }
    String[] segments = targetPath.split("/");
    for (String seg : segments) {
        if (seg.isEmpty()) continue;
        for (char c : MTP_INVALID_CHARS) {
            if (seg.indexOf(c) >= 0) {
                return "路径包含非法字符 '" + c + "'，MTP 设备不支持该字符";
            }
        }
        if (seg.endsWith(".") || seg.endsWith(" ")) {
            return "路径段不能以空格或点号结尾";
        }
    }
    String lastName = segments[segments.length - 1];
    if (lastName.contains(".") && !lastName.startsWith(".")) {
        return "目标路径的最后一段看起来像文件名（含扩展名 '" +
               lastName.substring(lastName.lastIndexOf('.')) + "'），请输入目录路径";
    }
    return null; // 合法
}
```

- 空路径 → 返回错误（但 `exportFile()` 中空路径视为根目录，跳过校验 — 见边界情况）
- 非法字符 → 返回具体字符提示
- 最后一段含扩展名 → 返回文件名警告
- 各段以`.`或空格结尾 → 返回格式错误

#### 3. 路径存在性检查 + createDirs

```java
if (resolvedTarget.isEmpty()) {
    // 根目录直接写入
    destPath = mountPointPath.resolve(meta.getOriginalName()).normalize();
} else {
    Path destDir = mountPointPath.resolve(resolvedTarget).normalize();
    if (!Files.exists(destDir)) {
        if (createDirs) {
            try { Files.createDirectories(destDir); }
            catch (IOException e) {
                return new ExportResult(false, "无法创建目标目录: " + e.getMessage(), null, "DIR_CREATE_FAIL", destDir.toString());
            }
        } else {
            return new ExportResult(false, "目标目录不存在: " + resolvedTarget, null, "DIR_NOT_FOUND", destDir.toString());
        }
    }
    destPath = destDir.resolve(meta.getOriginalName()).normalize();
}
```

**API 协议**：

```json
// DIR_NOT_FOUND
{ "success": false, "code": "DIR_NOT_FOUND", "message": "...", "path": "/run/user/1000/gvfs/mtp:host=.../内部存储设备/abc" }

// INVALID_PATH
{ "success": false, "code": "INVALID_PATH", "message": "路径包含非法字符 ':'，MTP 设备不支持该字符" }
```

#### 4. 前端增强（usb.html）

**导出路径对话框改造**：
- 将 `prompt()` 替换为模态对话框
- 路径输入框下方显示实时校验提示（非法字符 → 红色、含扩展名 → 黄色）
- 提交后若收到 `DIR_NOT_FOUND` → 弹出"目录不存在，是否创建？"确认
- 用户确认 → 带 `createDirs: true` 重新调用

**一键复制路径按钮**：
- 每个目录项右侧加 📋 按钮
- 点击调用 `navigator.clipboard.writeText(path)`
- 显示短暂 "已复制" toast

## 变更文件清单

| 文件 | 变更 | 说明 |
|------|------|------|
| `src/main/java/com/filetransfer/service/UsbDeviceService.java` | 修改 | 重构 `exportFile()` 路径处理，新增 `validateTargetPath()`，扩展 `ExportResult` |
| `src/main/java/com/filetransfer/controller/UsbController.java` | 修改 | `exportFile()` API 增加 `createDirs` 参数解析，返回 `code`/`path` |
| `src/main/resources/templates/usb.html` | 修改 | 导出对话框改造、校验提示、复制路径按钮 |
| `openspec/specs/usb-file-transfer/spec.md` | 无变更 | delta spec 已覆盖 |

## 边界情况

| 场景 | 处理 |
|------|------|
| 路径为空字符串 | 视为根目录，直接使用原文件名 |
| 路径为 `/` | 同空字符串，根目录 |
| 路径以 `/` 开头 | `substring(1)` 去除开头斜杠 |
| 中文字符路径 | MTP 正常支持，无需特殊处理 |
| 路径含 `.`/`..` | `normalize()` 正确解析，不单独校验 |
| 路径各段存在混合目录/文件冲突 | `createDirectories` 会抛异常 → 返回 DIR_CREATE_FAIL |
| 路径含尾部空格 | 各段校验拦截 `endsWith(" ")` |

## 测试策略

### 单元测试

`validateTargetPath()` 方法验证：

| 输入 | 期望结果 |
|------|----------|
| `"abc/def"` | null（合法）|
| `"abc/def:"` | 非法字符提示 |
| `"abc/def.jpg"` | 文件名提示 |
| `""` | 错误提示（但 API 层空路径视为合法）|
| `"abc/"` | 空 segment 跳过，合法 |
| `"abc "` | 空格结尾错误 |

### 集成测试（手动）

1. MTP 设备：选择目录 → 导出成功
2. MTP 设备：选择不存在目录 + `createDirs=false` → `DIR_NOT_FOUND`
3. MTP 设备：选择不存在目录 + `createDirs=true` → 自动创建并导出成功
4. MTP 设备：输入带非法字符路径 → `INVALID_PATH`
5. MTP 设备：输入含扩展名路径 → 警告提示
6. AFC 设备：回归测试，导出行为不受影响

## 回退策略

如果修复引入新问题，可回退到 destPath 直接构建方式。但当前方案与 iPhone (AFC) 现有行为一致（spec 第 53-55 行已声明目标路径为目录时自动追加文件名），本质上是将"检测目录 → 追加"改为"始终追加"，行为一致且更可靠。
