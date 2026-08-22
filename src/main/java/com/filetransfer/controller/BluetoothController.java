package com.filetransfer.controller;

import com.filetransfer.bluetooth.spi.BluetoothAdapter;
import com.filetransfer.model.BluetoothDevice;
import com.filetransfer.model.FileMeta;
import com.filetransfer.repository.FileMetaRepository;
import com.filetransfer.service.BluetoothService;
import com.filetransfer.service.FileService;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Controller
public class BluetoothController {

    private final BluetoothService bluetoothService;
    private final FileService fileService;
    private final FileMetaRepository fileMetaRepository;
    private final BluetoothAdapter adapter;

    public BluetoothController(BluetoothService bluetoothService,
                                FileService fileService,
                                FileMetaRepository fileMetaRepository,
                                BluetoothAdapter adapter) {
        this.bluetoothService = bluetoothService;
        this.fileService = fileService;
        this.fileMetaRepository = fileMetaRepository;
        this.adapter = adapter;
    }

    @GetMapping("/bluetooth")
    public String bluetoothPage(Model model) {
        model.addAttribute("adapterAvailable", bluetoothService.isAdapterAvailable());
        model.addAttribute("bluetoothEnabled", bluetoothService.isEnabled());
        model.addAttribute("bluetoothctlAvailable", bluetoothService.isBluetoothctlAvailable());
        model.addAttribute("platform", adapter.getPlatform());
        model.addAttribute("bluetoothUnavailableReason", adapter.getUnavailableReason());

        List<BluetoothDevice> pairedDevices = bluetoothService.getPairedDevices();
        model.addAttribute("pairedDevices", pairedDevices);

        List<com.filetransfer.model.FileMeta> bluetoothFiles = fileMetaRepository.findBySourceOrderByCreatedAtDesc("BLUETOOTH");
        model.addAttribute("bluetoothFiles", bluetoothFiles);

        List<com.filetransfer.model.FileMeta> allFiles = fileMetaRepository.findAllByOrderByCreatedAtDesc();
        model.addAttribute("allFiles", allFiles);

        return "bluetooth";
    }

    @GetMapping("/api/bluetooth/scan")
    public ResponseEntity<?> scanDevices() {
        if (!bluetoothService.isEnabled()) {
            return ResponseEntity.ok(Map.of(
                    "success", false,
                    "message", "Bluetooth is disabled"
            ));
        }

        if (!bluetoothService.isAdapterAvailable()) {
            return ResponseEntity.ok(Map.of(
                    "success", false,
                    "message", "Bluetooth adapter is not available"
            ));
        }

        List<BluetoothDevice> devices = bluetoothService.scanDevices();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "devices", devices
        ));
    }

    @GetMapping("/api/bluetooth/devices")
    public ResponseEntity<?> getPairedDevices() {
        if (!bluetoothService.isEnabled()) {
            return ResponseEntity.ok(Map.of(
                    "success", false,
                    "message", "Bluetooth is disabled"
            ));
        }

        List<BluetoothDevice> devices = bluetoothService.getPairedDevices();
        return ResponseEntity.ok(Map.of(
                "success", true,
                "devices", devices
        ));
    }

    @PostMapping("/api/bluetooth/send")
    public ResponseEntity<?> sendFile(@RequestParam("fileId") String fileId,
                                      @RequestParam("macAddress") String macAddress) {
        if (!bluetoothService.isEnabled()) {
            return ResponseEntity.ok(Map.of(
                    "success", false,
                    "message", "Bluetooth is disabled"
            ));
        }

        var fileMetaOpt = fileService.getFileById(fileId);
        if (fileMetaOpt.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "File not found"
            ));
        }

        String filePath = fileService.getAbsolutePath(fileMetaOpt.get());
        BluetoothService.TransferTask task = bluetoothService.sendFile(macAddress, filePath);

        Map<String, Object> result = new HashMap<>();
        result.put("success", true);
        result.put("taskId", task.getTaskId());
        result.put("status", task.getStatus());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/api/bluetooth/status/{taskId}")
    public ResponseEntity<?> getTransferStatus(@PathVariable String taskId) {
        BluetoothService.TransferTask task = bluetoothService.getTransferStatus(taskId);
        if (task == null) {
            return ResponseEntity.notFound().build();
        }

        Map<String, Object> result = new HashMap<>();
        result.put("taskId", task.getTaskId());
        result.put("status", task.getStatus());
        result.put("progress", task.getProgress());
        result.put("targetDevice", task.getTargetDevice());
        result.put("errorMessage", task.getErrorMessage());
        return ResponseEntity.ok(result);
    }

    @PostMapping("/api/bluetooth/cancel/{taskId}")
    public ResponseEntity<?> cancelTransfer(@PathVariable String taskId) {
        boolean cancelled = bluetoothService.cancelTransfer(taskId);
        return ResponseEntity.ok(Map.of(
                "success", cancelled,
                "message", cancelled ? "Transfer cancelled" : "No active transfer found"
        ));
    }

    @GetMapping("/api/bluetooth/received")
    public ResponseEntity<?> getReceivedFiles() {
        List<com.filetransfer.model.FileMeta> files = fileMetaRepository.findBySourceOrderByCreatedAtDesc("BLUETOOTH");
        return ResponseEntity.ok(Map.of(
                "success", true,
                "files", files
        ));
    }
}