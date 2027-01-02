package com.example.core;

import com.example.core.exception.ChecksumMismatchException;
import com.example.core.exception.DriveException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.CloudFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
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
