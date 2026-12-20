package com.example.core.exception;

public class UnsupportedOpenModeException extends Exception {
    public UnsupportedOpenModeException(String message, Throwable cause) {
        super(message, cause);
    }
    public UnsupportedOpenModeException(String message) {
        super(message);
    }
}
