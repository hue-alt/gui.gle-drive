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

class GoogleDriveGatewayTrashTest {

    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void movesItemToTrashWithTrashedTrue() {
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
                                .setContent("{\"id\":\"file-1\",\"trashed\":true}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        gateway.moveToTrash(ACCOUNT, new ItemId("file-1"));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("PATCH "));
        assertTrue(calls.getFirst().contains("/files/file-1"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"trashed\":true"));
    }

    @Test
    void restoresItemFromTrashAndReturnsUpdatedDriveItem() {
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
                                          "name": "raport.pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["folder-1"],
                                          "trashed": false,
                                          "starred": false,
                                          "size": "1024"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem restored = gateway.restoreFromTrash(ACCOUNT, new ItemId("file-1"));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("PATCH "));
        assertTrue(calls.getFirst().contains("/files/file-1"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"trashed\":false"));

        CloudFile cloudFile = assertInstanceOf(CloudFile.class, restored);
        assertEquals(new ItemId("file-1"), cloudFile.id());
        assertEquals("raport.pdf", cloudFile.name());
        assertFalse(cloudFile.trashed());
    }

    @Test
    void deletesItemPermanently() {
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
        gateway.deletePermanently(ACCOUNT, new ItemId("file-42"));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("DELETE "));
        assertTrue(calls.getFirst().contains("/files/file-42"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
    }

    @Test
    void emptiesTrash() {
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
        gateway.emptyTrash(ACCOUNT);

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("DELETE "));
        assertTrue(calls.getFirst().contains("/files/trash"));
    }

    @Test
    void wrapsTrashApiFailuresInDriveSyncException() {
        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(500)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("{\"error\":{\"code\":500,\"message\":\"Backend error\"}}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        assertThrows(DriveSyncException.class, () -> gateway.restoreFromTrash(ACCOUNT, new ItemId("f1")));
        assertThrows(DriveSyncException.class, () -> gateway.deletePermanently(ACCOUNT, new ItemId("f1")));
        assertThrows(DriveSyncException.class, () -> gateway.emptyTrash(ACCOUNT));
    }
}
