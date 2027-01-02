package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayShortcutTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void createsShortcutWithTargetIdAndParentFolder() {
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
                                          "id": "shortcut-1",
                                          "name": "Raport.pdf",
                                          "mimeType": "application/vnd.google-apps.shortcut",
                                          "parents": ["folder-dest"],
                                          "trashed": false,
                                          "starred": false
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem created = gateway.createShortcut(
                ACCOUNT, new ItemId("file-42"), new ItemId("folder-dest"), "Raport.pdf");

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("POST "));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"mimeType\":\"application/vnd.google-apps.shortcut\""));
        assertTrue(bodies.getFirst().contains("\"name\":\"Raport.pdf\""));
        assertTrue(bodies.getFirst().contains("\"parents\":[\"folder-dest\"]"));
        assertTrue(bodies.getFirst().contains("\"targetId\":\"file-42\""));

        assertEquals(new ItemId("shortcut-1"), created.id());
        assertEquals("Raport.pdf", created.name());
        assertEquals(new ItemId("folder-dest"), created.parentId());
        assertTrue(created.mimeType().isShortcut());
    }

    @Test
    void rejectsBlankShortcutName() {
        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(new MockHttpTransport()));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.createShortcut(ACCOUNT, new ItemId("f1"), ItemId.root(), "   "));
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
                                .setStatusCode(403)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("{\"error\":{\"code\":403,\"message\":\"Forbidden\"}}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        assertThrows(
                DriveSyncException.class,
                () -> gateway.createShortcut(ACCOUNT, new ItemId("f1"), ItemId.root(), "Link"));
    }
}
