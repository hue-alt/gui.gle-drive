package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayFolderColorTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void updatesFolderColorRgbAndMapsResponse() {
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
                                          "id": "folder-1",
                                          "name": "Projekty",
                                          "mimeType": "application/vnd.google-apps.folder",
                                          "parents": ["root"],
                                          "trashed": false,
                                          "starred": false,
                                          "folderColorRgb": "#16a765"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem updated = gateway.setFolderColor(ACCOUNT, new ItemId("folder-1"), "#16A765");

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("PATCH "));
        assertTrue(calls.getFirst().contains("/files/folder-1"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"folderColorRgb\":\"#16a765\""));

        DriveFolder folder = assertInstanceOf(DriveFolder.class, updated);
        assertEquals("#16a765", folder.folderColorRgb());
    }

    @Test
    void rejectsInvalidHexColor() {
        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(new MockHttpTransport()));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.setFolderColor(ACCOUNT, new ItemId("folder-1"), "red"));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.setFolderColor(ACCOUNT, new ItemId("folder-1"), "#123"));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.setFolderColor(ACCOUNT, new ItemId("folder-1"), null));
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
                                .setStatusCode(500)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("{\"error\":{\"code\":500,\"message\":\"Internal error\"}}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        assertThrows(
                DriveSyncException.class,
                () -> gateway.setFolderColor(ACCOUNT, new ItemId("folder-1"), "#f83a22"));
    }
}
