package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.ItemId;
import com.example.model.MimeType;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.api.services.drive.Drive;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayDownloadTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    @TempDir
    Path tempDir;

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void downloadsBinaryFileAndReportsByteProgress() throws IOException {
        byte[] content = "binarna zawartosc pliku z Google Drive".getBytes(StandardCharsets.UTF_8);
        List<String> calls = new ArrayList<>();
        List<long[]> progressEvents = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/octet-stream")
                                .addHeader("Content-Length", String.valueOf(content.length))
                                .setContent(content);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        Path target = tempDir.resolve("pobrany.bin");

        gateway.downloadFile(
                ACCOUNT,
                new ItemId("file-123"),
                target,
                content.length,
                (downloaded, total) -> progressEvents.add(new long[]{downloaded, total}));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("GET "));
        assertTrue(calls.getFirst().contains("/files/file-123"));
        assertTrue(calls.getFirst().contains("alt=media"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertArrayEquals(content, Files.readAllBytes(target));

        assertTrue(progressEvents.size() >= 2);
        assertEquals(0L, progressEvents.getFirst()[0]);
        assertEquals(content.length, progressEvents.getFirst()[1]);
        assertEquals(content.length, progressEvents.getLast()[0]);
        assertEquals(content.length, progressEvents.getLast()[1]);
        assertFalse(Files.exists(tempDir.resolve("pobrany.bin.part")));
    }

    @Test
    void wrapsDownloadErrorInDriveSyncExceptionAndCleansPartFile() {
        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(404)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("{\"error\":{\"code\":404,\"message\":\"File not found\"}}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        Path target = tempDir.resolve("brak.bin");

        assertThrows(
                DriveSyncException.class,
                () -> gateway.downloadFile(ACCOUNT, new ItemId("missing-1"), target, 100L, null));

        assertFalse(Files.exists(target));
        assertFalse(Files.exists(tempDir.resolve("brak.bin.part")));
    }

    @Test
    void exportsWorkspaceDocAndReportsProgress() throws IOException {
        byte[] content = "exported-pdf-payload".getBytes(StandardCharsets.UTF_8);
        List<String> calls = new ArrayList<>();
        List<long[]> progressEvents = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/pdf")
                                .addHeader("Content-Length", String.valueOf(content.length))
                                .setContent(content);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        Path target = tempDir.resolve("raport.pdf");

        gateway.exportFile(
                ACCOUNT,
                new ItemId("doc-99"),
                new MimeType("application/pdf"),
                target,
                (exported, total) -> progressEvents.add(new long[]{exported, total}));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("GET "));
        assertTrue(calls.getFirst().contains("/files/doc-99/export"));
        assertTrue(calls.getFirst().contains("mimeType=application/pdf"));
        assertArrayEquals(content, Files.readAllBytes(target));
        assertTrue(progressEvents.size() >= 2);
        assertEquals(0L, progressEvents.getFirst()[0]);
        assertEquals(content.length, progressEvents.getLast()[0]);
        assertFalse(Files.exists(tempDir.resolve("raport.pdf.part")));
    }
}
