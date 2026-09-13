## 1. Maven 依赖

- [ ] 1.1 在 `pom.xml` 中新增 `net.java.dev.jna:jna-platform:5.13.0` 依赖（compile scope；Spring Boot 父 POM 不带，需显式声明）
- [ ] 1.2 验证 `mvn -q dependency:tree | grep jna` 显示 jna + jna-platform 已加入 classpath

## 2. `BluetoothConfig` 平台感知

- [ ] 2.1 新增 `getPlatform()` 方法（返回 `"linux"`/`"windows"`/`"macos"`/`"other"`），与 `UsbConfig.getPlatform()` 一致
- [ ] 2.2 新增 `isWindows()` / `isMac()` / `isLinux()` 公共方法，使用 `System.getProperty("os.name").toLowerCase().contains(...)` 包含匹配
- [ ] 2.3 新增 `windowsReceiveDir` 字段，默认 `System.getProperty("user.home") + File.separator + ".file-transfer" + File.separator + "bluetooth-received"`，附 getter/setter
- [ ] 2.4 新增 `@PostConstruct init()`：Windows 且 `receiveDir == "/tmp/obexd"`（未自定义）时把 `receiveDir` 覆写为 `windowsReceiveDir`；日志记录覆写事件
- [ ] 2.5 `application.yml` 增加 `bluetooth.windows-receive-dir` 默认值注释（保留现有 `bluetooth.*` 配置键不变以向后兼容）

## 3. SPI 接口与异常

- [ ] 3.1 创建 `com.filetransfer.bluetooth.spi.BluetoothAdapter` 接口，定义 `boolean isAdapterAvailable()`、`List<BluetoothDevice> getPairedDevices()`、`SendResult sendFile(String mac, String filePath)`、`String getPlatform()`、`String getUnavailableReason()`
- [ ] 3.2 创建 `com.filetransfer.bluetooth.spi.BluetoothAdapter.SendResult` 静态内部类：`success` / `error(String msg)` 工厂、`isSuccess()` / `getErrorMessage()`
- [ ] 3.3 创建 `com.filetransfer.bluetooth.spi.BluetoothAdapterUnavailableException`（`extends RuntimeException`），携带平台名与原因
- [ ] 3.4 创建 `BluetoothAdapterConfig`（`@Configuration`），按运行平台注入对应实现：
  - `isLinux()` → 注册 `LinuxBluezAdapter` 为 `@Bean`（限定 `@ConditionalOnProperty`/`@Profile` 仅 Linux 注入；其他平台 Spring 不装载）
  - `isWindows()` → 注册 `WindowsBluetoothAdapter`
  - `isMac()` → 注册 `MacosBluetoothAdapter`
  - 用单一 `@Bean BluetoothAdapter bluetoothAdapter(...)` 工厂按平台 `if/else` 选择（更简洁，避免条件注解与 `@Primary` 组合）
- [ ] 3.5 在 `LinuxBluezAdapter` Bean 定义上加 `@ConditionalOnProperty(name = "bluetooth.adapter-impl", havingValue = "bluez", matchIfMissing = true)` 或 `@Conditional` 仅在 Linux 平台生效（参考方案：用 `Environment`/`os.name` 检查 + `@Conditional` 自定义条件）

## 4. Linux BlueZ 实现（迁移现有逻辑）

- [ ] 4.1 创建 `com.filetransfer.bluetooth.linux.LinuxBluezAdapter implements BluetoothAdapter`；构造函数注入 `BluetoothConfig` + `BluetoothCommandExecutor`（保持 `BluetoothCommandExecutor` 为 `@Component`，但只有 `LinuxBluezAdapter` 引用它；`BluetoothService` 不再直接依赖）
- [ ] 4.2 `isAdapterAvailable()` 返回 `commandExecutor.isBluetoothctlAvailable() && commandExecutor.isBluetoothAdapterAvailable()`
- [ ] 4.3 `getPairedDevices()` 复用 `BluetoothService.getPairedDevices()` 现有解析逻辑（`Pattern.compile("Device\\s+([0-9A-Fa-f:]{17})\\s+(.+)")`），从 `commandExecutor.executeBluetoothctl("devices Paired")` 解析
- [ ] 4.4 `sendFile(mac, filePath)` 复用现有 Python D-Bus 路径：调用 `commandExecutor.getLocalAdapterMac()` + `commandExecutor.executeObexSend(mac, sourceMac, filePath)`；返回 `SendResult`
- [ ] 4.5 `getPlatform()` 返回 `"linux"`；`getUnavailableReason()` 返回 `null` 或 `"missing-tools"`/`"disabled"`
- [ ] 4.6 MAC 规范化（无论平台）：返回前小写化 `macAddress`，与前端匹配逻辑一致

## 5. Windows JNA 实现

- [ ] 5.1 创建 `com.filetransfer.bluetooth.windows.BluetoothApi extends com.sun.jna.Library`，声明：
  - 适配器：`int BluetoothFindFirstRadio(com.sun.jna.NativeLong* pbluetoothFindRadioParams, HANDLE* phRadio)` 等（参考 MSDN `BLUETOOTH_FIND_RADIO_PARAMS`）
  - 已配对设备：`int BluetoothFindFirstDevice(BluetoothDeviceSearchParams* params, BluetoothDeviceInfo* info)` 等
  - 发送：`int BluetoothSendFile(HWND hwndParent, BluetoothAddress* pbta, WString lpszFile)`
  - 关闭：`int BluetoothFindRadioClose(HANDLE hFind)` / `int BluetoothFindDeviceClose(HANDLE hFind)`
- [ ] 5.2 创建必需的 JNA Structure 类：`BluetoothFindRadioParams`（size=4）、`BluetoothDeviceSearchParams`（size=4 + dwReturnAuthenticated + dwReturnRemembered + dwReturnUnknown + dwReturnConnected）、`BluetoothDeviceInfo`（参考 MSDN，UNICODE_STRING 字段、`szName` 数组）、`BluetoothAddress`（`ullLong` 8 字节，封装 MAC）
- [ ] 5.3 创建 `com.filetransfer.bluetooth.windows.WindowsBluetoothAdapter implements BluetoothAdapter`：
  - 构造函数注入 `BluetoothConfig`，调用 `Native.load("bluetoothapis", BluetoothApi.class)` 仅在 `isWindows()` 为 true 时
  - `isAdapterAvailable()`：调 `BluetoothFindFirstRadio`/`BluetoothFindNextRadio`/`BluetoothGetRadioInfo`；成功枚举至少一台 → true；任何异常返回 false 并打 WARN 日志
  - `getPairedDevices()`：调 `BluetoothFindFirstDevice`（`dwReturnRemembered = TRUE`，取已配对/已记住设备），迭代 `BluetoothFindNextDevice`，从 `BluetoothDeviceInfo.Address` 提取 MAC 字符串（小写 `XX:XX:XX:XX:XX:XX`），从 `szName` 提取名称
  - `sendFile(mac, filePath)`：构造 `BluetoothAddress` 调用 `BluetoothSendFile`，返回 `SendResult`；失败时返回 `SendResult.error("BluetoothSendFile failed: " + Native.getLastError() + " (Win32 error)")`
  - `getPlatform()` 返回 `"windows"`；`getUnavailableReason()` 根据 `isAdapterAvailable()` 返回 `null` 或 `"no-adapter"`
- [ ] 5.4 MAC 解析工具：从 `BluetoothAddress.ullLong` 字节转换为 6 字节数组 → `String.format("%02X:%02X:%02X:%02X:%02X:%02X", ...)` 统一大写后转小写
- [ ] 5.5 命名规范化：确保所有 `Structure.read()` 后调用一次；指针参数使用 `NativeLong` / `Structure.ByReference` 类型签名

## 6. macOS 降级实现

- [ ] 6.1 创建 `com.filetransfer.bluetooth.macos.MacosBluetoothAdapter implements BluetoothAdapter`
- [ ] 6.2 `isAdapterAvailable()`：通过 `Runtime.exec("system_profiler", "SPBluetoothDataType")` 检测是否有输出；成功 → true，否则 false
- [ ] 6.3 `getPairedDevices()` 返回空列表；`sendFile(...)` 返回 `SendResult.error("macOS 上蓝牙文件发送暂不支持")`
- [ ] 6.4 `getPlatform()` 返回 `"macos"`；`getUnavailableReason()` 根据情况返回 `"unsupported"` 或 `"missing-tools"`

## 7. `BluetoothService` 改为 SPI 驱动

- [ ] 7.1 构造函数改为接收 `BluetoothConfig` + `BluetoothAdapter`（不再直接接收 `BluetoothCommandExecutor`）；在构造时调一次 `adapter.isAdapterAvailable()` 缓存到 `adapterAvailable` 字段
- [ ] 7.2 保留 `TransferTask` 静态内部类与公共方法签名（`isAdapterAvailable`/`isBluetoothctlAvailable`/`isEnabled`/`getPairedDevices`/`sendFile`/`getTransferStatus`/`cancelTransfer`）——`isBluetoothctlAvailable()` 在非 Linux 平台返回 true（适配器可用即代表"工具栈"等价可用）
- [ ] 7.3 `scanDevices()` 标记 `@Deprecated` 或在非 Linux 平台直接返回空列表（Windows 无编程式扫描）
- [ ] 7.4 `sendFile(macAddress, filePath)` 后台线程逻辑改为：调 `adapter.sendFile(mac, filePath)`（已封装 Linux/Windows/macOS 全部错误）；按 `SendResult` 设置 `task.status = done/error` + progress/errorMessage
- [ ] 7.5 `cancelTransfer(taskId)` 在 Windows 上不执行 `pkill`（直接标记 `cancelled`），其余平台保留现有 `pkill` 逻辑

## 8. `BluetoothReceiveWatcher` 平台感知

- [ ] 8.1 `init()` 增加 Windows 分支：调 `bluetoothConfig.isWindows()`；为 true 时仅当 `bluetoothService.isAdapterAvailable()` 才启动轮询，否则记录"Windows 蓝牙适配器不可用，跳过接收目录轮询"并返回
- [ ] 8.2 Windows 上使用 `bluetoothConfig.getWindowsReceiveDir()` 作为接收目录；保留 Linux 现有 `/tmp/obexd` 路径不变
- [ ] 8.3 `Files.list(receiveDir)` 与已知文件集合比对 → `processReceivedFile` 逻辑保持不变（`FileMeta(source=BLUETOOTH)`）

## 9. `BluetoothController` 与前端

- [ ] 9.1 `bluetoothPage(Model)` 增加 `model.addAttribute("platform", adapter.getPlatform())`；增加 `model.addAttribute("bluetoothUnavailableReason", adapter.getUnavailableReason())`
- [ ] 9.2 保留现有 `adapterAvailable` / `bluetoothEnabled` / `bluetoothctlAvailable` 模型属性以向后兼容前端
- [ ] 9.3 `bluetooth.html` 模板增加平台感知分支：
  - `platform == "windows"` 且 `adapterAvailable`：隐藏"附近设备/扫描"区，仅展示已配对设备 + 发送按钮
  - `platform == "windows"` 且 `!adapterAvailable`：显示"未检测到 Windows 蓝牙适配器"
  - `platform == "macos"`：显示"macOS 上蓝牙设备枚举/发送暂不支持"
  - 其他平台（Linux）：保留现有文案与交互
- [ ] 9.4 错误提示文案参考 `usb.html` 的 `usbUnavailableReason` 模式，使用相同的国际化键值

## 10. 测试

- [ ] 10.1 新建 `BluetoothConfigTest`：覆盖 `getPlatform()` / `isWindows()` / `isMac()` / `isLinux()`，参数化 `System.setProperty("os.name", ...)`，每个测试 `@AfterEach` 恢复；至少 8 个 case（Windows / Windows 10 / Windows 11 / Linux / Mac OS X / Darwin / Solaris / empty）
- [ ] 10.2 扩展 `BluetoothConfigTest`：覆盖 Windows 下 `init()` 把 `receiveDir = "/tmp/obexd"` 覆写为 `windowsReceiveDir`；用户显式配置不被覆写
- [ ] 10.3 新建 `BluetoothAdapterConfigTest`：mock `Environment` 验证按 `os.name` 选择 Linux / Windows / macOS Bean；至少 3 个 case
- [ ] 10.4 扩展 `BluetoothServiceTest`：用 mock `BluetoothAdapter` 替换 `BluetoothCommandExecutor`；保留并通过原 5 个 Linux 用例（验证 SPI 注入后行为不变）
- [ ] 10.5 新建 `WindowsBluetoothAdapterTest`：mock `BluetoothApi` JNA 接口（用 Mockito 的 `when(api.BluetoothFindFirstRadio(...)).thenReturn(...)` 模拟），覆盖：
  - `isAdapterAvailable()` true（有适配器）/ false（无适配器）/ 抛错
  - `getPairedDevices()` 返回 1 台设备 / 0 台设备 / API 抛错
  - `sendFile()` 成功 / `BluetoothSendFile` 返回非零 / MAC 解析异常
  - 至少 6 个 case
- [ ] 10.6 新建 `MacosBluetoothAdapterTest`：覆盖 `isAdapterAvailable()` (true/false)、`getPairedDevices()` 返回空、`sendFile()` 返回 `SendResult.error("macOS 上蓝牙文件发送暂不支持")`；至少 3 个 case
- [ ] 10.7 扩展 `BluetoothReceiveWatcherTest`（或新建）：覆盖 Windows 下 `init()` 在适配器不可用时不启动；Linux 下保留原行为
- [ ] 10.8 现有 `BluetoothCommandExecutorTest` 全部继续通过（不动）；现有 5 个 `BluetoothServiceTest` 全部通过（注入方式变化不影响公共 API）

## 11. 验证

- [ ] 11.1 `mvn -q compile test-compile` 全绿（确认 JNA 引入与新包结构编译通过）
- [ ] 11.2 `mvn -q test` 全测试套件通过（Linux 主机上：现有 87 + 新增 ~25 = ~112 全绿；Windows 上新增 ~10 个 mocked 测试需通过）
- [ ] 11.3 在 Linux 主机上启动应用 → `/bluetooth` 行为与变更前完全一致（提示文案、已配对设备列表、OBEX 发送流程均不变）
- [ ] 11.4 在 Windows 主机上手测清单（手动）：
  - 启动应用 → `/bluetooth` 显示"已配对设备"列表（已配对的手机/耳机）
  - 选择一个文件 → 点击"发送" → Windows Shell OBEX 推送对话框弹出
  - 在接收端接受 → 文件落地到 `%USERPROFILE%\.file-transfer\bluetooth-received` → 应用轮询线程拾取 → `/bluetooth` 页面"已接收文件"列表显示
  - 在接收端拒绝 → `TransferTask.status = "error"`，前端展示失败
  - 拔掉蓝牙适配器 → `isAdapterAvailable()` 返回 false，页面显示"未检测到 Windows 蓝牙适配器"，接收轮询线程不启动
- [ ] 11.5 在 macOS 主机上手测清单：`/bluetooth` 页面显示"macOS 上设备枚举/发送暂不支持"，无 Java 异常抛入日志