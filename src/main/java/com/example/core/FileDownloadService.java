package com.example.core;

import com.example.core.exception.ChecksumMismatchException;
import com.example.core.exception.DriveException;
import com.example.core.exception.WorkspaceExportException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.MimeType;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public class FileDownloadService {
    private static final int BUFFER_SIZE = 8192;

    public enum VerificationStatus {
        VERIFIED,
        SKIPPED_NO_REMOTE_MD5
    }

    public record DownloadResult(
            Path targetPath,
            long bytesDownloaded,
            String actualMd5,
            String expectedMd5,
            VerificationStatus verificationStatus) {
        public boolean isVerified() {
            return verificationStatus == VerificationStatus.VERIFIED;
        }
    }

    public record ExportOption(MimeType mimeType, String extension, String label, String shortName) {
        @Override
        public String toString() {
            return label;
        }
    }

    public record ExportResult(
            Path targetPath,
            long bytesExported,
            ExportOption format) {
    }

    private final DriveGateway gateway;

    public FileDownloadService(DriveGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway must not be null");
    }

    public DownloadResult downloadBinaryFile(
            AccountId accountId,
            CloudFile file,
            Path targetPath,
            DriveGateway.DownloadProgressListener progressListener) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(file, "file must not be null");
        Objects.requireNonNull(targetPath, "targetPath must not be null");

        Path normalizedTarget = targetPath.toAbsolutePath().normalize();
        Path parentDir = normalizedTarget.getParent();
        Path stagingFile = null;
        try {
            if (parentDir != null) {
                Files.createDirectories(parentDir);
            }
            stagingFile = Files.createTempFile(
                    parentDir != null ? parentDir : Path.of("."),
                    ".gui-gle-download-",
                    ".tmp");

            long expectedTotalBytes = file.displaySize().isKnown() ? file.displaySize().bytes() : -1L;
            gateway.downloadFile(accountId, file.id(), stagingFile, expectedTotalBytes, progressListener);

            long bytesDownloaded = Files.size(stagingFile);
            String actualMd5 = computeMd5Hex(stagingFile);
            String rawExpectedMd5 = file.md5Checksum();
            String expectedMd5 = (rawExpectedMd5 != null && !rawExpectedMd5.isBlank())
                    ? rawExpectedMd5.trim().toLowerCase(Locale.ROOT)
                    : null;

            VerificationStatus status;
            if (expectedMd5 != null) {
                if (!expectedMd5.equals(actualMd5)) {
                    deleteQuietly(stagingFile);
                    throw new ChecksumMismatchException(file.name(), expectedMd5, actualMd5);
                }
                status = VerificationStatus.VERIFIED;
            } else {
                status = VerificationStatus.SKIPPED_NO_REMOTE_MD5;
            }

            Files.move(stagingFile, normalizedTarget, StandardCopyOption.REPLACE_EXISTING);
            stagingFile = null;
            return new DownloadResult(normalizedTarget, bytesDownloaded, actualMd5, expectedMd5, status);
        } catch (ChecksumMismatchException e) {
            throw e;
        } catch (IOException e) {
            throw new DriveException("Nie udało się zapisać pobranego pliku: " + normalizedTarget, e);
        } finally {
            if (stagingFile != null) {
                deleteQuietly(stagingFile);
            }
        }
    }

    public ExportResult exportWorkspaceDoc(
            AccountId accountId,
            GoogleWorkspaceDoc doc,
            MimeType exportMimeType,
            Path targetPath,
            DriveGateway.DownloadProgressListener progressListener) throws WorkspaceExportException {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(doc, "doc must not be null");
        Objects.requireNonNull(exportMimeType, "exportMimeType must not be null");
        Objects.requireNonNull(targetPath, "targetPath must not be null");

        if (!doc.supportedExportFormats().contains(exportMimeType)) {
            throw new WorkspaceExportException(
                    "Format eksportu " + exportMimeType.mimeType() + " nie jest obsługiwany dla: " + doc.name());
        }

        Path normalizedTarget = targetPath.toAbsolutePath().normalize();
        Path parentDir = normalizedTarget.getParent();
        Path stagingFile = null;
        try {
            if (parentDir != null) {
                Files.createDirectories(parentDir);
            }
            stagingFile = Files.createTempFile(
                    parentDir != null ? parentDir : Path.of("."),
                    ".gui-gle-export-",
                    ".tmp");

            gateway.exportFile(accountId, doc.id(), exportMimeType, stagingFile, progressListener);

            long bytesExported = Files.size(stagingFile);
            Files.move(stagingFile, normalizedTarget, StandardCopyOption.REPLACE_EXISTING);
            stagingFile = null;
            return new ExportResult(normalizedTarget, bytesExported, exportOptionFor(exportMimeType));
        } catch (IOException e) {
            throw new DriveException("Nie udało się zapisać wyeksportowanego pliku: " + normalizedTarget, e);
        } finally {
            if (stagingFile != null) {
                deleteQuietly(stagingFile);
            }
        }
    }

    public static List<ExportOption> supportedExportOptions(GoogleWorkspaceDoc doc) {
        if (doc == null) {
            return List.of();
        }
        return doc.supportedExportFormats().stream()
                .map(FileDownloadService::exportOptionFor)
                .toList();
    }

    public static ExportOption exportOptionFor(MimeType mimeType) {
        Objects.requireNonNull(mimeType, "mimeType must not be null");
        return switch (mimeType.mimeType()) {
            case "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ->
                    new ExportOption(mimeType, ".docx", "Microsoft Word (.docx)", "DOCX");
            case "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" ->
                    new ExportOption(mimeType, ".xlsx", "Microsoft Excel (.xlsx)", "XLSX");
            case "application/vnd.openxmlformats-officedocument.presentationml.presentation" ->
                    new ExportOption(mimeType, ".pptx", "Microsoft PowerPoint (.pptx)", "PPTX");
            case "application/pdf" ->
                    new ExportOption(mimeType, ".pdf", "Dokument PDF (.pdf)", "PDF");
            default -> new ExportOption(mimeType, "", mimeType.mimeType(), mimeType.mimeType());
        };
    }

    public static String suggestedExportFileName(String docName, ExportOption option) {
        String base = (docName == null || docName.isBlank()) ? "dokument" : docName.trim();
        String ext = option != null ? option.extension() : "";
        if (!ext.isEmpty() && !base.toLowerCase(Locale.ROOT).endsWith(ext.toLowerCase(Locale.ROOT))) {
            return base + ext;
        }
        return base;
    }

    public static String computeMd5Hex(Path file) throws IOException {
        Objects.requireNonNull(file, "file must not be null");
        MessageDigest digest = newMd5Digest();
        byte[] buffer = new byte[BUFFER_SIZE];
        try (InputStream in = Files.newInputStream(file)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private static MessageDigest newMd5Digest() {
        try {
            return MessageDigest.getInstance("MD5");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("MD5 algorithm not available in JVM", e);
        }
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
