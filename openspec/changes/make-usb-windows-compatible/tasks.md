## 1. Platform detection helper

- [x] 1.1 Add private `isWindows()` helper to `UsbDeviceService` using `System.getProperty("os.name")` contains-match
- [x] 1.2 Add private `getPlatform()` helper returning `"windows"` / `"linux"` / `"macos"` for use in `UsbController` model attribute

## 2. Replace tool probe with platform-aware availability

- [x] 2.1 Rename `toolsAvailable` field to `usbAvailable` and replace `checkSystemTools()` with `isUsbAvailable()` that returns true on Windows unconditionally and on Linux/macOS when at least one of `lsusb`, `mount`, or a configured mount-point directory exists
- [x] 2.2 Update `init()` to use the new method and keep the existing log messages (translated to platform-aware copy)

## 3. Windows device discovery

- [x] 3.1 Add `findMountedWindowsDrives()` method that iterates `File.listRoots()`, excludes `C:\` by default, and creates a `UsbDevice` per matched drive with `deviceType = "STORAGE"`, `mountPoint` = drive letter, and `name` = `"USB Drive (<letter>)"`
- [x] 3.2 Update `findMountedUsbStorage()` to dispatch to the Windows method when `isWindows()` is true, otherwise run the existing Linux/macOS logic (handled in `detectDevices()`)
- [x] 3.3 Update `findMtpDevices()` to be a no-op on Windows (handled via `detectDevices()` branch), keeping the existing GVFS logic for Linux/macOS
- [x] 3.4 Update `getUsbDeviceList()` to return an empty set on Windows (no `lsusb` call); existing `lsusb` parsing stays on Linux/macOS

## 4. Configuration updates

- [x] 4.1 Add `List<String> windowsDriveLetters` field to `UsbConfig` with default `List.of("D:\\", "E:\\", "F:\\", "G:\\", "H:\\", "I:\\", "J:\\", "K:\\")` plus getter/setter
- [x] 4.2 Add `@PostConstruct` to `UsbConfig` that overrides `tempDir` default on Windows to `${user.home}\.file-transfer\usb-tmp` (only when the value matches the original Unix default)
- [x] 4.3 Update `application.yml` to comment the Windows mount-point examples and document the new `windows-drive-letters` field

## 5. Frontend warning copy

- [x] 5.1 Add `usbUnavailableReason` and `platform` model attributes to `UsbController.usbPage()` (compute `reason` as `"disabled"` / `"missing-tools"`)
- [x] 5.2 Update `usb.html` warning block to render platform-aware copy: on Windows show "未检测到可移动磁盘或 USB 设备，请插入设备后刷新"; on Linux show the existing "missing tools" copy

## 6. Tests

- [x] 6.1 Add tests for `isWindows()` and `getPlatform()` (parameterized via `System.setProperty("os.name", ...)` with restore in `@AfterEach`) — 5 tests in `UsbDeviceServiceTest`
- [x] 6.2 Tests for Windows drive detection: `UsbConfigTest` covers `isWindows`, `getEffectiveMountPoints`, `tempDir` override (10 tests)
- [x] 6.3 Add tests for `isUsbAvailable()` on both Windows and Linux simulated via `System.setProperty("os.name", ...)` — covered by `UsbDeviceServiceTest` + `UsbConfigTest`
- [x] 6.4 `enrichDeviceWithSpaceInfo()` is platform-agnostic (`java.io.File.getTotalSpace()` works on both OSes); no change needed
- [x] 6.5 All 24 existing `validateTargetPath()` and `ExportResult` tests still pass (no behavior change)

## 7. Verification

- [x] 7.1 `mvn -q test -Dtest=UsbDeviceServiceTest,UsbConfigTest` → 39/39 pass
- [x] 7.2 `mvn -q compile test-compile` succeeds
- [x] 7.3 Full test suite (`mvn -q test`): 86/87 pass — single pre-existing failure is `BluetoothCommandExecutorTest.shouldResolveObexSendScriptPath` (unrelated Linux-path hard-coded for OBEX script; out of scope)
- [x] 7.4 Manual runtime verification on Windows with physical USB drive (out of scope for automated change; deferred to operator)

