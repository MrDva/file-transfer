## Context

本项目是一个已运行的 Spring Boot 3.x Web 应用，提供局域网内的文件上传、下载和分享功能。当前已支持 HTTP Web 和蓝牙（Bluetooth）两种传输通道。本变更在此基础上增加 USB 连线传输通道，使用户能够通过 USB 数据线连接设备（如 Android 手机、USB 存储设备）后，在 Web 界面中浏览 USB 设备文件并导入到应用，或将应用中的文件导出到 USB 设备。

USB 功能在 Linux 系统上通过系统工具（lsusb、blkid、mount）和 FUSE 文件系统（jmtpfs/simple-mtpfs）实现。应用运行在已有 Web 服务之上，USB 作为补充传输通道，所有通过 USB 导入的文件统一纳入系统的文件管理体系。

## Goals / Non-Goals

**Goals:**
- 实现 USB 设备检测功能，自动识别通过 USB 连接的设备（Android MTP、USB 存储设备）
- 实现 USB 文件浏览功能，在 Web 界面中浏览已连接 USB 设备上的文件目录结构
- 实现 USB 文件导入功能，将 USB 设备上的文件导入到应用的 uploads 存储目录，并创建文件元信息记录
- 实现 USB 文件导出功能，将应用中的文件导出到 USB 设备
- 在 Web 界面中集成 USB 管理入口（设备列表、文件浏览、导入导出操作）
- 扩展文件元数据模型，标识文件来源为 USB
- USB 传输状态在 Web 界面中实时反馈

**Non-Goals:**
- 不实现 USB 设备的热插拔自动检测（用户手动刷新设备列表）
- 不实现 USB 设备的格式化或分区管理
- 不实现 USB 设备的文件编辑功能（仅浏览和传输）
- 不实现跨平台 USB 支持（仅 Linux 系统）
- 不实现 USB 大文件分片传输
- 不修改现有的 Web 上传/下载核心逻辑

## Decisions

### 1. USB 技术选型

| 决策 | 选择 | 理由 |
|------|------|------|
| USB 设备检测 | 调用 `lsusb` + `blkid` + 解析 `/proc/mounts` | 系统原生工具，无需额外安装，稳定可靠 |
| MTP 设备挂载 | `jmtpfs` 或 `simple-mtpfs`（FUSE） | 将 Android MTP 设备挂载为本地目录，方便文件操作 |
| USB 存储设备 | 直接读取 `/media/`、`/mnt/`、`/run/media/` 挂载点 | Linux 系统自动挂载 USB 存储设备到这些目录 |
| 文件操作 | Java 标准 `java.nio.file` API | 挂载后 USB 设备表现为本地文件系统，可直接使用标准 IO 操作 |
| 设备信息模型 | 自定义 `UsbDevice` 模型类 | 封装设备名称、挂载点、文件系统类型、总容量/可用空间等信息 |

### 2. 架构设计

```
┌──────────────────────────────────────────────────────────────────┐
│                      Spring Boot 应用                             │
│                                                                  │
│  ┌──────────────────────────────────────────────────────────┐    │
│  │                    Web 层 (Controller)                     │    │
│  │  ┌──────────────┐  ┌──────────────┐  ┌────────────────┐ │    │
│  │  │ FileController│  │ShareController│  │  UsbController │ │    │
│  │  │ (REST API)   │  │ (私密链接)   │  │ (USB API)     │ │    │
│  │  └──────┬───────┘  └──────┬───────┘  └───────┬────────┘ │    │
│  └─────────┼─────────────────┼──────────────────┼──────────┘    │
│            │                 │                  │               │
│  ┌─────────▼─────────────────▼──────────────────▼──────────┐    │
│  │                     Service 层                           │    │
│  │  ┌────────────────┐  ┌──────────────────────────────┐   │    │
│  │  │ FileService    │  │ UsbDeviceService             │   │    │
│  │  │ (文件存储逻辑)  │  │ (设备检测/文件浏览/传输)    │   │    │
│  │  └────────────────┘  └──────────────────────────────┘   │    │
│  │  ┌────────────────┐  ┌──────────────────────────────┐   │    │
│  │  │ FileMetaRepo   │  │ UsbDevice (模型)             │   │    │
│  │  │ (元信息 CRUD)  │  │ (设备信息封装)              │   │    │
│  │  └────────────────┘  └──────────────────────────────┘   │    │
│  └──────────────────────────────────────────────────────────┘    │
│                                                                  │
│  ┌──────────────────────────────────────────────────────────┐    │
│  │                    数据层 / 系统层                         │    │
│  │  ┌──────────────┐  ┌──────────────┐  ┌────────────────┐ │    │
│  │  │ H2 Database  │  │ 本地文件系统  │  │ USB 设备       │ │    │
│  │  │ (元信息)     │  │ (文件存储)   │  │ (挂载点)       │ │    │
│  │  └──────────────┘  └──────────────┘  └────────────────┘ │    │
│  └──────────────────────────────────────────────────────────┘    │
└──────────────────────────────────────────────────────────────────┘
```

### 3. USB 服务设计

**UsbDeviceService** 核心服务，提供以下功能：

- `detectDevices()`: 调用系统命令检测已连接的 USB 设备，返回设备列表
  - 执行 `lsusb` 获取 USB 设备列表
  - 解析 `/proc/mounts` 查找 USB 存储设备挂载点
  - 尝试检测 MTP 设备（通过 `jmtpfs -l` 或检测 `/run/user/*/gvfs/` 目录）
- `getDeviceInfo(mountPoint)`: 获取指定挂载点的设备信息（总容量、可用空间、文件系统类型）
- `listFiles(mountPoint, path)`: 浏览 USB 设备上的文件目录
- `importFile(deviceId, filePath)`: 将 USB 设备上的文件导入到应用 uploads 目录
  - 复制文件到 uploads 目录
  - 创建 FileMeta 记录（source=USB, deviceName=设备名称）
- `exportFile(fileId, deviceId, targetPath)`: 将应用中的文件导出到 USB 设备
  - 从 uploads 目录复制文件到 USB 设备指定路径
  - 返回操作结果

### 4. 数据模型扩展

**FileMeta** 扩展 source 字段枚举值：

| 字段 | 当前值 | 新增值 |
|------|--------|--------|
| source | WEB, BLUETOOTH | + USB |

**UsbDevice** 新增模型类：

| 字段 | 类型 | 说明 |
|------|------|------|
| id | String | 设备唯一标识（基于设备序列号或挂载点） |
| name | String | 设备名称（如 "Android Phone", "USB Drive"） |
| mountPoint | String | 挂载点路径 |
| deviceType | String (MTP/STORAGE) | 设备类型：MTP 设备或 USB 存储设备 |
| totalSpace | Long | 总容量（字节） |
| usedSpace | Long | 已用空间（字节） |
| fileSystem | String | 文件系统类型（如 vfat, ext4, fuse） |
| isMounted | boolean | 是否已挂载 |

### 5. USB 设备检测流程

```
用户点击"扫描USB设备"
        ↓
UsbDeviceService.detectDevices()
        ↓
┌─────────────────────────────────────────────┐
│ 1. 执行 lsusb 获取所有 USB 设备列表          │
│ 2. 读取 /proc/mounts 查找已挂载的 USB 存储   │
│    (匹配 /media/, /mnt/, /run/media/ 路径)   │
│ 3. 检测 MTP 设备挂载点                       │
│    (检查 /run/user/*/gvfs/, mtp:// 等路径)   │
│ 4. 对每个挂载点执行 df/stat 获取容量信息     │
└─────────────────────────────────────────────┘
        ↓
返回 UsbDevice 列表 → 前端展示
```

### 6. USB 文件导入流程

```
用户在 USB 文件浏览器中选择文件 → 点击"导入"
        ↓
UsbDeviceService.importFile(deviceId, filePath)
        ↓
┌─────────────────────────────────────────────┐
│ 1. 验证源文件存在且可读                      │
│ 2. 生成目标文件名 (UUID + 原始扩展名)        │
│ 3. 使用 Files.copy() 复制到 uploads/ 目录    │
│ 4. 创建 FileMeta 记录                        │
│    - source = "USB"                          │
│    - deviceName = 设备名称                   │
│    - originalName = 原始文件名               │
│ 5. 返回导入结果 (成功/失败 + 文件信息)       │
└─────────────────────────────────────────────┘
        ↓
前端显示导入成功 → 文件出现在文件列表中
```

### 7. USB 文件导出流程

```
用户在文件列表中选择文件 → 点击"导出到USB" → 选择目标设备
        ↓
UsbDeviceService.exportFile(fileId, deviceId, targetPath)
        ↓
┌─────────────────────────────────────────────┐
│ 1. 根据 fileId 查找 FileMeta 记录            │
│ 2. 验证源文件 (uploads/ 下) 存在             │
│ 3. 验证目标路径 (USB 设备) 可写              │
│ 4. 检查目标设备有足够空间                    │
│ 5. 使用 Files.copy() 复制到 USB 设备         │
│ 6. 返回导出结果 (成功/失败)                  │
└─────────────────────────────────────────────┘
        ↓
前端显示导出成功
```

### 8. Web 界面集成

新增页面和路由：

| 路由 | 方法 | 说明 |
|------|------|------|
| GET /usb | - | USB 管理首页（设备列表 + 文件浏览） |
| GET /api/usb/devices | API | 获取已连接的 USB 设备列表 |
| POST /api/usb/devices/scan | API | 重新扫描 USB 设备 |
| GET /api/usb/devices/{deviceId}/files | API | 浏览 USB 设备上的文件目录（支持 path 参数） |
| POST /api/usb/import | API | 从 USB 设备导入文件到应用 |
| POST /api/usb/export | API | 从应用导出文件到 USB 设备 |

### 9. 配置项

新增 `application.yml` 配置：

```yaml
usb:
  enabled: true                    # 是否启用 USB 功能
  mount-points:                    # USB 设备挂载点搜索路径
    - /media
    - /mnt
    - /run/media
  temp-dir: /tmp/usb-transfer      # USB 文件操作临时目录
  scan-interval: 30000             # 自动扫描间隔（毫秒），0 表示不自动扫描
```

## Risks / Trade-offs

| 风险 | 缓解措施 |
|------|----------|
| 依赖系统工具（lsusb、jmtpfs），非 Linux 系统不可用 | 通过配置 `usb.enabled=false` 可关闭 USB 功能，不影响 Web 和蓝牙核心功能 |
| MTP 设备挂载需要安装 jmtpfs/simple-mtpfs，非系统默认安装 | 在 UI 中提示缺少依赖；提供安装指引链接；检测到未安装时优雅降级 |
| USB 设备挂载点路径因发行版而异 | 配置可自定义搜索路径；默认搜索 `/media/`、`/mnt/`、`/run/media/` 等常见路径 |
| 文件操作权限问题（USB 设备可能以只读方式挂载） | 导入/导出前检查文件权限；权限不足时给出明确错误提示 |
| 大文件 USB 传输耗时较长 | 在 UI 中显示传输进度条；支持取消操作 |
| USB 设备在操作过程中被拔出 | 文件操作前检查设备是否存在；操作失败时给出友好错误提示 |
| 并发导入导出冲突 | 同一设备同一时间只允许一个传输任务，使用锁机制保证串行传输 |
