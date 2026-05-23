package com.filetransfer.util;

public class FileSizeFormatter {

    private static final String[] UNITS = {"B", "KB", "MB", "GB", "TB"};

    public static String format(long bytes) {
        if (bytes <= 0) {
            return "0 B";
        }

        int unitIndex = 0;
        double size = bytes;

        while (size >= 1024 && unitIndex < UNITS.length - 1) {
            size /= 1024;
            unitIndex++;
        }

        if (unitIndex == 0) {
            return String.format("%d %s", (int) size, UNITS[unitIndex]);
        }

        return String.format("%.1f %s", size, UNITS[unitIndex]);
    }
}
