## Context

USB 传输页面 `usb.html` 的传输进度卡片（`#transferCard`）目前通过 JavaScript 动态管理 DOM 内容。每次导入/导出操作完成后，`showImportSuccess()`、`showTransferError()`、`showExportSuccess()` 三个函数会通过 `innerHTML` 完全替换 `#transferProgress` 容器的内容，导致：

- `<span id="transferFileName">` 
- `<div id="transferProgressBar">`
- `<span id="transferPercent">`
- `<button id="cancelTransferBtn">`

这些元素被从 DOM 中移除。当用户再次点击导入/导出时，`importFile()` 等函数尝试 `document.getElementById(...)` 获取这些元素，得到 `null`，访问 `.textContent` 时抛出 TypeError，JavaScript 执行中断，操作静默失败。

问题仅存在于前端 HTML/JS 代码中，不涉及后端服务。

## Goals / Non-Goals

**Goals:**
- 修复 DOM 持久性：进度条相关元素（progress bar、文件名、百分比、取消按钮）在传输完成后仍存在于 DOM 中
- 状态消息（成功/失败/已取消）通过独立容器展示，不破坏进度条结构
- `resetTransferCard()` 重置状态而非重建整个 DOM
- 保持现有视觉样式和交互行为不变
- 支持连续多次导入/导出操作而不需要刷新页面

**Non-Goals:**
- 不改变后端 API 或业务逻辑
- 不改变 spec.md 中的行为规范（仅修复实现问题）
- 不引入新 UI 框架或依赖
- 不重构不相关的代码

## Decisions

### Decision 1: 分离进度条 DOM 与消息 DOM

**方案**：将 `#transferProgress` 拆分为两个子区域：
1. **进度条区域**（`#transferProgressBarSection`）：包含 progress bar、文件名、百分比、取消按钮——这些元素始终保持固定 ID 且不被替换
2. **消息区域**（`#transferMessage`）：空的 `<div>`，仅用于展示成功/失败/已取消的文本消息

**为什么这样分**：这是最小改动方案。只修改 HTML 结构和 JS 中的 innerHTML 替换逻辑，使其替换的是 `#transferMessage` 而非整个 `#transferProgress`。

**替代方案考虑**：使用 `document.createElement` 动态创建消息元素而不使用 innerHTML。但此方案改动更大，且 innerHTML 用于静态消息内容本身没有问题，只要替换目标正确即可。

### Decision 2: `resetTransferCard()` 只重置状态

**方案**：`resetTransferCard()` 改为设置进度为 0%，清空 `#transferMessage` 内容，取消按钮恢复可用状态。**不再**重建 `#transferProgress` 的 innerHTML。

**为什么**：既然进度条 DOM 已经持久存在，就不需要重建了。只重置状态就是够。

### Decision 3: 传输完成状态保持可再次操作

**方案**：成功/失败/取消后，取消按钮保持 disabled，但 `importFile()` 和 `exportToUsb()` 函数在操作新文件时不需要检查任何"是否可操作"状态——它们直接设置进度条和消息即可。

## Risks / Trade-offs

- **[兼容性] 现有传输进行中状态被覆盖**：如果用户在前一次传输还没完成（polling 进行中）时点击新文件的导入/导出，会启动一个新的传输任务。但这实际上是一个合理的 UX——新操作替代旧操作。更严格的方案是加"当前有传输进行中"的 guard，但会增加复杂度。本 fix 不做此 guard，保持现状行为。
- **[向后兼容] 无风险**：只修改前端 HTML 模板和 JS，后端 API 不变，无需迁移。
