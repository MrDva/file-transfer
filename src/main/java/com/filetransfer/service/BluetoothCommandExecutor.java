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
     */
    public List<String> execute(String... command) throws IOException, InterruptedException {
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

        boolean finished = process.waitFor(30, TimeUnit.SECONDS);
        if (!finished) {
            process.destroyForcibly();
            throw new IOException("Command timed out: " + String.join(" ", command));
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
}
