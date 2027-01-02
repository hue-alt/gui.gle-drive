package com.example.google;

import com.example.core.PageChanges;
import com.example.core.SyncChanges;
import com.example.core.exception.DriveSyncException;
import com.example.core.port.DriveGateway;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import com.example.model.DriveItemDetails;
import com.example.model.DrivePermission;
import com.example.model.ItemId;
import com.example.model.ItemLinks;
import com.example.model.MimeType;
import com.example.model.PermissionRole;
import com.google.api.client.googleapis.json.GoogleJsonResponseException;
import com.google.api.client.googleapis.media.MediaHttpUploader;
import com.google.api.client.http.FileContent;
import com.google.api.services.drive.Drive;
import com.google.api.services.drive.model.About;
import com.google.api.services.drive.model.Change;
import com.google.api.services.drive.model.ChangeList;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.FileList;
import com.google.api.services.drive.model.Permission;
import com.google.api.services.drive.model.PermissionList;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

public class GoogleDriveGateway implements DriveGateway {
    private static final String FILE_FIELDS = "id,name,mimeType,parents,modifiedTime,trashed,starred,size,md5Checksum,sharedWithMeTime,ownedByMe,folderColorRgb,description,webViewLink,webContentLink";
    private static final String LIST_FIELDS = "nextPageToken,files(" + FILE_FIELDS + ")";
    private static final String CHANGES_FIELDS = "nextPageToken,newStartPageToken,changes(fileId,removed,file(" + FILE_FIELDS + "))";
    private static final String ABOUT_FIELDS = "user(emailAddress,displayName,photoLink),storageQuota(limit,usage)";
    private static final String PERMISSION_FIELDS = "id,type,role,emailAddress,displayName,domain";
    private static final String PERMISSIONS_LIST_FIELDS = "nextPageToken,permissions(" + PERMISSION_FIELDS + ")";
    private static final String DETAILS_FIELDS = "id,name,mimeType,size,md5Checksum,createdTime,modifiedTime,description,webViewLink,webContentLink,owners(displayName,emailAddress),permissions(" + PERMISSION_FIELDS + ")";
    private static final String DEFAULT_UPLOAD_MIME_TYPE = "application/octet-stream";
    private static final int PAGE_SIZE = 1000;

    private final Function<AccountId, Drive> clientProvider;

    public GoogleDriveGateway(GoogleAuthService authService) {
        this(Objects.requireNonNull(authService, "authService must not be null")::buildDriveClient);
    }

    public GoogleDriveGateway(Function<AccountId, Drive> clientProvider) {
        this.clientProvider = Objects.requireNonNull(clientProvider, "clientProvider must not be null");
    }

    @Override
    public AccountProfile fetchProfile(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Drive drive = clientProvider.apply(accountId);
        try {
            About about = drive.about().get().setFields(ABOUT_FIELDS).execute();
            return GoogleDriveMapper.toAccountProfile(accountId, about, Instant.now());
        } catch (IOException e) {
            throw new DriveSyncException("Failed to fetch Google Drive profile for account: " + accountId.value(), e);
        }
    }

    @Override
    public List<DriveItem> fetchAllMetadata(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Drive drive = clientProvider.apply(accountId);
        List<DriveItem> items = new ArrayList<>();
        String pageToken = null;
        try {
            do {
                FileList result = drive.files().list().setSpaces("drive").setPageSize(PAGE_SIZE).setPageToken(pageToken).setSupportsAllDrives(true).setIncludeItemsFromAllDrives(true).setFields(LIST_FIELDS).execute();

                List<File> files = result.getFiles();
                if (files != null) {
                    for (File file : files) {
                        items.add(GoogleDriveMapper.toDriveItem(accountId, file));
                    }
                }
                pageToken = result.getNextPageToken();
            } while (pageToken != null && !pageToken.isBlank());
            return items;
        } catch (IOException e) {
            throw new DriveSyncException("Failed to fetch Google Drive metadata for account: " + accountId.value(), e);
        }
    }

    @Override
    public DriveItem createFolder(AccountId accountId, ItemId parentId, String name) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(parentId, "parentId must not be null");
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Folder name must not be blank");
        }
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File().setName(name).setMimeType(GoogleDriveMapper.FOLDER_MIME_TYPE).setParents(List.of(parentId.value()));
        try {
            File created = drive.files().create(metadata).setSupportsAllDrives(true).setFields(FILE_FIELDS).execute();
            return GoogleDriveMapper.toDriveItem(accountId, created);
        } catch (IOException e) {
            throw new DriveSyncException("Failed to create folder '" + name + "' on Google Drive", e);
        }
    }

    @Override
    public DriveItem rename(AccountId accountId, ItemId itemId, String newName) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        if (newName == null || newName.isBlank()) {
            throw new IllegalArgumentException("New name must not be blank");
        }
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File().setName(newName);
        try {
            File updated = drive.files().update(itemId.value(), metadata).setSupportsAllDrives(true).setFields(FILE_FIELDS).execute();
            return GoogleDriveMapper.toDriveItem(accountId, updated);
        } catch (IOException e) {
            throw new DriveSyncException("Failed to rename item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public DriveItem move(AccountId accountId, ItemId itemId, ItemId previousParentId, ItemId targetParentId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(targetParentId, "targetParentId must not be null");
        if (itemId.equals(targetParentId)) {
            throw new IllegalArgumentException("Cannot move item into itself: " + itemId.value());
        }
        Drive drive = clientProvider.apply(accountId);
        try {
            if (previousParentId != null) {
                if (previousParentId.equals(targetParentId)) {
                    File current = drive.files().get(itemId.value()).setSupportsAllDrives(true).setFields(FILE_FIELDS).execute();
                    return GoogleDriveMapper.toDriveItem(accountId, current);
                }
                try {
                    return executeMoveUpdate(drive, accountId, itemId, previousParentId.value(), targetParentId.value());
                } catch (GoogleJsonResponseException e) {
                    if (e.getStatusCode() != 400 && e.getStatusCode() != 404) {
                        throw e;
                    }
                    // Cached previousParentId may be stale; re-fetch current parents and retry once.
                }
            }
            String removeParents = fetchParentsCsv(drive, itemId, targetParentId.value());
            return executeMoveUpdate(drive, accountId, itemId, removeParents, targetParentId.value());
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to move item " + itemId.value() + " to folder " + targetParentId.value() + " on Google Drive",
                    e);
        }
    }

    private DriveItem executeMoveUpdate(
            Drive drive,
            AccountId accountId,
            ItemId itemId,
            String removeParents,
            String addParent) throws IOException {
        Drive.Files.Update update = drive.files().update(itemId.value(), new File()).setAddParents(addParent).setSupportsAllDrives(true).setFields(FILE_FIELDS);
        if (removeParents != null && !removeParents.isBlank()) {
            update.setRemoveParents(removeParents);
        }
        File updated = update.execute();
        return GoogleDriveMapper.toDriveItem(accountId, updated);
    }

    private String fetchParentsCsv(Drive drive, ItemId itemId, String targetParentValue) throws IOException {
        File existing = drive.files().get(itemId.value()).setSupportsAllDrives(true).setFields("parents").execute();
        List<String> parents = existing.getParents();
        if (parents == null || parents.isEmpty()) {
            return null;
        }
        List<String> toRemove = parents.stream().filter(p -> p != null && !p.isBlank() && !p.equals(targetParentValue)).toList();
        return toRemove.isEmpty() ? null : String.join(",", toRemove);
    }

    @Override
    public DriveItem copy(AccountId accountId, ItemId itemId, ItemId targetParentId, String newName) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File();
        if (newName != null && !newName.isBlank()) {
            metadata.setName(newName);
        }
        if (targetParentId != null) {
            metadata.setParents(List.of(targetParentId.value()));
        }
        try {
            File copied = drive.files().copy(itemId.value(), metadata).setSupportsAllDrives(true).setFields(FILE_FIELDS).execute();
            return GoogleDriveMapper.toDriveItem(accountId, copied);
        } catch (IOException e) {
            throw new DriveSyncException("Failed to copy item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public DriveItem createShortcut(
            AccountId accountId,
            ItemId targetItemId,
            ItemId targetParentId,
            String shortcutName) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(targetItemId, "targetItemId must not be null");
        Objects.requireNonNull(targetParentId, "targetParentId must not be null");
        if (shortcutName == null || shortcutName.isBlank()) {
            throw new IllegalArgumentException("Shortcut name must not be blank");
        }
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File()
                .setName(shortcutName)
                .setMimeType(GoogleDriveMapper.SHORTCUT_MIME_TYPE)
                .setParents(List.of(targetParentId.value()))
                .setShortcutDetails(new File.ShortcutDetails().setTargetId(targetItemId.value()));
        try {
            File created = drive.files().create(metadata)
                    .setSupportsAllDrives(true)
                    .setFields(FILE_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDriveItem(accountId, created);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to create shortcut to item " + targetItemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public DriveItem uploadFile(
            AccountId accountId,
            ItemId parentId,
            Path localFile,
            UploadProgressListener progressListener) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(parentId, "parentId must not be null");
        Objects.requireNonNull(localFile, "localFile must not be null");
        if (!Files.isRegularFile(localFile) || !Files.isReadable(localFile)) {
            throw new IllegalArgumentException("File does not exist or cannot be read: " + localFile);
        }

        String fileName = localFile.getFileName().toString();
        Drive drive = clientProvider.apply(accountId);
        try {
            long totalBytes = Files.size(localFile);
            String mimeType = detectMimeType(localFile);

            File metadata = new File()
                    .setName(fileName)
                    .setParents(List.of(parentId.value()));
            FileContent mediaContent = new FileContent(mimeType, localFile.toFile());

            Drive.Files.Create createRequest = drive.files()
                    .create(metadata, mediaContent)
                    .setSupportsAllDrives(true)
                    .setFields(FILE_FIELDS);

            MediaHttpUploader uploader = createRequest.getMediaHttpUploader();
            uploader.setDirectUploadEnabled(false);
            uploader.setChunkSize(chooseChunkSize(totalBytes));
            if (progressListener != null) {
                uploader.setProgressListener(u -> {
                    switch (u.getUploadState()) {
                        case INITIATION_COMPLETE -> progressListener.onProgress(0L, totalBytes);
                        case MEDIA_IN_PROGRESS -> progressListener.onProgress(
                                Math.min(u.getNumBytesUploaded(), totalBytes), totalBytes);
                        case MEDIA_COMPLETE -> progressListener.onProgress(totalBytes, totalBytes);
                        default -> {
                        }
                    }
                });
            }

            File created = createRequest.execute();
            return GoogleDriveMapper.toDriveItem(accountId, created);
        } catch (IOException e) {
            throw new DriveSyncException("Failed to upload file '" + fileName + "' to Google Drive", e);
        }
    }

    private static String detectMimeType(Path localFile) {
        try {
            String probed = Files.probeContentType(localFile);
            if (probed != null && !probed.isBlank()) {
                return probed;
            }
        } catch (IOException ignored) {
        }
        String guessed = URLConnection.guessContentTypeFromName(localFile.getFileName().toString());
        return (guessed != null && !guessed.isBlank()) ? guessed : DEFAULT_UPLOAD_MIME_TYPE;
    }

    private static int chooseChunkSize(long totalBytes) {
        int minChunk = MediaHttpUploader.MINIMUM_CHUNK_SIZE;
        if (totalBytes <= 4L * 1024 * 1024) {
            return minChunk;
        }
        if (totalBytes <= 32L * 1024 * 1024) {
            return 4 * minChunk;
        }
        if (totalBytes <= 128L * 1024 * 1024) {
            return 16 * minChunk;
        }
        return MediaHttpUploader.DEFAULT_CHUNK_SIZE;
    }

    @Override
    public void moveToTrash(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File().setTrashed(true);
        try {
            drive.files().update(itemId.value(), metadata).setSupportsAllDrives(true).setFields("id,trashed").execute();
        } catch (IOException e) {
            throw new DriveSyncException("Failed to move item " + itemId.value() + " to trash on Google Drive", e);
        }
    }

    @Override
    public DriveItem restoreFromTrash(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File().setTrashed(false);
        try {
            File updated = drive.files().update(itemId.value(), metadata)
                    .setSupportsAllDrives(true)
                    .setFields(FILE_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDriveItem(accountId, updated);
        } catch (IOException e) {
            throw new DriveSyncException("Failed to restore item " + itemId.value() + " from trash on Google Drive", e);
        }
    }

    @Override
    public void deletePermanently(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        try {
            drive.files().delete(itemId.value()).setSupportsAllDrives(true).execute();
        } catch (IOException e) {
            throw new DriveSyncException("Failed to permanently delete item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public void emptyTrash(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Drive drive = clientProvider.apply(accountId);
        try {
            drive.files().emptyTrash().execute();
        } catch (IOException e) {
            throw new DriveSyncException("Failed to empty Google Drive trash for account: " + accountId.value(), e);
        }
    }

    @Override
    public DriveItem setStarred(AccountId accountId, ItemId itemId, boolean starred) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File().setStarred(starred);
        try {
            File updated = drive.files().update(itemId.value(), metadata)
                    .setSupportsAllDrives(true)
                    .setFields(FILE_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDriveItem(accountId, updated);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to update starred state for item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public DriveItem setFolderColor(AccountId accountId, ItemId folderId, String folderColorRgb) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(folderId, "folderId must not be null");
        if (folderColorRgb == null || !folderColorRgb.matches("^#[0-9a-fA-F]{6}$")) {
            throw new IllegalArgumentException("folderColorRgb must be a #RRGGBB hex color: " + folderColorRgb);
        }
        Drive drive = clientProvider.apply(accountId);
        File metadata = new File().setFolderColorRgb(folderColorRgb.toLowerCase());
        try {
            File updated = drive.files().update(folderId.value(), metadata)
                    .setSupportsAllDrives(true)
                    .setFields(FILE_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDriveItem(accountId, updated);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to update folder color for item " + folderId.value() + " on Google Drive", e);
        }
    }

    @Override
    public DriveItem updateDescription(AccountId accountId, ItemId itemId, String description) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        String normalized = description == null ? "" : description.trim();
        File metadata = new File().setDescription(normalized);
        try {
            File updated = drive.files().update(itemId.value(), metadata)
                    .setSupportsAllDrives(true)
                    .setFields(FILE_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDriveItem(accountId, updated);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to update description for item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public ItemLinks fetchItemLinks(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        try {
            File file = drive.files().get(itemId.value())
                    .setSupportsAllDrives(true)
                    .setFields("id,webViewLink,webContentLink")
                    .execute();
            return new ItemLinks(file.getWebViewLink(), file.getWebContentLink());
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to fetch links for item " + itemId.value() + " from Google Drive", e);
        }
    }

    @Override
    public List<DrivePermission> listPermissions(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        List<DrivePermission> result = new ArrayList<>();
        String pageToken = null;
        try {
            do {
                PermissionList list = drive.permissions().list(itemId.value())
                        .setSupportsAllDrives(true)
                        .setPageSize(100)
                        .setPageToken(pageToken)
                        .setFields(PERMISSIONS_LIST_FIELDS)
                        .execute();
                if (list.getPermissions() != null) {
                    for (Permission permission : list.getPermissions()) {
                        result.add(GoogleDriveMapper.toDrivePermission(permission));
                    }
                }
                pageToken = list.getNextPageToken();
            } while (pageToken != null && !pageToken.isBlank());
            return result;
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to list permissions for item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public DrivePermission shareWithUser(
            AccountId accountId,
            ItemId itemId,
            String emailAddress,
            PermissionRole role) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(role, "role must not be null");
        if (emailAddress == null || emailAddress.isBlank() || !emailAddress.contains("@")) {
            throw new IllegalArgumentException("Valid email address is required");
        }
        if (!role.isAssignable()) {
            throw new IllegalArgumentException("Role is not assignable: " + role);
        }
        Drive drive = clientProvider.apply(accountId);
        Permission payload = new Permission()
                .setType("user")
                .setRole(role.apiValue())
                .setEmailAddress(emailAddress.trim());
        try {
            Permission created = drive.permissions().create(itemId.value(), payload)
                    .setSupportsAllDrives(true)
                    .setSendNotificationEmail(true)
                    .setFields(PERMISSION_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDrivePermission(created);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to share item " + itemId.value() + " with " + emailAddress.trim(), e);
        }
    }

    @Override
    public DrivePermission updatePermissionRole(
            AccountId accountId,
            ItemId itemId,
            String permissionId,
            PermissionRole newRole) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(newRole, "newRole must not be null");
        if (permissionId == null || permissionId.isBlank()) {
            throw new IllegalArgumentException("permissionId must not be blank");
        }
        if (!newRole.isAssignable()) {
            throw new IllegalArgumentException("Role is not assignable: " + newRole);
        }
        Drive drive = clientProvider.apply(accountId);
        Permission payload = new Permission().setRole(newRole.apiValue());
        try {
            Permission updated = drive.permissions().update(itemId.value(), permissionId.trim(), payload)
                    .setSupportsAllDrives(true)
                    .setFields(PERMISSION_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDrivePermission(updated);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to update permission " + permissionId + " for item " + itemId.value(), e);
        }
    }

    @Override
    public void removePermission(AccountId accountId, ItemId itemId, String permissionId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        if (permissionId == null || permissionId.isBlank()) {
            throw new IllegalArgumentException("permissionId must not be blank");
        }
        Drive drive = clientProvider.apply(accountId);
        try {
            drive.permissions().delete(itemId.value(), permissionId.trim())
                    .setSupportsAllDrives(true)
                    .execute();
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to remove permission " + permissionId + " from item " + itemId.value(), e);
        }
    }

    @Override
    public DrivePermission enablePublicLink(AccountId accountId, ItemId itemId, PermissionRole role) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(role, "role must not be null");
        if (!role.isAssignable()) {
            throw new IllegalArgumentException("Public link role is not assignable: " + role);
        }
        Drive drive = clientProvider.apply(accountId);
        Permission payload = new Permission()
                .setType("anyone")
                .setRole(role.apiValue());
        try {
            Permission created = drive.permissions().create(itemId.value(), payload)
                    .setSupportsAllDrives(true)
                    .setFields(PERMISSION_FIELDS)
                    .execute();
            return GoogleDriveMapper.toDrivePermission(created);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to enable public link for item " + itemId.value() + " on Google Drive", e);
        }
    }

    @Override
    public void disablePublicLink(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        List<DrivePermission> permissions = listPermissions(accountId, itemId);
        for (DrivePermission permission : permissions) {
            if (permission.isAnyone() && !permission.id().isBlank()) {
                removePermission(accountId, itemId, permission.id());
            }
        }
    }

    @Override
    public DriveItemDetails fetchItemDetails(AccountId accountId, ItemId itemId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Drive drive = clientProvider.apply(accountId);
        try {
            File file = drive.files().get(itemId.value())
                    .setSupportsAllDrives(true)
                    .setFields(DETAILS_FIELDS)
                    .execute();
            List<DrivePermission> fallbackPermissions = List.of();
            if (file.getPermissions() == null || file.getPermissions().isEmpty()) {
                try {
                    fallbackPermissions = listPermissions(accountId, itemId);
                } catch (DriveSyncException ignored) {
                    // Some shared items do not expose permissions to non-owners.
                }
            }
            return GoogleDriveMapper.toDriveItemDetails(file, fallbackPermissions);
        } catch (IOException e) {
            throw new DriveSyncException(
                    "Failed to fetch details for item " + itemId.value() + " from Google Drive", e);
        }
    }

    @Override
    public String fetchStartPageToken(AccountId accountId) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Drive drive = clientProvider.apply(accountId);
        try {
            return drive.changes().getStartPageToken().setSupportsAllDrives(true).execute().getStartPageToken();
        } catch (IOException e) {
            throw new DriveSyncException("Failed to fetch start page token for account: " + accountId.value(), e);
        }
    }

    @Override
    public PageChanges fetchChanges(AccountId accountId, String pageToken) {
        if (Objects.isNull(pageToken) || pageToken.isBlank()) {
            throw new IllegalArgumentException("pageToken must not be null or blank");
        }
        Objects.requireNonNull(accountId, "accountId must not be null");
        Drive drive = clientProvider.apply(accountId);
        List<DriveItem> upsertedItems = new ArrayList<>();
        List<ItemId> removedItemIds = new ArrayList<>();
        try {
            ChangeList result = drive.changes().list(pageToken).setSpaces("drive").setPageSize(PAGE_SIZE).setIncludeRemoved(true).setSupportsAllDrives(true).setIncludeItemsFromAllDrives(true).setFields(CHANGES_FIELDS).execute();
            List<Change> changes = result.getChanges();
            if (changes != null) {
                for (Change change : changes) {
                    if (Boolean.TRUE.equals(change.getRemoved()) || change.getFile() == null) {
                        if (change.getFileId() != null && !change.getFileId().isBlank()) {
                            removedItemIds.add(new ItemId(change.getFileId()));
                        }
                    } else {
                        upsertedItems.add(GoogleDriveMapper.toDriveItem(accountId, change.getFile()));
                    }
                }
            }
            return new PageChanges(new SyncChanges(upsertedItems, removedItemIds), result.getNextPageToken(), result.getNewStartPageToken());
        } catch (IOException e) {
            throw new DriveSyncException("Failed to fetch Google Drive changes for account: " + accountId.value(), e);
        }
    }

    @Override
    public void downloadFile(AccountId accountId, ItemId itemId, Path targetPath) {
        downloadFile(accountId, itemId, targetPath, -1L, null);
    }

    @Override
    public void downloadFile(
            AccountId accountId,
            ItemId itemId,
            Path targetPath,
            long expectedTotalBytes,
            DownloadProgressListener progressListener) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(targetPath, "targetPath must not be null");
        Drive drive = clientProvider.apply(accountId);
        Path tempFile = targetPath.resolveSibling(targetPath.getFileName().toString() + ".part");
        try {
            Path parent = targetPath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (progressListener != null) {
                progressListener.onProgress(0L, expectedTotalBytes);
            }
            long downloadedBytes;
            try (OutputStream fileOut = Files.newOutputStream(tempFile);
                 CountingOutputStream countingOut = new CountingOutputStream(
                         fileOut, expectedTotalBytes, progressListener)) {
                drive.files().get(itemId.value()).setSupportsAllDrives(true).executeMediaAndDownloadTo(countingOut);
                countingOut.flush();
                downloadedBytes = countingOut.bytesWritten();
            }
            Files.move(tempFile, targetPath, StandardCopyOption.REPLACE_EXISTING);
            if (progressListener != null) {
                long reportedTotal = expectedTotalBytes >= 0 ? expectedTotalBytes : downloadedBytes;
                progressListener.onProgress(downloadedBytes, reportedTotal);
            }
        } catch (IOException e) {
            deleteQuietly(tempFile);
            throw new DriveSyncException("Failed to download file " + itemId.value() + " from Google Drive", e);
        }
    }

    private static final class CountingOutputStream extends OutputStream {
        private final OutputStream delegate;
        private final long expectedTotalBytes;
        private final DownloadProgressListener progressListener;
        private long written = 0L;

        private CountingOutputStream(
                OutputStream delegate,
                long expectedTotalBytes,
                DownloadProgressListener progressListener) {
            this.delegate = delegate;
            this.expectedTotalBytes = expectedTotalBytes;
            this.progressListener = progressListener;
        }

        @Override
        public void write(int b) throws IOException {
            delegate.write(b);
            written++;
            notifyProgress();
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            delegate.write(b, off, len);
            if (len > 0) {
                written += len;
                notifyProgress();
            }
        }

        @Override
        public void flush() throws IOException {
            delegate.flush();
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }

        private long bytesWritten() {
            return written;
        }

        private void notifyProgress() {
            if (progressListener != null) {
                progressListener.onProgress(written, expectedTotalBytes);
            }
        }
    }

    @Override
    public void exportFile(AccountId accountId, ItemId itemId, MimeType exportMimeType, Path targetPath) {
        exportFile(accountId, itemId, exportMimeType, targetPath, null);
    }

    @Override
    public void exportFile(
            AccountId accountId,
            ItemId itemId,
            MimeType exportMimeType,
            Path targetPath,
            DownloadProgressListener progressListener) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(itemId, "itemId must not be null");
        Objects.requireNonNull(exportMimeType, "exportMimeType must not be null");
        Objects.requireNonNull(targetPath, "targetPath must not be null");
        Drive drive = clientProvider.apply(accountId);
        Path tempFile = targetPath.resolveSibling(targetPath.getFileName().toString() + ".part");
        try {
            Path parent = targetPath.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            if (progressListener != null) {
                progressListener.onProgress(0L, -1L);
            }
            long exportedBytes;
            try (OutputStream fileOut = Files.newOutputStream(tempFile);
                 CountingOutputStream countingOut = new CountingOutputStream(fileOut, -1L, progressListener)) {
                drive.files().export(itemId.value(), exportMimeType.mimeType()).executeMediaAndDownloadTo(countingOut);
                countingOut.flush();
                exportedBytes = countingOut.bytesWritten();
            }
            Files.move(tempFile, targetPath, StandardCopyOption.REPLACE_EXISTING);
            if (progressListener != null) {
                progressListener.onProgress(exportedBytes, exportedBytes);
            }
        } catch (IOException e) {
            deleteQuietly(tempFile);
            throw new DriveSyncException("Failed to export file " + itemId.value() + " from Google Drive", e);
        }
    }

    private void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
        }
    }
}
