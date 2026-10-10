# 设计：多文件上传与批量下载（ZIP）

> 动机、范围与平台约束见 `proposal.md`；可验收行为见 `specs/`。本文只记录"怎么做"及取舍。

## Context

- 现状（`src/main/resources/templates/upload.html`）：文件选择依赖「隐形 file input 覆盖层 + 原生激活」，这是上一个 change（`2026-10-10-fix-ios-chrome-upload`）为修复 iOS WebKit 丢弃已选文件而确立的硬约束：**禁止编程式 `.click()`、禁止 `<label>` 转发**。前端状态是单文件（`selectedFile`），`FormData.append('file', selectedFile)` 提交到 `POST /api/files/upload`。
- 现状（`index.html` + `FileController`）：每个文件一个「📥 下载」链接（`<a href="/api/files/{id}">`），没有选择态；`GET /api/files/{id}` 返回 `attachment` 单文件。
- 现状（`application.yml`）：`spring.servlet.multipart.max-file-size: 500MB`、`max-request-size: 500MB`。
- 后端已有可复用能力：`FileService.getFileAsResource(FileMeta)`（`FileSystemResource`）、`getFileById(id)`、`getPublicFiles()`；`FileController` 已统一使用 `filename*=UTF-8''` 编码原始文件名。
- 浏览器约束（决定方案）：同一用户手势下的多次下载在 Android Chrome 常被拦截、在 iOS Chrome（WebKit）基本只放行第一个，因此"批量下载"必须收敛为**单个响应**。
- 目标平台：Windows / Linux / Android / iPhone / iPad 的 Chrome。

## Goals / Non-Goals

**Goals**

- 上传：一次选择多个文件/照片（含移动端相册多选）+ 多文件拖拽，逐文件可见结果，整体进度可见。
- 下载：勾选多个文件后**一次请求**得到一个 ZIP；桌面与移动端同一套交互。
- 不破坏既有契约：`POST /api/files/upload` 与 `GET /api/files/{id}` 行为与响应结构不变。
- 不引入新的运行时依赖，不引入前端框架或构建步骤（模板仍是 Thymeleaf + Bootstrap CDN + 原生 JS）。

**Non-Goals**

- 不做多选删除、不做批次级"全部取消"服务端事务、不做分片/断点续传。
- 不改 `share.html` 的私密分享页（仍是单文件分享）。
- 不做文件夹上传（`webkitdirectory`）、不做 HEIC 转码、不做 ZIP 内目录结构保留。
- 不改 `FileMeta` 实体与 H2 schema。

## Decisions

### D1：多选输入 = 既有覆盖层 input 上只加 `multiple`（采纳）

```html
<input type="file" id="fileInput" class="upload-input" multiple>
```

- 保留 `.upload-input { position:absolute; inset:-2px; opacity:0 }` 覆盖层与 `pointer-events:none` 的视觉按钮，**不引入任何新的编程式激活路径**。
- 备选（否决）：隐藏 input + 编程式 `.click()`、`<label for>`、JS 打开文件选择 API（`showOpenFilePicker`）。前两者正是上一 change 修复掉的 iOS 失效路径；后者在 iOS WebKit 上不受支持。
- 移动端相册多选由 `multiple` 提供；**不设置** `accept`，让 iOS/Android 仍可同时从"照片"与"文件"入口选择。

### D2：多文件上传 = 前端按顺序逐文件 POST，复用现有端点（采纳）

- 前端维护 `selectedFiles` 数组（来自 `input.files`），逐个调用 `POST /api/files/upload`（每请求 1 个文件），并在每个请求上用 `xhr.upload.onprogress` 计算**整体进度** = Σ(已传字节)/Σ(总字节)。
- 结果按文件记录（成功/失败 + 原因），失败的单个文件不影响其它文件。
- 后端**不新增**多文件上传接口，`uploadFile` 与响应结构保持不变。
- 备选（否决）：单请求 `MultipartFile[] files`。理由：① 会受 `max-request-size: 500MB` 整包上限约束（多文件合计超限即整批失败），逐文件请求则每个文件独立受 `max-file-size: 500MB` 约束；② 一个文件出错会牵动整批的状态码与响应语义；③ 进度只能按整包估计，无法给出逐文件结果；④ 需要改动既有接口契约。
- 备选（否决）：浏览器端并发（`Promise.all`）多个 XHR。理由：并发会争抢上行带宽、部分失败时的重试语义更复杂，且整体进度意义变弱；本应用是局域网单用户场景，顺序上传足够。

### D3：选择列表语义 = 新选择替换旧选择 + 可单独移除（采纳）

- 由于原生 `<input type="file">` 每次选择都会重置 `input.files`，把列表语义定为"最新一次选择 = 待上传集合"，页面提供逐项移除与清空。
- 备选（否决）：追加合并。需要处理文件去重（同名不同内容无法可靠区分），且移动端相册多次选择的体验收益不抵复杂度。

### D4：批量下载 = 服务端流式 ZIP（采纳）

- 新增 `GET /api/files/download-zip?ids=<id>&ids=<id>...`，用 `java.util.zip.ZipOutputStream` 边读边写，`ResponseEntity<StreamingResponseBody>` 返回，避免整包驻留内存。
- **先校验后写流**：在开始写响应体之前解析全部 `ids`（id 存在、`FileMeta` 存在、磁盘文件存在、数量与长度合法），任何一个不合法直接返回 400/404，**不写部分归档**——因为响应已开始写流后无法再改状态码。
- 备选（否决）：前端逐个触发下载（平台拦截，见 Context）、打包到临时文件再返回（磁盘与清理负担，且大包等待时间更长）。

### D5：ZIP 命名与条目名规则（采纳）

| 项 | 规则 | 理由 |
|---|---|---|
| 下载文件名 | `file-transfer-<yyyyMMddHHmmss>.zip`（纯 ASCII） | 移动端与旧解析器对 `filename*` 的支持不一致，ASCII 名最稳；`filename*=UTF-8''` 仍一并给出 |
| 条目名 | 取 `originalName` 的 basename：剥离 `/`、`\`、`..` 与前导点 | 防止解压时目录穿越（zip-slip） |
| 重名 | 追加 `(1)`、`(2)` 序号后缀（在扩展名前） | 保证两个同名文件都在归档内且互不覆盖 |
| 编码 | `ZipOutputStream` 默认 UTF-8 条目名 | 中文文件名在主流解压工具下可读 |

### D6：批量下载的触发方式 = 原生表单 GET 提交（采纳）

- 页面放一个 `<form id="batchDownloadForm" method="get" action="/api/files/download-zip">`，每个复选框写成 `<input type="checkbox" name="ids" value="{{id}}" form="batchDownloadForm">`（桌面表格与移动卡片都用 `form` 属性关联到同一个表单），提交按钮为 `<button type="submit" form="batchDownloadForm">`。
- 好处：**没有任何 JS 触发的下载**（避免移动端把脚本触发的下载当作弹窗拦截），选中集合天然就是请求参数；JS 只负责全选/计数/按钮禁用状态。
- 备选（否决）：JS 拼查询串后 `window.location.assign()` 或动态 `<a download>` 点击。脚本触发的下载在 iOS/Android Chrome 上更容易被拦截。

### D7：选择态与既有行内操作解耦（采纳）

- 复选框与「预览 / 下载 / 删除」互不影响：`change` 事件不冒泡到行的按钮；行内单文件下载仍走原 `<a href="/api/files/{id}">`，不改语义。
- "全选"只作用于当前列表渲染出的文件；分页/过滤功能当前不存在，无需额外处理。

## Risks / Trade-offs

| 风险 | 缓解 |
|---|---|
| 逐文件上传时总耗时随文件数增长，用户可能以为卡住 | 显示"第 n/N 个：<文件名>"与整体进度条；按钮文案变为"上传中 (n/N)" |
| `ids` 走查询串，勾选过多时 URL 过长（Chrome 约 8KB 上限，UUID 约 36 字符/个） | 前端限制单次最多选择 100 个文件并提示；服务端对超过 200 个 `ids` 返回 400 |
| 大文件多选下载 → 服务端长时间占用连接 | 流式写、不落临时文件；局域网场景；`Content-Length` 无法预知时由容器分块传输 |
| iOS 相册多选、ZIP 在「文件」App 的落地方式无法在开发机复现 | 以 Playwright 断言 DOM/请求契约（`multiple`、表单 GET、ZIP 头 `PK`）作为客观门槛；实机确认交由用户在 iPhone/iPad Chrome 完成 |
| 用户在批量下载过程中刷新/中断 | 下载为幂等 GET，无服务端状态残留，重试即可 |
| 扩展现有复选框可能影响移动端卡片布局 | 复选框放入卡片标题行并复用既有 `@media` 断点；模板测试锁定结构 |

## Migration Plan

- 无数据迁移、无配置变更（沿用现有 `max-file-size` / `max-request-size`）。部署即生效：Spring Boot 内嵌模板 + 后端新接口，重启应用即可。
- 回滚：`git revert <commit>`（或 `git checkout` 回滚 `upload.html` / `index.html` / `FileController` / `FileService`），新增接口可直接回退，无状态残留。

## Open Questions

- iPhone/iPad Chrome 中从相册多选照片的实机表现（是否一次可选多张、是否需要 `accept` 才出现相册入口）——不影响本方案与任务拆分，verify 阶段实机确认；若实机发现 `multiple` 在某个 iOS 版本上不生效，则回 build 阶段按 systematic-debugging 追加迭代。
- ZIP 在 iOS「文件」App 的内置解压体验（是否需要引导文案）——可在 verify 阶段根据实机结果决定是否补充提示文案。
