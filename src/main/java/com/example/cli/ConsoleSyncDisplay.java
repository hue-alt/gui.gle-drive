package com.example.cli;

import com.example.core.port.DriveChangeListener;
import com.example.model.AccountId;

import java.util.concurrent.atomic.AtomicLong;

public class ConsoleSyncDisplay implements DriveChangeListener {
    private final AtomicLong numOfChanges = new AtomicLong(0);
    @Override
    public void changedFilesOnDrive(AccountId accountId, String message) {
        long current = numOfChanges.incrementAndGet();
        System.out.println(accountId.value() + ": " + current + " " + message);
    }

    public long getNumOfChanges() {
        return numOfChanges.get();
    }
}
