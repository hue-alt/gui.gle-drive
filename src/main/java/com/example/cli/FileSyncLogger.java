package com.example.cli;

import com.example.core.exception.DriveSyncException;
import com.example.core.port.DriveChangeListener;
import com.example.model.AccountId;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;

public class FileSyncLogger implements DriveChangeListener {
    private Path logFileDirectory;
    public FileSyncLogger(Path logFileDirectory) {
        this.logFileDirectory = logFileDirectory;
    }

    @Override
    public void changedFilesOnDrive(AccountId accountId, String message){
        Path filePath = logFileDirectory.resolve(accountId.value() + ".log");
        try(Writer writer = Files.newBufferedWriter(filePath, StandardOpenOption.CREATE, StandardOpenOption.APPEND)){
            writer.write(accountId.value() + ": " + message + " " + LocalDateTime.now()  + "\n");
        } catch (IOException e){
            throw new DriveSyncException("Failed to write log file for account: " + accountId.value(), e);
        }
    }
}
