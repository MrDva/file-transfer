## 1. 数据模型扩展

- [x] 1.1 在 FileMeta 实体中增加 source 字段（String，枚举值 WEB/BLUETOOTH，默认 WEB）
- [x] 1.2 在 FileMeta 实体中增加 deviceName 字段（String，nullable，记录蓝牙发送方设备名称）
- [x] 1.3 更新 FileMetaRepository，增加按 source 查询的方法（findBySourceOrderByCreatedAtDesc）

## 2. 蓝牙配置与基础设施

- [x] 2.1 在 application.yml 中新增蓝牙配置项（enabled, receive-dir, auto-receive, scan-timeout, poll-interval）
- [x] 2.2 创建 BluetoothConfig 配置类，读取蓝牙配置并注入到 BluetoothService
- [x] 2.3 创建 BluetoothCommandExecutor 工具类，封装 bluetoothctl 命令调用和输出解析
- [x] 2.4 实现蓝牙适配器状态检测（检查系统是否支持蓝牙、适配器是否可用）

## 3. 蓝牙设备发现功能

- [x] 3.1 实现 BluetoothService.scanDevices() 方法，调用 bluetoothctl scan 扫描附近设备
- [x] 3.2 实现 BluetoothService.getPairedDevices() 方法，获取已配对设备列表
- [x] 3.3 实现蓝牙设备模型类 BluetoothDevice（name, macAddress, paired, rssi）
- [x] 3.4 实现 BluetoothController 的扫描和列表 API（GET /api/bluetooth/scan, GET /api/bluetooth/devices）

## 4. 蓝牙文件发送功能

- [x] 4.1 实现 BluetoothService.sendFile(macAddress, filePath) 方法，通过 bluetoothctl 发送文件
- [x] 4.2 实现传输任务管理（TransferTask 模型：taskId, status, progress, fileName, targetDevice）
- [x] 4.3 实现传输状态查询 API（GET /api/bluetooth/status/{taskId}）
- [x] 4.4 实现发送 API（POST /api/bluetooth/send），接收文件 ID 和目标设备 MAC 地址
- [x] 4.5 实现传输取消功能（取消正在进行的蓝牙传输）

## 5. 蓝牙文件接收功能

- [x] 5.1 创建 BluetoothReceiveWatcher 后台线程类，轮询 obexd 接收目录
- [x] 5.2 实现新文件检测逻辑（通过文件最后修改时间或文件名变化检测新文件）
- [x] 5.3 实现文件处理逻辑：将新文件移动到 uploads 目录并创建 FileMeta 记录（source=BLUETOOTH）
- [x] 5.4 在应用启动时根据配置自动启动/停止接收监控线程
- [x] 5.5 实现接收文件列表 API（GET /api/bluetooth/received）

## 6. 蓝牙管理 Web 页面

- [x] 6.1 创建蓝牙管理页面模板（bluetooth.html），包含适配器状态、设备列表、接收文件区域
- [x] 6.2 实现蓝牙管理页面 Controller（GET /bluetooth）
- [x] 6.3 实现设备扫描结果的前端展示（设备列表 + 扫描状态）
- [x] 6.4 实现文件发送选择界面（从文件列表选择文件 + 选择目标设备）
- [x] 6.5 实现传输进度前端展示（轮询状态 API + 进度条更新）
- [x] 6.6 实现蓝牙接收文件列表展示（带来源标识）

## 7. 文件列表扩展（来源筛选与标识）

- [x] 7.1 修改文件列表 API 支持 source 参数筛选（GET /api/files?source=WEB|BLUETOOTH|ALL）
- [x] 7.2 修改首页模板，在文件列表中添加来源筛选标签页（全部/Web/蓝牙）
- [x] 7.3 在文件列表每个条目中添加来源标识徽章（Web/蓝牙图标或文字标签）
- [x] 7.4 修改 FileService 支持按 source 查询文件

## 8. 测试与验证

- [x] 8.1 验证蓝牙适配器检测功能（有/无蓝牙适配器两种场景）
- [x] 8.2 验证蓝牙设备扫描和已配对设备列表显示
- [x] 8.3 验证蓝牙文件发送功能（向已配对设备发送文件）
- [x] 8.4 验证蓝牙文件接收功能（从其他设备接收文件并自动入库）
- [x] 8.5 验证文件来源标识和筛选功能
- [x] 8.6 验证蓝牙功能关闭时（bluetooth.enabled=false）不影响 Web 核心功能
- [x] 8.7 验证蓝牙适配器不可用时的优雅降级提示
