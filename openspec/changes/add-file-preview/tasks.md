## 1. 后端依赖与配置

- [x] 1.1 在 `pom.xml` 添加 Apache Tika Core 依赖 `org.apache.tika:tika-core`
- [x] 1.2 在 `application.yml` 添加 `file.preview-max-size` 配置项（默认 10485760 字节 = 10MB）

## 2. 后端预览 Service

- [x] 2.1 新建 `PreviewService.java` 类，注入 `FileService`，读取 `preview-max-size` 配置
- [x] 2.2 实现 `getPreview(FileMeta)` 方法：根据 MIME 类型分发到不同处理逻辑
- [x] 2.3 实现图片/PDF/音视频预览：返回 `Resource`，设置 `Content-Disposition: inline`
- [x] 2.4 实现文本预览：使用 Tika 检测编码 → `FileChannel` 读取内容 → 截断处理 → 返回结构化结果
- [x] 2.5 实现不支持的格式：返回错误信息

## 3. 后端预览 API

- [x] 3.1 在 `FileController.java` 新增 `GET /api/files/{id}/preview` 端点
- [x] 3.2 调用 `PreviewService` 处理预览逻辑，根据结果类型构建适当响应
- [x] 3.3 处理文件不存在、不支持格式等异常情况

## 4. 前端首页预览

- [x] 4.1 在 `index.html` 文件列表操作列，每行新增"预览"按钮（在下载按钮后面）
- [x] 4.2 在 `index.html` 添加预览模态框 HTML（`modal-xl` 尺寸）
- [x] 4.3 实现预览 JavaScript 逻辑：点击按钮 → 调用 API → 根据响应类型渲染模态框内容
- [x] 4.4 实现各类型渲染：`<img>` / `<pre>` / `<iframe>` / `<video>` / `<audio>` / 错误提示
- [x] 4.5 实现模态框关闭时停止媒体播放

## 5. 前端私密分享页预览

- [x] 5.1 在 `share.html` 新增"预览"按钮（在下载按钮旁边）
- [x] 5.2 在 `share.html` 添加预览模态框 HTML（可复用 `index.html` 的模态框结构）
- [x] 5.3 实现私密文件预览逻辑

## 6. 编译验证

- [x] 6.1 运行 `mvn compile` 确认编译通过
- [x] 6.2 运行 `mvn test` 确认测试通过
