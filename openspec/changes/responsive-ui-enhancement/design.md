## Context

目前项目有 6 个 Thymeleaf 模板页面，均使用 Bootstrap 5.3 作为 CSS 框架。所有页面在桌面端（>768px）显示良好，但在移动设备（≤768px）上存在导航按钮拥挤、表格列过多无法完整显示、间距/字号偏大等问题。聊天页面已有部分响应式代码，其他页面基本没有针对移动端的优化。

## Goals / Non-Goals

**Goals:**
- 所有 6 个页面在 375px~768px 宽度的移动设备上获得友好的浏览和操作体验
- 桌面端（>768px）布局完全保持不变
- 所有改动仅限于 CSS 样式和 HTML class 调整，不触及功能逻辑

**Non-Goals:**
- 不修改后端 Java 代码（Controller、Service、Model）
- 不修改 JavaScript 代码的功能逻辑（只可能修改 class 切换相关代码）
- 不替换或升级 Bootstrap 版本
- 不新增页面或功能

## Decisions

### 1. 响应式策略：纯 CSS 媒体查询 + Bootstrap 响应式工具类

| 方案 | 优缺点 |
|------|--------|
| ✅ **CSS 媒体查询 + Bootstrap 工具类** | 零侵入，只在已有页面添加 CSS 块，100% 向后兼容 |
| ❌ 引入独立移动端页面 | 维护成本翻倍，不推荐 |
| ❌ 使用 JS 检测设备动态调整 | 增加复杂度，闪烁问题 |

**选择：** 在每个页面的 `<style>` 块末尾追加 `@media (max-width: 768px)` 媒体查询，配合 Bootstrap 内置的 `table-responsive`、`flex-wrap`、`gap-*` 等工具类。

### 2. 表格处理策略

| 场景 | 处理方式 |
|------|---------|
| 数据列较多（操作列 2-3 个） | 用 `.table-responsive` 包裹，支持水平滑动 |
| 表格内部操作按钮过多 | 在手机上按钮改为 `btn-sm`，操作列按钮间距 `gap-1` |

### 3. 导航按钮组策略

首页和子页面的顶部导航按钮（btn-lg）在手机上改为：
- 移除 `btn-lg` 的固定类 → 使用 `btn` + 媒体查询中 `font-size/padding` 控制
- 使用 `flex-wrap` 实现自动换行
- 使用 `gap-2` 控制间距

### 4. 聊天页面

已有侧边栏滑动（`position: fixed` + `transform: translateX`）和遮罩层，需优化：
- 消息气泡在手机上 max-width 保持 85%
- 输入区间距缩小
- 键盘弹出时视觉视口适配优化

### 5. 上传页面

- 拖拽区域 `padding: 60px 40px` 缩小为 `padding: 30px 20px`
- 上传图标字体缩小
- 按钮保持全宽

### 6. USB 蓝牙公共模式

两者都有大量表格展示。统一策略：
- 所有 `<table>` 用 `<div class="table-responsive">` 包装
- 操作列按钮在手机上使用 `btn-sm`

## Risks / Trade-offs

| 风险 | 缓解措施 |
|------|---------|
| [CSS 覆盖冲突] 新增媒体查询样式意外覆盖桌面端样式 | 所有手机样式仅在 `@media (max-width: 768px)` 内生效，不影响桌面端 |
| [业务功能受影响] 修改 HTML class 导致 JS 事件绑定失效 | 不动 id/class 结构（除响应式工具类外），每个修改后手动检查 JS 绑定 |
| [浏览器兼容] 某些旧浏览器不支持 CSS 变量与弹性布局 | 项目使用 Bootstrap 5，已支持 IE 11+ |

## Migration Plan

1. 每次修改一个页面，完成后本地编译验证（`mvn compile`）
2. 修改顺序：index → share → upload → bluetooth → usb → chat（从简单到复杂）
