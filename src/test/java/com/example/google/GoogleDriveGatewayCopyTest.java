package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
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

class GoogleDriveGatewayCopyTest {

    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void copiesFileWithTargetParentAndNewName() {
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
                                          "id": "file-copy-1",
                                          "name": "raport (kopia).pdf",
                                          "mimeType": "application/pdf",
                                          "parents": ["folder-target"],
                                          "trashed": false,
                                          "starred": false,
                                          "size": "2048"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem copied = gateway.copy(
                ACCOUNT, new ItemId("file-1"), new ItemId("folder-target"), "raport (kopia).pdf");

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("POST "));
        assertTrue(calls.getFirst().contains("/files/file-1/copy"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertTrue(bodies.getFirst().contains("\"name\":\"raport (kopia).pdf\""));
        assertTrue(bodies.getFirst().contains("\"parents\":[\"folder-target\"]"));

        CloudFile cloudFile = assertInstanceOf(CloudFile.class, copied);
        assertEquals(new ItemId("file-copy-1"), cloudFile.id());
        assertEquals("raport (kopia).pdf", cloudFile.name());
        assertEquals(new ItemId("folder-target"), cloudFile.parentId());
    }

    @Test
    void copiesGoogleWorkspaceDocWithEmptyOptionalMetadata() {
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
                                          "id": "doc-copy-1",
                                          "name": "Copy of Notatki",
                                          "mimeType": "application/vnd.google-apps.document",
                                          "parents": ["root"]
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        DriveItem copied = gateway.copy(ACCOUNT, new ItemId("doc-1"), null, "  ");

        assertFalse(bodies.getFirst().contains("\"name\""));
        assertFalse(bodies.getFirst().contains("\"parents\""));
        GoogleWorkspaceDoc doc = assertInstanceOf(GoogleWorkspaceDoc.class, copied);
        assertEquals(new ItemId("doc-copy-1"), doc.id());
        assertEquals("Copy of Notatki", doc.name());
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
                                .setContent("{\"error\":{\"code\":403,\"message\":\"This file cannot be copied\"}}");
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        assertThrows(
                DriveSyncException.class,
                () -> gateway.copy(ACCOUNT, new ItemId("folder-1"), new ItemId("root"), "kopia"));
    }
}
