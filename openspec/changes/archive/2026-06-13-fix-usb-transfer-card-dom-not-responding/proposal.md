## Why

USB 传输页面（usb.html）在完成一次导入/导出后，进度区域的 DOM 元素被 `innerHTML` 替换销毁，导致用户无法再次点击导入或导出操作——点击按钮完全没有反应，只能刷新页面。这是一个纯前端 bug，严重影响用户连续操作体验。

## What Changes

- **修复 USB 传输进度区域的 DOM 持久性**：将进度条区域与状态消息区域分离，确保进度条 DOM 元素（progress bar、文件名标签、百分比标签、取消按钮）始终存在于 DOM 中，不被 `innerHTML` 替换销毁
- 所有传输状态反馈（成功/失败/已取消消息）通过独立的 `#transferMessage` 容器渲染，不破坏进度条 DOM
- `resetTransferCard()` 函数不再重建整个内 HTML，只重置进度状态和清空消息区域

## Capabilities

### New Capabilities
- (无新能力)

### Modified Capabilities
- `usb-file-transfer`: 前端传输进度 UI 的行为要求——传输卡片在每次操作后必须保持 DOM 元素持久性，确保后续操作仍然可用

## Impact

- 仅影响 `src/main/resources/templates/usb.html` 中的 JavaScript 代码和 HTML 结构
- 无后端影响
- 无 API 变化
