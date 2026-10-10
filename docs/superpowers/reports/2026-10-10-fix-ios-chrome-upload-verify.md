# Verification Report: fix-ios-chrome-upload

**Date:** 2026-10-10
**Change:** fix-ios-chrome-upload — iPhone/iPad Chrome（WebKit）无法上传文件/照片
**Verify mode:** full（自动评估：任务 13 > 3、变更文件 10 > 8）
**Base ref:** `cec217a`（plan frontmatter `base-ref`）
**Verified revision:** `984be02`（工作区干净；`upload.html` md5 `e61ececb64c3fca59e41fa2118d10b80`）
**Commits:** `ae69f30`（change artifacts）、`e9416f5`（主修复）、`98c3f5c`（实机确认后勾选任务）、`285f4c3`（verify 发现项修复）、`7885f88` / `984be02`（阶段退出）

---

## Summary

| Dimension | Status |
|-----------|--------|
| **Completeness** | ✅ 18/18 tasks complete（第 1–5 组，含 verify 阶段新增 5.1–5.5） |
| **Correctness** | ✅ 主规格 4 个需求 / 8 个场景全部复核通过（无 delta spec，见 §2） |
| **Coherence** | ✅ 实现与 `design.md` D1–D5 一致（1 处偏差已修复并回写 design.md） |

## 1. 验证级别与失败处理记录

- `comet state scale fix-ios-chrome-upload` → `verify_mode=full`（任务 13 > 3、变更文件 10 > 8；提交区间 `cec217a...HEAD` 为 10 文件 / +412 行）。
- 失败计数：`verify_failures` 0 → 1。首轮验证发现 1 项 WARNING（§5 偏差 1：覆盖层命中范围不含 2px 虚线边框环），属「修复安全、局部、无取舍」，按 Step 1b 自动执行 `comet state transition fix-ios-chrome-upload verify-fail` 回到 build 修复（`285f4c3`），本轮重新验证全部通过；未触发第 3 次失败后的人工策略决策点。

## 2. 产物与规格一致性

- **delta spec：无**。`.openspec.yaml` 标记 `skip_specs: true`，`comet classic openspec -- status --change fix-ios-chrome-upload --json` 中 `specs.existingOutputPaths` 为空；本次为缺陷修复，主规格 `openspec/specs/file-upload/spec.md` 未改动，故「能力规格场景」按主规格做回归级复核（§3）。
- **Design Doc：无**（hotfix 工作流，`design_doc: null`）→ 2b 检查项 3（Design Doc 一致性）与 7（设计文档可定位）不适用，改为复核 `design.md`。
- `comet classic openspec -- validate fix-ios-chrome-upload --strict` → `Change 'fix-ios-chrome-upload' is valid`。
- 2b 检查项 6（delta spec 与 design doc 矛盾/漂移）：无 delta spec；`design.md` D1 已回写 verify 阶段的实际参数（`inset: -2px`）并记录偏差成因，无残留矛盾。

## 3. 主规格场景复核（`openspec/specs/file-upload/spec.md`）

| 需求 / 场景 | 结果 | 证据 |
|-------------|------|------|
| User can upload files via web page / **Upload file via file selector** | ✅ | Playwright 4 配置：`appClicksOnFileInput=0`、`fileChooserEvents=1`、`elementFromPoint` 命中 `input#fileInput`、`setInputFiles` → 200「上传成功！」；实机 iPhone（照片）/ iPad（文件）用户确认通过 |
| 同上 / **Upload file via drag-and-drop** | ✅ | `drop` 分支 4 配置均 200「上传成功！」（`drop-test.bin`） |
| Upload progress display（2 个场景） | ✅ | 本次 diff 未触及上传 JS（`selectFile`/`uploadFile`/`xhr.onprogress`/`showResult` 未变），探针上传全流程无 `pageerror` |
| Configurable file size limit（2 个场景） | ✅ | 后端与配置未触及（`FileController`/`FileService`/`application.yml` 均不在 diff 中）；`mvn test` 91/91 含既有校验用例 |
| Private file upload option（2 个场景） | ✅ | `/api/files` 列表：public 文件出现（`public_listed=True`）、private 文件不出现（`private_hidden=True`）；`shareCode` 生成且 `GET /share/<code>` 返回 200 |

## 4. 关键证据

### 4.1 RED → GREEN（自动化回归）

| 阶段 | 命令 | 结果 |
|------|------|------|
| 主修复 RED（修复前） | `mvn test -Dtest=UploadPageTemplateTest` | 4/4 失败——页面存在 `fileInput.click()` 与 `uploadArea` 的 `click` 监听 |
| 主修复 GREEN（`e9416f5`） | 同上 | 4/4 通过 |
| verify 发现项 RED（`285f4c3` 之前） | 同上 | `Tests run: 4, Failures: 1`（新断言要求 `inset` = 负的边框宽度，实现为 `inset:0`） |
| verify 发现项 GREEN | 同上 | 4/4 通过 |

新断言不硬编码 `-2px`：由 `.upload-area` 的 `border:<n>px` 推导应断言的 inset，避免边框宽度变化后再次漂移。

### 4.2 静态检查

- `grep -c 'fileInput.click()' src/main/resources/templates/upload.html` → `0`
- 服务端渲染页面 `curl http://127.0.0.1:8080/upload` → 编程式激活 `0` 处，输出 `inset: -2px`

### 4.3 Playwright 行为探针（`/tmp/pw-upload-probe3.cjs`，证据 `/tmp/green-evidence.json`）

| 配置 | 编程式 click | filechooser 事件 | 命中测试（区域中心 / 按钮中心） | 上传 | 拖拽 | 私密分享 |
|------|--------------|------------------|-------------------------------|------|------|----------|
| chromium / 桌面（鼠标点击） | 0 | 1 | `input#fileInput` / `input#fileInput` | 200 | 200 | 200（分享链接可用） |
| chromium / iPhone UA + touch（轻触） | 0 | 1 | 同上 | 200 | 200 | 200 |
| chromium / Pixel 7 + touch（轻触） | 0 | 1 | 同上 | 200 | 200 | 200 |
| firefox / iPhone UA（点击） | 0 | 1 | 同上 | 200 | 200 | 200 |

`fileChooserEvents=1` 是本次修复的关键门槛：iOS 上所有浏览器均为 WebKit，`FileInputType::handleDOMActivateEvent() → showPicker() → applyFileChooserSettings()` 对**第二次**激活会无条件 `invalidate()` 已打开的 FileChooser，随后 `FileChooser::chooseFiles()` 的 `if (!m_client) return;` 会静默丢弃用户选择（`change` 永不触发）。修复后一次点击只产生一次原生激活，实测编程式激活为 0。

### 4.4 命中范围与键盘可达性（`/tmp/pw-verify-probe.cjs`，iPhone 390×844 视口）

- 覆盖层 vs 上传区域：`input=(12, 130.41, 366×257)` 与 `#uploadArea` 边框盒 `(12, 130.41, 366×257)` **完全一致** → `coversArea=true`；修复前为 padding box `(14, 132.41, 362×253)`（2px 虚线边框环不响应点击）。
- 键盘可达性：Tab 序列 `A → fileInput`（可聚焦），焦点位于 `#fileInput` 时 `Enter` 打开原生选择器（`enterOpenedChooser=true`），验证 design D5。

### 4.5 构建与测试

- `mvn test` → `Tests run: 91, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`
- `comet guard fix-ios-chrome-upload build --apply` → `[PASS] Build passes`，`ALL CHECKS PASSED`

### 4.6 探针残留清理

- 历次探针上传清理：26（build 阶段）+ 12（本轮回归）+ 2（公开/私密场景核对）= 40 个文件；脚本输出 `remaining_probe_files=0`，`uploads/` 无探针残留。

## 5. 偏差与限制

| # | 项目 | 级别 | 状态与影响 |
|---|------|------|-----------|
| 1 | 覆盖层命中范围仅为 padding box（不含 2px 虚线边框环），既与改动前容器 `click` 监听的范围不一致，也与 `design.md` D1「覆盖整个区域」措辞不符 | WARNING | **已修复**（`285f4c3`）：`inset: 0` → `inset: -2px`，并移除与 `inset` 冲突的 `width/height: 100%`（两者同写会忽略 `right/bottom` 偏移，导致右/下边框环仍覆盖不到）；新增由 `border` 宽度推导的断言锁定；探针复核 `coversArea=true`；`design.md` D1 追加偏差记录。影响范围仅上传区域内 2px 边框环的点击命中 |
| 2 | 本地无法启动 WebKit 浏览器（缺 `libgstreamer-plugins-bad1.0-0` / `libflite1` / `libavif16`，无 sudo） | WARNING（环境限制，无法消除） | 以「0 次编程式激活 + 1 次原生选择器事件」客观门槛 + WebKit 源码路径分析 + 用户实机验证替代。实机确认针对 `e9416f5` 的激活机制；其后 `285f4c3` 仅扩大命中范围 2px、未改变激活机制 |

**`review_mode: off` 记录**（build 阶段退出条件要求落盘理由）：本 change 走 hotfix 流程且自动 code review 关闭。人工按代码审查维度复核本区间 diff（10 文件；`upload.html` 25 行、`UploadPageTemplateTest` 102 行）：无硬编码密钥、无新增外部输入处理路径、无并发/边界风险，未发现正确性、安全或边界条件问题。

## 6. 结论

**All checks passed. Ready for archive.**（CRITICAL 0 项、未解决 WARNING 0 项、SUGGESTION 0 项）

- 修复目标达成：一次用户点击 → **一次**原生文件选择器激活（编程式激活 0 次），WebKit 不再发生二次激活导致的文件丢弃；iPhone 照片与 iPad 文件实机上传成功，桌面 Chrome 与 Android Chrome 回归无异常。
- `branch_status` 保持 `pending`；分支最终处理由 `/comet-archive` 在归档提交后执行。
