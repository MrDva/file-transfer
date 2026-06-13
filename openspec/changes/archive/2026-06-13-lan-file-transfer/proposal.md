## Why

在局域网环境下，多台电脑之间互相传输文件是一个常见需求。现有方案（U盘、网盘、即时通讯工具）要么操作繁琐，要么需要外网连接。本应用提供一个轻量级的 Spring Boot Web 应用，在局域网内任何设备打开浏览器即可上传和下载文件，实现零配置、零依赖的文件互传。

## What Changes

- 新增一个 Spring Boot Web 应用，提供局域网内的文件上传和下载服务
- 提供 Web 页面（Thymeleaf + Bootstrap），浏览器打开即用，无需安装客户端
- 支持两种文件分享模式：
  - **公共共享区**：上传的文件在首页列表中展示，所有人可见可下载
  - **私密分享**：上传时可选"私密"模式，生成专属链接，仅知道链接者可访问
- 文件上传带进度条显示
- 支持文件删除（任何人可删除，适合个人使用场景）
- 文件大小限制可配置（默认 500MB）
- 一键启动：`java -jar` 即可运行

## Capabilities

### New Capabilities
- `file-upload`: 文件上传功能，支持拖拽/选择文件上传，带进度条，支持公共和私密两种模式
- `file-download`: 文件下载功能，支持公共文件列表下载和私密链接下载
- `file-management`: 文件管理功能，包括文件列表展示、文件删除

### Modified Capabilities

（无，这是一个全新项目）

## Impact

- 新建 Spring Boot 3.x 项目，使用以下依赖：
  - Spring Web（REST API + MVC）
  - Thymeleaf（服务端模板引擎）
  - Spring Boot DevTools（开发时热重载）
- 文件存储于本地文件系统，元信息使用 H2 数据库或 JSON 索引
- 前端使用 Thymeleaf + Bootstrap 5 + 原生 JavaScript
- 无外部依赖，单 jar 包部署
