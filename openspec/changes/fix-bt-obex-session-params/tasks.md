# 蓝牙 OBEX Session 参数修复 — 任务清单

## 1. 规格文档更新

- [x] 1.1 更新 `specs/bluetooth-send/spec.md`，增加 D-Bus 会话带 Source/Target 参数创建的场景（已更新为 Python D-Bus 脚本方案）

## 2. 脚本和 Java 实现

- [x] 2.1 新增 `scripts/obex-send.py`：Python D-Bus 脚本，维持单个连接完成 CreateSession（带 Source/Target）+ SendFile + 保持连接 60 秒
- [x] 2.2 实现 `getLocalAdapterMac()`: 调用 `bluetoothctl show`，解析 `Controller` 行获取本机 MAC
- [x] 2.3 实现 `executeObexSend()`: 调用 Python 脚本，处理返回的 JSON 结果
- [x] 2.4 Java 调用超时改为 150 秒（原 30 秒超时不足）

## 3. BluetoothService 重写 sendFile()

- [x] 3.1 重写 `sendFile()`: 改用 Python D-Bus 脚本流程（getLocalMac → executeObexSend）
- [x] 3.2 更新错误处理：覆盖 python3 不可用、MAC 获取失败、CreateSession 失败、SendFile 失败等场景

## 4. 测试

- [x] 4.1 单元测试：`BluetoothCommandExecutor.getLocalAdapterMac()` MAC 地址解析
- [x] 4.2 单元测试：`BluetoothCommandExecutor.executeObexSend()` 返回解析
- [x] 4.3 单元测试：`BluetoothService.sendFile()` 成功路径
- [x] 4.4 单元测试：`BluetoothService.sendFile()` 各错误分支
- [x] 4.5 编译和测试验证：`mvn compile` + `mvn test` ✅ 测试通过

## 5. 手动验证

- [x] 5.1 启动应用，验证蓝牙页面正常加载
- [x] 5.2 向已配对的 Android 设备发送文件 — 传输成功
