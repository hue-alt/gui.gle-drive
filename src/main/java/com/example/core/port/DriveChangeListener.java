package com.example.core.port;

import com.example.model.AccountId;

@FunctionalInterface
public interface DriveChangeListener {
    void changedFilesOnDrive(AccountId accountId, String message);
}
