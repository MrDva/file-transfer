## Context

当前局域网文件传输工具（Spring Boot 3.2 + Thymeleaf + Bootstrap 5）的文件管理功能仅提供下载和删除操作。用户希望在文件列表中通过模态框直接预览常见格式的文件内容。

现有架构：
- **后端**：Spring Boot REST API，`FileController` 处理 `/api/files/*` 请求，`FileService` 管理文件存储与元数据
- **前端**：Thymeleaf 模板 + Bootstrap 5，`index.html` 展示公共文件列表，`share.html` 展示私密文件页面
- **文件存储**：本地文件系统，路径由 `file.upload-dir` 配置

本次新增预览能力涉及新增后端 API、新的 Service 层逻辑，以及前端 Modal 组件。

## Goals / Non-Goals

**Goals:**
- 提供文件预览 API `/api/files/{id}/preview`，根据 MIME 类型返回不同格式的响应
- 支持图片（jpg/png/gif/bmp/webp/svg）、文本（txt/log/csv/code等）、PDF、音视频（mp3/mp4）四类预览
- 文本文件预览支持编码检测（UTF-8/GBK/GB2312 等）和大小限制
- 预览大小限制可通过配置文件调整，默认 10MB
- 首页文件列表（index.html）操作列新增"预览"按钮
- 私密分享页面（share.html）新增"预览"按钮
- 统一的预览模态框组件，复用前端逻辑

**Non-Goals:**
- 不支持 Office 文档（docx/xlsx/pptx）的在线预览
- 不支持文件编辑
- 不支持蓝牙页面（bluetooth.html）和 USB 页面（usb.html）的预览适配（留作第二阶段）
- 不涉及文件存储结构的变更
- 不涉及用户认证/权限系统的变更

## Decisions

### Decision 1: 预览 API 设计

```
GET /api/files/{id}/preview
```

**选择理由**：
- 与现有下载 API `GET /api/files/{id}` 路径一致，语义清晰
- 对图片、PDF、音视频：返回文件流，设置 `Content-Disposition: inline` 让浏览器直接渲染
- 对文本：返回 JSON `{ "type": "text", "content": "...", "truncated": true/false }`
- 对不支持的格式：返回 400 + 错误信息 JSON

**响应格式：**

| 文件类型 | HTTP Status | Content-Type | 响应体 |
|---------|------------|-------------|--------|
| 图片 | 200 | image/* | 文件二进制流 |
| PDF | 200 | application/pdf | 文件二进制流 |
| 音视频 | 206 | audio/* / video/* | 部分内容（支持 Range 请求） |
| 文本 | 200 | application/json | `{"type":"text", "content":"...", "truncated":false}` |
| 不支持 | 400 | application/json | `{"error":"Unsupported file type for preview"}` |

### Decision 2: 文本编码检测方案

**选择**：使用 Apache Tika

**理由**：
- 与使用 juniversalchardet 相比，Tika 是 Apache 生态的标准工具，与 Spring Boot 兼容性好
- 不仅能检测编码，还能检测 MIME 类型（后续可扩展）
- 社区活跃，维护稳定
- 依赖：`tika-core` 即可，不需要 `tika-app` 或 `tika-parsers`（那会引入大量解析器依赖）

### Decision 3: 预览 Service 层设计

新建 `PreviewService`，职责分离：

```
FileController (API 路由)
  └─> PreviewService (预览逻辑)
        ├─> 判断文件类型
        ├─> 图片/PDF/音视频 → 返回 Resource 流
        └─> 文本 → 检测编码 → 读取内容 → 截断处理 → 返回字符串
```

**理由**：
- 不把预览逻辑放在 FileService 中，职责分离更清晰
- PreviewService 只负责"如何预览"，FileService 继续负责"文件管理"
- FileController 保持轻量，只做路由和响应构建

### Decision 4: 模态框实现方案

**选择**：单模态框 + 动态内容切换

```html
<!-- 预览模态框（各页面复用） -->
<div class="modal fade" id="previewModal">
  <div class="modal-dialog modal-xl">
    <div class="modal-content">
      <div class="modal-header">
        <h5 class="modal-title" id="previewTitle"></h5>
        <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
      </div>
      <div class="modal-body" id="previewBody">
        <!-- 动态渲染：img / pre / iframe / video / audio / 错误提示 -->
      </div>
    </div>
  </div>
</div>
```

**理由**：
- Bootstrap 5 原生 Modal 支持，无需额外依赖
- 单个模态框 ID 统一，`index.html` 和 `share.html` 共用同一段模态框 HTML
- 通过 CSS class `modal-xl` 提供足够大的预览空间
- 关闭模态框时自动暂停媒体播放（通过 JS 清理）

### Decision 5: 文本预览大小限制

**选择**：Spring `@Value` 注入配置

```yaml
file:
  preview-max-size: 10485760  # 10MB (默认值)
```

- 配置值以字节为单位（与 Spring 的 `spring.servlet.multipart.max-file-size` 风格一致）
- 读取时使用 `RandomAccessFile` 或 `FileChannel`，只读取前 N 字节，避免全量加载大文件
- 截断提示国际化：`"\n\n... (文件过大，仅显示前 X MB)"`

### Decision 6: 音视频预览的特殊处理

**选择**：Node.js 风格的范围请求不做特殊处理，通过 Spring 的 `ResourceRegion` 或 `InputStreamResource` 直接返回文件流

**理由**：
- 大多数现代浏览器支持 Range 请求，Spring 的 `Resource` 实现已原生支持 `InputStreamResource` 的随机部分读取
- 简单场景下直接返回整个文件流即可，浏览器会自行处理缓存和分段请求
- 对于局域网场景，网络延迟低，直接流式传输体验更好

## Data Flow

```
用户点击"预览"按钮
      │
      ▼
前端获取文件 ID 和 MIME 类型
      │
      ▼
发送 GET /api/files/{id}/preview
      │
      ▼
FileController → PreviewService
      │
      ├─ 图片/PDF → 返回 Resource (Content-Disposition: inline)
      ├─ 音视频 → 返回 Resource (Content-Disposition: inline)
      └─ 文本 → Tika 检测编码 → 读取内容 → 截断处理 → 返回 JSON
      │
      ▼
前端根据响应类型渲染模态框内容
      │
      ├─ image/* → <img src="...">
      ├─ application/pdf → <iframe src="...">
      ├─ audio/* → <audio controls src="...">
      ├─ video/* → <video controls src="...">
      ├─ text → <pre>...</pre>
      └─ error → 提示信息
```

## Risks / Trade-offs

| 风险 | 缓解措施 |
|------|---------|
| **文本编码检测不准确** | Tika 编码检测准确率较高，对于非常罕见的编码可 fallback 到 UTF-8 |
| **大文本文件预览导致 OOM** | 10MB 默认上限 + 可配置，且使用 `FileChannel.read(ByteBuffer.allocate(maxSize))` 精确控制内存 |
| **PDF 在某些浏览器中直接下载而非预览** | Content-Disposition: inline 已设置。Safari 的兼容性问题较小，留待后续处理 |
| **音视频大文件流式传输占用带宽** | 局域网场景带宽充足（通常千兆），且浏览器会自动处理缓存 |
| **Tika 依赖增加 jar 体积** | 仅引入 `tika-core`（约 200KB），不引入 `tika-parsers` 或 `tika-app`，影响极小 |

## Migration Plan

1. 在 `pom.xml` 添加 Apache Tika 依赖
2. 在 `application.yml` 添加 `file.preview-max-size` 配置
3. 新建 `PreviewService.java` 实现预览逻辑
4. 在 `FileController.java` 新增预览 API 端点
5. 在 `index.html` 添加预览按钮 + 预览模态框
6. 在 `share.html` 添加预览按钮 + 预览模态框
7. 编译测试：`mvn compile`
8. 运行验证：启动应用测试各类型文件预览

**回滚策略**：移除新增的 preview API 路由和前端按钮，回退代码即可。无数据迁移风险。
