## Why

当前局域网文件传输工具仅支持文件的下载和删除操作，用户无法直接在页面上查看文件内容。对于图片、文本、PDF、音视频等常见格式，用户需要先下载到本地才能查看，流程繁琐。增加文件预览功能可以显著提升用户体验，让文件浏览更高效便捷。

## What Changes

- **新增文件预览 API**：`GET /api/files/{id}/preview` 根据文件类型返回预览内容或文件流
- **文件类型分类处理**：图片返回文件 URL，文本返回纯文本内容，PDF 返回文件流，音视频返回文件流
- **新增文本预览大小配置**：`file.preview-max-size` 可配置（默认 10MB），超出时仅显示前 10MB 并给出提示
- **首页文件列表新增"预览"按钮**：在 `index.html` 文件列表操作列添加预览按钮
- **私密分享页面新增"预览"按钮**：在 `share.html` 文件信息下方添加预览按钮
- **新增预览模态框**：公共预览 Modal 组件，支持展示图片、文本、PDF、音视频、不支持格式提示
- 无 Breaking Changes

## Capabilities

### New Capabilities
- `file-preview`: 文件预览能力，支持按文件类型分类展示图片、文本、PDF、音视频内容

### Modified Capabilities
<!-- 无现有 spec 的需求变更 -->

## Impact

- **新增后端 API**：`FileController.java` 新增 `GET /api/files/{id}/preview` 端点
- **新增配置项**：`application.yml` 新增 `file.preview-max-size` 配置
- **前端模板修改**：
  - `index.html`：文件列表操作列新增预览按钮 + 预览模态框
  - `share.html`：私密文件预览按钮 + 预览模态框
- **新增依赖**：如使用 Apache Tika 做文本编码检测，需在 `pom.xml` 添加依赖
