package com.filetransfer.controller;

import com.filetransfer.model.UsbDevice;
import com.filetransfer.service.UsbDeviceService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/usb")
public class UsbController {

    private final UsbDeviceService usbDeviceService;

    public UsbController(UsbDeviceService usbDeviceService) {
        this.usbDeviceService = usbDeviceService;
    }

    /**
     * USB 管理首页
     */
    @GetMapping
    public String usbPage(Model model) {
        model.addAttribute("usbEnabled", usbDeviceService.isEnabled());
        model.addAttribute("platform", usbDeviceService.getPlatform());
        model.addAttribute("usbUnavailableReason", usbDeviceService.getUnavailableReason());
        return "usb";
    }

    // ========== REST API ==========

    @RestController
    @RequestMapping("/api/usb")
    public static class UsbApiController {

        private final UsbDeviceService usbDeviceService;

        public UsbApiController(UsbDeviceService usbDeviceService) {
            this.usbDeviceService = usbDeviceService;
        }

        /**
         * 获取已连接的 USB 设备列表
         */
        @GetMapping("/devices")
        public ResponseEntity<List<UsbDevice>> getDevices() {
            List<UsbDevice> devices = usbDeviceService.detectDevices();
            return ResponseEntity.ok(devices);
        }

        /**
         * 重新扫描 USB 设备
         */
        @PostMapping("/devices/scan")
        public ResponseEntity<List<UsbDevice>> scanDevices() {
            List<UsbDevice> devices = usbDeviceService.detectDevices();
            return ResponseEntity.ok(devices);
        }

        /**
         * 浏览 USB 设备上的文件目录
         */
        @GetMapping("/devices/{deviceId}/files")
        public ResponseEntity<?> listFiles(
                @PathVariable String deviceId,
                @RequestParam(value = "path", required = false, defaultValue = "") String path) {

            // 查找设备
            List<UsbDevice> devices = usbDeviceService.detectDevices();
            UsbDevice device = devices.stream()
                    .filter(d -> d.getId().equals(deviceId))
                    .findFirst()
                    .orElse(null);

            if (device == null) {
                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", "未找到指定的 USB 设备"
                ));
            }

            List<UsbDeviceService.FileEntry> files = usbDeviceService.listFiles(device.getMountPoint(), path);
            Map<String, Object> result = new HashMap<>();
            result.put("success", true);
            result.put("device", device);
            result.put("files", files);
            result.put("currentPath", path != null && !path.isEmpty() ? path : "/");
            return ResponseEntity.ok(result);
        }

        /**
         * 从 USB 设备导入文件
         */
        @PostMapping("/import")
        public ResponseEntity<?> importFile(@RequestBody Map<String, String> request) {
            String deviceId = request.get("deviceId");
            String filePath = request.get("filePath");

            if (deviceId == null || filePath == null) {
                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", "缺少必要参数: deviceId, filePath"
                ));
            }

            UsbDeviceService.ImportResult result = usbDeviceService.importFile(deviceId, filePath);
            if (result.isSuccess()) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", true);
                response.put("message", result.getMessage());
                response.put("file", result.getFileMeta());
                response.put("taskId", result.getTaskId());
                return ResponseEntity.ok(response);
            } else {
                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", result.getMessage()
                ));
            }
        }

        /**
         * 导出文件到 USB 设备
         */
        @PostMapping("/export")
        public ResponseEntity<?> exportFile(@RequestBody Map<String, Object> request) {
            String fileId = (String) request.get("fileId");
            String deviceId = (String) request.get("deviceId");
            String targetPath = (String) request.get("targetPath");
            boolean createDirs = request.get("createDirs") instanceof Boolean
                    ? (Boolean) request.get("createDirs") : false;

            if (fileId == null || deviceId == null || targetPath == null) {
                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", "缺少必要参数: fileId, deviceId, targetPath"
                ));
            }

            UsbDeviceService.ExportResult result = usbDeviceService.exportFile(fileId, deviceId, targetPath, createDirs);
            if (result.isSuccess()) {
                Map<String, Object> response = new HashMap<>();
                response.put("success", true);
                response.put("message", result.getMessage());
                response.put("taskId", result.getTaskId());
                return ResponseEntity.ok(response);
            } else {
                Map<String, Object> errorResponse = new HashMap<>();
                errorResponse.put("success", false);
                errorResponse.put("message", result.getMessage());
                if (result.getCode() != null) {
                    errorResponse.put("code", result.getCode());
                }
                if (result.getPath() != null) {
                    errorResponse.put("path", result.getPath());
                }
                return ResponseEntity.badRequest().body(errorResponse);
            }
        }

        /**
         * 获取服务器上的文件列表（用于导出到 USB）
         */
        @GetMapping("/server-files")
        public ResponseEntity<?> getServerFiles() {
            List<com.filetransfer.model.FileMeta> files = usbDeviceService.getServerFiles();
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "files", files
            ));
        }

        /**
         * 查询传输任务状态
         */
        @GetMapping("/status/{taskId}")
        public ResponseEntity<?> getTransferStatus(@PathVariable String taskId) {
            UsbDeviceService.TransferTask task = usbDeviceService.getTransferStatus(taskId);
            if (task == null) {
                return ResponseEntity.badRequest().body(Map.of(
                        "success", false,
                        "message", "未找到传输任务"
                ));
            }
            return ResponseEntity.ok(task);
        }

        /**
         * 取消传输任务
         */
        @PostMapping("/cancel/{taskId}")
        public ResponseEntity<?> cancelTransfer(@PathVariable String taskId) {
            boolean cancelled = usbDeviceService.cancelTransfer(taskId);
            return ResponseEntity.ok(Map.of(
                    "success", cancelled,
                    "message", cancelled ? "传输已取消" : "无法取消传输任务"
            ));
        }
    }
}
