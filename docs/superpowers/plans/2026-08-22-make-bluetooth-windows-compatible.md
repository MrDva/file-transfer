# Make Bluetooth Windows-Compatible 实现计划

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让蓝牙传输通道在 Windows 上完整可用：适配器检测 + 已配对设备枚举 + 向已配对设备 OBEX 文件推送（经 Win32 `BluetoothSendFile`）；Linux 现有行为零回归；macOS 优雅降级。

**Architecture:** 引入 `BluetoothAdapter` SPI 接口（`com.filetransfer.bluetooth.spi`），三平台实现：`LinuxBluezAdapter`（封装现有 `BluetoothCommandExecutor`）、`WindowsBluetoothAdapter`（JNA 调用 `bluetoothapis.dll`）、`MacosBluetoothAdapter`（system_profiler + 降级）。`BluetoothService` 改为依赖 SPI；`BluetoothReceiveWatcher` 平台感知接收目录；前端按平台渲染差异化 UI。参考 USB 模块已验证的跨平台模式。

**Tech Stack:** Spring Boot 3.2.5, Java 21, Maven, JNA 5.13.0 (`net.java.dev.jna:jna-platform`), Thymeleaf, JUnit 5 + Mockito

**Spec:**
- `openspec/changes/make-bluetooth-windows-compatible/proposal.md`
- `openspec/changes/make-bluetooth-windows-compatible/specs/bluetooth-platform-adapter/spec.md`
- `openspec/changes/make-bluetooth-windows-compatible/specs/bluetooth-windows-receive/spec.md`
- `openspec/changes/make-bluetooth-windows-compatible/specs/bluetooth-send/spec.md`
- `docs/superpowers/specs/2026-08-22-make-bluetooth-windows-compatible-design.md`

## Global Constraints

- 语言：`zh-CN`（Comet artifact language）
- 版本基线：Spring Boot 3.2.5, Java 21, JNA 5.13.0
- 依赖限制：仅新增 `net.java.dev.jna:jna-platform`，不得引入额外第三方依赖
- 无破坏性变更：REST API、`BluetoothDevice`、`TransferTask`、`FileMeta` 模型、现有 Linux 测试全部保持兼容
- MAC 地址统一为小写 `XX:XX:XX:XX:XX:XX` 格式
- 跨平台测试：Windows JNA 测试通过 Mockito mock `BluetoothApi` 实现，无需真实硬件，无需 `@EnabledOnOs`

## 文件结构映射

| 文件路径 | 操作 | 负责 |
|---|---|---|
| `pom.xml` | Modify | 新增 JNA 依赖 |
| `src/main/java/com/filetransfer/config/BluetoothConfig.java` | Modify | 平台探测方法、windowsReceiveDir、@PostConstruct 覆写 |
| `src/main/java/com/filetransfer/bluetooth/spi/BluetoothAdapter.java` | Create | SPI 接口 + SendResult + 异常 |
| `src/main/java/com/filetransfer/bluetooth/spi/BluetoothAdapterUnavailableException.java` | Create | 统一异常 |
| `src/main/java/com/filetransfer/bluetooth/BluetoothAdapterConfig.java` | Create | 单一 @Bean 工厂 |
| `src/main/java/com/filetransfer/bluetooth/linux/LinuxBluezAdapter.java` | Create | 封装现有逻辑 |
| `src/main/java/com/filetransfer/bluetooth/windows/BluetoothApi.java` | Create | JNA Library 接口 |
| `src/main/java/com/filetransfer/bluetooth/windows/BluetoothFindRadioParams.java` | Create | JNA Structure |
| `src/main/java/com/filetransfer/bluetooth/windows/BluetoothDeviceSearchParams.java` | Create | JNA Structure |
| `src/main/java/com/filetransfer/bluetooth/windows/BluetoothDeviceInfo.java` | Create | JNA Structure |
| `src/main/java/com/filetransfer/bluetooth/windows/BluetoothAddress.java` | Create | JNA Structure |
| `src/main/java/com/filetransfer/bluetooth/windows/WindowsBluetoothAdapter.java` | Create | Windows 实现 + 测试 seam |
| `src/main/java/com/filetransfer/bluetooth/macos/MacosBluetoothAdapter.java` | Create | macOS 降级 |
| `src/main/java/com/filetransfer/service/BluetoothService.java` | Modify | 构造函数改为 SPI，行为矩阵实现 |
| `src/main/java/com/filetransfer/service/BluetoothReceiveWatcher.java` | Modify | init() 平台感知、Windows 接收目录 |
| `src/main/java/com/filetransfer/controller/BluetoothController.java` | Modify | 增加 platform/unavailableReason 模型属性 |
| `src/main/resources/templates/bluetooth.html` | Modify | 平台分支 UI |
| `src/main/resources/application.yml` | Modify | 新增 windows-receive-dir |
| `src/test/java/com/filetransfer/config/BluetoothConfigTest.java` | Create | 平台探测测试 |
| `src/test/java/com/filetransfer/bluetooth/windows/WindowsBluetoothAdapterTest.java` | Create | Mock BluetoothApi 测试 |
| `src/test/java/com/filetransfer/bluetooth/macos/MacosBluetoothAdapterTest.java` | Create | 降级契约测试 |
| `src/test/java/com/filetransfer/bluetooth/linux/LinuxBluezAdapterTest.java` | Create | 封装层测试 |
| `src/test/java/com/filetransfer/bluetooth/BluetoothAdapterConfigTest.java` | Create | Bean 工厂测试 |
| `src/test/java/com/filetransfer/service/BluetoothServiceTest.java` | Modify | 重写为 mock SPI，保留 5 个 Linux 场景 |
| `src/test/java/com/filetransfer/service/BluetoothReceiveWatcherTest.java` | Modify/Extend | Windows 适配器不可用时不启动 |

### Task 1: Maven 依赖

**Files:**
- Modify: `pom.xml`

**Interfaces:**
- Produces: `net.java.dev.jna:jna-platform:5.13.0` 编译时/运行时可用

- [ ] **Step 1: 编写失败测试**（验证依赖缺失）

```bash
# 验证当前不包含 jna-platform
cd D:\project\file-transfer
mvn -q dependency:tree | grep -i jna || echo "NOT FOUND"
# 预期输出: NOT FOUND
```

- [ ] **Step 2: 添加依赖**

```xml
<!-- pom.xml <dependencies> 内插入 -->
<dependency>
    <groupId>net.java.dev.jna</groupId>
    <artifactId>jna-platform</artifactId>
    <version>5.13.0</version>
</dependency>
```

- [ ] **Step 3: 验证依赖解析**

```bash
cd D:\project\file-transfer
mvn -q dependency:tree | grep -A2 jna-platform
# 预期输出: jna-platform:5.13.0 + jna:5.13.0
```

- [ ] **Step 4: 编译验证**

```bash
cd D:\project\file-transfer
mvn -q compile
# 预期: BUILD SUCCESS
```

- [ ] **Step 5: 提交**

```bash
git add pom.xml
git commit -m "build: add jna-platform 5.13.0 for Windows Bluetooth JNA binding"
```

### Task 2: BluetoothConfig 平台感知扩展

**Files:**
- Modify: `src/main/java/com/filetransfer/config/BluetoothConfig.java`

**Interfaces:**
- Consumes: `pom.xml` (JNA 已就绪)
- Produces: `isWindows()`/`isMac()`/`isLinux()`/`getPlatform()`/`windowsReceiveDir` + `@PostConstruct init()`

- [ ] **Step 1: 编写测试先行** (`BluetoothConfigTest.java` 新建) — 见测试代码块

- [ ] **Step 2: 运行测试确认失败**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=BluetoothConfigTest
# 预期: 测试编译失败 / 找不到类
```

- [ ] **Step 3: 实现 `BluetoothConfig` 扩展** — 见实现代码块

- [ ] **Step 4: 运行测试验证通过**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=BluetoothConfigTest
# 预期: 10/10 PASS
```

- [ ] **Step 5: 提交**

```bash
git add src/main/java/com/filetransfer/config/BluetoothConfig.java \
         src/test/java/com/filetransfer/config/BluetoothConfigTest.java
git commit -m "feat(bt): add platform detection + windowsReceiveDir override in BluetoothConfig"
```

### Task 3: SPI 接口与异常类

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/spi/BluetoothAdapter.java`
- Create: `src/main/java/com/filetransfer/bluetooth/spi/BluetoothAdapterUnavailableException.java`

**Interfaces:**
- Produces: `BluetoothAdapter` 接口、`SendResult` 静态内部类、异常类供后续实现依赖

- [ ] **Step 1: 编写测试先行**（仅编译验证）

```bash
ls D:\project\file-transfer\src\main\java\com\filetransfer\bluetooth\spi\BluetoothAdapter.java 2>/dev/null || echo "MISSING"
# 预期: MISSING
```

- [ ] **Step 2: 实现 `BluetoothAdapter.java`**

```java
package com.filetransfer.bluetooth.spi;
import com.filetransfer.model.BluetoothDevice; import java.util.List;
public interface BluetoothAdapter {
    boolean isAdapterAvailable();
    List<BluetoothDevice> getPairedDevices();
    SendResult sendFile(String macAddress, String filePath);
    String getPlatform();
    String getUnavailableReason();
    final class SendResult {
        private final boolean success; private final String errorMessage;
        private SendResult(boolean s, String e) { success=s; errorMessage=e; }
        public static SendResult success() { return new SendResult(true,null); }
        public static SendResult error(String m) { return new SendResult(false,m); }
        public boolean isSuccess() { return success; }
        public String getErrorMessage() { return errorMessage; }
    }
}
```

- [ ] **Step 3: 实现 `BluetoothAdapterUnavailableException.java`**

```java
package com.filetransfer.bluetooth.spi;
public class BluetoothAdapterUnavailableException extends RuntimeException {
    private final String platform; private final String reason;
    public BluetoothAdapterUnavailableException(String p, String r, String m) { super(m); platform=p; reason=r; }
    public String getPlatform() { return platform; }
    public String getReason() { return reason; }
}
```

- [ ] **Step 4: 编译验证**

```bash
cd D:\project\file-transfer
mvn -q compile
# 预期: BUILD SUCCESS
```

- [ ] **Step 5: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/spi/BluetoothAdapter.java \
         src/main/java/com/filetransfer/bluetooth/spi/BluetoothAdapterUnavailableException.java
git commit -m "feat(bt): add BluetoothAdapter SPI interface + SendResult + UnavailableException"
```

### Task 4: Spring Bean 工厂配置

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/BluetoothAdapterConfig.java`

**Interfaces:**
- Consumes: `BluetoothConfig`、`BluetoothCommandExecutor`、SPI 接口
- Produces: `@Bean BluetoothAdapter bluetoothAdapter(...)` 单一工厂

- [ ] **Step 1: 编写测试先行** (`BluetoothAdapterConfigTest.java` 新建) — 见测试代码块
- [ ] **Step 2: 运行测试确认失败**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=BluetoothAdapterConfigTest
# 预期: 编译失败
```

- [ ] **Step 3: 实现 `BluetoothAdapterConfig.java`**

```java
package com.filetransfer.bluetooth;
import com.filetransfer.bluetooth.linux.LinuxBluezAdapter;
import com.filetransfer.bluetooth.macos.MacosBluetoothAdapter;
import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.bluetooth.windows.WindowsBluetoothAdapter;
import com.filetransfer.config.BluetoothConfig;
import com.filetransfer.service.BluetoothCommandExecutor;
import org.springframework.context.annotation.Bean; import org.springframework.context.annotation.Configuration;
@Configuration
public class BluetoothAdapterConfig {
    @Bean
    public BluetoothAdapter bluetoothAdapter(BluetoothConfig bluetoothConfig,
                                              BluetoothCommandExecutor commandExecutor) {
        BluetoothConfig cfg = bluetoothConfig;
        if (cfg.isWindows()) return new WindowsBluetoothAdapter(cfg);
        else if (cfg.isMac()) return new MacosBluetoothAdapter();
        else return new LinuxBluezAdapter(cfg, commandExecutor);
    }
}
```

- [ ] **Step 4: 运行测试验证通过**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=BluetoothAdapterConfigTest
# 预期: 3/3 PASS
```

- [ ] **Step 5: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/BluetoothAdapterConfig.java \
         src/test/java/com/filetransfer/bluetooth/BluetoothAdapterConfigTest.java
git commit -m "feat(bt): add BluetoothAdapterConfig factory bean for platform-specific adapter"
```

### Task 5: LinuxBluezAdapter 封装层

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/linux/LinuxBluezAdapter.java`
- Create: `src/test/java/com/filetransfer/bluetooth/linux/LinuxBluezAdapterTest.java`

**Interfaces:**
- Consumes: `BluetoothConfig`、`BluetoothCommandExecutor`、SPI 接口
- Produces: Linux 实现（零行为变更，仅委托）

- [ ] **Step 1: 编写测试先行** — 见测试代码块
- [ ] **Step 2: 实现 `LinuxBluezAdapter.java`** — 见实现代码块
- [ ] **Step 3: 运行测试验证**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=LinuxBluezAdapterTest
# 预期: 5/5 PASS
```

- [ ] **Step 4: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/linux/LinuxBluezAdapter.java \
         src/test/java/com/filetransfer/bluetooth/linux/LinuxBluezAdapterTest.java
git commit -m "feat(bt): add LinuxBluezAdapter wrapping existing BlueZ logic"
```

### Task 6: Windows JNA Structures (4 个类)

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/windows/BluetoothFindRadioParams.java`
- Create: `src/main/java/com/filetransfer/bluetooth/windows/BluetoothDeviceSearchParams.java`
- Create: `src/main/java/com/filetransfer/bluetooth/windows/BluetoothDeviceInfo.java`
- Create: `src/main/java/com/filetransfer/bluetooth/windows/BluetoothAddress.java`

**Interfaces:**
- Produces: 4 个 JNA `Structure` 子类，供 `BluetoothApi` 与 `WindowsBluetoothAdapter` 使用

- [ ] **Step 1: 实现 `BluetoothFindRadioParams.java`** — `dwSize=4`
- [ ] **Step 2: 实现 `BluetoothDeviceSearchParams.java`** — `dwSize=20`, `fReturnRemembered=1`
- [ ] **Step 3: 实现 `BluetoothDeviceInfo.java`** — `dwSize=6800`, `szName=char[248]`, `address=long`
- [ ] **Step 4: 实现 `BluetoothAddress.java`** — `ullLong` 8 字节，`toString()` 输出小写 MAC
- [ ] **Step 5: 编译验证**

```bash
cd D:\project\file-transfer
mvn -q compile
# 预期: BUILD SUCCESS
```

- [ ] **Step 6: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/windows/BluetoothFindRadioParams.java \
         src/main/java/com/filetransfer/bluetooth/windows/BluetoothDeviceSearchParams.java \
         src/main/java/com/filetransfer/bluetooth/windows/BluetoothDeviceInfo.java \
         src/main/java/com/filetransfer/bluetooth/windows/BluetoothAddress.java
git commit -m "feat(bt): add Windows JNA Structure classes for Bluetooth API"
```

### Task 7: Windows BluetoothApi JNA 接口

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/windows/BluetoothApi.java`

**Interfaces:**
- Produces: `BluetoothApi extends Library`，供 `WindowsBluetoothAdapter` 使用

- [ ] **Step 1: 实现 `BluetoothApi.java`** — 声明 7 个方法（FindRadio/FindDevice/Close/GetRadioInfo/SendFile）
- [ ] **Step 2: 编译验证**

```bash
cd D:\project\file-transfer
mvn -q compile
# 预期: BUILD SUCCESS
```

- [ ] **Step 3: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/windows/BluetoothApi.java
git commit -m "feat(bt): add BluetoothApi JNA Library interface for bluetoothapis.dll"
```

### Task 8: WindowsBluetoothAdapter 实现 + 测试

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/windows/WindowsBluetoothAdapter.java`
- Create: `src/test/java/com/filetransfer/bluetooth/windows/WindowsBluetoothAdapterTest.java`

**Interfaces:**
- Consumes: `BluetoothConfig`、`BluetoothApi`、JNA Structures、SPI 接口
- Produces: 完整 Windows 实现 + 包级私有测试 seam 构造函数

- [ ] **Step 1: 编写测试先行** (`WindowsBluetoothAdapterTest.java`) — 8 个测试用例 mock `BluetoothApi`
- [ ] **Step 2: 实现 `WindowsBluetoothAdapter.java`** — `isAdapterAvailable`/`getPairedDevices`/`sendFile` + 包级私有构造函数注入 `BluetoothApi`
- [ ] **Step 3: 运行测试验证**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=WindowsBluetoothAdapterTest
# 预期: 8/8 PASS
```

- [ ] **Step 4: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/windows/WindowsBluetoothAdapter.java \
         src/test/java/com/filetransfer/bluetooth/windows/WindowsBluetoothAdapterTest.java
git commit -m "feat(bt): add WindowsBluetoothAdapter with JNA BluetoothSendFile + test seam"
```

### Task 9: macOS 降级实现 + 测试

**Files:**
- Create: `src/main/java/com/filetransfer/bluetooth/macos/MacosBluetoothAdapter.java`
- Create: `src/test/java/com/filetransfer/bluetooth/macos/MacosBluetoothAdapterTest.java`

**Interfaces:**
- Consumes: SPI 接口
- Produces: macOS 降级实现（adapter 检测可用，枚举/发送返回 unsupported）

- [ ] **Step 1: 编写测试先行** (4 用例) — `isAdapterAvailable`/`getPairedDevices`/`sendFile`/`getPlatform`
- [ ] **Step 2: 实现 `MacosBluetoothAdapter.java`** — `system_profiler SPBluetoothDataType` 检测，枚举空列表，发送返回 "macOS 上蓝牙文件发送暂不支持"
- [ ] **Step 3: 运行测试验证**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=MacosBluetoothAdapterTest
# 预期: 4/4 PASS
```

- [ ] **Step 4: 提交**

```bash
git add src/main/java/com/filetransfer/bluetooth/macos/MacosBluetoothAdapter.java \
         src/test/java/com/filetransfer/bluetooth/macos/MacosBluetoothAdapterTest.java
git commit -m "feat(bt): add MacosBluetoothAdapter graceful degradation"
```

### Task 10: BluetoothService 重构为 SPI 驱动

**Files:**
- Modify: `src/main/java/com/filetransfer/service/BluetoothService.java`
- Modify: `src/test/java/com/filetransfer/service/BluetoothServiceTest.java`

**Interfaces:**
- Consumes: `BluetoothAdapter` (SPI)、`BluetoothConfig`
- Produces: 行为矩阵实现（Linux/Windows/macOS 统一委托）

- [ ] **Step 1: 重写测试** (`BluetoothServiceTest.java`) — 7 个用例 mock `BluetoothAdapter`，保留 Linux 5 场景 + Windows/macOS 2 场景
- [ ] **Step 2: 实现 `BluetoothService.java`** — 构造函数改为 `(BluetoothConfig, BluetoothAdapter)`，`scanDevices` 非 Linux 返回空，`cancelTransfer` Linux `pkill` 其他平台仅标记
- [ ] **Step 3: 运行测试验证**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=BluetoothServiceTest
# 预期: 7/7 PASS
```

- [ ] **Step 4: 提交**

```bash
git add src/main/java/com/filetransfer/service/BluetoothService.java \
         src/test/java/com/filetransfer/service/BluetoothServiceTest.java
git commit -m "refactor(bt): BluetoothService now delegates to BluetoothAdapter SPI"
```

### Task 11: BluetoothReceiveWatcher 平台感知

**Files:**
- Modify: `src/main/java/com/filetransfer/service/BluetoothReceiveWatcher.java`
- Modify: `src/test/java/com/filetransfer/service/BluetoothReceiveWatcherTest.java`

**Interfaces:**
- Consumes: `BluetoothConfig`、`BluetoothService`、`FileService`、`FileMetaRepository`
- Produces: Windows 下 adapter 不可用时不启动轮询；Windows 接收目录

- [ ] **Step 1: 修改 `init()`** — Windows 且 `!bluetoothService.isAdapterAvailable()` 时记录日志并返回
- [ ] **Step 2: 扩展测试** — 验证 Windows adapter 不可用时不启动
- [ ] **Step 3: 运行测试验证**

```bash
cd D:\project\file-transfer
mvn -q test -Dtest=BluetoothReceiveWatcherTest
# 预期: 通过
```

- [ ] **Step 4: 提交**

```bash
git add src/main/java/com/filetransfer/service/BluetoothReceiveWatcher.java \
         src/test/java/com/filetransfer/service/BluetoothReceiveWatcherTest.java
git commit -m "feat(bt): ReceiveWatcher skips polling on Windows when adapter unavailable"
```

### Task 12: BluetoothController 注入平台模型属性

**Files:**
- Modify: `src/main/java/com/filetransfer/controller/BluetoothController.java`

**Interfaces:**
- Consumes: `BluetoothAdapter` (`getPlatform`、`getUnavailableReason`)
- Produces: 模板可用 `platform`、`bluetoothUnavailableReason`

- [ ] **Step 1: `bluetoothPage()` 中添加**

```java
model.addAttribute("platform", adapter.getPlatform());
model.addAttribute("bluetoothUnavailableReason", adapter.getUnavailableReason());
```

- [ ] **Step 2: 编译验证**

```bash
cd D:\project\file-transfer
mvn -q compile
# 预期: BUILD SUCCESS
```

- [ ] **Step 3: 提交**

```bash
git add src/main/java/com/filetransfer/controller/BluetoothController.java
git commit -m "feat(bt): BluetoothController injects platform + unavailableReason for template"
```

### Task 13: 前端 `bluetooth.html` 平台分支 UI

**Files:**
- Modify: `src/main/resources/templates/bluetooth.html`

**Interfaces:**
- Consumes: `platform`、`adapterAvailable`、`bluetoothUnavailableReason`
- Produces: macOS/Windows/Linux 差异化渲染

- [ ] **Step 1: 编辑模板** — 插入 macOS 警告、Windows 无 adapter 警告、Windows 有 adapter 信息提示（隐藏扫描区）、Linux 保持原样
- [ ] **Step 2: 编译验证** → `mvn -q compile`
- [ ] **Step 3: 提交**

```bash
git add src/main/resources/templates/bluetooth.html
git commit -m "feat(bt): bluetooth.html platform-aware UI (macOS/Windows/Linux)"
```

### Task 14: application.yml 新增配置键

**Files:**
- Modify: `src/main/resources/application.yml`

- [ ] **Step 1: 在 `bluetooth:` 下追加**

```yaml
  # Windows-only: receive dir for files pushed via BluetoothSendFile.
  # On Windows, if receive-dir is still the Unix default /tmp/obexd at startup,
  # it is auto-overridden to this value (user customizations are preserved).
  windows-receive-dir: ${user.home}\.file-transfer\bluetooth-received
```

- [ ] **Step 2: 验证启动日志** → 观察 "Windows detected: overriding bluetooth.receive-dir default"
- [ ] **Step 3: 提交**

```bash
git add src/main/resources/application.yml
git commit -m "config(bt): add bluetooth.windows-receive-dir default with comment"
```

### Task 15: 全量测试与验证

**Files:** (无新增)

- [ ] **Step 1: 编译 + 测试编译**

```bash
cd D:\project\file-transfer
mvn -q compile test-compile
# 预期: BUILD SUCCESS
```

- [ ] **Step 2: 全量测试**

```bash
cd D:\project\file-transfer
mvn -q test
# 预期: 所有测试通过（现有 ~87 + 新增 ~37 ≈ 124）
```

- [ ] **Step 3: 提交最终验证**

```bash
git add -A
git commit -m "test(bt): full test suite passes; ready for verification"
```

## 自检清单

- [ ] **Spec coverage:** 所有 3 个 spec 文件的每个 Requirement/Scenario 均有对应 Task 实现
- [ ] **Placeholder scan:** 无 "TBD" / "implement later" / "add error handling" 等占位符
- [ ] **Type consistency:** 所有任务中类名、方法签名、字段名与设计文档完全一致
- [ ] **Cross-task 接口一致性:** Task 3 SPI 被 Task 4/5/8/9/10 统一实现/消费；`BluetoothConfig` 新增方法被 Task 2/10/11 使用

---

**Plan complete and saved to** `docs/superpowers/plans/2026-08-22-make-bluetooth-windows-compatible.md`.

**Two execution options:**

1. **Subagent-Driven (recommended)** — I dispatch a fresh subagent per task, review between tasks, fast iteration
2. **Inline Execution** — Execute tasks in this session using executing-plans, batch execution with checkpoints

**Which approach?**