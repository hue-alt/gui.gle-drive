package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.google.api.client.googleapis.media.MediaHttpUploader;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayUploadTest {

    private static final AccountId ACCOUNT = new AccountId("default");
    private static final String UPLOAD_SESSION_URL = "https://www.googleapis.com/upload/drive/v3/files?uploadType=resumable&upload_id=mock-session";

    @TempDir
    Path tempDir;

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void uploadsSingleChunkFileWithMetadataAndProgressCallbacks() throws IOException {
        Path file = tempDir.resolve("notatka.txt");
        byte[] content = "hello google drive".getBytes(StandardCharsets.UTF_8);
        Files.write(file, content);

        List<String> calls = new ArrayList<>();
        List<String> bodies = new ArrayList<>();
        List<long[]> progressEvents = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() throws IOException {
                        if ("POST".equals(method)) {
                            bodies.add(getContentAsString());
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(200)
                                    .addHeader("Location", UPLOAD_SESSION_URL)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("");
                        }
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "uploaded-1",
                                          "name": "notatka.txt",
                                          "mimeType": "text/plain",
                                          "parents": ["folder-target"],
                                          "trashed": false,
                                          "starred": false,
                                          "size": "18"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem uploaded = gateway.uploadFile(
                ACCOUNT,
                new ItemId("folder-target"),
                file,
                (uploadedBytes, totalBytes) -> progressEvents.add(new long[]{uploadedBytes, totalBytes}));

        assertEquals(2, calls.size());
        assertTrue(calls.get(0).startsWith("POST "));
        assertTrue(calls.get(0).contains("uploadType=resumable"));
        assertTrue(calls.get(0).contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"name\":\"notatka.txt\""));
        assertTrue(bodies.getFirst().contains("\"parents\":[\"folder-target\"]"));
        assertTrue(calls.get(1).startsWith("PUT "));

        CloudFile cloudFile = assertInstanceOf(CloudFile.class, uploaded);
        assertEquals(new ItemId("uploaded-1"), cloudFile.id());
        assertEquals("notatka.txt", cloudFile.name());
        assertEquals(new ItemId("folder-target"), cloudFile.parentId());
        assertEquals(18L, cloudFile.size().bytes());

        assertTrue(progressEvents.size() >= 2);
        assertEquals(0L, progressEvents.getFirst()[0]);
        assertEquals(content.length, progressEvents.getFirst()[1]);
        assertEquals(content.length, progressEvents.getLast()[0]);
        assertEquals(content.length, progressEvents.getLast()[1]);
    }

    @Test
    void reportsIntermediateProgressForMultiChunkResumableUpload() throws IOException {
        int chunkSize = MediaHttpUploader.MINIMUM_CHUNK_SIZE;
        int totalSize = chunkSize + 1024;
        Path file = tempDir.resolve("duzy.bin");
        Files.write(file, new byte[totalSize]);

        List<String> calls = new ArrayList<>();
        List<long[]> progressEvents = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            int putCount = 0;

            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        if ("POST".equals(method)) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(200)
                                    .addHeader("Location", UPLOAD_SESSION_URL)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("");
                        }
                        putCount++;
                        if (putCount == 1) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(308)
                                    .addHeader("Range", "bytes=0-" + (chunkSize - 1))
                                    .setContent("");
                        }
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "uploaded-big",
                                          "name": "duzy.bin",
                                          "mimeType": "application/octet-stream",
                                          "parents": ["root"],
                                          "size": "%d"
                                        }
                                        """.formatted(totalSize));
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem uploaded = gateway.uploadFile(
                ACCOUNT,
                ItemId.root(),
                file,
                (uploadedBytes, totalBytes) -> progressEvents.add(new long[]{uploadedBytes, totalBytes}));

        assertEquals(3, calls.size());
        assertEquals(new ItemId("uploaded-big"), uploaded.id());

        assertTrue(progressEvents.stream().anyMatch(p -> p[0] == 0L && p[1] == totalSize));
        assertTrue(progressEvents.stream().anyMatch(p -> p[0] == chunkSize && p[1] == totalSize));
        assertTrue(progressEvents.stream().anyMatch(p -> p[0] == totalSize && p[1] == totalSize));
    }

    @Test
    void uploadsEmptyFile() throws IOException {
        Path emptyFile = tempDir.resolve("pusty.txt");
        Files.createFile(emptyFile);

        List<long[]> progressEvents = new ArrayList<>();
        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        if ("POST".equals(method)) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(200)
                                    .addHeader("Location", UPLOAD_SESSION_URL)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("");
                        }
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "uploaded-empty",
                                          "name": "pusty.txt",
                                          "mimeType": "text/plain",
                                          "parents": ["root"],
                                          "size": "0"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem uploaded = gateway.uploadFile(
                ACCOUNT,
                ItemId.root(),
                emptyFile,
                (uploadedBytes, totalBytes) -> progressEvents.add(new long[]{uploadedBytes, totalBytes}));

        CloudFile cloudFile = assertInstanceOf(CloudFile.class, uploaded);
        assertEquals(0L, cloudFile.size().bytes());
        assertTrue(progressEvents.stream().anyMatch(p -> p[0] == 0L && p[1] == 0L));
    }

    @Test
    void rejectsMissingOrDirectoryPath() {
        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(new MockHttpTransport()));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.uploadFile(ACCOUNT, ItemId.root(), tempDir.resolve("nie-istnieje.txt"), null));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.uploadFile(ACCOUNT, ItemId.root(), tempDir, null));
    }

    @Test
    void wrapsApiFailureInDriveSyncException() throws IOException {
        Path file = tempDir.resolve("blad.txt");
        Files.writeString(file, "data");

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(403)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("{\"error\":{\"code\":403,\"message\":\"Storage quota exceeded\"}}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        assertThrows(
                DriveSyncException.class,
                () -> gateway.uploadFile(ACCOUNT, ItemId.root(), file, null));
    }
}
