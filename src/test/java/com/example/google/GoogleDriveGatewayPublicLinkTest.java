package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.DrivePermission;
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

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayPublicLinkTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void enablesPublicLinkWithAnyonePermission() {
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
                                          "id": "anyoneWithLink",
                                          "type": "anyone",
                                          "role": "reader"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DrivePermission created = gateway.enablePublicLink(ACCOUNT, new ItemId("file-1"), PermissionRole.READER);

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("POST "));
        assertTrue(calls.getFirst().contains("/files/file-1/permissions"));
        assertTrue(bodies.getFirst().contains("\"type\":\"anyone\""));
        assertTrue(bodies.getFirst().contains("\"role\":\"reader\""));

        assertTrue(created.isAnyone());
        assertEquals(PermissionRole.READER, created.role());
        assertEquals("Każdy mający link", created.principalLabel());
    }

    @Test
    void disablesPublicLinkByDeletingAnyonePermissionsOnly() {
        List<String> calls = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        if ("GET".equals(method)) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(200)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("""
                                            {
                                              "permissions": [
                                                {
                                                  "id": "perm-owner",
                                                  "type": "user",
                                                  "role": "owner",
                                                  "emailAddress": "owner@example.com"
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
                        return new MockLowLevelHttpResponse().setStatusCode(204);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        gateway.disablePublicLink(ACCOUNT, new ItemId("file-1"));

        assertEquals(2, calls.size());
        assertTrue(calls.get(0).startsWith("GET "));
        assertTrue(calls.get(1).startsWith("DELETE "));
        assertTrue(calls.get(1).contains("/files/file-1/permissions/anyoneWithLink"));
    }

    @Test
    void rejectsNonAssignableRoleForPublicLink() {
        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(new MockHttpTransport()));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.enablePublicLink(ACCOUNT, new ItemId("file-1"), PermissionRole.OWNER));
    }

    @Test
    void wrapsApiErrorWhenEnablingPublicLink() {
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
                () -> gateway.enablePublicLink(ACCOUNT, new ItemId("file-1"), PermissionRole.READER));
    }
}
