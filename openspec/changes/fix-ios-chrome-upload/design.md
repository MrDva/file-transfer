# 设计：修复 iOS Chrome 无法上传（file input 双重激活）

> 动机与根因见 `proposal.md`（Why）。本文只记录"怎么做"及取舍。

## Context

- 现状：`upload.html` 通过 JS 触发文件选择 —— `#uploadArea` 上的 `click` 监听调用 `fileInput.click()`，同时 `#uploadArea` 内部的「选择文件」按钮也带内联 `onclick` 调用同一个 `fileInput.click()`；由于事件冒泡，一次点击触发两次。
- 约束：
  - 后端 `FileController` / `FileService` / `WebConfig` 已确认无问题（移动端 UA/视口下上传返回 200），本次**不允许**改后端，保持接口契约不变。
  - 页面需同时保留：点选上传、拖拽上传、上传进度、私密分享、继续上传等既有行为与视觉。
  - iOS 上所有浏览器均为 WebKit，问题在 WebKit 引擎层（`applyFileChooserSettings()` 无条件 invalidate 已打开的 FileChooser），因此修复必须在**页面侧避免第二次激活**。
- 已获取的关键证据（本轮实测）：

  | 证据 | 结果 | 说明 |
  |------|------|------|
  | 页面级插桩（`input.click` 影子计数） | 一次点/触 = **2 次** `fileInput.click()`（Chromium 桌面/iPhone UA/Pixel 7 UA、Firefox 一致） | 页面缺陷，与引擎无关 |
  | Playwright `filechooser` 事件（Chromium） | 2 次请求 → **1 次** chooser 事件 | 与 `WebContentsImpl::RunFileChooser` 的 `if (active_file_chooser_) return;` 守卫吻合 |
  | WebKit 源码 `FileInputType::showPicker()/applyFileChooserSettings()` | 无"已打开则忽略"守卫，无条件 `m_fileChooser->invalidate()` | 第 2 次激活使第 1 个 chooser 的 `m_client` 置空 |
  | WebKit 源码 `FileChooser::chooseFiles()` | `if (!m_client) return;` | 用户选择被静默丢弃 → `change` 不触发 |
  | 移动仿真端到端上传 | `uploadStatus=200`、`resultTitle=上传成功！` | 服务端与上传 JS 逻辑无关 |
  | 按钮命中测试（390×844 / 412×915） | `topElement=BUTTON`，可见且可点 | 移动端布局无关 |

## Goals / Non-Goals

**Goals**

- 让"点击上传区域 / 「选择文件」按钮"在 WebKit（iOS）与 Chromium 下都只产生**一次**文件选择器激活，且由浏览器**原生激活**完成，不依赖脚本。
- 保持既有 DOM id（`#uploadArea`、`#fileInput`、`#fileInfo`、`#uploadBtn`…）与 JS 函数名不变，避免连带回归。

**Non-Goals**

- 不重构上传协议、不引入前端框架/构建步骤、不新增第三方依赖。
- 不改后端（`FileController`/`FileService`/`WebConfig`）。
- 不改进错误信息文案、不做移动端视觉调整（超出本次修复范围）。
- 不改动 `openspec/specs/file-upload/spec.md`（行为规格未变，见 proposal 的 Capabilities）。

## Decisions

### D1：用「隐形 file input 覆盖层 + 原生激活」取代「编程式 `.click()`」（采纳）

```html
<div class="upload-area" id="uploadArea">
    <!-- ...文案与图标不变... -->
    <input type="file" id="fileInput" class="upload-input">
    <button type="button" class="btn btn-primary mt-2 upload-cta">选择文件</button>
</div>
```

```css
.upload-area { position: relative; }            /* 追加：为覆盖层提供定位上下文 */
.upload-input {                                  /* 新增：把 input 变成整块区域的命中目标 */
    position: absolute;
    inset: -2px;                                 /* = 负的边框宽度；覆盖层相对 padding box 定位，
                                                    必须外扩 2px 才与边框盒（含虚线边框环）一致 */
    opacity: 0;
    cursor: pointer;
}
.upload-cta { pointer-events: none; }            /* 视觉保留，点击穿透到覆盖层 */
```

> **verify 阶段修订（2026-10-10）**：初版实现使用 `inset: 0` 且同时写了 `width/height: 100%`，
> 实测命中范围仅为 padding box，`#uploadArea` 的 2px 虚线边框环不再打开选择器（改动前容器
> `click` 监听覆盖整个边框盒）。已改为 `inset: -2px` 并移除冲突的 `width/height: 100%`
> （两者同时存在时 `right/bottom` 偏移被忽略，会导致右侧与下侧边框环仍覆盖不到）。
> 该修订由 `UploadPageTemplateTest.stylesShouldSupportNativeActivation` 锁定：断言值由
> `.upload-area` 的 `border` 宽度推导，避免边框宽度变化后再次漂移。

```js
// 删除：uploadArea.addEventListener('click', () => fileInput.click());
```

**理由**：用户点击区域任意位置（含按钮位置）都直接命中 `<input type="file">` 本身，由浏览器产生一次**原生激活**，全平台只会有一次 FileChooser 请求；WebKit 的 `invalidate` 逻辑不会再被触发。

### D2：不采用「仅删除重复触发器、保留 `display:none` + 编程式 click」（否决）

- 只删掉按钮内联 `onclick`（或只删容器监听）确实能把调用次数降为 1，理论上也能绕开 WebKit 的 invalidate。
- 否决原因：仍依赖"对 `display:none` 的 input 编程式 `.click()` 能合成用户手势"，这在 iOS 上属于历史性灰色地带（隐藏元素的编程式激活在 WebKit 各版本上行为不一致）；而 D1 完全不需要脚本参与，确定性更高，且不依赖 iOS 版本差异。

### D3：不使用 `<label for="fileInput">` 作为主要机制（否决）

`<label>` 转发激活同样可能受隐藏元素渲染影响（input 不可渲染时 label 激活在 WebKit 上并不总是打开选择器），与 D2 同类的灰色地带。D1 的覆盖层不依赖任何转发机制，因此更稳。

### D4：覆盖层方案下的拖拽行为

- `dragover` / `dragleave` / `drop` 监听仍留在 `#uploadArea` 上；事件从覆盖层冒泡到 `#uploadArea`，`e.preventDefault()` 与 `selectFile(e.dataTransfer.files[0])` 行为不变。
- 文件被拖到 input 上时，浏览器原生行为也会把文件写入 input，两条路径最终都调用 `selectFile()`，结果一致（幂等：同一文件重复 `selectFile` 无副作用）。

### D5：可访问性

- input 覆盖整块区域且 `opacity: 0`，仍可 Tab 聚焦、Enter/Space 触发（原生功能），相比 `display:none` 的 input **更**可访问。
- 视觉与文案不变（图标 + "拖拽文件到此处 / 或点击选择文件" + 按钮外观）。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 覆盖层可能挡住区域内的文字/图标点击（本就要打开选择器） | 这正是期望行为：整块区域即选择器触发器，与修改前容器监听的语义一致 |
| 覆盖层挡住拖拽时 `drop` 事件的目标元素 | 事件冒泡到 `#uploadArea` 的 `drop` 监听，已验证路径不变；构建阶段用探针复测拖拽分支 |
| `pointer-events: none` 使按钮在桌面端不显示 hover 反馈 | 按钮仅作视觉引导，区域本身已有 `:hover` 边框/背景反馈；如需 hover 反馈可后续单独处理（不属本次范围） |
| 无本地 iOS 设备，无法端到端复现 WebKit 行为 | 以 Playwright 断言"一次点击 = 0 次编程式 click + 区域中心命中 input"作为客观门槛；实机验证交由用户在 iPhone/iPad Chrome 完成（tasks 第 4 组） |
| 本地 WebKit 无法启动（缺 `libgstreamer-plugins-bad1.0-0`/`libflite1`/`libavif16` 且无 sudo） | 结论由 WebKit 引擎源码 + Chromium 行为对照佐证，并在 design/verify 中显式标注该限制 |

## Migration Plan

- 无数据迁移、无配置变更。改动为单个模板文件，部署即生效（Spring Boot 内嵌模板，无需前端构建）。
- 回滚策略：`git revert <commit>`（或 `git checkout` 回滚 `upload.html`），无状态残留。

## Open Questions

- 无。iOS 实机验证结论预计在 verify 阶段由用户确认；若实机仍失败，将回到 build 阶段按 systematic-debugging 继续定位（该结论不改变本次方案与任务拆分）。
