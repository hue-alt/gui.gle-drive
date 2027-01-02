package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.ItemId;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.api.services.drive.Drive;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayDescriptionTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void updatesFileDescriptionAndMapsResponse() {
        List<String> calls = new ArrayList<>();
        List<String> bodies = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() throws IOException {
                        bodies.add(getContentAsString());
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "file-1",
                                          "name": "umowa.pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["root"],
                                          "size": "1024",
                                          "description": "Wersja podpisana przez klienta"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem updated = gateway.updateDescription(
                ACCOUNT, new ItemId("file-1"), "  Wersja podpisana przez klienta  ");

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("PATCH "));
        assertTrue(calls.getFirst().contains("/files/file-1"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"description\":\"Wersja podpisana przez klienta\""));

        CloudFile file = assertInstanceOf(CloudFile.class, updated);
        assertEquals("Wersja podpisana przez klienta", file.description());
    }

    @Test
    void clearsFolderDescriptionWhenNullOrBlank() {
        List<String> bodies = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() throws IOException {
                        bodies.add(getContentAsString());
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "folder-1",
                                          "name": "Archiwum",
                                          "mimeType": "application/vnd.google-apps.folder",
                                          "parents": ["root"],
                                          "description": ""
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem updated = gateway.updateDescription(ACCOUNT, new ItemId("folder-1"), null);

        assertTrue(bodies.getFirst().contains("\"description\":\"\""));
        DriveFolder folder = assertInstanceOf(DriveFolder.class, updated);
        assertNull(folder.description());
    }

    @Test
    void wrapsApiFailureInDriveSyncException() {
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
        assertThrows(
                DriveSyncException.class,
                () -> gateway.updateDescription(ACCOUNT, new ItemId("missing"), "notatka"));
    }
}
