package com.example.core.exception;

public class ChecksumMismatchException extends DriveException {
    private final String fileName;
    private final String expectedMd5;
    private final String actualMd5;

    public ChecksumMismatchException(String fileName, String expectedMd5, String actualMd5) {
        super("MD5 checksum mismatch for '" + fileName + "': expected " + expectedMd5 + ", got " + actualMd5);
        this.fileName = fileName;
        this.expectedMd5 = expectedMd5;
        this.actualMd5 = actualMd5;
    }

    public String fileName() {
        return fileName;
    }

    public String expectedMd5() {
        return expectedMd5;
    }

    public String actualMd5() {
        return actualMd5;
    }
}
