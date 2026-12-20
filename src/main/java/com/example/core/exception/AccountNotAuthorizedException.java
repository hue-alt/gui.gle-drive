package com.example.core.exception;

public class AccountNotAuthorizedException extends DriveException {
    public AccountNotAuthorizedException(String message, Throwable cause) {
        super(message, cause);
    }
    public AccountNotAuthorizedException(String message) {
        super(message);
    }
}
