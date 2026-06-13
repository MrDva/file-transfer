---
archived-with: 2026-06-13-fix-mtp-export-path-detection
status: final
---
# MTP 导出路径检测修复 实施计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 修复 MTP 设备导出文件中 `Files.isDirectory()` 在路径冲突场景下不可靠的问题，新增路径校验和自动创建目录功能。

**Architecture:** 后端 UsbDeviceService 重构路径处理逻辑（移除 isDirectory 依赖 → 始终追加文件名 + 路径存在性检查 + 路径合法性校验），ExpotResult 扩展 code/path 字段；UsbController API 增加 createDirs 参数；前端 usb.html 增加一键复制路径、DIR_NOT_FOUND 确认对话框、路径校验提示。

**Tech Stack:** Java 21, Spring Boot 3, Thymeleaf, Bootstrap 5

**Base ref:** `c13716846c22b1d2d8c3c9bee49f3c29f6d0f534`

---
**Change:** fix-mtp-export-path-detection
**Design Doc:** docs/superpowers/specs/2026-06-13-fix-mtp-export-path-detection-design.md

---

### Task 1: 重构 exportFile() 路径处理逻辑（移除 isDirectory 依赖）

**文件：**
- Modify: `src/main/java/com/filetransfer/service/UsbDeviceService.java` (lines 466-574 exportFile 方法, ExportResult 内部类)

- [ ] **Step 1: 扩展 ExportResult 内部类 — 增加 code 和 path 字段**

修改 UsbDeviceService.java 中的 ExportResult 内部类，在现有类中添加 `code` 和 `path` 字段以及对应的构造器：

```java
/**
 * 导出结果
 */
public static class ExportResult {
    private final boolean success;
    private final String message;
    private final String taskId;
    private final String code;    // 新增：错误码（如 DIR_NOT_FOUND, INVALID_PATH）
    private final String path;    // 新增：相关路径

    public ExportResult(boolean success, String message) {
        this(success, message, null, null, null);
    }

    public ExportResult(boolean success, String message, String taskId) {
        this(success, message, taskId, null, null);
    }

    public ExportResult(boolean success, String message, String taskId, String code, String path) {
        this.success = success;
        this.message = message;
        this.taskId = taskId;
        this.code = code;
        this.path = path;
    }

    public boolean isSuccess() { return success; }
    public String getMessage() { return message; }
    public String getTaskId() { return taskId; }
    public String getCode() { return code; }
    public String getPath() { return path; }
}
```

- [ ] **Step 2: 重构 exportFile() 方法 — 移除 isDirectory 依赖 + 新增路径存在性检查 + createDirs 参数**

将方法签名从：
```java
public ExportResult exportFile(String fileId, String deviceId, String targetPath)
```
改为：
```java
public ExportResult exportFile(String fileId, String deviceId, String targetPath, boolean createDirs)
```

修改路径处理逻辑（~495-504 行），将：
```java
Path destPath;
if (resolvedTarget.isEmpty()) {
    destPath = mountPointPath.resolve(meta.getOriginalName()).normalize();
} else {
    destPath = mountPointPath.resolve(resolvedTarget).normalize();
}
if (Files.isDirectory(destPath)) {
    destPath = destPath.resolve(meta.getOriginalName()).normalize();
}
```
改为：
```java
// 始终将 targetPath 视为目录路径，追加原文件名
Path destDir;
if (resolvedTarget.isEmpty()) {
    // 目标为根目录，使用原文件名
    destDir = mountPointPath.normalize();
} else {
    destDir = mountPointPath.resolve(resolvedTarget).normalize();
}
Path destPath = destDir.resolve(meta.getOriginalName()).normalize();

// 检查目标目录是否存在
if (!Files.exists(destDir)) {
    if (createDirs) {
        try {
            Files.createDirectories(destDir);
            log.info("已创建目标目录: {}", destDir);
        } catch (IOException e) {
            return new ExportResult(false, "无法创建目标目录: " + e.getMessage(), null, "DIR_CREATE_FAIL", destDir.toString());
        }
    } else {
        return new ExportResult(false, "目标目录不存在: " + resolvedTarget, null, "DIR_NOT_FOUND", destDir.toString());
    }
}
```

同时修改调用 `Files.createDirectories(destPath.getParent())` 的行（~537 行），由于 destPath 始终包含文件名，其 parent 就是 destDir，但 destDir 如果已通过上面创建了则不需要重复创建。可以移除该行或保留作为保险，不会造成问题。

- [ ] **Step 3: 编译验证**

Run: `mvn compile -q 2>&1`
Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add src/main/java/com/filetransfer/service/UsbDeviceService.java
git commit -m "refactor: remove Files.isDirectory() dependency and add createDirs support in exportFile()

- Always treat targetPath as directory path, append original filename
- Add directory existence check with createDirs parameter
- Extend ExportResult with code and path fields for error differentiation"
```

---

### Task 2: 新增 validateTargetPath() 方法

**文件：**
- Modify: `src/main/java/com/filetransfer/service/UsbDeviceService.java`

- [ ] **Step 1: 在 UsbDeviceService 类中添加 MTP_INVALID_CHARS 常量**

在类的顶部（例如 `private static final Logger log` 后面）：

```java
/**
 * MTP 设备不支持的文件名字符
 * 参考: https://en.wikipedia.org/wiki/Design_of_the_FAT_file_system
 */
public static final Set<Character> MTP_INVALID_CHARS = Set.of('\\', ':', '?', '*', '"', '<', '>', '|');
```

- [ ] **Step 2: 新增 validateTargetPath() 方法**

在 `exportFile()` 方法之前或之后（例如放在 `getServerFiles()` 方法前面）：

```java
/**
 * 校验目标路径是否合法（MTP 设备文件名限制）
 * @param targetPath 用户输入的目标路径
 * @return null 表示合法，非空字符串表示错误信息
 */
public String validateTargetPath(String targetPath) {
    if (targetPath == null || targetPath.trim().isEmpty()) {
        return null; // 空路径视为根目录，合法
    }
    // 按 / 分割路径各段
    String[] segments = targetPath.split("/");
    for (int i = 0; i < segments.length; i++) {
        String seg = segments[i];
        if (seg.isEmpty()) continue;
        // 检查各段中的非法字符
        for (char c : MTP_INVALID_CHARS) {
            if (seg.indexOf(c) >= 0) {
                return "路径包含非法字符 '" + c + "'，MTP 设备不支持该字符";
            }
        }
        // 检查是否以空格或点号结尾
        if (seg.endsWith(".") || seg.endsWith(" ")) {
            return "路径段 '" + seg + "' 不能以空格或点号结尾";
        }
    }
    // 检查最后一段是否看起来像文件名（含扩展名且不是以点开头）
    String lastName = segments[segments.length - 1];
    if (lastName.contains(".") && !lastName.startsWith(".")) {
        int dotIndex = lastName.lastIndexOf('.');
        String ext = lastName.substring(dotIndex);
        return "目标路径的最后一段看起来像文件名（含扩展名 '" + ext + "'），请输入目录路径";
    }
    return null; // 合法
}
```

- [ ] **Step 3: 在 exportFile() 方法开头集成 validateTargetPath() 调用**

在 `exportFile()` 方法开头（在查找文件之后，路径处理之前），在拿到 `targetPath` 之后添加：

```java
// 路径合法性校验
String validationError = validateTargetPath(targetPath);
if (validationError != null) {
    return new ExportResult(false, validationError, null, "INVALID_PATH", targetPath);
}
```

注意：需要在 `if (targetPath == null)` 的 Guard 检查被移除后（原 controller 中会做非空检查），在 `exportFile()` 内部目标路径处理的开头调用。

实际上 `exportFile` 方法中没有对 targetPath 为 null 的处理。controller 中会检查非 null。所以直接在 `exportFile` 中方法开头、解析 targetPath 之前调用即可：

```java
// 路径合法性校验
String validationError = validateTargetPath(targetPath);
if (validationError != null) {
    return new ExportResult(false, validationError, null, "INVALID_PATH", targetPath);
}
```

- [ ] **Step 4: 编译验证**

Run: `mvn compile -q 2>&1`
Expected: BUILD SUCCESS

- [ ] **Step 5: Commit**

```bash
git add src/main/java/com/filetransfer/service/UsbDeviceService.java
git commit -m "feat: add validateTargetPath() for MTP path validation

- Add MTP_INVALID_CHARS constant set
- Add validateTargetPath() method checking illegal chars, trailing dots/spaces, filename-like segments
- Integrate validation into exportFile() returning INVALID_PATH error code"
```

---

### Task 3: 修改 export API 支持 createDirs 参数

**文件：**
- Modify: `src/main/java/com/filetransfer/controller/UsbController.java`

- [ ] **Step 1: 修改 exportFile API — 提取 createDirs 参数并传递到 service**

在 `UsbApiController.exportFile()` 方法中（~128-154 行）：
1. 从 request body 提取 `createDirs` 参数（boolean，默认 false）
2. 调用 `usbDeviceService.exportFile(fileId, deviceId, targetPath, createDirs)` 
3. 当后端返回 `code` 字段时，在 response 中带上 code 和 path

修改方法内容为：

```java
/**
 * 导出文件到 USB 设备
 */
@PostMapping("/export")
public ResponseEntity<?> exportFile(@RequestBody Map<String, String> request) {
    String fileId = request.get("fileId");
    String deviceId = request.get("deviceId");
    String targetPath = request.get("targetPath");
    boolean createDirs = Boolean.parseBoolean(request.getOrDefault("createDirs", "false"));

    if (fileId == null || deviceId == null || targetPath == null) {
        return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "message", "缺少必要参数: fileId, deviceId, targetPath"
        ));
    }

    UsbDeviceService.ExportResult result = usbDeviceService.exportFile(fileId, deviceId, targetPath, createDirs);
    Map<String, Object> response = new HashMap<>();
    response.put("success", result.isSuccess());
    response.put("message", result.getMessage());
    if (result.isSuccess()) {
        if (result.getTaskId() != null) {
            response.put("taskId", result.getTaskId());
        }
    } else {
        if (result.getCode() != null) {
            response.put("code", result.getCode());
        }
        if (result.getPath() != null) {
            response.put("path", result.getPath());
        }
    }
    if (result.isSuccess()) {
        return ResponseEntity.ok(response);
    } else {
        return ResponseEntity.badRequest().body(response);
    }
}
```

- [ ] **Step 2: 编译验证**

Run: `mvn compile -q 2>&1`
Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add src/main/java/com/filetransfer/controller/UsbController.java
git commit -m "feat: add createDirs parameter to export API

- Accept createDirs boolean from request body (default false)
- Pass createDirs to service layer
- Include code and path fields in error response"
```

---

### Task 4: 前端 USB 页面交互增强

**文件：**
- Modify: `src/main/resources/templates/usb.html`

- [ ] **Step 1: 添加复制路径按钮到目录条目**

在文件浏览器的文件列表渲染中（~370-403 行），修改目录条目的操作列，增加一键复制路径按钮。

修改：
```javascript
tr.innerHTML = `
    <td>
        <span class="file-icon">${icon}</span>
        <span>${file.name}</span>
    </td>
    <td>${size}</td>
    <td>${time}</td>
    <td>
        ${file.directory
            ? `<button class="btn btn-sm btn-outline-primary enter-dir-btn" data-path="${file.path}">📂 打开</button>
               <button class="btn btn-sm btn-outline-secondary copy-path-btn" data-path="${file.path}">📋</button>`
            : `<button class="btn btn-sm btn-success import-btn" data-path="${file.path}" data-name="${file.name}">📥 导入</button>`
        }
    </td>
`;
```

并在文件列表渲染后，为 `.copy-path-btn` 绑定事件：

```javascript
// 复制路径按钮
document.querySelectorAll('.copy-path-btn').forEach(btn => {
    btn.addEventListener('click', function() {
        const path = this.dataset.path;
        navigator.clipboard.writeText(path).then(() => {
            // 显示短暂 toast
            const toast = document.createElement('div');
            toast.className = 'toast-copy';
            toast.textContent = '✅ 已复制';
            this.parentNode.appendChild(toast);
            setTimeout(() => toast.remove(), 1500);
        }).catch(err => {
            // fallback
            const textArea = document.createElement('textarea');
            textArea.value = path;
            document.body.appendChild(textArea);
            textArea.select();
            document.execCommand('copy');
            document.body.removeChild(textArea);
            const toast = document.createElement('div');
            toast.className = 'toast-copy';
            toast.textContent = '✅ 已复制';
            this.parentNode.appendChild(toast);
            setTimeout(() => toast.remove(), 1500);
        });
    });
});
```

- [ ] **Step 2: 添加 toast 样式**

在 `<style>` 标签中添加 toast 样式：

```css
.toast-copy {
    position: absolute;
    background: #28a745;
    color: white;
    padding: 2px 8px;
    border-radius: 4px;
    font-size: 12px;
    white-space: nowrap;
    z-index: 100;
    margin-left: 8px;
}
```

并给操作列 td 设置 `position: relative` 以便 toast 正确定位：

```css
#fileListBody td:last-child {
    position: relative;
}
```

- [ ] **Step 3: 改造 exportToUsb() — 支持 DIR_NOT_FOUND 确认对话框**

修改 `exportToUsb()` 函数，接收并处理后端返回的 `code` 字段。

当前 `exportToUsb()` 使用 `prompt()` 获取路径。修改方案：保留 `prompt()` 获取路径，但将导出逻辑抽离为独立函数，便于重试时携带 `createDirs: true`。

```javascript
// 导出文件到 USB 设备
function exportToUsb(fileId, fileName) {
    if (!selectedDeviceId) {
        alert('请先选择一个 USB 设备');
        return;
    }

    const targetPath = prompt('请输入导出到 USB 设备的目标路径（留空则使用根目录）:', '/');
    if (targetPath === null) return;

    const finalPath = targetPath.trim() || '/';
    doExport(fileId, fileName, finalPath, false);
}

// 实际的导出请求（带 createDirs 参数）
function doExport(fileId, fileName, targetPath, createDirs) {
    const transferCard = document.getElementById('transferCard');
    transferCard.style.display = 'block';
    document.getElementById('transferFileName').textContent = `正在导出: ${fileName}`;
    document.getElementById('transferProgressBar').style.width = '0%';
    document.getElementById('transferPercent').textContent = '0%';
    document.getElementById('transferProgressBar').classList.remove('bg-success', 'bg-danger');
    document.getElementById('transferProgressBar').classList.add('progress-bar-animated');
    document.getElementById('cancelTransferBtn').disabled = false;

    fetch('/api/usb/export', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            fileId: fileId,
            deviceId: selectedDeviceId,
            targetPath: targetPath,
            createDirs: createDirs
        })
    })
    .then(response => response.json())
    .then(data => {
        if (data.success) {
            currentTaskId = data.taskId;
            if (data.taskId) {
                pollTransferProgress(data.taskId, function(success, errorMsg) {
                    if (success) {
                        showExportSuccess(fileName, targetPath);
                    } else {
                        showTransferError(errorMsg || '导出失败');
                    }
                });
            } else {
                showExportSuccess(fileName, targetPath);
            }
        } else {
            // 处理 DIR_NOT_FOUND 错误
            if (data.code === 'DIR_NOT_FOUND' && !createDirs) {
                // 隐藏传输卡片，弹出确认对话框
                transferCard.style.display = 'none';
                if (confirm(`目录 '${targetPath}' 不存在，是否创建？\n\n点击「确定」创建目录并继续导出，点击「取消」返回。`)) {
                    doExport(fileId, fileName, targetPath, true);
                }
            } else {
                showTransferError(data.message);
            }
        }
    })
    .catch(error => {
        showTransferError(error.message);
    });
}
```

- [ ] **Step 4: 添加路径校验前端提示（直接在 prompt 中）**

由于当前使用 `prompt()` 输入路径，无法做实时校验提示。做轻量改进：在调用 `prompt()` 之前做基本的前端校验：

```javascript
// 导出文件到 USB 设备
function exportToUsb(fileId, fileName) {
    if (!selectedDeviceId) {
        alert('请先选择一个 USB 设备');
        return;
    }

    const targetPath = prompt('请输入导出到 USB 设备的目标路径（留空则使用根目录）:', '/');
    if (targetPath === null) return;

    const finalPath = targetPath.trim() || '/';

    // 前端基本校验
    const invalidChars = ['\\', ':', '?', '*', '"', '<', '>', '|'];
    for (let c of invalidChars) {
        if (finalPath.includes(c)) {
            alert(`路径包含非法字符 '${c}'，MTP 设备不支持该字符`);
            return;
        }
    }

    // 检查路径最后一段是否看起来像文件名
    const segments = finalPath.split('/').filter(s => s);
    if (segments.length > 0) {
        const lastSeg = segments[segments.length - 1];
        if (lastSeg.includes('.') && !lastSeg.startsWith('.')) {
            const ext = lastSeg.substring(lastSeg.lastIndexOf('.'));
            if (!confirm(`⚠️ 目标路径的最后一段看起来像文件名（含扩展名 '${ext}'），请输入目录路径。\n\n点击「确定」继续导出，点击「取消」返回修改。`)) {
                return;
            }
        }
    }

    doExport(fileId, fileName, finalPath, false);
}
```

- [ ] **Step 5: 验证前端页面加载正常**

Run: `mvn compile -q 2>&1`
Expected: BUILD SUCCESS

- [ ] **Step 6: Commit**

```bash
git add src/main/resources/templates/usb.html
git commit -m "feat: enhance USB export UI with copy path, DIR_NOT_FOUND dialog, and path validation

- Add one-click copy path button (📋) for directory entries
- Add DIR_NOT_FOUND confirmation dialog (confirm → createDirs: true)
- Add frontend path validation (illegal chars, filename-like path)
- Add toast notification for copy feedback"
```

---

### Task 5: 更新 tasks.md 标记完成

**文件：**
- Modify: `openspec/changes/fix-mtp-export-path-detection/tasks.md`

将所有验收标准的 `- [ ]` 改为 `- [x]`，以及任务顶部的 `- [ ]` 改为 `- [x]`。

- [ ] **Step 1: 更新 tasks.md**

将每个任务的 `- [ ]` 复选框改为 `- [x]`。

- [ ] **Step 2: Commit**

```bash
git add openspec/changes/fix-mtp-export-path-detection/tasks.md
git commit -m "chore: mark all tasks as completed"
```

---

### 自检清单

- [ ] 所有 4 个实现任务（Task 1-4）和 1 个文档任务（Task 5）完成
- [ ] ExportResult 新增了 code 和 path 字段
- [ ] exportFile() 使用 createDirs 参数控制目录自动创建
- [ ] validateTargetPath() 覆盖非法字符、尾部空格/点号、文件名误识别
- [ ] API 的 createDirs 默认为 false，向后兼容
- [ ] 前端在 DIR_NOT_FOUND 时弹出确认对话框
- [ ] 前端有基本路径校验和复制路径功能
- [ ] delta spec 已在 Task 5 中标注为已完成
