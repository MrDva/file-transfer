## Context

当前 `BluetoothService` 直接依赖 `BluetoothCommandExecutor`，而后者通过 `ProcessBuilder` 调用 `bluetoothctl`、`obexctl`、`python3 scripts/obex-send.py`（均为 Linux BlueZ 栈专属）。这些二进制在 Windows 上不存在：`isBluetoothctlAvailable()` 返回 false，导致 `adapterAvailable` 恒为 false，`/bluetooth` 页面永久显示"未检测到 bluetoothctl 工具"，扫描、已配对设备枚举、OBEX 推送全部不可达。同时 `BluetoothReceiveWatcher` 默认轮询 `/tmp/obexd`（Unix 路径），在 Windows 上写入必然失败。动机详见 `proposal.md - Why`。

USB 模块已完成同类的跨平台改造（见 `openspec/specs/usb-file-transfer` 与归档 change `2026-08-16-make-usb-windows-compatible`）：通过 `System.getProperty("os.name")` 平台探测 + 平台感知配置 + 前端 `platform` 属性做差异化提示。本设计沿用这套已被验证的模式，但蓝牙模块需要引入新依赖（JNA）与 SPI 抽象，复杂度高于 USB 模块。

## Goals / Non-Goals

**Goals:**
- 在 Windows 上提供**真实可用**的蓝牙能力：适配器检测、已配对设备枚举、向已配对设备 OBEX 推送（经 Win32 `BluetoothSendFile`）。
- Linux 现有行为零回归：`bluetoothctl`/`obexctl`/`obex-send.py` 路径、`BluetoothController` REST 契约、`TransferTask` 生命周期、错误消息文案全部不变。
- macOS 优雅降级：适配器检测走 `system_profiler`，枚举/发送返回明确的"暂不支持"，不抛未捕获异常。
- 前端按平台渲染差异化提示，参考 `usb.html` 的平台感知 UI 模式。
- 所有现有 Linux 测试保持通过；新增 Windows 路径可被 mock 的单测覆盖（无需真实硬件）。

**Non-Goals:**
- Windows 上对**未配对**设备的编程式发现/扫描（Windows 原生无官方 API；Windows 仅枚举已配对设备）。`/bluetooth` 页面"附近设备/扫描"区域在 Windows 上显示为不可用。
- 实现接收端——`BluetoothSendFile` 会拉起 Windows 系统 Shell 对话框由接收方决定；本应用只负责调用发送 API 与轮询接收目录。
- 改变 `BluetoothController`、`BluetoothDevice`、`TransferTask`、REST API 契约或 `FileMeta` 模型。
- 在 Linux/macOS 上引入 `bluetoothapis.dll` 的原生加载（JNA 仅在 Windows 分支实际调用）。
- 蓝牙权限精细化（设备可发现性、可连接性开关）——仅探测"有无适配器"，不管理适配器状态位。

## Decisions

### 决策 1：平台探测使用 `System.getProperty("os.name")` 包含匹配

新增公共 `getPlatform()` 辅助方法（返回 `"linux"` / `"windows"` / `"macos"` / `"other"`）放在 `BluetoothConfig` 中，与 USB 模块 `UsbConfig.getPlatform()` 对齐。`isWindows()` 检查 `os.name.toLowerCase().contains("win")`，`isMac()` 检查 `mac`/`darwin`，`isLinux()` 检查 `linux`/`nix`/`nux`。

**Why**：与已有 USB 实现一致、单行、便于在测试中用 `System.setProperty("os.name", ...)` stub。
**Alternatives**：Apache Commons `SystemUtils` 会引入额外依赖，否决；反射也不必要。

### 决策 2：引入 `BluetoothAdapter` SPI 抽象层

```
com.filetransfer.bluetooth.spi
├─ BluetoothAdapter                 (接口)
└─ BluetoothAdapterUnavailableException (统一"蓝牙不可用"错误)
com.filetransfer.bluetooth.linux
└─ LinuxBluezAdapter               (包装现有 bluetoothctl/obexctl/obex-send.py)
com.filetransfer.bluetooth.windows
├─ WindowsBluetoothAdapter          (JNA 包装 bluetoothapis.dll)
└─ BluetoothApi                     (com.sun.jna.Library, 声明 Win32 函数签名)
com.filetransfer.bluetooth.macos
└─ MacosBluetoothAdapter            (system_profiler + 降级)
```

`BluetoothService` 构造函数改为接收 `BluetoothAdapter`（由 Spring 依据运行平台注入）。接口方法：

```text
boolean isAdapterAvailable();
List<BluetoothDevice> getPairedDevices();
SendResult sendFile(String macAddress, String filePath);  // 同步返回成功/错误；由 Service 放入后台线程
String getPlatform();
String getUnavailableReason();       // null=可用, "missing-tools"/"disabled"/"unsupported"
```

`BluetoothCommandExecutor` 保留为 `LinuxBluezAdapter` 的**私有依赖**（不再是独立的 Spring `@Component`，或仅限 Linux 注入），承担现有 Linux 探测 + OBEX 逻辑。`BluetoothService` 中的扫描逻辑（`scanDevices`）在 Windows 上无底层支持，SPI 不暴露 scan；页面在 Windows 上隐藏扫描区。

**Why**：单一接口让测试可用 Mockito 直接 stub 任意平台行为，无需真实硬件或原生桥。降低 `BluetoothService` 对 Linux 工具的直接耦合。
**Alternatives**：直接 if/else 在 `BluetoothService` 内判断平台会更乱（新增 Win32 JNA 方法全部堆在同一类）；Strategy 模式同一接口但命名不同。选接口 SPI 更清晰。

### 决策 3：Windows 实现用 JNA 调用 `bluetoothapis.dll`

新增 `net.java.dev.jna:jna-platform`（稳定 6.x）依赖。用 `com.sun.jna.Library`/`Structure` 声明并调用：

- 适配器：`BluetoothFindFirstRadio` / `BluetoothFindNextRadio` / `BluetoothGetRadioInfo` / `BluetoothFindRadioClose`
- 已配对设备：`BluetoothFindFirstDevice` / `BluetoothFindNextDevice` / `BluetoothGetDeviceInfo` / `BluetoothFindDeviceClose`
- 发送：`BluetoothSendFile`（`HWND hwndParent, BLUETOOTH_ADDRESS* pbta, LPCWSTR lpszFile, ...`）——由系统拉起 Shell OBEX 推送对话框

关键点：
1. **仅 Windows 路径加载**：JAR 在所有平台都在 classpath，但 `BluetoothApi.INSTANCE` 只在 `isWindows()` 分支被访问，Linux/macOS 永远不会触发 `bluetoothapis.dll` 解析/加载。
2. **JNA 自动窄/宽适配**：`bluetoothapis.dll` 是 ANSI/WIDE 混合，宏化函数（如 `BluetoothFindRadioClose`/`BluetoothFindDeviceClose`）实现时以 jna-platform 提供的签名类/实际符号为准。
3. **发送必然弹 Shell 对话框且阻塞**：`BluetoothSendFile` 阻塞直到用户确认/拒绝。因此 `BluetoothService.sendFile` 本就运行在后台线程（现有 `TransferTask` 线程），天然适配，无需新增调度。
4. **进度粒度**：`BluetoothSendFile` 不提供中间进度回调，只有成功/失败。`TransferTask` 使用"transferring → done/error"两态足矣；前端进度条在 Windows 上表现为不定态等待后跳 100%。

**Why**：`bluetoothapis.dll` 是 Windows 10/11 系统自带组件（无需安装特性），是驱动兼容性最好的 Win32 蓝牙发送路径；最少代码。
**Alternatives**：
- PowerShell `Send-BTFile`——非系统内置、需额外模块，否决。
- InnoBle/第三方 BLE 库——重、未必支持 OBEX OPP，否决。
- 让 Java 关闭蓝牙再走 LAN——改变产品语义，超范围。

### 决策 4：`BluetoothConfig` 增加平台默认覆盖（沿用 `UsbConfig` 模式）

新增字段 `windowsReceiveDir`（默认 `${user.home}\.file-transfer\bluetooth-received`）与 `getPlatform()`/`isWindows()`/`isMac()`/`isLinux()`。

`@PostConstruct init()` 在 Windows 且 `receiveDir` 仍等于 Unix 默认 `/tmp/obexd` 时，用 `String.format("%s\\.file-transfer\\bluetooth-received", System.getProperty("user.home"))` 覆写 `receiveDir`（与 `UsbConfig.tempDir` 覆盖逻辑一致）。运行期 Windows 接收目录优先取 `bluetooth.windows-receive-dir`（用户在 `application.yml` 显式配置时），否则取默认。`BluetoothReceiveWatcher` 通过平台感知方法解析实际接收目录。

`application.yml` 增加 `bluetooth.windows-receive-dir` 默认值注释，并保持现有 `bluetooth.*` 键不动（向后兼容）。

**Why**：Spring binding 无法表达"默认值随平台变化"，用 `@PostConstruct` 在启动时判定。用户显式配置永远优先。

### 决策 5：接收目录轮询平台感知

`BluetoothReceiveWatcher` 保留现有 Linux 逻辑，新增 Windows 分支：
- 启动条件改为 `isEnabled() && isAutoReceive()`，且（Windows 时）`isAdapterAvailable()` 为 true；否则记录"Windows 蓝牙适配器不可用，跳过接收目录轮询"并跳过。
- Windows 上 `init()` 使用平台解析的接收目录（由 `BluetoothConfig` 提供），由 `BluetoothSendFile` 在接收方接受后把文件落地到该目录。
- 轮询/移动/`FileMeta(source=BLUETOOTH)` 逻辑复用（目录路径由平台探测结果解析）。

**交互要点**：先保证 `BluetoothSendFile` 落地目录与轮询目录一致，才能让接收到的文件被拾取。
**Why**：把"字段级 else 分支"收敛到少数入口，Linux 代码路径（`bluetoothctl` 的 obexd 目录）几乎不动。

### 决策 6：`BluetoothController` 注入平台模型属性

`bluetoothPage()` 增加 `platform`（`"linux"`/`"windows"`/`"macos"`）、`platformLabel` 等模型属性。`bluetooth.html` 在 Windows 上：
- 有适配器 → 展示已配对设备列表 + "发送"按钮（走 `/api/bluetooth/send`，参数 `macAddress`），隐藏"附近设备/扫描"区。
- 无适配器 → 显示"未检测到 Windows 蓝牙适配器"。
- macOS → 显示"macOS 上设备枚举/发送暂不支持"。

**Why**：与 `usb.html` 的 platform 感知 UI 模式一致，前端无需全局改造、零破坏。

## Risks / Trade-offs

- **[Risk] JNA 原生加载失败在 Windows 上无法被 CI 覆盖** —— 单元测试用 `Mockito` mock JNA 接口返回值 + `System.setProperty("os.name","Windows 11")` 覆盖，不需要真实硬件；蓝牙 API 声明成接口便于 mock。真实弹窗发送仅做手测清单。
- **[Risk] `BluetoothSendFile` 弹 Shell 对话框阻塞线程** —— 已在后台线程运行；若用户不响应会长时间挂起。→ 为 Windows 发送设置合理超时/可取消（复用 `cancelTransfer`，Windows 分支不执行 `pkill` 而是尝试标记取消）。
- **[Risk] Windows 返回的 MAC 格式可能与 Linux 不同（大小写/分隔符）** —— 在两个平台统一规范化 `BluetoothDevice.macAddress`（统一 `XX:XX:...` 分隔格式），与前端既有匹配逻辑一致。
- **[Risk] 依赖版本** —— `jna-platform` 6.x 稳定、scope 默认 compile，仅 Windows 分支使用；包体积增加可接受。
- **[Trade-off] Windows 无法编程式扫描未配对设备** —— 产品决策：Windows 上"扫描"按钮隐藏，仅支持已配对设备；这是 Windows 官方能力边界。
- **[Risk] Linux 回归** —— Linux 分支几乎保持原样，现有 `BluetoothCommandExecutor`/`obex-send.py`/`BluetoothService` 测试全部保留；新增适配器注入不改变任何 Linux 行为。

## Migration Plan

无数据迁移。部署步骤：
1. 合并变更到目标分支。
2. 在 Linux 上：`mvn -q test` 全绿；`/bluetooth` 行为与变更前一致。
3. 在 Windows 上：`mvn spring-boot:run`（或打包 jar），配对一台手机 → 打开 `/bluetooth` → 选择文件 → BluetoothSendFile 拉起接收对话框 → 接受后文件出现在文件列表。
4. 回滚：`git revert` 变更提交。新增 `bluetooth.windows-receive-dir` 配置键没有持久化 schema，回滚无残留。

## Open Questions

无。平台探测、SPI 边界、JNA 调用点均已在本设计中确定；Windows Shell 对话框的精确文本依赖本地系统语言，不影响架构决策，可在实现/手测阶段确认。