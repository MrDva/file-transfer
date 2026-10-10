# 任务清单：fix-ios-chrome-upload

## 1. 复现与 RED 证据固化

- [x] 1.1 启动应用（`mvn spring-boot:run`），用 Playwright 页面级插桩（影子 `input.click`）复现"一次点击 = 2 次 `fileInput.click()`"
- [x] 1.2 记录对照证据：Chromium 下 2 次请求仅 1 次 `filechooser` 事件；移动 UA/视口下上传返回 200；按钮命中测试正常

## 2. 修复 `upload.html` 的双重激活

- [x] 2.1 `#fileInput` 由 `display:none` 改为覆盖 `#uploadArea` 的隐形覆盖层（`.upload-area{position:relative}` + `.upload-input{position:absolute;inset:0;opacity:0;cursor:pointer}`）
- [x] 2.2 删除 `uploadArea.addEventListener('click', () => fileInput.click())`；「选择文件」按钮改为 `type="button"` 且 `pointer-events:none` 保留视觉
- [x] 2.3 确认保留 `dragover`/`dragleave`/`drop` 监听与 `selectFile()`/`uploadFile()` 等逻辑不变（仅结构层调整）

## 3. GREEN 断言与回归

- [x] 3.1 探针复测：一次点击/轻触后编程式 `click()` 调用数为 **0**，且 `elementFromPoint(区域中心)` 命中 `#fileInput`
- [x] 3.2 端到端回归：`setInputFiles` → `POST /api/files/upload` 返回 200 且页面显示"上传成功！"；`private` 开关路径仍正常
- [x] 3.3 静态检查：`grep -c "fileInput.click()" src/main/resources/templates/upload.html` 结果为 0
- [x] 3.4 `mvn -q compile` 与 `mvn test` 全绿（前端改动不应破坏现有用例）
- [x] 3.5 新增 JUnit 模板不变量回归测试 `UploadPageTemplateTest`（修复前 4/4 失败 = RED，修复后全绿 = GREEN）

## 4. 实机验证（用户执行）

- [x] 4.1 iPhone Chrome：选择照片（相机/相册）→ 出现文件信息 → 上传成功
- [x] 4.2 iPad Chrome：选择非图片文件 → 出现文件信息 → 上传成功
- [x] 4.3 桌面 Chrome 与 Android Chrome 回归无异常（行为不变）

## 5. verify 阶段发现的偏差修复（覆盖层命中范围 ≠ 边框盒）

- [x] 5.1 新增 RED 断言：`.upload-input` 的 inset 必须等于 `.upload-area` 边框宽度的负值（`UploadPageTemplateTest.stylesShouldSupportNativeActivation`，修复前 1/4 失败）
- [x] 5.2 修复 `.upload-input`：`inset: 0` → `inset: -2px`，并移除与 `inset` 冲突的 `width/height: 100%`（同时书写会忽略 right/bottom 偏移）
- [x] 5.3 探针复测：覆盖层矩形与 `#uploadArea` 边框盒完全一致（`coversArea=true`），且 Tab 可聚焦 + Enter 打开原生选择器
- [x] 5.4 端到端复测：4 种配置下编程式 `click()`=0、原生选择器事件=1、上传/拖拽/私密分享均 200；`mvn test` 91/91 全绿；探针残留文件 0
- [x] 5.5 更新 `design.md` D1 片段并记录该偏差的成因与锁定方式（供归档时设计文档漂移评估）
