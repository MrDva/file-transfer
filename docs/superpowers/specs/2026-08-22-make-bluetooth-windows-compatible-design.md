---
comet_change: make-bluetooth-windows-compatible
role: technical-design
canonical_spec: openspec
---

# Make Bluetooth Windows-Compatible — 技术设计文档

本文档对 OpenSpec open 阶段 `openspec/changes/make-bluetooth-windows-compatible/design.md` 的高层方案进行细化，给出可直接落地的实现设计。Open 阶段产出的 proposal、specs、design 是**规范**；本文档补充实现细节、边界场景、测试策略，供 Build 阶段的实现计划引用。

技术术语、代码标识符、API 名称、类名、文件路径按原样保留英文，不做翻译。

## 1. 包与类布局

```
com.filetransfer.bluetooth.spi/
  ├─ BluetoothAdapter.java                  (接口)
  ├─ BluetoothAdapter.SendResult.java       (静态内部类)
  └─ BluetoothAdapterUnavailableException.java

com.filetransfer.bluetooth.linux/
  └─ LinuxBluezAdapter.java                 (封装现有 BluetoothCommandExecutor)

com.filetransfer.bluetooth.windows/
  ├─ BluetoothApi.java                      (com.sun.jna.Library)
  ├─ BluetoothFindRadioParams.java          (com.sun.jna.Structure)
  ├─ BluetoothDeviceSearchParams.java
  ├─ BluetoothDeviceInfo.java
  ├─ BluetoothAddress.java
  └─ WindowsBluetoothAdapter.java

com.filetransfer.bluetooth.macos/
  └─ MacosBluetoothAdapter.java

com.filetransfer.bluetooth/
  └─ BluetoothAdapterConfig.java            (@Configuration, 单一 @Bean 工厂)
```

新包 `com.filetransfer.bluetooth` 与现有 `com.filetransfer.service.BluetoothService` **并存**（无需重命名），与 `service` 包同级。

## 2. SPI 接口契约

```java
public interface BluetoothAdapter {
    boolean isAdapterAvailable();
    List<BluetoothDevice> getPairedDevices();
    SendResult sendFile(String macAddress, String filePath);
    String getPlatform();              // "linux" | "windows" | "macos" | "other"
    String getUnavailableReason();      // null | "missing-tools" | "disabled" | "no-adapter" | "unsupported"

    final class SendResult {
        public static SendResult success();
        public static SendResult error(String msg);
        public boolean isSuccess();
        public String getErrorMessage();
    }
}
```

**MAC 规范化契约**：所有 `getPairedDevices()` 返回的 `BluetoothDevice.macAddress` **必须**统一为小写 `XX:XX:XX:XX:XX:XX` 格式。各实现在返回前统一规范化。

## 3. Spring Bean 装配

`BluetoothAdapterConfig` 是单一 `@Configuration` 类，工厂方法一次返回当前平台的实现：

```java
@Configuration
public class BluetoothAdapterConfig {
    @Bean
    public BluetoothAdapter bluetoothAdapter(BluetoothConfig bluetoothConfig,
                                              BluetoothCommandExecutor commandExecutor) {
        BluetoothConfig cfg = bluetoothConfig;
        if (cfg.isWindows()) {
            return new WindowsBluetoothAdapter(cfg);
        } else if (cfg.isMac()) {
            return new MacosBluetoothAdapter();
        } else {
            // Linux 与 "other" 走 BlueZ；Linux 上是生产路径。
            return new LinuxBluezAdapter(cfg, commandExecutor);
        }
    }
}
```

`BluetoothCommandExecutor` 仍保留 `@Component` 让 Spring 启动时实例化（其 `isBluetoothctlAvailable()` 检测在 Windows 上仅返回 false，无副作用）。Windows 上 `WindowsBluetoothAdapter` 不引用 `commandExecutor`。

**为什么不用 `@ConditionalOnOs`**：Spring Boot 3.x 提供 `@ConditionalOnOs`，但单一 `@Bean` 工厂让所有平台分支集中可见、避免注解组合爆炸，匹配本仓库现有 `UsbDeviceService.init()` 在 `@PostConstruct` 内做平台分支的风格。

## 4. `BluetoothConfig` 扩展

在现有 `BluetoothConfig` 中新增：

```java
private String windowsReceiveDir =
    System.getProperty("user.home") + File.separator + ".file-transfer"
        + File.separator + "bluetooth-received";
private static final String UNIX_DEFAULT_RECEIVE_DIR = "/tmp/obexd";

public boolean isWindows() {
    String os = System.getProperty("os.name");
    return os != null && os.toLowerCase().contains("win");
}
public boolean isMac() {
    String os = System.getProperty("os.name");
    return os != null && (os.toLowerCase().contains("mac") || os.toLowerCase().contains("darwin"));
}
public boolean isLinux() {
    String os = System.getProperty("os.name");
    return os != null && (os.toLowerCase().contains("linux")
        || os.toLowerCase().contains("nix") || os.toLowerCase().contains("nux"));
}
public String getPlatform() {
    if (isWindows()) return "windows";
    if (isMac()) return "macos";
    if (isLinux()) return "linux";
    return "other";
}

@PostConstruct
public void init() {
    if (isWindows() && UNIX_DEFAULT_RECEIVE_DIR.equals(receiveDir)) {
        log.info("Windows detected: overriding bluetooth.receive-dir default '{}' -> '{}'",
            receiveDir, windowsReceiveDir);
        this.receiveDir = windowsReceiveDir;
    }
}
```

## 5. Windows JNA 实现细节

### 5.1 `BluetoothApi` (com.sun.jna.Library)

```java
public interface BluetoothApi extends com.sun.jna.Library {
    BluetoothApi INSTANCE = com.sun.jna.Native.load("bluetoothapis", BluetoothApi.class,
        com.sun.jna.W32APIOptions.DEFAULT_OPTIONS);

    int BluetoothFindFirstRadio(com.sun.jna.Pointer pFindRadioParams, com.sun.jna.ptr.PointerByReference phRadio);
    int BluetoothFindNextRadio(com.sun.jna.HANDLE hFind, com.sun.jna.ptr.PointerByReference phRadio);
    int BluetoothFindRadioClose(com.sun.jna.HANDLE hFind);

    int BluetoothFindFirstDevice(com.sun.jna.Pointer pFindDeviceParams, com.sun.jna.Pointer pbtdi);
    int BluetoothFindNextDevice(com.sun.jna.HANDLE hFind, com.sun.jna.Pointer pbtdi);
    int BluetoothFindDeviceClose(com.sun.jna.HANDLE hFind);

    int BluetoothGetRadioInfo(com.sun.jna.HANDLE hRadio, com.sun.jna.Pointer pRadioInfo);

    int BluetoothSendFile(com.sun.jna.platform.win32.WinDef.HWND hwndParent,
                          com.sun.jna.Pointer pbta,
                          com.sun.jna.platform.win32.WinDef.LPCWSTR lpszFile);
}
```

`Native.load` 使用 `W32APIOptions.DEFAULT_OPTIONS` 启用自动 Unicode/ANSI 映射（`BluetoothFindRadioClose` 与 `BluetoothFindDeviceClose` 等宏在现代 Windows 上解析为 `W` 变体）。

### 5.2 JNA Structure 布局

**`BluetoothFindRadioParams`**
```java
public class BluetoothFindRadioParams extends com.sun.jna.Structure {
    public int dwSize;
    public BluetoothFindRadioParams() { dwSize = 4; read(); }
    protected java.util.List<String> getFieldOrder() { return java.util.List.of("dwSize"); }
}
```

**`BluetoothDeviceSearchParams`**
```java
public class BluetoothDeviceSearchParams extends com.sun.jna.Structure {
    public int dwSize;
    public int fReturnAuthenticated;   // BOOL (4 bytes)
    public int fReturnRemembered;
    public int fReturnUnknown;
    public int fReturnConnected;
    public BluetoothDeviceSearchParams() {
        dwSize = 4 * 5; // 5 个 DWORD
        fReturnAuthenticated = 1;
        fReturnRemembered = 1;     // "已配对" 主标志
        fReturnUnknown = 0;
        fReturnConnected = 1;      // 包含当前已连接
        read();
    }
    protected java.util.List<String> getFieldOrder() {
        return java.util.List.of("dwSize","fReturnAuthenticated","fReturnRemembered","fReturnUnknown","fReturnConnected");
    }
}
```

**`BluetoothDeviceInfo`**（按 MSDN，结构复杂，此处简化）
```java
public class BluetoothDeviceInfo extends com.sun.jna.Structure {
    public int dwSize;
    public long address;                       // BLUETOOTH_ADDRESS.ullLong (8 bytes)
    public int ulClassofDevice;
    public int fConnected;
    public int fRemembered;
    public int fAuthenticated;
    public long lastSeen;                      // SYSTEMTIME
    public long lastUsed;
    public char[] szName = new char[248];      // WCHAR[248]
    public BluetoothDeviceInfo() { dwSize = 6800; }  // ~6.8 KB
    protected java.util.List<String> getFieldOrder() { /* 顺序必须准确 */ }
}
```

本实现把 `szName` 声明为 `char[248]`，提取方式：
```java
String name = new String(info.szName).trim();  // 去除末尾 null
```
**`dwSize` 必须设置为文档值（或构造后用 `Structure.size()`）**——设置错误是 `BluetoothFindFirstDevice` 返回 `ERROR_INVALID_PARAMETER` 的首要原因。

**`BluetoothAddress`**
```java
public class BluetoothAddress extends com.sun.jna.Structure {
    public long ullLong;  // 8 字节；低 6 字节为 MAC
    public BluetoothAddress() {}
    public BluetoothAddress(byte[] mac) {
        // mac[0] 为 ullLong 的最低有效字节
        ullLong = ((long)(mac[0] & 0xFF))
                | ((long)(mac[1] & 0xFF) << 8)
                | ((long)(mac[2] & 0xFF) << 16)
                | ((long)(mac[3] & 0xFF) << 24)
                | ((long)(mac[4] & 0xFF) << 32)
                | ((long)(mac[5] & 0xFF) << 40);
        write();
    }
    public String toString() {
        long b = ullLong;
        return String.format("%02x:%02x:%02x:%02x:%02x:%02x",
            (b) & 0xFF, (b >>> 8) & 0xFF, (b >>> 16) & 0xFF,
            (b >>> 24) & 0xFF, (b >>> 32) & 0xFF, (b >>> 40) & 0xFF);
    }
    protected java.util.List<String> getFieldOrder() { return java.util.List.of("ullLong"); }
}
```

### 5.3 `WindowsBluetoothAdapter`

```java
public class WindowsBluetoothAdapter implements BluetoothAdapter {
    private final BluetoothApi api;
    private final BluetoothConfig config;

    public WindowsBluetoothAdapter(BluetoothConfig config) {
        this(config, BluetoothApi.INSTANCE);  // 生产：真实 JNA 绑定
    }

    /** 测试 seam：注入 mock 的 BluetoothApi。 */
    WindowsBluetoothAdapter(BluetoothConfig config, BluetoothApi api) {
        this.config = config;
        this.api = api;
    }

    @Override public boolean isAdapterAvailable() {
        BluetoothFindRadioParams p = new BluetoothFindRadioParams();
        p.write();
        com.sun.jna.ptr.PointerByReference hRadio = new com.sun.jna.ptr.PointerByReference();
        try {
            int hr = api.BluetoothFindFirstRadio(p.getPointer(), hRadio);
            if (hr != 0) return false;       // ERROR_NO_MORE_ITEMS 等
            api.BluetoothFindRadioClose(hRadio.getValue());
            return true;
        } catch (Throwable t) {
            log.warn("Windows Bluetooth adapter probe failed: {}", t.getMessage());
            return false;
        }
    }

    @Override public List<BluetoothDevice> getPairedDevices() {
        List<BluetoothDevice> result = new ArrayList<>();
        BluetoothDeviceSearchParams p = new BluetoothDeviceSearchParams();
        BluetoothDeviceInfo info = new BluetoothDeviceInfo();
        p.write();
        info.write();
        com.sun.jna.ptr.PointerByReference hFind = new com.sun.jna.ptr.PointerByReference();
        try {
            int hr = api.BluetoothFindFirstDevice(p.getPointer(), info.getPointer());
            if (hr != 0) return result;
            do {
                info.read();
                String mac = parseMac(info.address);
                String name = new String(info.szName).trim();
                result.add(new BluetoothDevice(name.isEmpty() ? "Bluetooth Device" : name, mac, true, null));
                info = new BluetoothDeviceInfo();
                info.write();
                hr = api.BluetoothFindNextDevice(hFind.getValue(), info.getPointer());
            } while (hr == 0);
        } catch (Throwable t) {
            log.warn("Windows paired-device enumeration failed: {}", t.getMessage());
        } finally {
            if (hFind.getValue() != null) api.BluetoothFindDeviceClose(hFind.getValue());
        }
        return result;
    }

    @Override public SendResult sendFile(String mac, String filePath) {
        byte[] macBytes = parseMacBytes(mac);
        if (macBytes == null) return SendResult.error("Invalid MAC address: " + mac);
        BluetoothAddress addr = new BluetoothAddress(macBytes);
        addr.write();
        // BluetoothSendFile 阻塞至接收方接受/拒绝（Shell 对话框）。
        int hr = api.BluetoothSendFile(null, addr.getPointer(),
            new com.sun.jna.platform.win32.WinDef.LPCWSTR(
                Paths.get(filePath).toAbsolutePath().toString()));
        if (hr == 0) return SendResult.success();
        return SendResult.error("BluetoothSendFile failed: Win32 error " + hr
            + " (file=" + filePath + ")");
    }

    @Override public String getPlatform() { return "windows"; }
    @Override public String getUnavailableReason() { return isAdapterAvailable() ? null : "no-adapter"; }
}
```

### 5.4 `BluetoothApi` 测试 seam

接收 `BluetoothApi api` 的构造函数为**包级私有**（无 `public`），同包测试可注入 Mockito mock。生产代码使用单参构造函数（加载 `BluetoothApi.INSTANCE`）——仅在 Spring 实例化 `WindowsBluetoothAdapter` 时触发，且仅在 Windows 上发生。

## 6. `LinuxBluezAdapter`：纯封装

```java
public class LinuxBluezAdapter implements BluetoothAdapter {
    private final BluetoothConfig config;
    private final BluetoothCommandExecutor executor;
    public LinuxBluezAdapter(BluetoothConfig config, BluetoothCommandExecutor executor) { ... }
    @Override public boolean isAdapterAvailable() {
        return executor.isBluetoothctlAvailable() && executor.isBluetoothAdapterAvailable();
    }
    @Override public List<BluetoothDevice> getPairedDevices() {
        // 把 BluetoothService.getPairedDevices() 中的解析逻辑搬到这里，
        // MAC 小写规范化后返回。
    }
    @Override public SendResult sendFile(String mac, String filePath) {
        try {
            String sourceMac = executor.getLocalAdapterMac();
            BluetoothCommandExecutor.ObexSendResult r = executor.executeObexSend(mac, sourceMac, filePath);
            return r.isSuccess() ? SendResult.success() : SendResult.error(r.getErrorMessage());
        } catch (IOException | InterruptedException e) {
            return SendResult.error("蓝牙文件传输失败: " + e.getMessage());
        }
    }
    @Override public String getPlatform() { return "linux"; }
    @Override public String getUnavailableReason() {
        if (!config.isEnabled()) return "disabled";
        if (!executor.isBluetoothctlAvailable()) return "missing-tools";
        return null;
    }
}
```

## 7. `BluetoothService` 重构

构造函数改为：
```java
public BluetoothService(BluetoothConfig bluetoothConfig, BluetoothAdapter adapter) {
    this.bluetoothConfig = bluetoothConfig;
    this.adapter = adapter;
    this.adapterAvailable = adapter.isAdapterAvailable();
}
```

行为矩阵：

| 方法 | Linux | Windows | macOS |
|---|---|---|---|
| `isAdapterAvailable()` | 委托给 adapter | 委托给 adapter | 委托给 adapter |
| `isBluetoothctlAvailable()` | 委托（工具存在即 true） | adapter 可用时返回 true（合成） | adapter 可用时返回 true（合成） |
| `isEnabled()` | `config.isEnabled() && adapter.isAdapterAvailable()` | 同 | 同 |
| `scanDevices()` | 保持不变 | 返回空列表（无扫描 API） | 返回空列表 |
| `getPairedDevices()` | 调 adapter | 调 adapter | 调 adapter（返回空） |
| `sendFile(mac, path)` | 后台线程 → `adapter.sendFile` | 同 | 同；adapter 返回 error → `task.errorMessage` |
| `cancelTransfer(taskId)` | Linux: `pkill obex-send.py`；Win/Mac: 仅标记 cancelled（无需 kill） | 同 | 同 |

## 8. `BluetoothReceiveWatcher` 重构

`init()` 修改：
```java
@PostConstruct
public void init() {
    if (!bluetoothConfig.isEnabled() || !bluetoothConfig.isAutoReceive()) return;
    if (bluetoothConfig.isWindows() && !bluetoothService.isAdapterAvailable()) {
        log.info("Windows 蓝牙适配器不可用，跳过接收目录轮询");
        return;
    }
    startWatching();
}
```

`startWatching()` 使用 `bluetoothConfig.getReceiveDir()`——Windows 上已被 `BluetoothConfig.@PostConstruct` 覆写为 `%USERPROFILE%\.file-transfer\bluetooth-received`。

## 9. 前端 — `bluetooth.html` 平台分支

在现有模板中追加以下 Thymeleaf 分支（与 `usb.html` 模式一致）：

```html
<!-- macOS：不支持 -->
<div th:if="${platform == 'macos'}" class="alert alert-warning">
    <strong>⚠️ macOS 上蓝牙暂不支持</strong>
    <p class="mb-0 small">macOS 没有公开的蓝牙 OBEX API；本应用暂不支持 macOS 蓝牙设备枚举与文件发送。请使用局域网文件传输或 USB 通道。</p>
</div>

<!-- Windows：适配器不可用 -->
<div th:if="${platform == 'windows' and !adapterAvailable}" class="alert alert-warning">
    <strong>⚠️ 未检测到 Windows 蓝牙适配器</strong>
    <p class="mb-0 small">请确认电脑具备蓝牙适配器且已在 Windows 设置中开启。</p>
</div>

<!-- Windows：隐藏扫描按钮，仅显示已配对设备发送 -->
<div th:if="${platform == 'windows' and adapterAvailable}">
    <div class="alert alert-info">
        ℹ️ Windows 上仅支持向<strong>已配对</strong>设备发送文件（系统 Shell OBEX 推送对话框）。
    </div>
    <!-- (已配对设备列表 + 发送按钮，扫描区隐藏) -->
</div>

<!-- Linux：保持原样 -->
<div th:if="${platform != 'windows' and platform != 'macos'}">
    <!-- 现有 Linux 流程 -->
</div>
```

## 10. `application.yml` 更新

```yaml
bluetooth:
  enabled: true
  receive-dir: /tmp/obexd
  auto-receive: true
  scan-timeout: 10
  poll-interval: 5000
  # Windows-only: BluetoothSendFile 接收文件的落地目录。
  # Windows 上若 receive-dir 启动时仍为 Unix 默认 /tmp/obexd，
  # 会自动覆写为该值（用户自定义配置不受影响）。
  windows-receive-dir: ${user.home}\.file-transfer\bluetooth-received
```

## 11. 测试策略

| 测试类 | 用例数 | Mock 策略 |
|---|---|---|
| `BluetoothConfigTest` | 10 | `System.setProperty("os.name", ...)` + `@AfterEach` 恢复 |
| `WindowsBluetoothAdapterTest` | 8 | Mockito mock `BluetoothApi`，通过包级私有构造函数注入 |
| `MacosBluetoothAdapterTest` | 3 | 不需要（跳过真实 `ProcessBuilder`，仅验证 SendResult 契约） |
| `LinuxBluezAdapterTest` | 5 | Mockito mock `BluetoothCommandExecutor` |
| `BluetoothAdapterConfigTest` | 3 | `BluetoothConfig` mock，桩 `isWindows()`/`isMac()` |
| `BluetoothServiceTest`（重写） | 5 | Mockito mock `BluetoothAdapter`；经 SPI 保留原 5 个 Linux 场景 |
| `BluetoothReceiveWatcherTest` | 3 | mock `BluetoothService.isAdapterAvailable()` |

新增测试合计约 37 个。现有测试全部保留。

**跨平台测试兼容**：所有 Windows adapter 测试在任意主机可运行（含 Linux CI），因为 `BluetoothApi` 已被 mock。无需 `@EnabledOnOs(WINDOWS)`。

## 12. 风险与缓解

| 风险 | 缓解 |
|---|---|
| 精简版 Windows 上 `Native.load("bluetoothapis")` 失败 | `WindowsBluetoothAdapter` 构造函数捕获 `UnsatisfiedLinkError`；`isAdapterAvailable()` 返回 false；UI 显示警告 |
| `BluetoothDeviceInfo` 字段偏移在不同 Windows 构建上变化 | `dwSize` 用 `Structure.size()` 动态设置（不硬编码）；JNA 从 `getFieldOrder()` 自动对齐 |
| Linux 行为回归 | 现有 5 个 `BluetoothServiceTest` 重写为 mock `BluetoothAdapter`（保留行为契约）；`BluetoothCommandExecutorTest` 不动 |
| 用户忽略对话框导致 `BluetoothSendFile` 长时间阻塞 | 调用方在后台线程运行（现有 `TransferTask` 机制）；`cancelTransfer` 无法中止它但能标记 task 为 cancelled——Windows 在用户操作后返回 |
| Windows 路径反斜杠在非 Windows JVM 上出错 | JNA `WString` 正确处理反斜杠；`Paths.get(filePath).toAbsolutePath()` 标准化 |
| 空 `szName` 返回乱码字符串 | `new String(szName).trim()`；为空时回退 "Bluetooth Device" |
| Spring 在 Windows 上仍加载 `BluetoothCommandExecutor` | 无副作用——仅触发一次 `which bluetoothctl` 返回 false。可接受 |

## 13. Rollout 计划

1. 将本设计文档验证后的变更合入 master。
2. CI：`mvn -q compile test-compile && mvn -q test`——必须在 Linux runner 上通过。
3. Linux 开发机：手动冒烟测试 `/bluetooth` 页面（保持现有行为）。
4. Windows 开发机：手机蓝牙配对 → 发送文件 → 观察接收目录与 `/bluetooth` 页面。
5. macOS 开发机：打开 `/bluetooth` 页面，验证优雅的"暂不支持"提示。

回滚：`git revert`。无持久 schema 变更——配置项 `bluetooth.windows-receive-dir` 有安全默认值，Linux 上忽略。

## 14. OpenSpec Spec 自检

- **占位符**：无残留。
- **内部一致性**：SPI 接口方法与 `bluetooth-platform-adapter` spec 和 `bluetooth-send` MODIFIED 场景一致。
- **范围**：单一聚焦变更——一个平台矩阵、一个新依赖。
- **歧义**："已配对设备"——Windows 用 `dwReturnRemembered=TRUE` / Linux 用 `devices Paired` / macOS 不支持。已在本设计文档明确。

无需进一步 spec 补丁。