---
comet_change: responsive-ui-enhancement
role: technical-design
canonical_spec: openspec
---

# 响应式 UI 改造设计

## 概述

对项目 6 个 Thymeleaf 模板页面添加移动端响应式适配，使页面在 ≤768px 宽度的设备上获得良好显示效果。仅修改 CSS 和 HTML class，不改任何业务逻辑。

## 改造方案

### 通用规则

所有手机端样式写在 `@media (max-width: 768px)` 媒体查询内，不影响桌面端。

### 1. 首页（index.html）

**导航按钮区**（第 43-47 行）：
- 添加 `flex-wrap gap-2` 到按钮容器
- `btn-lg` 在手机上改为缩小版：`padding: 0.4rem 0.6rem; font-size: 0.85rem;`

**操作列**（第 82-89 行）：
- 预览/下载/删除三个按钮 → 手机上 `btn-sm`
- 按钮间距 `me-1` 在手机上缩小

### 2. 私密分享（share.html）

**卡片容器**（第 12 行）：
- `py-5` → 手机上 `py-3`
- 锁定图标 `font-size: 4rem` → 手机上 `2.5rem`

**按钮组**（第 33-45 行）：
- 去掉 `btn-lg` 固定类，用 CSS 控制桌面尺寸
- 手机上按钮 padding/font-size 缩小

### 3. 上传（upload.html）

**拖拽区域**（第 12 行）：
- `padding: 60px 40px` → 手机上 `padding: 30px 20px`

**上传图标**（第 27 行）：
- `font-size: 4rem` → 手机上 `font-size: 2.5rem`

**进度条**（第 31 行）：
- `height: 30px` → 手机上 `height: 20px`

**结果按钮**（第 115-116 行）：
- "返回首页"+"继续上传"在手机上 `d-block` 堆叠，间距调整

### 4. 蓝牙（bluetooth.html）

**发送文件表单**（第 109-133 行）：
- 原有 `col-md-6`、`col-md-4`、`col-md-2` → 手机上全部 `col-12`
- 每次只显示一个下拉选择，方便手指操作

**表格操作按钮**（第 178-181 行）：
- 下载+删除按钮保持 `btn-sm`，手机上 `gap-1`

### 5. USB（usb.html）

**设备卡片网格**（第 339 行 `col-md-6`）：
- 手机上改为 `col-12` 单列

**文件浏览器操作列**（第 431-435 行）：
- 目录的"打开"+"复制路径"按钮组：手机上 `btn-sm`，保留并排

**传输进度卡片**（第 208 行）：
- 手机上 padding 适当缩小

### 6. 聊天（chat.html）

**iOS 安全区适配**：
- `.input-area` 追加 `padding-bottom: calc(15px + env(safe-area-inset-bottom))`
- `.nav-bar` 追加 `padding-top: env(safe-area-inset-top)`

**键盘弹出优化**（第 638-668 行）：
- 现有 visualViewport 逻辑基本正确
- 追加 `position: static` 回退处理，避免 iOS Safari 键盘关闭后布局错位

**消息列表**（第 228 行）：
- 手机上 `padding: 10px`（已有） → 不变

### 无 spec 变更

本次为纯 UI 改造，不涉及 OpenSpec delta spec 变更。

## 实现顺序

按复杂度递增：share → upload → index → bluetooth → usb → chat
