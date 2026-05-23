## 1. 项目初始化

- [ ] 1.1 使用 Spring Initializr 创建 Maven 项目骨架（Spring Boot 3.x, JDK 17）
- [ ] 1.2 配置 pom.xml 依赖（Spring Web, Thymeleaf, H2 Database, Spring Data JPA, DevTools）
- [ ] 1.3 配置 application.yml（上传大小限制、文件存储路径、H2 数据库、服务器端口）
- [ ] 1.4 创建项目包结构（controller, service, model, repository, config）

## 2. 数据模型与持久层

- [ ] 2.1 创建 FileMeta 实体类（id, originalName, storedPath, fileSize, contentType, isPrivate, shareCode, createdAt）
- [ ] 2.2 创建 FileMetaRepository 接口（继承 JpaRepository）
- [ ] 2.3 创建 WebConfig 配置类（静态资源映射、CORS 配置）

## 3. 文件上传功能

- [ ] 3.1 实现 FileService 上传逻辑（文件存储到本地 + 元信息保存到 H2）
- [ ] 3.2 实现 FileController 上传 API（POST /api/files/upload）
- [ ] 3.3 实现上传页面（Thymeleaf 模板：拖拽/选择文件、私密选项、进度条）
- [ ] 3.4 实现前端上传进度条 JavaScript（XMLHttpRequest + upload.onprogress）

## 4. 文件下载功能

- [ ] 4.1 实现 FileService 下载逻辑（根据 ID 查找文件元信息 + 返回文件流）
- [ ] 4.2 实现 FileController 下载 API（GET /api/files/{id}）
- [ ] 4.3 实现私密分享 Controller（GET /share/{shareCode}）
- [ ] 4.4 实现私密分享页面（Thymeleaf 模板：文件信息 + 下载按钮）

## 5. 文件管理功能

- [ ] 5.1 实现 FileService 删除逻辑（删除文件 + 删除元信息）
- [ ] 5.2 实现 FileController 删除 API（DELETE /api/files/{id}）
- [ ] 5.3 实现首页文件列表（Thymeleaf 模板：文件列表 + 删除按钮 + 确认对话框）

## 6. 首页与导航

- [ ] 6.1 实现首页 Controller（GET /）
- [ ] 6.2 实现首页模板（公共文件列表 + 上传入口 + 响应式布局）
- [ ] 6.3 实现文件大小格式化工具类

## 7. 测试与验证

- [ ] 7.1 启动应用并验证首页可访问
- [ ] 7.2 测试文件上传（含进度条）
- [ ] 7.3 测试文件下载（含原始文件名）
- [ ] 7.4 测试私密分享链接
- [ ] 7.5 测试文件删除
- [ ] 7.6 测试文件大小限制
- [ ] 7.7 验证局域网内其他设备可访问
