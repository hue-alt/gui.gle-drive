package com.example.google;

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

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayMoveTest {

    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void movesItemInSingleRequestWhenPreviousParentIsKnown() {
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
                                          "id": "file-1",
                                          "name": "raport.pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["folder-target"],
                                          "trashed": false,
                                          "starred": false,
                                          "size": "1234"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem moved = gateway.move(ACCOUNT, new ItemId("file-1"), new ItemId("folder-old"), new ItemId("folder-target"));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("PATCH "));
        assertTrue(calls.getFirst().contains("addParents=folder-target"));
        assertTrue(calls.getFirst().contains("removeParents=folder-old"));
        assertEquals(new ItemId("folder-target"), moved.parentId());
        assertEquals("raport.pdf", moved.name());
    }

    @Test
    void fetchesParentsFirstWhenPreviousParentIsNull() {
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
                                    .setContent("{\"parents\":[\"0A_REAL_ROOT\"]}");
                        }
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "file-1",
                                          "name": "raport.pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["folder-target"]
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem moved = gateway.move(ACCOUNT, new ItemId("file-1"), new ItemId("folder-target"));

        assertEquals(2, calls.size());
        assertTrue(calls.get(0).startsWith("GET "));
        assertTrue(calls.get(1).startsWith("PATCH "));
        assertTrue(calls.get(1).contains("addParents=folder-target"));
        assertTrue(calls.get(1).contains("removeParents=0A_REAL_ROOT"));
        assertEquals(new ItemId("folder-target"), moved.parentId());
    }

    @Test
    void retriesWithFreshParentsWhenCachedPreviousParentIsStale() {
        List<String> calls = new ArrayList<>();
        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                int callIndex = calls.size();
                calls.add(method + " " + url);
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        if (callIndex == 0) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(400)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("{\"error\":{\"code\":400,\"message\":\"Invalid parent\"}}");
                        }
                        if ("GET".equals(method)) {
                            return new MockLowLevelHttpResponse()
                                    .setStatusCode(200)
                                    .setContentType("application/json; charset=UTF-8")
                                    .setContent("{\"parents\":[\"actual-old-parent\"]}");
                        }
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "id": "file-1",
                                          "name": "raport.pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["folder-target"]
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem moved = gateway.move(ACCOUNT, new ItemId("file-1"), new ItemId("stale-parent"), new ItemId("folder-target"));

        assertEquals(3, calls.size());
        assertTrue(calls.get(0).contains("removeParents=stale-parent"));
        assertTrue(calls.get(1).startsWith("GET "));
        assertTrue(calls.get(2).contains("removeParents=actual-old-parent"));
        assertEquals(new ItemId("folder-target"), moved.parentId());
    }

    @Test
    void rejectsMovingItemIntoItself() {
        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(new MockHttpTransport()));
        assertThrows(
                IllegalArgumentException.class,
                () -> gateway.move(ACCOUNT, new ItemId("folder-1"), new ItemId("root"), new ItemId("folder-1")));
    }
}
