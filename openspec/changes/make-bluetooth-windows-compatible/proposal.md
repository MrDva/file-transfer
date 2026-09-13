## Why

本项目的蓝牙传输通道目前完全依赖 Linux BlueZ 协议栈（`bluetoothctl`、`obexd`、`obexctl`、Python D-Bus 脚本 `scripts/obex-send.py`）。在 Windows 主机上启动应用后，`/bluetooth` 页面会持续显示 "未检测到 bluetoothctl 工具，请确保已安装 BlueZ 蓝牙协议栈"，且应用启动时会持续探测这些 Linux 专属二进制，污染日志、浪费启动时间。整个蓝牙通道在 Windows 上完全不可用。

我们需要让蓝牙通道跨平台：保留 Linux 现有行为不变，在 Windows 上提供**真实可用**的蓝牙适配器检测、已配对设备枚举和已配对设备 OBEX 文件推送能力（Windows 原生不提供编程式发现未配对设备的官方接口）。macOS 上保持优雅降级提示，Web 核心功能在任何平台都不受影响。

## What Changes

- 引入 **平台感知的 `BluetoothAdapter` 抽象层**（`com.filetransfer.bluetooth.spi.BluetoothAdapter` SPI 接口），根据 `System.getProperty("os.name")` 在运行时注入对应实现：
  - `LinuxBluezAdapter`（迁移并封装现有的 `bluetoothctl` + `obexctl` + `scripts/obex-send.py` 逻辑）
  - `WindowsBluetoothAdapter`（**新增**：通过 JNA 调用 Win32 `bluetoothapis.dll` 的 `BluetoothFindFirstRadio` / `BluetoothFindNextRadio` / `BluetoothGetRadioInfo` 检测适配器；`BluetoothFindFirstDevice` / `BluetoothFindNextDevice` / `BluetoothGetDeviceInfo` 枚举已配对设备；调用 `BluetoothSendFile` Win32 Shell API 推送文件）
  - `MacosBluetoothAdapter`（**新增**：优雅降级，适配器检测走 `system_profiler SPBluetoothDataType`；扫描/发送明确告知"暂不支持"）
- 在 `BluetoothConfig` 中新增 `isWindows()` / `getPlatform()` 辅助方法，并加入 `windowsReceiveDir`（默认 `${user.home}\.file-transfer\bluetooth-received`，模仿 USB 模块的 `tempDir` 覆盖模式）。
- 改造 `BluetoothService` 通过 `BluetoothAdapter` SPI 操作蓝牙，而不是直接调用 `BluetoothCommandExecutor`。
- 改造 `BluetoothCommandExecutor` 退化为 `LinuxBluezAdapter` 的私有依赖（仅 Linux 路径使用）；新增 `WindowsBluetoothCommandExecutor`（JNA 包装），仅 Windows 路径使用。
- 新增 JNA 依赖（`net.java.dev.jna:jna-platform`），用于在 Windows 上调用 `bluetoothapis.dll`。
- 前端 `bluetooth.html` 增加 `platform` 模型属性，根据平台渲染不同提示语（参考 USB 模块 `usb.html` 的平台感知 UI 模式）。
- 接收目录轮询逻辑（`BluetoothReceiveWatcher`）改为平台感知：Linux 继续轮询 `obexd` 接收目录；Windows 轮询 `${user.home}\.file-transfer\bluetooth-received`（由 `BluetoothSendFile` 调用 Windows Shell 接收后落地），并在适配器不可用时不启动。
- 新增 `BluetoothAdapterUnavailableException` 类型，统一"蓝牙不可用"错误模型。
- 所有现有 Linux 测试保留并通过；新增 Windows 路径的 mock-based 单元测试（用 `System.setProperty("os.name", ...)` + JNA 接口 mock 覆盖）。

**BREAKING** — **无破坏性变更**。所有现有 REST API、文件元数据模型、模板结构保持兼容。

## Capabilities

### New Capabilities
- `bluetooth-platform-adapter`: SPI 抽象层，统一 Linux/Windows/macOS 蓝牙能力协商与命令执行；包括适配器检测、已配对设备枚举、文件发送能力声明、能力降级提示。
- `bluetooth-windows-receive`: Windows 上接收蓝牙 OBEX OPP 文件的轮询机制与目录约定；Linux `obexd` 路径不变。

### Modified Capabilities
- `bluetooth-send`: 系统 SHALL 在 Linux 上继续通过 Python D-Bus 脚本发送 OBEX；系统 SHALL 在 Windows 上通过 JNA 调用 Win32 `BluetoothSendFile` Shell API 推送给已配对设备；系统 SHALL 在 macOS 上返回明确的"暂不支持"错误；发送 API 契约与 `TransferTask` 模型不变。

## Impact

- **新增 Maven 依赖**：`net.java.dev.jna:jna-platform`（已稳定 6.x，跨平台；仅 Windows 路径实际加载 `bluetoothapis.dll`）。
- **新增包**：`com.filetransfer.bluetooth.spi`（SPI 接口与异常），`com.filetransfer.bluetooth.linux`（Linux 实现），`com.filetransfer.bluetooth.windows`（Windows JNA 包装），`com.filetransfer.bluetooth.macos`（macOS 降级）。
- **修改文件**：
  - `BluetoothConfig.java` — 增加 `windowsReceiveDir`、`isWindows()`、`getPlatform()`
  - `BluetoothService.java` — 改为通过 `BluetoothAdapter` SPI 操作；保留 `TransferTask` 与公共 API
  - `BluetoothCommandExecutor.java` — 退化为 `LinuxBluezAdapter` 的内部依赖，类名标记为 `@Component` 但路径仅在 Linux 注入
  - `BluetoothReceiveWatcher.java` — 平台感知接收目录
  - `BluetoothController.java` — 增加 `platform` 模型属性
  - `bluetooth.html` — 平台感知 UI 提示
  - `application.yml` — 增加 `bluetooth.windows-receive-dir` 默认值
- **测试影响**：所有现有 Linux 测试保留；新增 ~12 个 mock-based Windows 路径测试（`System.setProperty("os.name", "Windows 11")`），用 `Mockito` 模拟 JNA 接口返回值。
- **部署影响**：无。Spring Boot 打包 jar 不变；Windows 主机需要 JRE 21 与可用的蓝牙适配器（Windows 10/11 自带蓝牙栈即可）。
