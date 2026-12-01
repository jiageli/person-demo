package com.personnel.dto;

public class ExportResult {

    private final byte[] content;
    private final int rowCount;
    private final String filename;

    public ExportResult(byte[] content, int rowCount, String filename) {
        this.content = content;
        this.rowCount = rowCount;
        this.filename = filename;
    }

    public byte[] getContent() {
        return content;
    }

    public int getRowCount() {
        return rowCount;
    }

    public String getFilename() {
        return filename;
    }
}
