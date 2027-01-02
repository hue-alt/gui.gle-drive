package com.example.core;

import com.example.core.exception.ChecksumMismatchException;
import com.example.core.exception.DriveException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class FolderZipDownloadService {
    private static final int BUFFER_SIZE = 8192;

    @FunctionalInterface
    public interface FolderZipProgressListener {
        void onProgress(
                int completedFiles,
                int totalFiles,
                String currentFileName,
                long downloadedBytes,
                long totalKnownBytes);
    }

    public record PlannedZipFile(
            DriveItem item,
            String zipEntryPath,
            long knownSizeBytes,
            MimeType exportMimeType) {
    }

    public record FolderZipPlan(
            String rootEntryName,
            List<String> directoryEntries,
            List<PlannedZipFile> files,
            List<String> skippedItems,
            long totalKnownBytes) {
    }

    public record FolderZipResult(
            Path targetZipPath,
            int packedFiles,
            int packedFolders,
            int verifiedMd5Files,
            List<String> skippedItems,
            long zipSizeBytes) {
    }

    private final DriveGateway gateway;
    private final FileDownloadService fileDownloadService;

    public FolderZipDownloadService(DriveGateway gateway, FileDownloadService fileDownloadService) {
        this.gateway = Objects.requireNonNull(gateway, "gateway must not be null");
        this.fileDownloadService = Objects.requireNonNull(fileDownloadService, "fileDownloadService must not be null");
    }

    public FolderZipDownloadService(DriveGateway gateway) {
        this(gateway, new FileDownloadService(gateway));
    }

    public static FolderZipPlan plan(DriveFolder rootFolder, Map<ItemId, DriveItem> allItemsById) {
        Objects.requireNonNull(rootFolder, "rootFolder must not be null");
        Objects.requireNonNull(allItemsById, "allItemsById must not be null");

        Map<ItemId, List<DriveItem>> childrenByParent = new HashMap<>();
        for (DriveItem item : allItemsById.values()) {
            if (item == null || item.trashed() || item.parentId() == null) {
                continue;
            }
            childrenByParent.computeIfAbsent(item.parentId(), k -> new ArrayList<>()).add(item);
        }
        Comparator<DriveItem> order = Comparator
                .comparing((DriveItem item) -> !item.isNavigable())
                .thenComparing(DriveItem::name, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(item -> item.id().value());
        for (List<DriveItem> list : childrenByParent.values()) {
            list.sort(order);
        }

        String rootName = sanitizeSegment(rootFolder.name(), "folder");
        List<String> directoryEntries = new ArrayList<>();
        List<PlannedZipFile> files = new ArrayList<>();
        List<String> skippedItems = new ArrayList<>();
        long[] totalKnownBytes = {0L};
        Set<ItemId> visitedFolders = new HashSet<>();

        String rootPrefix = rootName + "/";
        directoryEntries.add(rootPrefix);
        visitedFolders.add(rootFolder.id());

        collectFolderContents(
                rootFolder.id(),
                rootPrefix,
                childrenByParent,
                visitedFolders,
                directoryEntries,
                files,
                skippedItems,
                totalKnownBytes);

        return new FolderZipPlan(
                rootName,
                List.copyOf(directoryEntries),
                List.copyOf(files),
                List.copyOf(skippedItems),
                totalKnownBytes[0]);
    }

    public FolderZipResult downloadFolderAsZip(
            AccountId accountId,
            DriveFolder rootFolder,
            Map<ItemId, DriveItem> allItemsById,
            Path targetZipPath,
            FolderZipProgressListener progressListener) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(rootFolder, "rootFolder must not be null");
        Objects.requireNonNull(allItemsById, "allItemsById must not be null");
        Objects.requireNonNull(targetZipPath, "targetZipPath must not be null");

        FolderZipPlan plan = plan(rootFolder, allItemsById);
        Path normalizedTarget = targetZipPath.toAbsolutePath().normalize();
        Path parentDir = normalizedTarget.getParent();
        Path stagingZip = null;
        Path workDir = null;

        try {
            if (parentDir != null) {
                Files.createDirectories(parentDir);
            }
            Path baseDir = parentDir != null ? parentDir : Path.of(".");
            stagingZip = Files.createTempFile(baseDir, ".gui-gle-zip-", ".tmp");
            workDir = Files.createTempDirectory(baseDir, ".gui-gle-zip-work-");

            int totalFiles = plan.files().size();
            long totalKnownBytes = plan.totalKnownBytes();
            int packedFiles = 0;
            int verifiedMd5Files = 0;
            long completedKnownBytes = 0L;

            if (progressListener != null) {
                progressListener.onProgress(0, totalFiles, rootFolder.name(), 0L, totalKnownBytes);
            }

            try (ZipOutputStream zos = new ZipOutputStream(
                    new BufferedOutputStream(Files.newOutputStream(stagingZip)),
                    StandardCharsets.UTF_8)) {

                for (String dirEntry : plan.directoryEntries()) {
                    ZipEntry entry = new ZipEntry(dirEntry);
                    zos.putNextEntry(entry);
                    zos.closeEntry();
                }

                for (int i = 0; i < totalFiles; i++) {
                    PlannedZipFile planned = plan.files().get(i);
                    Path tempItemFile = workDir.resolve("item-" + i + ".bin");
                    final int fileIndex = i;
                    final long baseBytes = completedKnownBytes;

                    if (planned.item() instanceof CloudFile cloudFile) {
                        FileDownloadService.DownloadResult dlResult = fileDownloadService.downloadBinaryFile(
                                accountId,
                                cloudFile,
                                tempItemFile,
                                (downloadedBytes, fileTotalBytes) -> {
                                    if (progressListener != null) {
                                        long safeFileBytes = planned.knownSizeBytes() > 0
                                                ? Math.min(downloadedBytes, planned.knownSizeBytes())
                                                : downloadedBytes;
                                        long overall = totalKnownBytes > 0
                                                ? Math.min(totalKnownBytes, baseBytes + safeFileBytes)
                                                : baseBytes + safeFileBytes;
                                        progressListener.onProgress(
                                                fileIndex, totalFiles, cloudFile.name(), overall, totalKnownBytes);
                                    }
                                });
                        if (dlResult.isVerified()) {
                            verifiedMd5Files++;
                        }
                    } else if (planned.item() instanceof GoogleWorkspaceDoc doc && planned.exportMimeType() != null) {
                        if (progressListener != null) {
                            progressListener.onProgress(
                                    fileIndex, totalFiles, doc.name(), baseBytes, totalKnownBytes);
                        }
                        gateway.exportFile(accountId, doc.id(), planned.exportMimeType(), tempItemFile);
                    } else {
                        continue;
                    }

                    writeFileToZip(zos, tempItemFile, planned.zipEntryPath(), planned.item());
                    deleteQuietly(tempItemFile);

                    packedFiles++;
                    completedKnownBytes += planned.knownSizeBytes();
                    if (progressListener != null) {
                        long reportedBytes = totalKnownBytes > 0
                                ? Math.min(totalKnownBytes, completedKnownBytes)
                                : completedKnownBytes;
                        progressListener.onProgress(
                                packedFiles, totalFiles, planned.item().name(), reportedBytes, totalKnownBytes);
                    }
                }
            }

            long zipSizeBytes = Files.size(stagingZip);
            Files.move(stagingZip, normalizedTarget, StandardCopyOption.REPLACE_EXISTING);
            stagingZip = null;

            return new FolderZipResult(
                    normalizedTarget,
                    packedFiles,
                    plan.directoryEntries().size(),
                    verifiedMd5Files,
                    plan.skippedItems(),
                    zipSizeBytes);
        } catch (ChecksumMismatchException e) {
            throw e;
        } catch (IOException e) {
            throw new DriveException("Nie udało się utworzyć archiwum ZIP: " + normalizedTarget, e);
        } finally {
            if (stagingZip != null) {
                deleteQuietly(stagingZip);
            }
            if (workDir != null) {
                deleteDirectoryQuietly(workDir);
            }
        }
    }

    private static void collectFolderContents(
            ItemId folderId,
            String folderPrefix,
            Map<ItemId, List<DriveItem>> childrenByParent,
            Set<ItemId> visitedFolders,
            List<String> directoryEntries,
            List<PlannedZipFile> files,
            List<String> skippedItems,
            long[] totalKnownBytes) {
        List<DriveItem> children = childrenByParent.get(folderId);
        if (children == null || children.isEmpty()) {
            return;
        }

        Set<String> usedNamesInDir = new HashSet<>();
        for (DriveItem child : children) {
            if (child instanceof DriveFolder subFolder) {
                if (!visitedFolders.add(subFolder.id())) {
                    continue;
                }
                String safeName = sanitizeSegment(subFolder.name(), "folder");
                String uniqueName = deduplicateName(safeName, usedNamesInDir, false);
                String subPrefix = folderPrefix + uniqueName + "/";
                directoryEntries.add(subPrefix);
                collectFolderContents(
                        subFolder.id(),
                        subPrefix,
                        childrenByParent,
                        visitedFolders,
                        directoryEntries,
                        files,
                        skippedItems,
                        totalKnownBytes);
            } else if (child instanceof CloudFile cloudFile) {
                String safeName = sanitizeSegment(cloudFile.name(), "plik");
                String uniqueName = deduplicateName(safeName, usedNamesInDir, true);
                long knownBytes = cloudFile.displaySize().isKnown() ? cloudFile.displaySize().bytes() : 0L;
                totalKnownBytes[0] += knownBytes;
                files.add(new PlannedZipFile(cloudFile, folderPrefix + uniqueName, knownBytes, null));
            } else if (child instanceof GoogleWorkspaceDoc doc) {
                List<MimeType> formats = doc.supportedExportFormats();
                if (formats.isEmpty()) {
                    skippedItems.add(doc.name());
                    continue;
                }
                MimeType exportMime = formats.getFirst();
                String extension = extensionForMime(exportMime);
                String baseName = sanitizeSegment(doc.name(), "dokument");
                String fileName = (!extension.isEmpty() && !baseName.toLowerCase(Locale.ROOT).endsWith(extension))
                        ? baseName + extension
                        : baseName;
                String uniqueName = deduplicateName(fileName, usedNamesInDir, true);
                files.add(new PlannedZipFile(doc, folderPrefix + uniqueName, 0L, exportMime));
            }
        }
    }

    private static void writeFileToZip(
            ZipOutputStream zos,
            Path sourceFile,
            String entryName,
            DriveItem item) throws IOException {
        ZipEntry entry = new ZipEntry(entryName);
        if (item.modifiedTime() != null) {
            entry.setTime(item.modifiedTime().toEpochMilli());
        }
        zos.putNextEntry(entry);
        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream in = Files.newInputStream(sourceFile)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                zos.write(buffer, 0, read);
            }
        }
        zos.closeEntry();
    }

    private static String deduplicateName(String candidate, Set<String> usedLowercaseNames, boolean preserveExtension) {
        if (usedLowercaseNames.add(candidate.toLowerCase(Locale.ROOT))) {
            return candidate;
        }
        String base = candidate;
        String ext = "";
        if (preserveExtension) {
            int dotIndex = candidate.lastIndexOf('.');
            if (dotIndex > 0 && dotIndex < candidate.length() - 1) {
                base = candidate.substring(0, dotIndex);
                ext = candidate.substring(dotIndex);
            }
        }
        int counter = 2;
        while (true) {
            String next = base + " (" + counter + ")" + ext;
            if (usedLowercaseNames.add(next.toLowerCase(Locale.ROOT))) {
                return next;
            }
            counter++;
        }
    }

    private static String extensionForMime(MimeType mimeType) {
        return switch (mimeType.mimeType()) {
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ".docx";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> ".xlsx";
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> ".pptx";
            case "application/pdf" -> ".pdf";
            default -> "";
        };
    }

    private static String sanitizeSegment(String value, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String sanitized = value.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        while (sanitized.endsWith(".")) {
            sanitized = sanitized.substring(0, sanitized.length() - 1).trim();
        }
        if (sanitized.isEmpty() || ".".equals(sanitized) || "..".equals(sanitized)) {
            return fallback;
        }
        return sanitized;
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }

    private static void deleteDirectoryQuietly(Path dir) {
        try (var stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(FolderZipDownloadService::deleteQuietly);
        } catch (IOException ignored) {
        }
    }
}
