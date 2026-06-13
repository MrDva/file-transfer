---
comet_change: fix-usb-transfer-card-dom-not-responding
role: technical-design
canonical_spec: openspec
archived-with: 2026-06-13-fix-usb-transfer-card-dom-not-responding
status: final
---

# USB 传输进度卡片 DOM 持久性修复

## 问题

USB 传输页面（usb.html）每次传输完成后，`showImportSuccess()`、`showTransferError()`、`showExportSuccess()` 通过 `#transferProgress.innerHTML = '...'` 替换整个进度区域，导致 `#transferFileName`、`#transferProgressBar`、`#transferPercent`、`#cancelTransferBtn` 被从 DOM 删除。再次点击导入/导出时 `getElementById()` 返回 `null`，操作静默失败。

## 方案

将传输卡片的进度区域拆分为两个独立 DOM 容器：

### HTML 结构调整

```html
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

### JS 改动

| 函数 | 原行为 | 新行为 |
|------|--------|--------|
| `showImportSuccess()` | 替换 `#transferProgress.innerHTML` | 渲染 `#transferMessage.innerHTML`，同时更新进度条样式为 100%/绿色 |
| `showTransferError()` | 替换 `#transferProgress.innerHTML` | 渲染 `#transferMessage.innerHTML`，进度条变红 |
| `showExportSuccess()` | 替换 `#transferProgress.innerHTML` | 渲染 `#transferMessage.innerHTML`，进度条 100%/绿色 |
| `resetTransferCard()` | 重建 `#transferProgress.innerHTML` | 进度 0% + 清空 `#transferMessage` + 启用取消按钮 |
| cancelled 回调 | 替换 `#transferProgress.innerHTML` | 渲染 `#transferMessage.innerHTML` + 进度条变黄 |

### 细节

- 成功/失败后，取消按钮 disabled 属性设置为 true（保持现有行为）
- `resetTransferCard()` 还要清除 progress bar 的 bg-success/bg-danger 额外 class，恢复 animated class
- `importFile()` 和 `exportToUsb()`/`confirmExportBtn`/`confirmCreateDirBtn` 在开始新传输时不需要特殊处理——它们直接设置 `#transferFileName.textContent`、进度等，DOM 元素始终存在

## 影响范围

仅 `src/main/resources/templates/usb.html`，无后端变更。
