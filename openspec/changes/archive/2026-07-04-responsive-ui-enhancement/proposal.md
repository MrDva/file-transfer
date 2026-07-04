## Why

所有 Thymeleaf 模板页面在手机（≤768px 宽度）上显示不友好：导航按钮组拥挤重叠、表格列过多无法完整显示、间距/字号/按钮尺寸偏大导致内容被压缩。需统一进行响应式改造，使电脑版和手机版都能获得良好的浏览和操作体验。

## What Changes

对以下 6 个页面添加 CSS 媒体查询（`@media (max-width: 768px)`）和响应式布局调整，不修改任何业务逻辑和功能行为：

1. **index.html（首页）**：导航按钮组在手机上自动换行缩小尺寸，文件列表表格支持水平滚动
2. **chat.html（聊天）**：侧边栏滑动交互优化，输入区域在键盘弹出时更好适配
3. **share.html（私密分享）**：整体布局间距在手机上适当缩小
4. **upload.html（上传文件）**：拖拽区域 padding 缩小，按钮尺寸自适应
5. **usb.html（USB 传输）**：文件浏览/服务器文件列表表格在手机上支持水平滚动，操作按钮自适应
6. **bluetooth.html（蓝牙传输）**：发送表单列布局在手机上自动堆叠，文件列表表格水平滚动

所有改动仅限：
- CSS 媒体查询块
- HTML class 调整（如响应式网格）
- 添加 `table-responsive` 包装或水平滚动容器
- 按钮组的 `gap`/`wrap` 样式

不涉及：
- 后端 Java 代码
- JavaScript 功能逻辑
- API 调用
- 数据库

## Capabilities

### New Capabilities
（无 — 纯 UI 改造，不新增能力）

### Modified Capabilities
（无 — 不改变任何 spec 级别的需求）

## Impact

- **唯一改动文件**：6 个 Thymeleaf 模板文件（`src/main/resources/templates/` 目录下）
- **零功能影响**：所有按钮事件、表单提交、API 请求、路由链接均保持不变
- **渐进增强**：桌面端（>768px）布局完全不变，移动端（≤768px）自动应用优化样式
