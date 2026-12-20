package com.example.core.exception;

public class DriveException extends RuntimeException {
    public DriveException(String message, Throwable cause) {
        super(message, cause);
    }
    public DriveException(String message) {
        super(message);
    }
}
