---
comet_change: add-file-preview
role: technical-design
canonical_spec: openspec
archived-with: 2026-07-04-add-file-preview
status: final
---

# 文件预览功能 — Design Doc

## 概述

在局域网文件传输工具中增加文件预览功能，用户可在文件列表中点击"预览"按钮，通过模态框直接查看文件内容。支持图片、文本、PDF、音视频四类常见格式。

## 架构

```
浏览器 (index.html / share.html)
    │
    ├─ GET /api/files/{id}/preview ──── FileController.preview()
    │                                       │
    │                                       ▼
    │                                  PreviewService
    │                                       │
    │                         ┌─────────────┼─────────────┐
    │                         ▼             ▼             ▼
    │                     图片/PDF      音视频          文本
    │                     Resource      Resource    Tika检测编码
    │                     inline流      inline流    读取内容(≤10MB)
    │                                                 返回JSON
    │
    ▼
模态框渲染:
  ├─ <img>         — 图片
  ├─ <iframe>      — PDF
  ├─ <video>       — 视频
  ├─ <audio>       — 音频
  ├─ <pre>         — 文本内容
  └─ 提示信息      — 不支持格式
```

## 预览 API

**端点**: `GET /api/files/{id}/preview`

**响应格式**:

| 文件类型 | HTTP Status | Content-Type | 响应体 |
|---------|------------|-------------|--------|
| 图片 (jpg/png/gif/bmp/webp/svg) | 200 | image/* | 文件二进制流 (inline) |
| PDF | 200 | application/pdf | 文件二进制流 (inline) |
| 音视频 (mp3/mp4/webm/ogg) | 200 | audio/* / video/* | 文件二进制流 (inline) |
| 文本 (txt/log/csv/code/json/xml) | 200 | application/json | `{"type":"text", "content":"...", "truncated":false}` |
| 不支持格式 | 400 | application/json | `{"error":"Unsupported file type for preview"}` |
| 文件不存在 | 404 | application/json | `{"error":"File not found"}` |

## 关键技术决策

### PreviewService

新建 `PreviewService`，注入 `FileService` 和 `file.preview-max-size` 配置：

- `getPreviewResource(FileMeta)`: 图片/PDF/音视频 → 返回 `Resource` 并设置 `Content-Disposition: inline`
- `getPreviewText(FileMeta)`: 文本 → 返回 `PreviewTextResult` 对象（含 content/truncated）
- `isSupportPreview(String mimeType)`: 判断是否支持预览

### 文本编码检测

- 使用 Apache Tika Core 做编码检测
- 检测失败时 fallback 到 UTF-8
- 文件读取使用 `FileChannel` + `ByteBuffer.allocate(maxSize)`，精确控制内存

### 文本大小限制

- 配置项: `file.preview-max-size`（默认 10485760 = 10MB）
- 读取时只取前 N 字节，超出时设置 `truncated=true`
- 截断提示文案附在内容末尾

### 模态框

- Bootstrap 5 `modal-xl` 尺寸
- 单模态框 ID `#previewModal`，首页和分享页共用
- 按类型动态切换内容：`<img>` / `<iframe>` / `<video>` / `<audio>` / `<pre>` / 错误提示
- 关闭时停止音视频播放

## 测试策略

- **单元测试**: PreviewService（编码检测、大小限制、截断、MIME 判断）
- **集成测试**: FileController preview 端点
- **手动测试**: 各类型文件模态框渲染、关闭停播

## 边界条件

| 条件 | 处理方式 |
|------|---------|
| 文本编码检测失败 | fallback 到 UTF-8 |
| 文本超过预览大小 | 读取前 N 字节 + truncated 标记 |
| 超大图片 (>20MB) | 浏览器自行处理，不限制 |
| PDF 浏览器兼容 | Content-Disposition: inline，针对 Chrome/Firefox/Edge |
| Office 文档 | 返回"暂不支持预览此文件类型" |

## 实现计划

参考 `tasks.md`，按以下顺序实施：

1. pom.xml + application.yml 配置
2. PreviewService 实现
3. FileController preview 端点
4. index.html 预览按钮 + 模态框
5. share.html 预览按钮 + 模态框
6. 编译验证
