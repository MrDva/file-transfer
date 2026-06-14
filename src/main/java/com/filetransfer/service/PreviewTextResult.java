package com.filetransfer.service;

/**
 * Result object for text file preview.
 */
public class PreviewTextResult {

    private final String type = "text";
    private final String content;
    private final boolean truncated;

    public PreviewTextResult(String content, boolean truncated) {
        this.content = content;
        this.truncated = truncated;
    }

    public String getType() {
        return type;
    }

    public String getContent() {
        return content;
    }

    public boolean isTruncated() {
        return truncated;
    }
}
