package com.example.core.exception;

public class WorkspaceExportException extends Exception {
    public WorkspaceExportException(String message, Throwable cause) {
        super(message, cause);
    }
    public WorkspaceExportException(String message) {
        super(message);
    }
}
