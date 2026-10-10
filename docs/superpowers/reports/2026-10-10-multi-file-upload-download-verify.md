# 验证报告：multi-file-upload-download

- **Change**：`multi-file-upload-download`（OpenSpec `spec-driven` schema；Comet Classic，phase=verify）
- **验证模式**：`full`（`comet state scale` 自动判定：24 tasks > 3、3 capabilities > 1、23 changed files > 8）
- **分支 / 基线**：`feature/20261010/multi-file-upload-download`；`base-ref: fab2efb`；实现提交区间 `fab2efb..HEAD`（13 个提交，最新 `ddd61ef` + 本报告提交）
- **产物语言**：zh-CN（`comet state get … language`）
- **OpenSpec CLI**：全部经 `comet classic openspec -- <args>` adapter 执行；路径使用 resolver 逻辑根（`openSpecRoot=openspec`、`changesRoot=openspec/changes`、`specsRoot=openspec/specs`）
- **日期**：2026-10-10

## 1. 摘要（Summary Scorecard）

| 维度 | 状态 |
|---|---|
| Completeness | **24/24 tasks 完成**；3 个 capability（11 条 ADDED Requirement + 1 条 MODIFIED Requirement）全部有实现 |
| Correctness | **7/7 requirements 覆盖**；**28/28 scenarios 有自动化或实机证据** |
| Coherence | delta design D1–D7 全部遵循；3 处实现偏差已记录（见 §5）；Design Doc 与 delta spec 无矛盾 |

**最终结论：无 CRITICAL。3 条 WARNING、2 条 SUGGESTION 均有记录与处置。可以归档。**

## 2. 验证方法与证据来源

| # | 手段 | 命令 / 脚本 | 结果 |
|---|---|---|---|
| V1 | 构建与全量测试 | `mvn test` | `Tests run: 130, Failures: 0, Errors: 0, Skipped: 0` → BUILD SUCCESS（`/tmp/ft-mvn-final.log`） |
| V2 | 构建阶段守卫 | `comet guard multi-file-upload-download build --apply` | ALL CHECKS PASSED（含 Maven 构建检查）→ `phase=verify` |
| V3 | 本地端到端（HTTP 契约） | `curl`（本机 8080；413 用例用 8081 + 1KB 上限 + 独立 H2/上传目录） | 全部符合期望，含 200 文件硬指标 |
| V4 | 移动端视口/UA 行为仿真 | `/tmp/ft-e2e/cdp-check.cjs`（headless Chrome 154 + CDP；iPhone 12 Pro 390×844 / Pixel 7 412×915） | **24/24 PASS**，截图 6 张（`/tmp/ft-e2e/mobile/`） |
| V5 | spec 场景补证 | `/tmp/ft-e2e/verify-spec.cjs`（拖拽多文件、逐项状态、private 整批、下载后停留、单文件下载独立性） | **5/5 PASS** |
| V6 | 真机确认（用户执行） | 计划 Task 11 表格 | Windows / Linux / Android / iPhone / iPad 的 Chrome **全部通过**（设备侧 21:04–21:05 有 49 个移动端文件进入公共列表） |

## 3. Completeness（完整性）

- **任务**：`openspec/changes/multi-file-upload-download/tasks.md` 1.1–5.3 共 **24/24** `[x]`；计划文件 51 个 Step 亦全部 `[x]`（guard 检查项 `tasks.md all tasks checked` 与 `Superpowers plan all tasks checked` 均 PASS）。
- **Capability 覆盖**：`multi-file-upload`、`batch-file-download`（新增）、`file-upload`（MODIFIED）→ 实现分别落在 `upload.html`、`index.html`、`FileController`/`ZipArchiveService`/`FileService`。

## 4. Correctness（需求 → 实现 → 证据）

| Requirement（delta spec） | 实现位置 | 证据 |
|---|---|---|
| multi-file-upload · Select multiple files for upload | `upload.html`（`#fileInput multiple`、`applySelection/renderSelection`） | V4（3 项列表 + 中文名 + 合计大小）、V5（拖拽 2 文件）、V6（相册多选）；模板静态断言 `UploadPageTemplateTest` |
| multi-file-upload · Upload all selected files | `upload.html`（`uploadAll/uploadOne`、`Σ` 进度、`renderFailures/renderShareLinks`） | V4（3/3 成功 + 100% + 逐项徽标）、V5（逐项状态含「等待/上传中/成功」、private 每条分享链接且公共列表 57→57 不变）、V3（413 项 ❌ 其余 ✅） |
| multi-file-upload · File picker is activated natively | `upload.html`（覆盖层 input，无编程式激活） | V4（一次点击 **恰好 1 次** `Page.fileChooserOpened`；新增的 3 个 click 监听均在 `.upload-area` 之外且不调 `fileInput.click()`）、`UploadPageTemplateTest`（无 `fileInput.click()` / 无 `#uploadArea` click 监听） |
| batch-file-download · Select files for batch download | `index.html`（工具条 + `form="batchDownloadForm"` 复选框 + `selectedValues/refreshSelection`） | V4（勾选 2 → 「已选 2 个文件」+ 按钮启用；全选 9 → 9；两套布局各 9 个勾选同步）、`IndexPageTemplateTest`（结构/禁用/无重复 id） |
| batch-file-download · Download selected files as one ZIP archive | `FileController#downloadZip` + `ZipArchiveService` + `FileService#resolveDownloadableFiles` | V3（顺序/内容/去重/重名/200 文件 8199B 查询串/404/400）、V4（浏览器下载单个 `file-transfer-<14位>.zip`，8 条目含中文条目名）、`ZipArchiveServiceTest`、`FileControllerTest` |
| batch-file-download · Single file download stays available | 未改动的 `<a href="/api/files/{id}">` | V5（勾选 4 个后点击单文件链接 → 下载 `f002.bin` 1024B 与原文件 `cmp` 一致且选择保持 4）、`IndexPageTemplateTest`（正好 2 处单文件链接）、V3（单文件下载回归） |
| file-upload（MODIFIED）· 多选/多文件拖拽 | 同上上传实现 | V5（拖拽多文件）、V4（文件对话框多选）、V3（每请求 1 文件、`private` 语义不变）、V6（真机） |

### 场景覆盖明细（28/28）

- **multi-file-upload（11）**：文件对话框多选、移动端相册多选、新选择替换旧选择、逐项移除、多文件全部成功、单文件失败其余继续、整体进度、private 整批生效、上传中逐项状态、部分失败结果汇总与新选择要求、单次手势只激活一次 → 全部有 V4/V5/V6 或静态断言证据。
- **batch-file-download（13）**：单选/多选、全选、未选择禁用、移动布局可用、一次请求单 ZIP、归档名、重名不覆盖、不安全条目名净化、未知/缺失 404 且无半截归档、空选择 400、超上限 400、下载后停留列表且选择保留、勾选后单文件下载独立 → 全部有 V3/V4/V5 证据。
- **file-upload（4）**：选择器单文件、一次选择多文件、拖拽单文件（原有行为，V3 回归）、拖拽多文件 → 覆盖。

## 5. 一致性与偏差（Coherence / Divergence）

**对齐 delta design.md 决策**：D1（只加 `multiple`，无编程式激活）✓；D2（逐文件 POST + Σ 进度，后端不新增多文件接口）✓；D3（新选择替换旧选择 + 可移除）✓；D4（流式 ZIP，先校验后写流，`ResponseEntity<StreamingResponseBody>`）✓；D5（ASCII 归档名 + basename 净化 + `(1)` 序号 + UTF-8 条目名）✓；D6（原生表单 GET，复选框 `form` 关联，无 JS 触发下载）✓；D7（选择态与预览/下载/删除解耦）✓。

| 编号 | 级别 | 偏差 | 处置与影响 |
|---|---|---|---|
| W1 | WARNING | delta design「Risks」表写了「前端限制单次最多选择 100 个文件并提示」，实现改为**不做前端上限拦截**，只展示服务端上限提示（`${maxFiles}`=200），由服务端对 >200 返回 400 | 有意的取舍（服务端为上限唯一事实源，避免两处常量漂移），已在计划「已知限制 9」与「后续候选 3」记录；delta spec 只要求服务端 400（已满足），无需改实现。**delta design.md 该行以本报告为准（归档时 design doc 标记 `superseded-by-main-spec`）** |
| W2 | WARNING | delta design「Risks」表把客观门槛写成 Playwright 断言；实际环境无 Playwright，改用 headless Chrome + CDP 脚本 | 同等（更强）行为证据：V4 24/24 + V5 5/5（含「一次点击只激活一次选择器」与「下载落盘」这类 Playwright 也不易覆盖的断言）；记录于计划偏差表 |
| W3 | WARNING | 容器级 multipart 超限（>500MB）时控制器内 `@ExceptionHandler` 不生效 → 413 响应体为空（`Content-Length: 0`） | 用户可见文案由前端兜底「文件超过 500MB 上限」保证（delta spec 场景「One file fails while others succeed」与 design B16 的「❌ 且含 500MB」成立，V4 实测）；服务端 JSON 文案需全局 `@ControllerAdvice`，与 §2.5 的收窄影响面取舍冲突 → 「已知限制 8」+「后续候选 2」 |
| S1 | SUGGESTION | `index.html` 预览模态用未转义的 `fileName`/`fileType` 拼 `innerHTML`（存储型 XSS 面，**基线 fab2efb 已存在，本次未触碰**） | 超范围，不静默修复 → 「后续候选 1」并在交付说明中上报用户 |
| S2 | SUGGESTION | 两个模板测试是静态文本断言，无法执行 JS（构建阶段 `refreshSelection` 计数缺陷即由此漏出，已在 CDP 仿真中发现并修复） | 本次以 CDP 行为仿真补足；长期回归需要浏览器级测试依赖 → 「后续候选 4」 |

**Design Doc（`docs/superpowers/specs/2026-10-10-multi-file-upload-download-design.md`）一致性**：技术决策（流式 ZIP、双路径错误、逐文件串行上传、`max-files` 唯一事实源、`max-http-request-header-size`）均已实现；构建阶段出现的 4 处技术偏差（Zip64 API 不存在、`ResponseEntity<StreamingResponseBody>` 泛型要求、`@ExceptionHandler` 无 `@RequestHeader`、HTML 错误页 charset）已在 Design Doc 与计划偏差表中同步记录 → **未发现 delta spec 与 design doc 的矛盾（检查项 6 通过）**。

**proposal.md 目标核对（检查项 5）**：多选上传（含相册多选）✓、逐文件结果与整体进度 ✓、一次请求单 ZIP ✓、桌面与移动一致 ✓、`POST /api/files/upload` 与 `GET /api/files/{id}` 契约不变 ✓（V3 回归 + `FileControllerTest#shouldKeepUploadResponseShape`）、无新增依赖 ✓（仅 JDK `java.util.zip`）、`FileMeta`/H2 schema 未改 ✓、`share.html` 未改 ✓。

**检查项 7（设计文档可定位）**：`docs/superpowers/specs/2026-10-10-multi-file-upload-download-design.md`（807 行）与本 change 直接相关且存在 ✓；实现计划 `docs/superpowers/plans/2026-10-10-multi-file-upload-download.md` 存在且 frontmatter `change`/`design-doc`/`base-ref` 完整 ✓。

## 6. 问题汇总（按优先级）

**CRITICAL（必须修复后才能归档）**：无。

**WARNING（应修/已记录）**：W1（前端上限拦截未实现）、W2（Playwright → CDP）、W3（413 响应体为空）——均为已记录的取舍或环境差异，**不阻塞归档**；其中 W1/W2 在归档后由主 spec + 本报告承接，W3 记入「已知限制 8」。

**SUGGESTION（可选）**：S1（既有预览 XSS 加固）、S2（浏览器级模板测试）。

## 7. 结论

- 完整性：24/24 任务、7/7 需求；正确性：28/28 场景有证据；一致性：7 个设计决策全部遵循，无 CRITICAL、无 delta spec 与 design doc 矛盾。
- **验证通过（verify_result=pass，由 `comet guard verify --apply` 推进）**；`branch_status` 保持 `pending`，分支收尾（合并/清理）由 `/comet-archive` 在归档提交后按用户选择执行。
