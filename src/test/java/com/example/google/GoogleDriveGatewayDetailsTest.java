package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.DriveItemDetails;
import com.example.model.ItemId;
import com.example.model.PermissionRole;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.api.services.drive.Drive;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayDetailsTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void fetchesFullItemDetailsIncludingOwnerDatesMd5AndPermissions() {
        List<String> calls = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "file-99",
                                          "name": "spec.pdf",
                                          "mimeType": "application/pdf",
                                          "size": "4096",
                                          "md5Checksum": "d41d8cd98f00b204e9800998ecf8427e",
                                          "createdTime": "2026-01-10T08:30:00.000Z",
                                          "modifiedTime": "2026-02-15T14:45:00.000Z",
                                          "description": "Specyfikacja techniczna",
                                          "webViewLink": "https://drive.google.com/file/d/file-99/view",
                                          "webContentLink": "https://drive.google.com/uc?id=file-99&export=download",
                                          "owners": [
                                            {
                                              "displayName": "Jan Kowalski",
                                              "emailAddress": "jan@example.com"
                                            }
                                          ],
                                          "permissions": [
                                            {
                                              "id": "p-1",
                                              "type": "user",
                                              "role": "owner",
                                              "displayName": "Jan Kowalski",
                                              "emailAddress": "jan@example.com"
                                            },
                                            {
                                              "id": "anyoneWithLink",
                                              "type": "anyone",
                                              "role": "reader"
                                            }
                                          ]
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItemDetails details = gateway.fetchItemDetails(ACCOUNT, new ItemId("file-99"));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("GET "));
        assertTrue(calls.getFirst().contains("/files/file-99"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));

        assertEquals("Jan Kowalski", details.ownerDisplayName());
        assertEquals("jan@example.com", details.ownerEmail());
        assertEquals("Jan Kowalski (jan@example.com)", details.ownerLabel());
        assertEquals(4096L, details.size().bytes());
        assertEquals("application/pdf", details.mimeType());
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", details.md5Checksum());
        assertEquals(Instant.parse("2026-01-10T08:30:00Z"), details.createdTime());
        assertEquals(Instant.parse("2026-02-15T14:45:00Z"), details.modifiedTime());
        assertEquals("Specyfikacja techniczna", details.description());
        assertEquals(2, details.permissions().size());
        assertEquals(PermissionRole.OWNER, details.permissions().get(0).role());
        assertTrue(details.permissions().get(1).isAnyone());
    }

    @Test
    void fallsBackToPermissionsListWhenFileResponseOmitsPermissions() {
        List<String> calls = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        if (url.contains("/permissions")) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(200)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("""
                                            {
                                              "permissions": [
                                                {
                                                  "id": "p-shared",
                                                  "type": "user",
                                                  "role": "writer",
                                                  "emailAddress": "team@example.com"
                                                }
                                              ]
                                            }
                                            """);
                        }
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "folder-7",
                                          "name": "Wspólny",
                                          "mimeType": "application/vnd.google-apps.folder",
                                          "createdTime": "2026-03-01T10:00:00.000Z"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItemDetails details = gateway.fetchItemDetails(ACCOUNT, new ItemId("folder-7"));

        assertEquals(2, calls.size());
        assertEquals(1, details.permissions().size());
        assertEquals("team@example.com", details.permissions().getFirst().emailAddress());
        assertEquals(PermissionRole.WRITER, details.permissions().getFirst().role());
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
                () -> gateway.fetchItemDetails(ACCOUNT, new ItemId("missing")));
    }
}
