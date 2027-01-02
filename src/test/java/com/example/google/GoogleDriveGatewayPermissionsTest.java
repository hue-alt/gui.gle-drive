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

class GoogleDriveGatewayPermissionsTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void listsPermissionsWithPagination() {
        List<String> calls = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                int callNumber = calls.size();
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        String json = callNumber == 1
                                ? """
                                  {
                                    "nextPageToken": "page-2",
                                    "permissions": [
                                      {
                                        "id": "perm-owner",
                                        "type": "user",
                                        "role": "owner",
                                        "emailAddress": "owner@example.com",
                                        "displayName": "Jan Właściciel"
                                      }
                                    ]
                                  }
                                  """
                                : """
                                  {
                                    "permissions": [
                                      {
                                        "id": "perm-2",
                                        "type": "user",
                                        "role": "commenter",
                                        "emailAddress": "anna@example.com",
                                        "displayName": "Anna Nowak"
                                      }
                                    ]
                                  }
                                  """;
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent(json);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        List<DrivePermission> permissions = gateway.listPermissions(ACCOUNT, new ItemId("file-1"));

        assertEquals(2, calls.size());
        assertTrue(calls.get(0).contains("/files/file-1/permissions"));
        assertTrue(calls.get(1).contains("pageToken=page-2"));
        assertEquals(2, permissions.size());
        assertEquals(PermissionRole.OWNER, permissions.get(0).role());
        assertEquals("owner@example.com", permissions.get(0).emailAddress());
        assertEquals(PermissionRole.COMMENTER, permissions.get(1).role());
        assertEquals("anna@example.com", permissions.get(1).emailAddress());
    }

    @Test
    void sharesFileWithUserEmailAndRole() {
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
                                          "id": "perm-new",
                                          "type": "user",
                                          "role": "writer",
                                          "emailAddress": "colab@example.com",
                                          "displayName": "Krzysztof"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DrivePermission created = gateway.shareWithUser(
                ACCOUNT, new ItemId("file-1"), "  colab@example.com ", PermissionRole.WRITER);

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("POST "));
        assertTrue(calls.getFirst().contains("/files/file-1/permissions"));
        assertTrue(calls.getFirst().contains("sendNotificationEmail=true"));
        assertTrue(bodies.getFirst().contains("\"type\":\"user\""));
        assertTrue(bodies.getFirst().contains("\"role\":\"writer\""));
        assertTrue(bodies.getFirst().contains("\"emailAddress\":\"colab@example.com\""));

        assertEquals("perm-new", created.id());
        assertEquals(PermissionRole.WRITER, created.role());
        assertEquals("colab@example.com", created.emailAddress());
    }

    @Test
    void updatesPermissionRole() {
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
                                          "id": "perm-2",
                                          "type": "user",
                                          "role": "reader",
                                          "emailAddress": "anna@example.com"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DrivePermission updated = gateway.updatePermissionRole(
                ACCOUNT, new ItemId("file-1"), "perm-2", PermissionRole.READER);

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("PATCH "));
        assertTrue(calls.getFirst().contains("/files/file-1/permissions/perm-2"));
        assertTrue(bodies.getFirst().contains("\"role\":\"reader\""));
        assertEquals(PermissionRole.READER, updated.role());
    }

    @Test
    void removesPermission() {
        List<String> calls = new ArrayList<>();

        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse().setStatusCode(204);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        gateway.removePermission(ACCOUNT, new ItemId("file-1"), "perm-2");

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("DELETE "));
        assertTrue(calls.getFirst().contains("/files/file-1/permissions/perm-2"));
    }

    @Test
    void validatesEmailAndAssignableRole() {
        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(new MockHttpTransport()));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.shareWithUser(ACCOUNT, new ItemId("file-1"), "not-an-email", PermissionRole.READER));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.shareWithUser(ACCOUNT, new ItemId("file-1"), "a@b.com", PermissionRole.OWNER));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.updatePermissionRole(ACCOUNT, new ItemId("file-1"), "perm-2", PermissionRole.OWNER));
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
                () -> gateway.listPermissions(ACCOUNT, new ItemId("file-1")));
    }
}
