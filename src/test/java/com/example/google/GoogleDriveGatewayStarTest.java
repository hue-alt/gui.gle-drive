package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.CloudFile;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayStarTest {

    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void starsAndUnstarsItemViaPatchUpdate() {
        List<String> calls = new ArrayList<>();
        List<String> bodies = new ArrayList<>();
        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() throws IOException {
                        String body = getContentAsString();
                        bodies.add(body);
                        boolean starred = body.contains("\"starred\":true");
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "file-9",
                                          "name": "umowa.pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["root"],
                                          "trashed": false,
                                          "starred": %s,
                                          "size": "4096"
                                        }
                                        """.formatted(starred));
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));

        DriveItem starredItem = gateway.setStarred(ACCOUNT, new ItemId("file-9"), true);
        CloudFile cloudStarred = assertInstanceOf(CloudFile.class, starredItem);
        assertTrue(cloudStarred.starred());
        assertEquals(new ItemId("file-9"), cloudStarred.id());

        DriveItem unstarredItem = gateway.setStarred(ACCOUNT, new ItemId("file-9"), false);
        assertFalse(unstarredItem.starred());

        assertEquals(2, calls.size());
        assertTrue(calls.get(0).startsWith("PATCH "));
        assertTrue(calls.get(0).contains("/files/file-9"));
        assertTrue(calls.get(0).contains("supportsAllDrives=true"));
        assertTrue(bodies.get(0).contains("\"starred\":true"));
        assertTrue(bodies.get(1).contains("\"starred\":false"));
    }

    @Test
    void wrapsStarApiFailureInDriveSyncException() {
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
        assertThrows(DriveSyncException.class, () -> gateway.setStarred(ACCOUNT, new ItemId("file-9"), true));
    }
}
