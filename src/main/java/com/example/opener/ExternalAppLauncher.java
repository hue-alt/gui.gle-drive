package com.example.opener;

import com.example.core.exception.DriveException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public class ExternalAppLauncher {
    public void open(Path filePath) {
        if (filePath == null || !Files.isRegularFile(filePath)) {
            throw new DriveException("File to open does not exist: " + filePath);
        }
        List<String> command = buildCommand(filePath.toAbsolutePath());
        try {
            new ProcessBuilder(command).start();
        } catch (IOException e) {
            throw new DriveException("Failed to open file with system app: " + filePath, e);
        }
    }

    private List<String> buildCommand(Path absolutePath) {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String pathString = absolutePath.toString();
        if (os.contains("win")) {
            return List.of("cmd", "/c", "start", "", pathString);
        }
        if (os.contains("mac")) {
            return List.of("open", pathString);
        }
        return List.of("xdg-open", pathString);
    }
}
