## 1. HTML 结构调整

- [ ] 1.1 在 `#transferProgress` 中分离进度条区域（`#transferProgressBarSection`）和消息区域（`#transferMessage`），进度条元素（progress bar、文件名标签、百分比标签、取消按钮）保持固定 ID 且不被替换

## 2. JavaScript 修复

- [ ] 2.1 修改 `showImportSuccess()`：不再替换整个 `#transferProgress` 的 innerHTML，改为向 `#transferMessage` 渲染成功消息，保留进度条 DOM 元素
- [ ] 2.2 修改 `showTransferError()`：不再替换整个 `#transferProgress` 的 innerHTML，改为向 `#transferMessage` 渲染错误消息，保留进度条 DOM 元素
- [ ] 2.3 修改 `showExportSuccess()`：不再替换整个 `#transferProgress` 的 innerHTML，改为向 `#transferMessage` 渲染成功消息，保留进度条 DOM 元素
- [ ] 2.4 修改 `resetTransferCard()`：重置进度为 0%、重置进度条样式、清除消息区域内容、启用取消按钮，不再重建整个 `#transferProgress` 的 innerHTML
- [ ] 2.5 修改取消传输回调（`pollTransferProgress` 中的 cancelled 分支）：改为向 `#transferMessage` 渲染取消消息，保留进度条 DOM 元素
