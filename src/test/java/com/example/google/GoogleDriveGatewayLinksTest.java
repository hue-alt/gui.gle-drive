package com.example.google;

import com.example.core.exception.DriveSyncException;
import com.example.model.AccountId;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.ItemLinks;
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
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoogleDriveGatewayLinksTest {
    private static final AccountId ACCOUNT = new AccountId("default");

    private Drive buildMockDrive(MockHttpTransport transport) {
        return new Drive.Builder(transport, GsonFactory.getDefaultInstance(), null)
                .setApplicationName("test-app")
                .build();
    }

    @Test
    void mapsWebViewAndWebContentLinksInFetchAllMetadata() {
        MockHttpTransport transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest() {
                    @Override
                    public LowLevelHttpResponse execute() {
                        return new MockLowLevelHttpResponse()
                                .setStatusCode(200)
                                .setContentType("application/json; charset=UTF-8")
                                .setContent("""
                                        {
                                          "files": [
                                            {
                                              "id": "file-1",
                                              "name": "raport.pdf",
                                              "mimeType": "application/pdf",
                                              "parents": ["root"],
                                              "size": "2048",
                                              "webViewLink": "https://drive.google.com/file/d/file-1/view",
                                              "webContentLink": "https://drive.google.com/uc?id=file-1&export=download"
                                            },
                                            {
                                              "id": "folder-1",
                                              "name": "Projekty",
                                              "mimeType": "application/vnd.google-apps.folder",
                                              "parents": ["root"],
                                              "webViewLink": "https://drive.google.com/drive/folders/folder-1"
                                            },
                                            {
                                              "id": "doc-1",
                                              "name": "Notatki",
                                              "mimeType": "application/vnd.google-apps.document",
                                              "parents": ["root"],
                                              "webViewLink": "https://docs.google.com/document/d/doc-1/edit"
                                            }
                                          ]
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        List<DriveItem> items = gateway.fetchAllMetadata(ACCOUNT);

        assertEquals(3, items.size());

        CloudFile file = assertInstanceOf(CloudFile.class, items.get(0));
        assertEquals("https://drive.google.com/file/d/file-1/view", file.webViewLink());
        assertEquals("https://drive.google.com/uc?id=file-1&export=download", file.webContentLink());

        DriveFolder folder = assertInstanceOf(DriveFolder.class, items.get(1));
        assertEquals("https://drive.google.com/drive/folders/folder-1", folder.webViewLink());
        assertNull(folder.webContentLink());

        GoogleWorkspaceDoc doc = assertInstanceOf(GoogleWorkspaceDoc.class, items.get(2));
        assertEquals("https://docs.google.com/document/d/doc-1/edit", doc.webViewLink());
        assertNull(doc.webContentLink());
    }

    @Test
    void fetchesItemLinksById() {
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
                                          "id": "file-42",
                                          "webViewLink": "https://drive.google.com/file/d/file-42/view",
                                          "webContentLink": "https://drive.google.com/uc?id=file-42&export=download"
                                        }
                                        """);
                    }
                };
            }
        };

        GoogleDriveGateway gateway = new GoogleDriveGateway(acc -> buildMockDrive(transport));
        ItemLinks links = gateway.fetchItemLinks(ACCOUNT, new ItemId("file-42"));

        assertEquals(1, calls.size());
        assertTrue(calls.getFirst().startsWith("GET "));
        assertTrue(calls.getFirst().contains("/files/file-42"));
        assertTrue(calls.getFirst().contains("supportsAllDrives=true"));
        assertEquals("https://drive.google.com/file/d/file-42/view", links.webViewLink());
        assertEquals("https://drive.google.com/uc?id=file-42&export=download", links.webContentLink());
    }

    @Test
    void wrapsApiFailureWhenFetchingLinks() {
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
                () -> gateway.fetchItemLinks(ACCOUNT, new ItemId("missing")));
    }
}
