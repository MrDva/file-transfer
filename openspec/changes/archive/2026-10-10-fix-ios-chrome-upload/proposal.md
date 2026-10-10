## Why

在 iPhone / iPad 的 Chrome 中，用户在「上传文件」页选择照片或文件后，文件无法进入待上传状态，导致 iOS 移动端用户完全无法上传（iOS 上所有浏览器都必须使用 WebKit 内核，因此 iOS Chrome 与 Safari 表现相同）；桌面 Chrome 与 Android Chrome 正常。

**根因已定位**：`src/main/resources/templates/upload.html` 中，「选择文件」按钮带有内联 `onclick="document.getElementById('fileInput').click()"`，同时其祖先元素 `#uploadArea` 上也绑定了 `click → fileInput.click()`，且点击事件会冒泡。于是用户**一次点击会连续触发两次** `fileInput.click()`（已用 Playwright 页面级插桩在 Chromium 桌面 / iPhone UA / Pixel 7 UA 以及 Firefox 中实测：一次轻触 = 2 次调用）。

为什么只有 iOS 失败：

- **Chromium（桌面 / Android Chrome）**：`WebContentsImpl::RunFileChooser()` 中有守卫 `if (active_file_chooser_) return;`（注释 "Only allow one active file chooser at one time."），第二次请求被直接忽略，第一次的 chooser 依然有效，用户选择被正常回传 → 功能正常。
- **WebKit（iOS Chrome / Safari）**：`FileInputType::handleDOMActivateEvent()` → `showPicker()` → `applyFileChooserSettings()` 会**无条件**执行 `m_fileChooser->invalidate()`（把 `m_client` 置空）并重建 FileChooser，且**没有任何"已有 picker 打开则忽略"的保护**；随后 `FileChooser::chooseFiles()` 中的 `if (!m_client) return;` 会把用户选择的文件**静默丢弃**，`filesChosen()` 不会被调用、`change` 事件永不触发 → 页面永远拿不到文件，表现即"选择的照片或文件无法上传"。

**已排除的方向**（证据见 design.md）：

- 服务端无关：在 iPhone / Pixel 7 的 UA + 视口仿真下，`POST /api/files/upload` 返回 200，页面显示"上传成功！"。
- 移动端布局无关：iPhone(390×844) / Pixel 7(412×915) 视口下按钮命中测试正常（`elementFromPoint` 落在按钮上）。
- 上传 JS 逻辑无关：`FormData` 构造、`private` 字段、XHR 上传与进度显示在 Chromium/Firefox 下均正常。

## What Changes

- `src/main/resources/templates/upload.html`（唯一改动文件）：
  - 让 `<input type="file" id="fileInput">` 成为上传区域的**原生**点击目标：改为覆盖整个 `#uploadArea` 的隐形覆盖层（`position:absolute; inset:0; width:100%; height:100%; opacity:0; cursor:pointer`），不再使用 `display:none`。
  - 删除 `uploadArea.addEventListener('click', () => fileInput.click());`，页面中不再有任何**编程式** `.click()` 调用。
  - 「选择文件」按钮保留原视觉外观，但设置 `pointer-events: none`，点击穿透到覆盖层输入框。
  - `dragover` / `dragleave` / `drop` 监听、`selectFile()` / `uploadFile()` / `showResult()` / `resetUpload()` 等逻辑保持不变。
- 结果：一次用户点击只产生**一次原生激活**，Chromium 与 WebKit（含 iOS）行为一致。

无 **BREAKING** 变更：不修改后端接口、上传协议、数据库或页面视觉。

## Capabilities

### New Capabilities

无。本次为纯缺陷修复，不引入新能力。

### Modified Capabilities

无。现有 `openspec/specs/file-upload/spec.md` 的验收场景（如 "Upload file via file selector"）不变——本次修复正是让 iOS 平台重新满足该场景，属于实现缺陷修复而非规格变更。因此本 change 在 `.openspec.yaml` 中标记 `skip_specs: true`。

## Impact

- 受影响文件：`src/main/resources/templates/upload.html`（约 10 行 CSS/HTML/JS）。
- 不受影响：`FileController` / `FileService` / `WebConfig`、`/api/files/upload` 契约、H2 数据库、其他页面模板。
- 影响平台：修复 iOS Chrome / Safari（WebKit）的上传；桌面与 Android 行为不变。
- 验证方式：
  1. Playwright 探针断言"一次点击 = 0 次编程式 `click()`"，且区域中心点命中 `#fileInput`；
  2. 端到端探针断言 `setInputFiles` 后上传返回 200 且页面显示"上传成功！"；
  3. 用户在 iPhone / iPad Chrome 上实机确认照片与非图片文件均可上传。
