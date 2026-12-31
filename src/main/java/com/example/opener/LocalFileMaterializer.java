package com.example.opener;

import com.example.core.exception.DriveException;
import com.example.core.exception.WorkspaceExportException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.MimeType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

public class LocalFileMaterializer {
    private static final String VERSION_SUFFIX = ".version";

    private final DriveGateway gateway;
    private final Path cacheRoot;

    public LocalFileMaterializer(DriveGateway gateway, Path cacheRoot) {
        this.gateway = gateway;
        this.cacheRoot = cacheRoot;
    }

    public Path materialize(AccountId accountId, DriveItem item) throws WorkspaceExportException {
        if (item == null || accountId == null) {
            throw new DriveException("Account and item must not be null");
        }
        if (item instanceof DriveFolder) {
            throw new DriveException("Cannot open folder as a local file: " + item.name());
        }

        if (item instanceof GoogleWorkspaceDoc doc) {
            return materializeWorkspaceDoc(accountId, doc);
        }
        if (item instanceof CloudFile file) {
            return materializeCloudFile(accountId, file);
        }
        throw new DriveException("Unsupported drive item type: " + item.name());
    }

    private Path materializeCloudFile(AccountId accountId, CloudFile file) {
        String safeName = sanitizeSegment(file.name());
        Path targetPath = itemDirectory(accountId, file).resolve(safeName);
        String version = buildFileVersion(file);
        if (isCacheValid(targetPath, version)) {
            return targetPath;
        }
        ensureParentDirectory(targetPath);
        gateway.downloadFile(accountId, file.id(), targetPath);
        writeVersion(targetPath, version);
        return targetPath;
    }

    private Path materializeWorkspaceDoc(AccountId accountId, GoogleWorkspaceDoc doc) throws WorkspaceExportException {
        List<MimeType> formats = doc.supportedExportFormats();
        if (formats.isEmpty()) {
            throw new WorkspaceExportException("No export format supported for document: " + doc.name());
        }
        MimeType exportMime = formats.getFirst();
        String extension = extensionForMime(exportMime);
        String baseName = sanitizeSegment(doc.name());
        String fileName = baseName;
        if (!baseName.toLowerCase(Locale.ROOT).endsWith(extension)) {
            fileName = baseName + extension;
        }
        Path targetPath = itemDirectory(accountId, doc).resolve(fileName);
        String version = buildDocVersion(doc, exportMime);
        if (isCacheValid(targetPath, version)) {
            return targetPath;
        }
        ensureParentDirectory(targetPath);
        gateway.exportFile(accountId, doc.id(), exportMime, targetPath);
        writeVersion(targetPath, version);
        return targetPath;
    }

    private Path itemDirectory(AccountId accountId, DriveItem item) {
        String accountDir = sanitizeSegment(accountId.value());
        String itemDir = sanitizeSegment(item.id().value());
        return cacheRoot.resolve(accountDir).resolve(itemDir);
    }

    private String buildFileVersion(CloudFile file) {
        if (file.md5Checksum() != null && !file.md5Checksum().isBlank()) {
            return "md5:" + file.md5Checksum();
        }
        if (file.modifiedTime() != null) {
            return "time:" + file.modifiedTime().toString();
        }
        return "";
    }

    private String buildDocVersion(GoogleWorkspaceDoc doc, MimeType exportMime) {
        if (doc.modifiedTime() != null) {
            return "doc:" + doc.modifiedTime().toString() + ":" + exportMime.mimeType();
        }
        return "doc:" + exportMime.mimeType();
    }

    private boolean isCacheValid(Path targetPath, String expectedVersion) {
        if (expectedVersion.isEmpty() || !Files.isRegularFile(targetPath)) {
            return false;
        }
        Path versionFile = versionFilePath(targetPath);
        if (!Files.isRegularFile(versionFile)) {
            return false;
        }
        try {
            String stored = Files.readString(versionFile, StandardCharsets.UTF_8).trim();
            return expectedVersion.equals(stored);
        } catch (IOException e) {
            return false;
        }
    }

    private void writeVersion(Path targetPath, String version) {
        if (version.isEmpty()) {
            return;
        }
        Path versionFile = versionFilePath(targetPath);
        try {
            Files.writeString(versionFile, version, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new DriveException("Failed to write cache version file: " + versionFile, e);
        }
    }

    private Path versionFilePath(Path targetPath) {
        return targetPath.resolveSibling(targetPath.getFileName().toString() + VERSION_SUFFIX);
    }

    private void ensureParentDirectory(Path targetPath) {
        Path parent = targetPath.toAbsolutePath().getParent();
        if (parent == null) {
            return;
        }
        try {
            Files.createDirectories(parent);
        } catch (IOException e) {
            throw new DriveException("Failed to create cache directory: " + parent, e);
        }
    }

    private String extensionForMime(MimeType mimeType) {
        return switch (mimeType.mimeType()) {
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> ".docx";
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" -> ".xlsx";
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> ".pptx";
            case "application/pdf" -> ".pdf";
            default -> "";
        };
    }

    private String sanitizeSegment(String value) {
        if (value == null || value.isBlank()) {
            return "file";
        }
        return value.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }
}
