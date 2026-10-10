## Why

上传页当前只能选择一个文件（`upload.html` 的 `<input type="file" id="fileInput">` 没有 `multiple`，前端状态是单文件），首页下载也只能逐条点击「📥 下载」。用户在手机上要把多张照片一次传到电脑、或在电脑上取回多个文件时，必须重复"选择 → 上传 / 点击 → 等待"N 次，操作成本高且容易漏文件。

同时，需求明确要求 **Windows / Linux / Android / iPhone / iPad 的 Chrome 都支持多选**。这决定了批量下载不能靠在页面里连续触发 N 次下载：桌面 Chrome 会弹"是否允许多个下载"，Android Chrome 常被拦截，iOS Chrome（WebKit 内核）在同一用户手势下基本只放行第一个下载。因此批量下载必须在**一次请求**内完成 → 由服务端打包成 ZIP 返回。

## What Changes

**上传（多选）**

- `src/main/resources/templates/upload.html`
  - `<input type="file" id="fileInput">` 增加 `multiple` 属性，实现"一次选择多个文件/照片"（iOS/Android 相册多选依赖该属性）。
  - 保持上一个 change（`2026-10-10-fix-ios-chrome-upload`）确立的"隐形覆盖层 + 原生激活"方案：**不新增**编程式 `.click()`，**不使用** `<label>` 转发，避免 WebKit 第二次激活丢弃已选文件。
  - 拖拽支持多文件（`dataTransfer.files` 全量）。
  - 新增"已选文件列表"（文件名、大小、可单独移除、可清空）+ 总进度条 + 逐文件成功/失败结果；`private` 选项对本次选中的所有文件统一生效。
  - 上传执行方式：按文件顺序**逐个** POST 现有 `/api/files/upload`（每请求 1 个文件），因此每个文件仍受 `max-file-size: 500MB` 约束，不会撞上 `max-request-size: 500MB` 的整包上限，且单个文件失败不影响其它文件。

**下载（多选 → ZIP）**

- `src/main/resources/templates/index.html`
  - 文件列表（移动端卡片 + 桌面端表格）新增复选框、全选/取消全选、已选计数与「批量下载」按钮；未选中任何文件时按钮禁用或给出提示。
  - 勾选多个文件后，一次请求 ZIP 接口下载**一个 zip 文件**。
- `src/main/java/com/filetransfer/controller/FileController.java`
  - 新增 `GET /api/files/download-zip?ids=<id1,id2,...>`，把所选公共文件打包为 ZIP 流式返回，响应头使用 `Content-Disposition: attachment; filename*=UTF-8''<zip-name>`。
- `src/main/java/com/filetransfer/service/FileService.java`
  - 新增 ZIP 打包/流式输出能力，处理重复文件名、文件缺失、空选择等边界。

**兼容性**

- **BREAKING**：无。`POST /api/files/upload`（单文件）与 `GET /api/files/{id}`（单文件下载）契约保持不变，单文件场景行为不变。
- 新增依赖：无（使用 JDK 自带 `java.util.zip.ZipOutputStream`）。

**测试**

- 扩展 `src/test/java/com/filetransfer/controller/UploadPageTemplateTest.java`：锁定 `multiple` 属性存在、原生激活方式未被破坏（覆盖层仍为唯一触发器）。
- 新增多选上传 UI 与批量 ZIP 下载的行为测试。

## Capabilities

### New Capabilities

- `multi-file-upload`: 上传页一次选择多个文件/照片并上传，覆盖多选交互、多文件拖拽、逐文件上传执行、总进度与逐文件结果反馈。
- `batch-file-download`: 首页勾选多个公共文件并一次性下载为 ZIP，覆盖多选交互、ZIP 内容与文件名规则、边界与错误处理。

### Modified Capabilities

- `file-upload`: 现有需求「User can upload files via web page」由"一次选择一个文件"扩展为"一次可选择一个或多个文件"（多选与拖拽多文件）；该需求的 `private`、文件大小上限与进度显示语义不变。

## Impact

- 受影响代码：
  - `src/main/resources/templates/upload.html`（多选 + 批量上传交互）
  - `src/main/resources/templates/index.html`（多选 + 批量下载交互）
  - `src/main/java/com/filetransfer/controller/FileController.java`（新增 ZIP 接口）
  - `src/main/java/com/filetransfer/service/FileService.java`（ZIP 打包能力）
  - `src/test/java/com/filetransfer/controller/UploadPageTemplateTest.java`（扩展）及新增测试
- 新增 API：`GET /api/files/download-zip?ids=...`（仅公共文件，与现有 `GET /api/files` 列表语义一致）。
- 不受影响：`POST /api/files/upload` 与 `GET /api/files/{id}` 契约、`/api/files/{id}/preview`、私密分享页 `share.html`、H2 schema 与 `FileMeta` 字段、蓝牙 / USB / 聊天模块。
- 目标平台：Windows / Linux / Android / iPhone / iPad 的 Chrome（iOS Chrome 使用 WebKit 内核）。
- 关键未知项 / 依赖：
  - iOS 相册多选的实际交互（`accept` 不设置时可同时从"照片"与"文件"选择）；
  - ZIP 在 iPhone/iPad Chrome 中的落地位置（保存到「文件」App）与用户解压体验，需实机确认；
  - 服务端 ZIP 为流式打包，需确认大体量多文件下载时的内存占用与超时表现。
