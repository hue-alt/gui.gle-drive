package com.example.cli;

import com.example.core.port.DriveChangeListener;
import com.example.model.AccountId;

public class ConsoleSyncDisplay implements DriveChangeListener {
    private int numOfChanges = 0;
    @Override
    public void changedFilesOnDrive(AccountId accountId, String message) {
        numOfChanges++;
        System.out.println(accountId.value() + ": " + numOfChanges + " " + message);
    }

    public int getNumOfChanges() {
        return numOfChanges;
    }
}
