package com.example.core;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

//Scans local files and directories recursively to build a top-down upload plan

public final class LocalUploadPlanner {

    public record PlannedFolder(Path localPath, Path parentLocalPath, String name) {
    }

    public record PlannedFile(Path localPath, Path parentLocalPath, String name, long sizeBytes) {
    }

    public record UploadPlan(
            List<PlannedFolder> folders,
            List<PlannedFile> files,
            long totalBytes,
            List<String> scanErrors) {

        public UploadPlan {
            folders = List.copyOf(folders);
            files = List.copyOf(files);
            scanErrors = List.copyOf(scanErrors);
        }

        public boolean isEmpty() {
            return folders.isEmpty() && files.isEmpty();
        }

        public int totalItems() {
            return folders.size() + files.size();
        }
    }

    private LocalUploadPlanner() {
    }

    public static UploadPlan plan(List<Path> selectedPaths) {
        Objects.requireNonNull(selectedPaths, "selectedPaths must not be null");

        List<PlannedFolder> folders = new ArrayList<>();
        List<PlannedFile> files = new ArrayList<>();
        List<String> scanErrors = new ArrayList<>();
        Set<Path> seenFolders = new HashSet<>();
        Set<Path> seenFiles = new HashSet<>();
        long[] totalBytes = { 0L };

        // Process shallower paths first so overlapping selections keep the outer folder
        // hierarchy.
        List<Path> normalizedRoots = selectedPaths.stream()
                .filter(Objects::nonNull)
                .map(p -> p.toAbsolutePath().normalize())
                .distinct()
                .sorted(Comparator.comparingInt(Path::getNameCount))
                .toList();

        for (Path root : normalizedRoots) {
            if (!Files.exists(root)) {
                scanErrors.add("Ścieżka nie istnieje: " + root);
                continue;
            }
            if (Files.isSymbolicLink(root)) {
                continue;
            }
            if (Files.isDirectory(root)) {
                walkDirectory(root, folders, files, scanErrors, seenFolders, seenFiles, totalBytes);
            } else if (Files.isRegularFile(root)) {
                addFile(root, null, files, scanErrors, seenFiles, totalBytes);
            } else {
                scanErrors.add("Nieobsługiwany typ elementu: " + root);
            }
        }

        return new UploadPlan(folders, files, totalBytes[0], scanErrors);
    }

    private static void walkDirectory(
            Path rootDir,
            List<PlannedFolder> folders,
            List<PlannedFile> files,
            List<String> scanErrors,
            Set<Path> seenFolders,
            Set<Path> seenFiles,
            long[] totalBytes) {
        if (seenFolders.contains(rootDir)) {
            return;
        }
        try {
            Files.walkFileTree(rootDir, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    Path normalized = dir.toAbsolutePath().normalize();
                    if (!normalized.equals(rootDir) && attrs.isSymbolicLink()) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (!seenFolders.add(normalized)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    Path parent = normalized.equals(rootDir) ? null : normalized.getParent();
                    folders.add(new PlannedFolder(normalized, parent, displayName(normalized)));
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (attrs.isSymbolicLink() || !attrs.isRegularFile()) {
                        return FileVisitResult.CONTINUE;
                    }
                    Path normalized = file.toAbsolutePath().normalize();
                    addFile(normalized, normalized.getParent(), files, scanErrors, seenFiles, totalBytes, attrs.size());
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    scanErrors.add("Nie można odczytać \"" + displayName(file) + "\": " + exc.getMessage());
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            scanErrors.add("Błąd podczas skanowania folderu \"" + displayName(rootDir) + "\": " + e.getMessage());
        }
    }

    private static void addFile(
            Path file,
            Path parentLocalPath,
            List<PlannedFile> files,
            List<String> scanErrors,
            Set<Path> seenFiles,
            long[] totalBytes) {
        if (!Files.isReadable(file)) {
            scanErrors.add("Brak uprawnień do odczytu pliku \"" + displayName(file) + "\"");
            return;
        }
        try {
            long size = Files.size(file);
            addFile(file, parentLocalPath, files, scanErrors, seenFiles, totalBytes, size);
        } catch (IOException e) {
            scanErrors.add("Nie można odczytać rozmiaru pliku \"" + displayName(file) + "\": " + e.getMessage());
        }
    }

    private static void addFile(
            Path file,
            Path parentLocalPath,
            List<PlannedFile> files,
            List<String> scanErrors,
            Set<Path> seenFiles,
            long[] totalBytes,
            long size) {
        if (!Files.isReadable(file)) {
            scanErrors.add("Brak uprawnień do odczytu pliku \"" + displayName(file) + "\"");
            return;
        }
        if (!seenFiles.add(file)) {
            return;
        }
        long safeSize = Math.max(0L, size);
        files.add(new PlannedFile(file, parentLocalPath, displayName(file), safeSize));
        totalBytes[0] += safeSize;
    }

    private static String displayName(Path path) {
        Path fileName = path.getFileName();
        return fileName != null ? fileName.toString() : path.toString();
    }
}
