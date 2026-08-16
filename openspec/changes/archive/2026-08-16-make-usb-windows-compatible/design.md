## Context

`UsbDeviceService` currently hard-codes Linux assumptions: it shells out to `lsusb`, reads `/proc/mounts`, and searches `/media`, `/mnt`, `/run/media` plus GVFS mount points. The pre-flight `checkSystemTools()` runs `which lsusb` / `which mount` and, on Windows, always returns false because those binaries don't exist there. The result is that on Windows the USB page permanently shows the warning "USB 功能未启用或系统缺少必要工具（lsusb、mount）。请检查配置或安装相关工具。" and the rest of the device/file/import/export code is unreachable.

We need a single code path that works on both Linux and Windows with no new runtime dependencies. The standard JDK already provides everything we need on Windows: `java.io.File.listRoots()` returns every drive root (e.g. `C:\`, `D:\`, `E:\`), and each `File` can be queried for its `DriveType` (REMOVABLE for U-disks and SD cards) and total/free space via `getTotalSpace()` / `getUsableSpace()` — no shell commands required.

See `proposal.md` for motivation.

## Goals / Non-Goals

**Goals:**
- USB functionality works on both Linux/macOS and Windows hosts with no behavioral regression on Linux.
- No new external dependencies (no `oshi`, no JNA, no WMI bindings).
- Configuration continues to drive behavior; platform differences are auto-detected but can be overridden via `usb.mount-points`.
- All existing import/export flows, validation rules, transfer task lifecycle, and tests on Linux remain green.
- The "missing tools" warning is replaced by a platform-aware, actionable hint.

**Non-Goals:**
- iOS AFC / Android MTP / PTP camera detection on Windows (out of scope; we only target the common case of a USB stick appearing as a removable drive letter). The Linux GVFS/MTP path stays as-is.
- Hot-plug event notification (file-system watcher). Existing polling-based detection is sufficient.
- Changing `UsbController`, `UsbDevice` model, or REST API contracts.
- Cross-platform path normalization beyond what `Paths.get()` already gives us.

## Decisions

### Decision 1: Platform detection via `System.getProperty("os.name")`

Use a small private helper `isWindows()` that checks `System.getProperty("os.name").toLowerCase().contains("win")`. macOS and Linux are detected by similar string contains. No reflection, no `File.separator` checks — `os.name` is reliable and trivial to stub in tests via `System.setProperty("os.name", ...)`.

**Why**: Simplest portable approach; one line, no new abstractions.
**Alternatives considered**:
- `System.getProperty("os.name").startsWith("Windows")` — works but `os.name` can be `"Windows 10"`, `"Windows 11"`, `"Windows Server 2022"`, so contains-match is more robust.
- Apache Commons `SystemUtils.IS_OS_WINDOWS` — would add a dependency for a one-line check. Rejected.

### Decision 2: Replace `checkSystemTools()` with `isUsbAvailable()`

The new method returns `true` if any platform-appropriate discovery path can run:
- On Windows: always `true` (we can always call `File.listRoots()`; if no removable drive is present, the device list is simply empty, but the USB page renders normally).
- On Linux/macOS: `true` if any of `lsusb`, `mount`, or the configured mount-point directories exist (we don't gate on tool binaries alone, because a user may have GVFS mounts without `lsusb`).

`toolsAvailable` field is renamed to `usbAvailable` and the gate in `isEnabled()` becomes `usbConfig.isEnabled() && usbAvailable`.

### Decision 3: Windows discovery via `File.listRoots()` + drive-type filter

In `findMountedUsbStorage()`, branch on `isWindows()`:

```text
if (Windows):
    for each root in File.listRoots():
        if root.exists() && root.canRead():
            letter = root.absolutePath (e.g. "E:\")
            if letter.equalsIgnoreCase("C:\") skip  // exclude system drive
            if letter in configured mountPoints OR root in user-configured windowsDriveLetters:
                create UsbDevice(id="usb-storage-<letter>", name="USB Drive (<letter>)",
                                 mountPoint=letter, deviceType="STORAGE")
                enrichDeviceWithSpaceInfo(device)
else:
    existing Linux/macOS logic (/proc/mounts + GVFS + mountPoints)
```

To avoid polluting the device list with `C:\` (the system drive), we filter it out by default but allow re-inclusion via `usb.mount-points` config. This matches how most USB apps on Windows work — show non-system drives, let the user pick.

### Decision 4: `enrichDeviceWithSpaceInfo()` works on both platforms

The existing implementation already uses `java.io.File.getTotalSpace()` / `getUsableSpace()`, both of which work on Windows. No changes needed. The "FUSE returns 0 → mark as -1 (unknown)" guard stays.

### Decision 5: `UsbConfig` adds `windowsDriveLetters`

Add a `List<String> windowsDriveLetters` field with default `List.of("D:\\", "E:\\", "F:\\", "G:\\", "H:\\", "I:\\", "J:\\", "K:\\")`. This is merged with `mountPoints` at runtime on Windows so users can add `E:\\` or `Z:\\` without restarting.

Also update `tempDir` default to be platform-aware:
- Windows: `${user.home}\\.file-transfer\\usb-tmp`
- Unix: `/tmp/usb-transfer` (existing default)

Achieved by giving `UsbConfig` a `@PostConstruct` that overrides `tempDir` with the platform default if the user didn't customize it (detect by checking against the literal default value).

### Decision 6: Frontend warning copy is platform-aware

`usb.html` receives the same `usbEnabled` flag it already uses. When `false` on Windows, the warning message changes from the Linux-style "missing lsusb/mount" copy to "未检测到可移动磁盘或 USB 设备，请插入设备后刷新". When `false` on Linux, the existing "missing tools" copy is kept.

We add a new model attribute `usbUnavailableReason` (string: `"missing-tools"`, `"no-devices"`, `"disabled"`) and `platform` (string: `"windows"`, `"linux"`, `"macos"`), and let the template render the appropriate message. Backend computes these in `UsbController.usbPage()`.

### Decision 7: `getUsbDeviceList()` (the `lsusb` shell-out) becomes Windows-aware

On Linux/macOS: keep calling `lsusb` and parse output.
On Windows: skip `lsusb` entirely; rely solely on `File.listRoots()` enumeration. The `Set<String>` returned to `findMountedUsbStorage` is empty on Windows (which is fine — Windows doesn't need the `lsusb` filter because we enumerate drives directly).

## Risks / Trade-offs

- **[Risk] System drive `C:\` accidentally listed as a USB device** → Mitigation: explicitly exclude `C:\` (case-insensitive) unless it's explicitly listed in `usb.windows-drive-letters` config. Also exclude drives with `DriveType.FIXED` by default on Windows.
- **[Risk] Cross-platform test coverage gap** — unit tests run on Windows (the developer machine). The Linux path may regress silently. → Mitigation: keep the Linux branch's existing test coverage (drive-letter discovery tests only run on Windows via `@EnabledOnOs(WINDOWS)`; existing Linux tests stay green via `@EnabledOnOs(LINUX)` annotations where needed). For pure logic tests (path validation, mount-point parsing), no OS annotation needed.
- **[Risk] `File.listRoots()` returning network drives** → Mitigation: filter by `DriveType.REMOVABLE`; if a drive's type can't be determined on a non-Windows JDK, fall back to including it (the user can still select it manually).
- **[Risk] Windows `tempDir` defaults differ between packaged and dev runs** → Mitigation: use `System.getProperty("user.home")` so the path is always writable under the current user's profile.
- **[Trade-off] No real "USB vendor/product" metadata on Windows** — the existing `UsbDevice` already degrades gracefully when this metadata is absent (just shows `name = "USB Drive (E:)"`). Acceptable trade-off; spec only requires the device to be discoverable, not to identify vendor/product.

## Migration Plan

No data migration. Deployment steps:
1. Merge the change to the target branch.
2. Rebuild and restart the Spring Boot application.
3. On Windows: insert a USB drive → refresh `/usb` page → drive appears in list.
4. On Linux: existing behavior is unchanged; existing tests remain green.

Rollback: revert the commit. No schema or config-file changes that would persist after rollback.

## Open Questions

None. The platform detection is straightforward and the standard JDK covers all needed operations.
