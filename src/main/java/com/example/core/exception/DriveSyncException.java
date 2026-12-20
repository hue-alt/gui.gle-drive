package com.example.core.exception;

public class DriveSyncException extends DriveException {
    public DriveSyncException(String message, Throwable cause) {
        super(message, cause);
    }
    public DriveSyncException(String message) {
        super(message);
    }
}
