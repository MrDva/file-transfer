package com.filetransfer.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
public class BluetoothCommandExecutor {

    private static final Logger log = LoggerFactory.getLogger(BluetoothCommandExecutor.class);

    /**
     * Execute a shell command and return the output lines.
     * Default timeout: 30 seconds.
     */
    public List<String> execute(String... command) throws IOException, InterruptedException {
        return executeWithTimeout(30, command);
    }

    /**
     * Execute a shell command with a custom timeout in seconds.
     */
    public List<String> executeWithTimeout(int timeoutSeconds, String... command) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }

        boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("Command timed out after " + timeoutSeconds + "s: " + String.join(" ", command));
        }

        return lines;
    }

    /**
     * Execute a bluetoothctl command via stdin pipe (interactive mode).
     * bluetoothctl requires interactive input for most commands.
     */
    public List<String> executeBluetoothctl(String... commands) throws IOException, InterruptedException {
        // Build the full input string with all commands, ending with exit
        StringBuilder input = new StringBuilder();
        for (String cmd : commands) {
            input.append(cmd).append("\n");
        }
        input.append("exit\n");

        ProcessBuilder pb = new ProcessBuilder("bluetoothctl");
        pb.redirectErrorStream(true);
        Process process = pb.start();

        // Write commands to stdin
        process.getOutputStream().write(input.toString().getBytes());
        process.getOutputStream().flush();
        process.getOutputStream().close();

        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }

        boolean finished = process.waitFor(30, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("bluetoothctl command timed out");
        }

        return lines;
    }

    /**
     * Execute an obexctl command via stdin pipe (interactive mode).
     * obexctl is used for Bluetooth file transfer (OBEX Object Push).
     * Flow: connect <mac> -> send <file>
     */
    public List<String> executeObexctl(String... commands) throws IOException, InterruptedException {
        StringBuilder input = new StringBuilder();
        for (String cmd : commands) {
            input.append(cmd).append("\n");
        }
        input.append("exit\n");

        ProcessBuilder pb = new ProcessBuilder("obexctl");
        pb.redirectErrorStream(true);
        Process process = pb.start();

        process.getOutputStream().write(input.toString().getBytes());
        process.getOutputStream().flush();
        process.getOutputStream().close();

        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }

        boolean finished = process.waitFor(30, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("obexctl command timed out");
        }

        return lines;
    }

    /**
     * Check if Bluetooth adapter is available on the system.
     */
    public boolean isBluetoothAdapterAvailable() {
        try {
            List<String> lines = execute("bluetoothctl", "show");
            for (String line : lines) {
                if (line.contains("Powered: yes") || line.contains("Powered: no")) {
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            log.warn("Bluetooth adapter check failed: {}", e.getMessage());
            return false;
        }
    }

    /**
     * Check if the bluetoothctl command is available on the system.
     */
    public boolean isBluetoothctlAvailable() {
        try {
            Process process = new ProcessBuilder("which", "bluetoothctl")
                    .redirectErrorStream(true)
                    .start();
            boolean exited = process.waitFor(5, TimeUnit.SECONDS);
            return exited && process.exitValue() == 0;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Check if the python3 command and dbus module are available on the system.
     */
    public boolean isPythonAvailable() {
        try {
            List<String> output = execute("python3", "-c", "import dbus; print('ok')");
            return !output.isEmpty() && "ok".equals(output.get(0));
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Parse the local Bluetooth adapter MAC address from bluetoothctl show output.
     * Package-private for testing.
     */
    String parseLocalAdapterMac(List<String> output) {
        for (String line : output) {
            if (line.startsWith("Controller ")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 2) {
                    return parts[1];
                }
            }
        }
        throw new IllegalStateException("No Bluetooth controller found in bluetoothctl output");
    }

    /**
     * Get the local Bluetooth adapter MAC address.
     */
    public String getLocalAdapterMac() throws IOException, InterruptedException {
        List<String> output = execute("bluetoothctl", "show");
        return parseLocalAdapterMac(output);
    }

    /**
     * Result holder for OBEX send operation.
     */
    public static class ObexSendResult {
        private final boolean success;
        private final String errorMessage;

        public ObexSendResult(boolean success, String errorMessage) {
            this.success = success;
            this.errorMessage = errorMessage;
        }

        public boolean isSuccess() { return success; }
        public String getErrorMessage() { return errorMessage; }

        public static ObexSendResult success() {
            return new ObexSendResult(true, null);
        }

        public static ObexSendResult error(String msg) {
            return new ObexSendResult(false, msg);
        }
    }

    /**
     * Get the absolute path to the obex-send.py script.
     * Resolved relative to the application working directory.
     */
    String getObexSendScriptPath() {
        // Try to find the script relative to the current working directory
        java.io.File script = new java.io.File("scripts/obex-send.py");
        if (script.exists()) {
            return script.getAbsolutePath();
        }
        // Fallback: try from classpath parent
        return "scripts/obex-send.py";
    }

    /**
     * Send a file to a Bluetooth device using a Python D-Bus script.
     * The script keeps a single D-Bus connection alive for both
     * CreateSession and SendFile calls.
     *
     * @param targetMac the target device MAC address
     * @param sourceMac the local adapter MAC address
     * @param filePath the absolute path to the file to send
     * @return ObexSendResult with success/failure info
     */
    public ObexSendResult executeObexSend(String targetMac, String sourceMac, String filePath) {
        try {
            String scriptPath = getObexSendScriptPath();
            // Use 150s timeout: 120s for transfer polling + 30s buffer
            List<String> output = executeWithTimeout(150, "python3", scriptPath, targetMac, sourceMac, filePath);
            String rawOutput = String.join("\n", output);
            log.info("obex-send.py raw output: {}", rawOutput);

            // Parse JSON output
            com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            com.fasterxml.jackson.databind.JsonNode root = mapper.readTree(rawOutput);

            String status = root.has("status") ? root.get("status").asText() : "error";
            if ("complete".equals(status)) {
                return ObexSendResult.success();
            } else {
                String errorMsg = root.has("error") ? root.get("error").asText() : "蓝牙文件传输失败: 传输未完成";
                return ObexSendResult.error(errorMsg);
            }
        } catch (IOException | InterruptedException e) {
            log.error("obex-send.py invocation failed: {}", e.getMessage());
            return ObexSendResult.error("蓝牙文件传输失败: " + e.getMessage());
        }
    }
}
