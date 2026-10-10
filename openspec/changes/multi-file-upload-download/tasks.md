# 任务：多文件上传与批量下载（ZIP）

> 行为要求见 `specs/`，技术决策见 `design.md`。

## 1. 后端：批量下载 ZIP 能力

- [x] 1.1 新增 `ZipArchiveService`：`writeArchive(List<FileMeta>, OutputStream)` 用 `ZipOutputStream` 边读边写（`BufferedOutputStream(64KB)`、UTF-8 条目名、ZIP64 由 JDK 自动按需写入、结尾 `finish()`+`flush()` 且**不关闭**传入流）；在 `FileService` 中新增 `resolveDownloadableFiles(List<String> ids)`：单次 `findAllById` 建映射，按请求顺序校验「存在 + 公共 + `Files.isRegularFile`」，任一不满足即返回 `Optional.empty()`；同时抽出 `resolveStoredPath(FileMeta)` 供复用
- [x] 1.2 在 `ZipArchiveService` 中实现归档条目名规则：`sanitizeEntryName` 取 basename、去控制字符、`:`→`_`、剥离前导点、空则退化为 `file`；`uniqueEntryName` 对同名（大小写不敏感）在扩展名前追加 `(1)`、`(2)`，保证不覆盖
- [x] 1.3 在 `FileController` 中新增 `GET /api/files/download-zip`，接收重复参数 `ids`；空列表或超过上限返回 400，未知 id / 私密文件 / 磁盘缺失返回 404，且**全部校验在构造响应前完成**（不返回部分归档）；成功时以 `application/zip` 返回流式响应体（`ResponseEntity<StreamingResponseBody>`），并用 `Content-Disposition: attachment` 给出 ASCII 归档名 `file-transfer-<yyyyMMddHHmmss>.zip`（同时保留 `filename*=UTF-8''` 形式），附加 `Cache-Control: no-store` 与 `X-Content-Type-Options: nosniff`
- [x] 1.4 `FileController`：错误响应按 `Accept` 分流——含 `text/html` 时返回极简 HTML 提示页（固定文案 + 「返回文件列表」链接，不回显任何请求参数），否则返回 `application/json` 的 `{"error","message"}`
- [x] 1.5 在 `application.yml` 增加 `file.batch-download.max-files: 200` 与 `server.max-http-request-header-size: 64KB`（后者必需：200 个 id 的查询串约 8.2KB，超过 Tomcat 默认 8192B 请求行上限会被判 400），由 `FileController` 的 `@Value` 与 `HomeController` 构造参数注入；`HomeController#home` 把该值放入模型（`maxFiles`），使服务端配置成为上限的唯一事实源
- [x] 1.6 `FileController` 增加 `@ExceptionHandler(MaxUploadSizeExceededException.class)`：返回 413 与中文说明（文件超过服务端允许的最大大小），供上传页展示明确的失败原因

## 2. 前端：上传页多选上传

- [x] 2.1 `upload.html`：给 `<input type="file" id="fileInput">` 添加 `multiple`；确认覆盖层与 `pointer-events:none` 按钮结构不变、页面内仍无任何编程式 `click()` 与 `<label for>` 转发
- [x] 2.2 `upload.html`：把单文件状态改为已选文件列表（数组，来自 `input.files`，新选择替换旧选择），渲染每项的文件名与大小，并提供逐项移除与清空
- [x] 2.3 `upload.html`：`uploadFile()` 改为按顺序逐文件 `POST /api/files/upload`（每请求 1 个文件），请求间以 Σ(已传/总量) 计算整体进度，按钮显示"上传中 (n/N)"，全部结束后按文件逐条展示成功/失败结果
- [x] 2.4 `upload.html`：拖拽分支改用 `dataTransfer.files` 全量文件；`private` 开关对本次选中的所有文件统一生效（每个文件各自的 `shareCode`）
- [x] 2.5 `upload.html`：上传成功后保留"继续上传"能力并正确重置已选列表、进度与结果区（失败项不提供重试入口，必须重新选择）
- [x] 2.6 `upload.html`：静态资源就绪——已选列表容器与移除控件放在 `.upload-area` 之外（避免被覆盖层遮挡造成二次激活）；列表项用 `createElement`/`textContent` 构造（不拼接 `innerHTML`）；上传开始时快照 `private` 开关、禁用该开关与 `fileInput`（上传中不得再激活选择器），并把失败原因逐项显示

## 3. 前端：首页多选批量下载

- [ ] 3.1 `index.html`：在桌面表格与移动卡片列表中为每个文件添加复选框，统一用 `form="batchDownloadForm"` 关联到页面上的 `<form id="batchDownloadForm" method="get" action="/api/files/download-zip">`
- [ ] 3.2 `index.html`：新增全选/取消全选、已选计数与「批量下载」提交按钮；未选中任何文件时按钮禁用（不发起请求）
- [ ] 3.3 `index.html`：确认复选框与「预览 / 单文件下载 / 删除」互不干扰，单文件下载仍走原有 `<a href="/api/files/{id}">`；**表单不得扩展到包住文件列表**（列表内「预览 / 删除」按钮没有 `type`，落入表单会误触发下载）
- [ ] 3.4 `index.html`：工具条细节——表单与工具条放在 `th:unless="${#lists.isEmpty(files)}"` 内；行内复选框带 `name="ids"` 与 `form="batchDownloadForm"` 但**不带 `id`**；全选复选框**不带 `name`**；提交守卫 + 防重复提交；全选只作用于当前可见布局并按文件 id 同步另一套布局的复选框，保证计数与提交集合一致；展示 `${maxFiles}` 上限提示


## 4. 自动化测试

- [ ] 4.1 扩展 `UploadPageTemplateTest`：断言 `#fileInput` 带 `multiple`、覆盖层仍是唯一天然激活目标（无编程式 `click()`/`label`）、已选文件列表容器与移除控件存在
- [ ] 4.2 新增首页模板测试：断言桌面表格与移动卡片都渲染复选框且通过 `form` 属性关联到 `batchDownloadForm`，并存在批量下载提交按钮
- [ ] 4.3 新增 `download-zip` 接口测试（`FileControllerTest` 风格）：多文件归档可解出全部条目与原始文件名、重名文件归档内条目不覆盖、id 不存在返回 404、空 `ids` 与超过上限返回 400、条目名不含路径穿越字符
- [ ] 4.4 运行 `mvn test` 并确认全部通过
- [ ] 4.5 新增测试类：`ZipArchiveServiceTest`（条目名净化/重名序号/内容与顺序/空列表合法 ZIP/不关闭传入流）、`FileServiceTest`（`resolveDownloadableFiles` 的存在性/私密/磁盘缺失分支与单次查询）、`FileControllerTest`（400/404/413/成功路径 `asyncDispatch` 解包/`Accept: text/html` 错误页/去重保序/Accept 双路径）、`IndexPageTemplateTest`（表单与复选框结构、按钮禁用、表单区间内无 `preview-btn`/`delete-btn`）


## 5. 验证与实机确认

- [ ] 5.1 本地端到端验证：多选上传（含拖拽多文件、含一个超限文件）后文件出现在公共列表；勾选多个文件批量下载得到的 ZIP 可解压且文件名正确；**用满额 200 个文件实测一次**（验证 8.2KB 查询串不会被容器拒绝）；触发一次错误路径（如勾选后删除其中一个文件）确认 HTML 提示页可返回；单文件上传/下载回归正常
- [ ] 5.2 使用移动端 UA/视口仿真复核多选 UI 与批量下载请求（桌面表格与移动卡片两种布局）
- [ ] 5.3 由用户在 Windows/Linux/Android/iPhone/iPad 的 Chrome 实机确认多选上传（相册多选）与批量 ZIP 下载，并回填本组任务
