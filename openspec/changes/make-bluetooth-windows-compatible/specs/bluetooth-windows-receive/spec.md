## Purpose

为 Windows 平台定义 OBEX 文件接收目录约定与轮询机制，与 Linux 上的 `obexd` 默认接收路径解耦；适配器不可用时不启动轮询线程。

## ADDED Requirements

### Requirement: Windows 接收目录

系统 SHALL 在 Windows 平台上将 `${user.home}\.file-transfer\bluetooth-received` 作为默认 OBEX 接收目录；该目录 SHALL 在首次启动时自动创建。

#### Scenario: 首次启动自动创建接收目录
- **WHEN** 应用在 Windows 主机首次启动且 `${user.home}\.file-transfer\bluetooth-received` 不存在
- **THEN** 系统 SHALL 自动创建该目录（包括任何缺失的中间目录）
- **THEN** 创建失败时 SHALL 记录 ERROR 级别日志且不启动轮询线程

#### Scenario: 接收目录不可写
- **WHEN** 接收目录已存在但当前用户无写权限
- **THEN** 系统 SHALL 记录 ERROR 级别日志且不启动轮询线程
- **THEN** `/bluetooth` 页面 SHALL 继续正常渲染，不出现崩溃

#### Scenario: 自定义接收目录
- **WHEN** `application.yml` 中显式配置 `bluetooth.windows-receive-dir`
- **THEN** 系统 SHALL 使用该值作为接收目录，不再使用默认路径
- **THEN** 用户显式配置 SHALL 永远覆盖默认行为（与 Linux `bluetooth.receive-dir` 的覆盖语义一致）

### Requirement: Windows 接收文件轮询

系统 SHALL 在 Windows 平台上启动守护线程轮询接收目录，新出现的文件 SHALL 被移动到 uploads 目录并创建 `source = "BLUETOOTH"` 的 `FileMeta` 元数据。

#### Scenario: 接收目录出现新文件
- **WHEN** Windows 接收目录中出现新的常规文件
- **THEN** 系统 SHALL 在下次轮询（`bluetooth.poll-interval` 毫秒内）将其移动到 `file.upload-dir`
- **THEN** 系统 SHALL 为该文件创建 `FileMeta`，`source = "BLUETOOTH"`，`deviceName = "Bluetooth Device"`
- **THEN** 系统 SHALL NOT 重复处理同一文件（启动时已索引的文件不触发处理）

#### Scenario: 接收目录轮询可关闭
- **WHEN** `bluetooth.auto-receive = false`
- **THEN** 系统 SHALL NOT 启动接收目录轮询线程（Windows 与 Linux 行为一致）

#### Scenario: 适配器不可用时不启动 Windows 接收轮询
- **WHEN** Windows 主机上 `isAdapterAvailable` 返回 false
- **THEN** 系统 SHALL NOT 启动接收目录轮询线程
- **THEN** 应用启动日志 SHALL 包含"Windows 蓝牙适配器不可用，跳过接收目录轮询"

### Requirement: Linux 接收行为保持不变

系统 SHALL 在 Linux 平台上继续使用 `bluetooth.receive-dir`（默认 `/tmp/obexd`）作为接收目录，行为与本变更之前完全一致。

#### Scenario: Linux 上 obexd 写入新文件
- **WHEN** Linux 主机上 `obexd` 在 `bluetooth.receive-dir` 中写入新文件
- **THEN** 系统 SHALL 继续按现有逻辑轮询、搬运、创建 `FileMeta`
- **THEN** Linux 上的 `application.yml` 默认值、错误消息、日志格式 SHALL 与变更前保持一致

