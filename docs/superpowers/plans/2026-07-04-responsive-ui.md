---
change: responsive-ui-enhancement
design-doc: docs/superpowers/specs/2026-07-04-responsive-ui-design.md
base-ref: d1421f9df6d875826c064c375d944173c48ad8ac
---

# Responsive UI Enhancement Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Add `@media (max-width: 768px)` responsive CSS to all 6 Thymeleaf templates so mobile browsers display a comfortable, finger-friendly layout without altering desktop appearance.

**Architecture:** Each template gets a new `@media` block appended to its existing `<style>` section. No JS/logic changes. Bootstrap 5.3.3 utility classes adjusted via responsive-prefix variants (e.g., `btn-sm` → used selectively; `col-md-6` → add mobile override via inline `col-12`).

**Tech Stack:** Bootstrap 5.3.3, Thymeleaf, CSS3 media queries

**Files Modified:**
- `src/main/resources/templates/share.html`
- `src/main/resources/templates/upload.html`
- `src/main/resources/templates/index.html`
- `src/main/resources/templates/bluetooth.html`
- `src/main/resources/templates/usb.html`
- `src/main/resources/templates/chat.html`

---

### Task 1: share.html — 私密分享页面响应式

**Files:**
- Modify: `src/main/resources/templates/share.html`

**Changes needed:**
1. Delete `btn-lg` from both buttons (第 33-39 行) — 桌面保留大按钮通过媒体查询找不到，改用自定义 CSS 样式
2. Add mobile media query block at end of `<style>` section

- [ ] **追加 `@media (max-width: 768px)` 到 `<style>` 末尾**

Open file `src/main/resources/templates/share.html`, find the existing `<style>` section (currently empty after the meta tag, as share.html has no `<style>` block), and add a `<style>` block before `</head>` then add:

```html
<style>
    .share-card { padding-top: 3rem !important; padding-bottom: 3rem !important; }
    .share-lock-icon { font-size: 4rem; }
    @media (max-width: 768px) {
        .share-card { padding-top: 1.5rem !important; padding-bottom: 1.5rem !important; }
        .share-lock-icon { font-size: 2.5rem; }
    }
</style>
```

Then update the existing inline styles to use these classes:
- Change `style="font-size: 4rem;"` on the lock icon to `class="share-lock-icon"`
- Add `class="share-card"` to the card div

- [ ] **Commit Task 1**

```bash
git add src/main/resources/templates/share.html
git commit -m "feat: responsive share.html for mobile view"
```

- [ ] **验证：启动应用并检查 share.html 手机布局**

```bash
cd /home/jy/project/java/file-transfer && mvn spring-boot:run -q &
sleep 8
curl -s http://localhost:8080/share/TEST | head -50
```

在浏览器 DevTools（F12）切换至手机模式（375px 宽度），确认：
- 锁图标缩小
- 卡片上下 padding 减少
- 按钮尺寸适合手指点击
- 返回首页链接可点击
- 桌面端（>768px）布局不变

---

### Task 2: upload.html — 上传页面响应式

**Files:**
- Modify: `src/main/resources/templates/upload.html`

- [ ] **追加手机端媒体查询到 `<style>` 末尾**

Add to the existing `<style>` block (before `</style>`):

```css
@media (max-width: 768px) {
    .upload-area { padding: 30px 20px !important; }
    .upload-area .upload-icon { font-size: 2.5rem !important; }
    .progress { height: 20px !important; }
}
```

- [ ] **调整上传结果按钮桌面/手机布局**

Find the div inside `#resultCard` containing the buttons (lines 114-117). Change from:
```html
<div class="mt-3">
    <a href="/" class="btn btn-primary">返回首页</a>
    <button class="btn btn-outline-secondary ms-2" onclick="resetUpload()">继续上传</button>
</div>
```
To:
```html
<div class="mt-3 d-flex flex-wrap gap-2 justify-content-center">
    <a href="/" class="btn btn-primary">返回首页</a>
    <button class="btn btn-outline-secondary" onclick="resetUpload()">继续上传</button>
</div>
```

- [ ] **Commit Task 2**

```bash
git add src/main/resources/templates/upload.html
git commit -m "feat: responsive upload.html for mobile view"
```

- [ ] **验证：启动应用并检查 upload.html 手机布局**

在浏览器 DevTools（375px 宽度）打开 `/upload`，确认：
- 拖拽区域 padding 缩小，不再占满屏幕
- 上传图标变小
- 进度条高度减少
- 结果页"返回首页"和"继续上传"按钮堆叠排列，间距合理
- 桌面端（>768px）布局不变

---


### Task 3: index.html — 首页响应式

**Files:**
- Modify: `src/main/resources/templates/index.html`

- [ ] **修改导航按钮容器支持 flex-wrap**

Find the div with classes `d-flex align-items-center justify-content-between` (header section, line 37). Change the desktop header button container to wrap. Actually, the header uses `d-flex align-items-center justify-content-between`. The buttons are in the second `<div>` on line 42. Add `flex-wrap gap-2` to that div:

Find:
```html
<div>
    <a href="/bluetooth" class="btn btn-outline-primary btn-lg me-2">📶 蓝牙</a>
    <a href="/usb" class="btn btn-outline-info btn-lg me-2">🔌 USB</a>
    <a href="/chat" class="btn btn-outline-success btn-lg me-2">💬 聊天</a>
    <a href="/upload" class="btn btn-primary btn-lg">📤 上传文件</a>
</div>
```

Change to:
```html
<div class="d-flex flex-wrap gap-2">
    <a href="/bluetooth" class="btn btn-outline-primary btn-lg">📶 蓝牙</a>
    <a href="/usb" class="btn btn-outline-info btn-lg">🔌 USB</a>
    <a href="/chat" class="btn btn-outline-success btn-lg">💬 聊天</a>
    <a href="/upload" class="btn btn-primary btn-lg">📤 上传文件</a>
</div>
```

- [ ] **追加手机端媒体查询到 `<style>` 末尾**

Add to the existing `<style>` block before `</style>`:

```css
@media (max-width: 768px) {
    .btn-lg { padding: 0.4rem 0.6rem; font-size: 0.85rem; }
}
```

- [ ] **缩小表格操作列按钮间距**

Find the `<td>` with 3 action buttons (preview, download, delete — lines 82-89). Add a `gap-1` class to the button container. The buttons are wrapped in the `<td>` element. Wrap them in a `<div class="d-flex flex-wrap gap-1">`:

Change from:
```html
<td>
    <button class="btn btn-sm btn-info me-1 preview-btn"
            th:data-id="${file.id}"
            th:data-name="${file.originalName}"
            th:data-type="${file.contentType}">👁️ 预览</button>
    <a th:href="@{'/api/files/' + ${file.id}}" class="btn btn-sm btn-success me-1">📥 下载</a>
    <button class="btn btn-sm btn-outline-danger delete-btn"
            th:data-id="${file.id}"
            th:data-name="${file.originalName}">🗑️ 删除</button>
</td>
```
To:
```html
<td>
    <div class="d-flex flex-wrap gap-1">
        <button class="btn btn-sm btn-info preview-btn"
                th:data-id="${file.id}"
                th:data-name="${file.originalName}"
                th:data-type="${file.contentType}">👁️ 预览</button>
        <a th:href="@{'/api/files/' + ${file.id}}" class="btn btn-sm btn-success">📥 下载</a>
        <button class="btn btn-sm btn-outline-danger delete-btn"
                th:data-id="${file.id}"
                th:data-name="${file.originalName}">🗑️ 删除</button>
    </div>
</td>
```

- [ ] **Commit Task 3**

```bash
git add src/main/resources/templates/index.html
git commit -m "feat: responsive index.html for mobile view"
```

- [ ] **验证：启动应用并检查 index.html 手机布局**

在浏览器 DevTools（375px 宽度）打开 `/`，确认：
- 导航按钮自动换行，不溢出屏幕
- 按钮尺寸缩小，适合手指点击
- 表格操作列（预览/下载/删除）间距合理，不挤在一起
- 右上角文件计数徽章显示正常
- 桌面端（>768px）布局不变

---


### Task 4: bluetooth.html — 蓝牙页面响应式

**Files:**
- Modify: `src/main/resources/templates/bluetooth.html`

- [ ] **修改发送文件表单为手机堆叠布局**

Find the row with `row g-3` containing col-md-6/4/2 (lines 109-133). Add responsive col class override:

Change:
```html
<div class="row g-3">
    <div class="col-md-6">
```
To:
```html
<div class="row g-3">
    <div class="col-md-6 col-12">
```

Change:
```html
    <div class="col-md-4">
```
To:
```html
    <div class="col-md-4 col-12">
```

Change:
```html
    <div class="col-md-2 d-flex align-items-end">
```
To:
```html
    <div class="col-md-2 d-flex align-items-end">
```

Also change the "发送" button's `w-100` is fine for mobile.

- [ ] **追加手机端媒体查询到 `<style>` 末尾**

Add to existing `<style>` block before `</style>`:

```css
@media (max-width: 768px) {
    .device-card { padding: 8px; }
    .status-badge { font-size: 0.7rem; }
}
```

- [ ] **Commit Task 4**

```bash
git add src/main/resources/templates/bluetooth.html
git commit -m "feat: responsive bluetooth.html for mobile view"
```

- [ ] **验证：启动应用并检查 bluetooth.html 手机布局**

在浏览器 DevTools（375px 宽度）打开 `/bluetooth`，确认：
- 发送文件表单的文件选择、设备选择、发送按钮垂直堆叠
- 每个表单元素占满屏幕宽度
- 状态徽章字体不溢出
- 页面整体不出现水平滚动条
- 桌面端（>768px）依然三列布局不变

---


### Task 5: usb.html — USB 页面响应式

**Files:**
- Modify: `src/main/resources/templates/usb.html`

- [ ] **修改设备卡片网格列数为手机单列**

Find the device card container where `col-md-6` is set (line 339 in JS-generated HTML). The col-md-6 is created dynamically in JS. Add a `<style>` override instead.

Add to existing `<style>` block before `</style>`:

```css
@media (max-width: 768px) {
    .device-card .card-body { padding: 0.75rem; }
    .file-table-actions .btn { font-size: 0.8rem; padding: 0.2rem 0.4rem; }
}
```

- [ ] **修改 JS 中设备卡片的网格列**

Find the line: `col.className = 'col-md-6 mb-3';` (line 339) and change to:
```js
col.className = 'col-md-6 col-12 mb-3';
```

- [ ] **修改传输进度卡片在手机上的 padding**

Find line 208 (`<div class="card" id="transferCard" style="display:none;">`). The ID is already there, no need to change. The `@media` CSS already handles it.

- [ ] **Commit Task 5**

```bash
git add src/main/resources/templates/usb.html
git commit -m "feat: responsive usb.html for mobile view"
```

- [ ] **验证：启动应用并检查 usb.html 手机布局**

在浏览器 DevTools（375px 宽度）打开 `/usb`，确认：
- 设备卡片改为单列布局
- 卡片 body padding 缩小
- 文件表格操作按钮不溢出
- 传输进度卡片不撑出屏幕
- 桌面端（>768px）依然两列布局不变

---

### Task 6: chat.html — 聊天页面 iOS 安全区 & 微调

**Files:**
- Modify: `src/main/resources/templates/chat.html`

- [ ] **追加 iOS 安全区和手机端微调到 `<style>`**

Add to existing `<style>` block before `</style>`:

```css
@supports (padding: env(safe-area-inset-bottom)) {
    .input-area { padding-bottom: calc(15px + env(safe-area-inset-bottom)) !important; }
    .nav-bar { padding-top: env(safe-area-inset-top); }
}
```

Also update the existing `@media (max-width: 768px)` block. Find `@media (max-width: 768px) {` at around line 206. Inside it, add:

```css
    .message { max-width: 90%; }
```

- [ ] **修复 iOS 键盘关闭后布局错位**

Find the visualViewport handler (lines 638-668). Update the "keyboard closed" restoration:

Find:
```js
} else {
    // Keyboard closed - restore
    document.body.style.height = '';
    document.body.style.position = '';
    document.body.style.top = '';
    document.body.style.width = '';
    document.querySelector('.nav-bar').style.position = '';
    document.querySelector('.nav-bar').style.top = '';
    document.querySelector('.nav-bar').style.zIndex = '';
}
```

Change to:
```js
} else {
    // Keyboard closed - restore
    document.body.style.height = '';
    document.body.style.position = '';
    document.body.style.top = '';
    document.body.style.width = '';
    const navBar = document.querySelector('.nav-bar');
    navBar.style.position = '';
    navBar.style.top = '';
    navBar.style.zIndex = '';
    // Force reflow for iOS Safari to recalculate layout
    document.body.style.overflow = '';
}
```

- [ ] **Commit Task 6**

```bash
git add src/main/resources/templates/chat.html
git commit -m "feat: responsive chat.html with iOS safe area and keyboard fix"
```

- [ ] **验证：启动应用并检查 chat.html 手机布局**

在浏览器 DevTools（375px 宽度）打开 `/chat`，确认：
- 消息气泡宽度不超过屏幕 90%
- 底部输入区域有 iOS 安全区 padding
- 顶部导航栏有 iOS 安全区 padding
- 键盘弹出/关闭后布局不跑偏
- 桌面端（>768px）布局不变

---

### Verify Build

- [ ] **Run Maven build to verify no errors**

```bash
cd /home/jy/project/java/file-transfer && mvn compile 2>&1 | tail -20
```

Expected: `BUILD SUCCESS`

- [ ] **最终全局验证**

启动应用后，在浏览器 DevTools 中：
1. 切换到手机模式（375px），逐一访问 `/`、`/upload`、`/share/TEST`、`/bluetooth`、`/usb`、`/chat`
2. 每个页面检查：无水平滚动条、按钮可点击、文字不溢出
3. 切换到桌面模式（1440px），检查到所有页面布局和改动前一致
4. 在真实手机浏览器中打开各页面做最终确认
