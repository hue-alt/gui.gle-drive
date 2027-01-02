package com.example.google;

import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.DriveItemDetails;
import com.example.model.DrivePermission;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;
import com.example.model.PermissionRole;
import com.example.model.StorageQuota;
import com.google.api.client.util.DateTime;
import com.google.api.services.drive.model.About;
import com.google.api.services.drive.model.File;
import com.google.api.services.drive.model.Permission;
import com.google.api.services.drive.model.User;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

public final class GoogleDriveMapper {
    public static final String FOLDER_MIME_TYPE = "application/vnd.google-apps.folder";
    public static final String SHORTCUT_MIME_TYPE = "application/vnd.google-apps.shortcut";
    private static final String FALLBACK_MIME_TYPE = "application/octet-stream";

    private GoogleDriveMapper() {
    }

    public static DriveItem toDriveItem(AccountId accountId, File file) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(file, "file must not be null");

        ItemId id = new ItemId(file.getId());
        String name = file.getName() != null && !file.getName().isBlank() ? file.getName() : id.value();
        String rawMime = file.getMimeType() != null && !file.getMimeType().isBlank()
                ? file.getMimeType()
                : FALLBACK_MIME_TYPE;
        MimeType mimeType = new MimeType(rawMime);
        ItemId parentId = extractParentId(file.getParents());
        Instant modifiedTime = toInstant(file.getModifiedTime());
        boolean trashed = Boolean.TRUE.equals(file.getTrashed());
        boolean starred = Boolean.TRUE.equals(file.getStarred());
        boolean sharedWithMe = file.getSharedWithMeTime() != null || Boolean.FALSE.equals(file.getOwnedByMe());
        String description = file.getDescription() != null && !file.getDescription().isBlank()
                ? file.getDescription()
                : null;
        String webViewLink = normalizeLink(file.getWebViewLink());
        String webContentLink = normalizeLink(file.getWebContentLink());

        if (mimeType.isFolder()) {
            String folderColorRgb = file.getFolderColorRgb() != null && !file.getFolderColorRgb().isBlank()
                    ? file.getFolderColorRgb().trim()
                    : null;
            return new DriveFolder(
                    id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred,
                    sharedWithMe, folderColorRgb, description, webViewLink);
        }
        if (mimeType.isGoogleWorkspace()) {
            return new GoogleWorkspaceDoc(
                    id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, sharedWithMe,
                    description, webViewLink);
        }

        ByteSize size = file.getSize() != null && file.getSize() >= 0
                ? ByteSize.ofBytes(file.getSize())
                : ByteSize.unknown();
        return new CloudFile(
                id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred,
                size, file.getMd5Checksum(), sharedWithMe, description, webViewLink, webContentLink);
    }

    private static String normalizeLink(String link) {
        if (link == null || link.isBlank()) {
            return null;
        }
        return link.trim();
    }

    public static DriveItemDetails toDriveItemDetails(File file, List<DrivePermission> fallbackPermissions) {
        Objects.requireNonNull(file, "file must not be null");
        ItemId id = new ItemId(file.getId());

        String ownerDisplayName = null;
        String ownerEmail = null;
        List<User> owners = file.getOwners();
        if (owners != null && !owners.isEmpty()) {
            User firstOwner = owners.getFirst();
            if (firstOwner != null) {
                ownerDisplayName = firstOwner.getDisplayName();
                ownerEmail = firstOwner.getEmailAddress();
            }
        }

        Instant createdTime = file.getCreatedTime() != null
                ? Instant.ofEpochMilli(file.getCreatedTime().getValue())
                : null;
        Instant modifiedTime = file.getModifiedTime() != null
                ? Instant.ofEpochMilli(file.getModifiedTime().getValue())
                : null;
        ByteSize size = file.getSize() != null && file.getSize() >= 0
                ? ByteSize.ofBytes(file.getSize())
                : ByteSize.unknown();

        List<DrivePermission> permissions;
        if (file.getPermissions() != null && !file.getPermissions().isEmpty()) {
            permissions = file.getPermissions().stream()
                    .filter(Objects::nonNull)
                    .map(GoogleDriveMapper::toDrivePermission)
                    .toList();
        } else {
            permissions = fallbackPermissions != null ? List.copyOf(fallbackPermissions) : List.of();
        }

        return new DriveItemDetails(
                id,
                ownerDisplayName,
                ownerEmail,
                createdTime,
                modifiedTime,
                size,
                file.getMimeType(),
                file.getMd5Checksum(),
                file.getDescription(),
                file.getWebViewLink(),
                file.getWebContentLink(),
                permissions);
    }

    public static DrivePermission toDrivePermission(Permission permission) {
        Objects.requireNonNull(permission, "permission must not be null");
        String id = permission.getId() != null ? permission.getId() : "";
        return new DrivePermission(
                id,
                permission.getType(),
                PermissionRole.fromApiValue(permission.getRole()),
                permission.getEmailAddress(),
                permission.getDisplayName(),
                permission.getDomain());
    }

    public static AccountProfile toAccountProfile(AccountId accountId, About about, Instant syncedAt) {
        Objects.requireNonNull(accountId, "accountId must not be null");
        Objects.requireNonNull(about, "about must not be null");
        Objects.requireNonNull(syncedAt, "syncedAt must not be null");

        User user = about.getUser();
        String email = user != null && user.getEmailAddress() != null ? user.getEmailAddress() : "";
        String displayName = user != null && user.getDisplayName() != null ? user.getDisplayName() : email;
        String avatarUrl = user != null ? user.getPhotoLink() : null;

        About.StorageQuota apiQuota = about.getStorageQuota();
        ByteSize used = apiQuota != null && apiQuota.getUsage() != null && apiQuota.getUsage() >= 0
                ? ByteSize.ofBytes(apiQuota.getUsage())
                : ByteSize.unknown();
        ByteSize limit = apiQuota != null && apiQuota.getLimit() != null && apiQuota.getLimit() >= 0
                ? ByteSize.ofBytes(apiQuota.getLimit())
                : ByteSize.unknown();

        return new AccountProfile(accountId, email, displayName, avatarUrl, new StorageQuota(used, limit), syncedAt);
    }

    private static ItemId extractParentId(List<String> parents) {
        if (parents == null || parents.isEmpty()) {
            return ItemId.root();
        }
        String first = parents.getFirst();
        if (first == null || first.isBlank()) {
            return ItemId.root();
        }
        return new ItemId(first);
    }

    private static Instant toInstant(DateTime dateTime) {
        if (dateTime == null) {
            return Instant.EPOCH;
        }
        return Instant.ofEpochMilli(dateTime.getValue());
    }
}
