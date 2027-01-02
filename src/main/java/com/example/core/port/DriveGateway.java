package com.example.core.port;

import com.example.core.PageChanges;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.DriveItem;
import com.example.model.DriveItemDetails;
import com.example.model.DrivePermission;
import com.example.model.ItemId;
import com.example.model.ItemLinks;
import com.example.model.MimeType;
import com.example.model.PermissionRole;

import java.nio.file.Path;
import java.util.List;

public interface DriveGateway {
    @FunctionalInterface
    interface UploadProgressListener {
        void onProgress(long uploadedBytes, long totalBytes);
    }

    @FunctionalInterface
    interface DownloadProgressListener {
        void onProgress(long downloadedBytes, long totalBytes);
    }

    AccountProfile fetchProfile(AccountId accountId);
    List<DriveItem> fetchAllMetadata(AccountId accountId);
    DriveItem createFolder(AccountId accountId, ItemId parentId, String name);
    DriveItem rename(AccountId accountId, ItemId itemId, String newName);
    default DriveItem move(AccountId accountId, ItemId itemId, ItemId previousParentId, ItemId targetParentId) {
        throw new UnsupportedOperationException("move is not supported by " + getClass().getSimpleName());
    }
    default DriveItem move(AccountId accountId, ItemId itemId, ItemId targetParentId) {
        return move(accountId, itemId, null, targetParentId);
    }
    default DriveItem copy(AccountId accountId, ItemId itemId, ItemId targetParentId, String newName) {
        throw new UnsupportedOperationException("copy is not supported by " + getClass().getSimpleName());
    }
    default DriveItem createShortcut(AccountId accountId, ItemId targetItemId, ItemId targetParentId, String shortcutName) {
        throw new UnsupportedOperationException("createShortcut is not supported by " + getClass().getSimpleName());
    }
    default DriveItem uploadFile(
            AccountId accountId,
            ItemId parentId,
            Path localFile,
            UploadProgressListener progressListener) {
        throw new UnsupportedOperationException("uploadFile is not supported by " + getClass().getSimpleName());
    }
    void moveToTrash(AccountId accountId, ItemId itemId);
    default DriveItem restoreFromTrash(AccountId accountId, ItemId itemId) {
        throw new UnsupportedOperationException("restoreFromTrash is not supported by " + getClass().getSimpleName());
    }
    default void deletePermanently(AccountId accountId, ItemId itemId) {
        throw new UnsupportedOperationException("deletePermanently is not supported by " + getClass().getSimpleName());
    }
    default void emptyTrash(AccountId accountId) {
        throw new UnsupportedOperationException("emptyTrash is not supported by " + getClass().getSimpleName());
    }
    default DriveItem setStarred(AccountId accountId, ItemId itemId, boolean starred) {
        throw new UnsupportedOperationException("setStarred is not supported by " + getClass().getSimpleName());
    }
    default DriveItem setFolderColor(AccountId accountId, ItemId folderId, String folderColorRgb) {
        throw new UnsupportedOperationException("setFolderColor is not supported by " + getClass().getSimpleName());
    }
    default DriveItem updateDescription(AccountId accountId, ItemId itemId, String description) {
        throw new UnsupportedOperationException("updateDescription is not supported by " + getClass().getSimpleName());
    }
    default ItemLinks fetchItemLinks(AccountId accountId, ItemId itemId) {
        throw new UnsupportedOperationException("fetchItemLinks is not supported by " + getClass().getSimpleName());
    }
    default List<DrivePermission> listPermissions(AccountId accountId, ItemId itemId) {
        throw new UnsupportedOperationException("listPermissions is not supported by " + getClass().getSimpleName());
    }
    default DrivePermission shareWithUser(
            AccountId accountId,
            ItemId itemId,
            String emailAddress,
            PermissionRole role) {
        throw new UnsupportedOperationException("shareWithUser is not supported by " + getClass().getSimpleName());
    }
    default DrivePermission updatePermissionRole(
            AccountId accountId,
            ItemId itemId,
            String permissionId,
            PermissionRole newRole) {
        throw new UnsupportedOperationException("updatePermissionRole is not supported by " + getClass().getSimpleName());
    }
    default void removePermission(AccountId accountId, ItemId itemId, String permissionId) {
        throw new UnsupportedOperationException("removePermission is not supported by " + getClass().getSimpleName());
    }
    default DrivePermission enablePublicLink(AccountId accountId, ItemId itemId, PermissionRole role) {
        throw new UnsupportedOperationException("enablePublicLink is not supported by " + getClass().getSimpleName());
    }
    default void disablePublicLink(AccountId accountId, ItemId itemId) {
        throw new UnsupportedOperationException("disablePublicLink is not supported by " + getClass().getSimpleName());
    }
    default DriveItemDetails fetchItemDetails(AccountId accountId, ItemId itemId) {
        throw new UnsupportedOperationException("fetchItemDetails is not supported by " + getClass().getSimpleName());
    }
    String fetchStartPageToken(AccountId accountId);
    PageChanges fetchChanges(AccountId accountId, String pageToken);
    default void downloadFile(AccountId accountId, ItemId itemId, Path targetPath) {
        throw new UnsupportedOperationException("downloadFile is not supported by " + getClass().getSimpleName());
    }
    default void downloadFile(
            AccountId accountId,
            ItemId itemId,
            Path targetPath,
            long expectedTotalBytes,
            DownloadProgressListener progressListener) {
        downloadFile(accountId, itemId, targetPath);
        if (progressListener != null && expectedTotalBytes >= 0) {
            progressListener.onProgress(expectedTotalBytes, expectedTotalBytes);
        }
    }
    default void exportFile(AccountId accountId, ItemId itemId, MimeType exportMimeType, Path targetPath) {
        throw new UnsupportedOperationException("exportFile is not supported by " + getClass().getSimpleName());
    }
    default void exportFile(
            AccountId accountId,
            ItemId itemId,
            MimeType exportMimeType,
            Path targetPath,
            DownloadProgressListener progressListener) {
        exportFile(accountId, itemId, exportMimeType, targetPath);
        if (progressListener != null) {
            progressListener.onProgress(-1L, -1L);
        }
    }
}
