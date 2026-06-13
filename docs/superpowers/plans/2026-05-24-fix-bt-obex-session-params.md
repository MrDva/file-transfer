# 蓝牙 OBEX Session 参数修复 — 实施计划（已归档）

> **状态：已完成**
> 实际实现采用 Python D-Bus 脚本方案（非原计划的 gdbus 命令行方案），
> 因为 `gdbus call` 每次开新进程导致 D-Bus 连接断开 → obexd 清理 session，
> 且无法保持 session 存活完成传输。

## 最终实现方案

### 核心改动

| 文件 | 改动 |
|------|------|
| `scripts/obex-send.py` | **新增** Python D-Bus 脚本，使用 `python3-dbus` 库 |
| `BluetoothCommandExecutor.java` | 新增 `executeObexSend()` 调用 Python 脚本；150 秒超时 |
| `BluetoothService.java` | 重写 `sendFile()` 适配新流程 |

### Python 脚本流程

```
1. dbus.SessionBus() — 连接 session 总线
2. CreateSession(target, {'Source': source, 'Target': 'opp'})
3. SendFile(file)
4. time.sleep(60) — 保持连接存活，防止 obexd 取消 session
5. 输出 {"status": "complete"}
```

### 关键发现

- D-Bus 连接断开 → obexd 清理 session → 手机显示"用户取消了传输"
- Python 脚本在 `SendFile` 后**必须保持运行**（不退出、不轮询），只用 `sleep` 保持连接
- 不能轮询 transfer 对象的 Properties — 可能会干扰 obexd 内部状态机

### 验证结果

- 手动测试：文件可成功传输到 Android 手机
- `mvn compile` + `mvn test` ✅ 测试通过

### 相关文档

- `openspec/changes/fix-bt-obex-session-params/proposal.md`
- `openspec/changes/fix-bt-obex-session-params/design.md`
- `openspec/changes/fix-bt-obex-session-params/tasks.md`
- `openspec/changes/fix-bt-obex-session-params/specs/bluetooth-send/spec.md`
