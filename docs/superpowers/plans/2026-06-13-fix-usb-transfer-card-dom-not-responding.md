---
change: fix-usb-transfer-card-dom-not-responding
design-doc: docs/superpowers/specs/2026-06-13-fix-usb-transfer-card-dom-not-responding-design.md
base-ref: 3412265596f6bb2ac12ced1a68da7f51b4913dba
archived-with: 2026-06-13-fix-usb-transfer-card-dom-not-responding
---

# USB 传输进度卡片 DOM 持久性修复 - 实施计划

**影响文件**：仅 `src/main/resources/templates/usb.html`（1 个文件）

## 任务

### 1. HTML 结构调整

- [x] 1.1 将 `#transferProgress` 中的进度条区域包裹在 `#transferProgressBarSection` 中，新增 `#transferMessage` 作为独立消息容器

```
<!-- 原结构 -->
<div id="transferProgress">
  <div> ...进度条... </div>
  <button>取消传输</button>
</div>

<!-- 新结构 -->
<div id="transferProgress">
  <!-- 进度条区域：固定，不被替换 -->
  <div id="transferProgressBarSection">
    <div class="d-flex justify-content-between mb-1">
      <span id="transferFileName"></span>
      <span id="transferPercent">0%</span>
    </div>
    <div class="progress">
      <div class="progress-bar progress-bar-striped progress-bar-animated"
           id="transferProgressBar" role="progressbar" style="width: 0%"></div>
    </div>
    <div class="mt-2">
      <button class="btn btn-danger btn-sm" id="cancelTransferBtn">取消传输</button>
    </div>
  </div>
  <!-- 消息区域：仅用于渲染成功/失败/取消消息 -->
  <div id="transferMessage"></div>
</div>
```

### 2. JavaScript 修复

- [x] 2.1 修改 `showImportSuccess()`：替换 `#transferProgress.innerHTML = ...` 为 `#transferMessage.innerHTML = ...`，同时更新进度条样式（100%/绿色）和禁用取消按钮
- [x] 2.2 修改 `showTransferError()`：替换 `#transferProgress.innerHTML = ...` 为 `#transferMessage.innerHTML = ...`，进度条变红，禁用取消按钮
- [x] 2.3 修改 `showExportSuccess()`：替换 `#transferProgress.innerHTML = ...` 为 `#transferMessage.innerHTML = ...`，更新进度条样式（100%/绿色）和禁用取消按钮
- [x] 2.4 修改 `resetTransferCard()`：重置进度 0%、清除 progress bar class（移除 bg-success/bg-danger）、清空 `#transferMessage.innerHTML`、启用取消按钮、隐藏 transferCard；不再重建 `#transferProgress.innerHTML`
- [x] 2.5 修改取消传输回调（`cancelTransferBtn` click handler）：取消成功后，进度条变黄，`#transferPercent` 显示"已取消"，在 `#transferMessage` 中添加关闭按钮
