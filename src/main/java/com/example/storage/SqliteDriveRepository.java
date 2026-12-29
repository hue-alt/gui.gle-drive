package com.example.storage;

import com.example.core.DriveItemComparators;
import com.example.core.DriveQuery;
import com.example.core.SyncChanges;
import com.example.core.exception.DriveException;
import com.example.model.AccountId;
import com.example.model.AccountProfile;
import com.example.model.ByteSize;
import com.example.model.CloudFile;
import com.example.model.DriveFolder;
import com.example.model.DriveItem;
import com.example.model.GoogleWorkspaceDoc;
import com.example.model.ItemId;
import com.example.model.MimeType;
import com.example.model.StorageQuota;
import com.example.repository.AbstractDriveRepository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class SqliteDriveRepository extends AbstractDriveRepository {
    private static final String upsert_item = """
            INSERT INTO drive_items (
                account_id, id, name, mime_type, item_type,
                size_bytes, modified_time, parent_id, trashed, starred, md5_checksum
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(account_id, id) DO UPDATE SET
                name = excluded.name,
                mime_type = excluded.mime_type,
                item_type = excluded.item_type,
                size_bytes = excluded.size_bytes,
                modified_time = excluded.modified_time,
                parent_id = excluded.parent_id,
                trashed = excluded.trashed,
                starred = excluded.starred,
                md5_checksum = excluded.md5_checksum
            """;

    private static final String delete_item = """
            DELETE FROM drive_items WHERE account_id = ? AND id = ?
            """;

    private final DatabaseManager databaseManager;
    public SqliteDriveRepository(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }


    private DriveItem rowToDriveItem(ResultSet row) throws SQLException {
        AccountId accountId = new AccountId(row.getString("account_id"));
        ItemId id = new ItemId(row.getString("id"));
        String name = row.getString("name");
        MimeType mimeType = new MimeType(row.getString("mime_type"));
        String rawParentId = row.getString("parent_id");
        ItemId parentId = null;
        if (rawParentId != null) {
            parentId = new ItemId(rawParentId);
        }
        String rawModifiedTime = row.getString("modified_time");
        Instant modifiedTime = Instant.EPOCH;
        if (rawModifiedTime != null) {
            modifiedTime = Instant.parse(rawModifiedTime);
        }
        boolean trashed = row.getInt("trashed") == 1;
        boolean starred = row.getInt("starred") == 1;
        String itemType = row.getString("item_type");

        return switch (itemType) {
            case "FOLDER" -> new DriveFolder(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred);
            case "WORKSPACE_DOC" -> new GoogleWorkspaceDoc(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred);
            default -> {
                long rawSize = row.getLong("size_bytes");
                ByteSize size;
                if (row.wasNull() || rawSize < 0) {
                    size = ByteSize.unknown();
                } else {
                    size = ByteSize.ofBytes(rawSize);
                }
                String md5 = row.getString("md5_checksum");
                yield new CloudFile(id, accountId, name, mimeType, parentId, modifiedTime, trashed, starred, size, md5);
            }
        };
    }
    @Override
    protected int saveChanges(AccountId accountId, SyncChanges changes) {
        int numOfChanges = 0;
        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try {
                if (changes.upserted() != null && !changes.upserted().isEmpty()) {
                    try (PreparedStatement ps = connection.prepareStatement(upsert_item)) {
                        for (DriveItem item : changes.upserted()) {
                            bindDriveItem(ps, accountId, item);
                            ps.addBatch();
                        }
                        ps.executeBatch();
                        numOfChanges += changes.upserted().size();
                    }
                }
                if (changes.removedIds() != null && !changes.removedIds().isEmpty()) {
                    try (PreparedStatement ps = connection.prepareStatement(delete_item)) {
                        for (ItemId itemId : changes.removedIds()) {
                            ps.setString(1, accountId.value());
                            ps.setString(2, itemId.value());
                            ps.addBatch();
                        }
                        int[] deletedCounts = ps.executeBatch();
                        for (int count : deletedCounts) {
                            if (count > 0) {
                                numOfChanges += count;
                            }
                        }
                    }
                }
                connection.commit();
                return numOfChanges;
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DriveException("Failed to save changes for account: " + accountId.value(), e);
        }
    }

    @Override
    public void saveAll(AccountId accountId, Collection<DriveItem> items) {
        if (items == null || items.isEmpty()) {
            return;
        }
        saveChanges(accountId, new SyncChanges(List.copyOf(items), List.of()));
    }

    private void bindDriveItem(PreparedStatement ps, AccountId accountId, DriveItem item) throws SQLException {
        ps.setString(1, accountId.value());
        ps.setString(2, item.id().value());
        ps.setString(3, item.name());
        ps.setString(4, item.mimeType().mimeType());

        String itemType = switch (item) {
            case DriveFolder ignored -> "FOLDER";
            case GoogleWorkspaceDoc ignored -> "WORKSPACE_DOC";
            case CloudFile ignored -> "FILE";
        };
        ps.setString(5, itemType);

        ByteSize size = item.displaySize();
        if (size != null && size.isKnown()) {
            ps.setLong(6, size.bytes());
        } else {
            ps.setNull(6, Types.INTEGER);
        }

        if (item.modifiedTime() != null) {
            ps.setString(7, item.modifiedTime().toString());
        } else {
            ps.setNull(7, Types.VARCHAR);
        }

        if (item.parentId() != null) {
            ps.setString(8, item.parentId().value());
        } else {
            ps.setNull(8, Types.VARCHAR);
        }

        if (item.trashed()) {
            ps.setInt(9, 1);
        } else {
            ps.setInt(9, 0);
        }
        if (item.starred()) {
            ps.setInt(10, 1);
        } else {
            ps.setInt(10, 0);
        }

        if (item instanceof CloudFile cloudFile && cloudFile.md5Checksum() != null) {
            ps.setString(11, cloudFile.md5Checksum());
        } else {
            ps.setNull(11, Types.VARCHAR);
        }
    }

    @Override
    public List<DriveItem> listContent(AccountId accountId, ItemId parentId) {
        String sql = "SELECT * FROM drive_items WHERE account_id = ? AND trashed = 0 AND parent_id IS ?";
        List<DriveItem> items = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, accountId.value());
            if (parentId != null) {
                ps.setString(2, parentId.value());
            } else {
                ps.setNull(2, Types.VARCHAR);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(rowToDriveItem(rs));
                }
            }
            return items;
        } catch (SQLException e) {
            throw new DriveException("Failed to list content for account: " + accountId.value(), e);
        }
    }

    @Override
    public Optional<DriveItem> findById(AccountId accountId, ItemId itemId) {
        String sql = "SELECT * FROM drive_items WHERE account_id = ? AND id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, accountId.value());
            ps.setString(2, itemId.value());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(rowToDriveItem(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new DriveException("Failed to find item " + itemId.value() + " for account: " + accountId.value(), e);
        }
    }

    @Override
    public void deleteByIds(AccountId accountId, Collection<ItemId> itemIds) {
        if (itemIds == null || itemIds.isEmpty()) {
            return;
        }
        saveChanges(accountId, new SyncChanges(List.of(), List.copyOf(itemIds)));
    }

    @Override
    public List<DriveItem> query(DriveQuery query) {
        StringBuilder sql = new StringBuilder("SELECT * FROM drive_items WHERE account_id = ?");
        List<String> params = new ArrayList<>();
        params.add(query.accountId().value());

        if (query.parentId() != null) {
            sql.append(" AND parent_id = ?");
            params.add(query.parentId().value());
        }
        if (!query.includeTrashed()) {
            sql.append(" AND trashed = 0");
        }
        if (query.starredOnly()) {
            sql.append(" AND starred = 1");
        }
        String searchText = query.searchText();
        if (searchText != null && !searchText.isBlank()) {
            sql.append(" AND INSTR(LOWER(name), ?) > 0");
            params.add(searchText.toLowerCase(Locale.ROOT));
        }

        List<DriveItem> items = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setString(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    items.add(rowToDriveItem(rs));
                }
            }
        } catch (SQLException e) {
            throw new DriveException("Failed to query items for account: " + query.accountId().value(), e);
        }
        items.sort(DriveItemComparators.compare(query.sortField(), query.sortDirection()));
        return items;
    }

    public Optional<String> findStartPageToken(AccountId accountId) {
        String sql = "SELECT start_page_token FROM accounts WHERE account_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, accountId.value());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String token = rs.getString("start_page_token");
                    if (token != null && !token.isBlank()) {
                        return Optional.of(token);
                    }
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new DriveException("Failed to read start_page_token for account: " + accountId.value(), e);
        }
    }

    public void saveStartPageToken(AccountId accountId, String startPageToken) {
        String sql = """
                INSERT INTO accounts (account_id, start_page_token, last_synced_at)
                VALUES (?, ?, ?)
                ON CONFLICT(account_id) DO UPDATE SET
                    start_page_token = excluded.start_page_token,
                    last_synced_at = excluded.last_synced_at
                """;
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, accountId.value());
            ps.setString(2, startPageToken);
            ps.setString(3, Instant.now().toString());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DriveException("Failed to save start_page_token for account: " + accountId.value(), e);
        }
    }

    public void clearAccountItems(AccountId accountId) {
        String sql = "DELETE FROM drive_items WHERE account_id = ?";
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, accountId.value());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DriveException("Failed to clear items for account: " + accountId.value(), e);
        }
    }

    public void saveAccountProfile(AccountProfile profile) {
        String sql = """
                INSERT INTO accounts (account_id, email, display_name, avatar_url, storage_used, storage_limit, last_synced_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(account_id) DO UPDATE SET
                    email = excluded.email,
                    display_name = excluded.display_name,
                    avatar_url = excluded.avatar_url,
                    storage_used = excluded.storage_used,
                    storage_limit = excluded.storage_limit,
                    last_synced_at = excluded.last_synced_at
                """;
        ByteSize storageUsed = null;
        ByteSize storageLimit = null;
        if (profile.quota() != null) {
            storageUsed = profile.quota().used();
            storageLimit = profile.quota().limit();
        }
        try (Connection connection = databaseManager.getConnection(); PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, profile.id().value());
            ps.setString(2, profile.email());
            ps.setString(3, profile.displayName());
            ps.setString(4, profile.avatarUrl());
            if (storageUsed != null && storageUsed.isKnown()) {
                ps.setLong(5, storageUsed.bytes());
            } else {
                ps.setNull(5, Types.INTEGER);
            }
            if (storageLimit != null && storageLimit.isKnown()) {
                ps.setLong(6, storageLimit.bytes());
            } else {
                ps.setNull(6, Types.INTEGER);
            }
            if (profile.lastSyncedAt() != null) {
                ps.setString(7, profile.lastSyncedAt().toString());
            } else {
                ps.setNull(7, Types.VARCHAR);
            }
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DriveException("Failed to save account profile for account: " + profile.id().value(), e);
        }
    }

    public List<AccountProfile> findAllAccounts() {
        String sql = "SELECT account_id, email, display_name, avatar_url, storage_used, storage_limit, last_synced_at FROM accounts ORDER BY account_id";
        List<AccountProfile> accounts = new ArrayList<>();
        try (Connection connection = databaseManager.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                AccountId id = new AccountId(rs.getString("account_id"));
                String email = rs.getString("email");
                String displayName = rs.getString("display_name");
                String avatarUrl = rs.getString("avatar_url");
                long rawUsed = rs.getLong("storage_used");
                ByteSize used;
                if (rs.wasNull() || rawUsed < 0) {
                    used = ByteSize.unknown();
                } else {
                    used = ByteSize.ofBytes(rawUsed);
                }
                long rawLimit = rs.getLong("storage_limit");
                ByteSize limit;
                if (rs.wasNull() || rawLimit < 0) {
                    limit = ByteSize.unknown();
                } else {
                    limit = ByteSize.ofBytes(rawLimit);
                }
                String rawSyncedAt = rs.getString("last_synced_at");
                Instant lastSyncedAt = null;
                if (rawSyncedAt != null) {
                    lastSyncedAt = Instant.parse(rawSyncedAt);
                }
                accounts.add(new AccountProfile(id, email, displayName, avatarUrl, new StorageQuota(used, limit), lastSyncedAt));
            }
            return accounts;
        } catch (SQLException e) {
            throw new DriveException("Failed to load saved accounts", e);
        }
    }

    public void deleteAccount(AccountId accountId) {
        String deleteItemsSql = "DELETE FROM drive_items WHERE account_id = ?";
        String deleteAccountSql = "DELETE FROM accounts WHERE account_id = ?";
        try (Connection connection = databaseManager.getConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement itemsPs = connection.prepareStatement(deleteItemsSql); PreparedStatement accountPs = connection.prepareStatement(deleteAccountSql)) {
                itemsPs.setString(1, accountId.value());
                itemsPs.executeUpdate();
                accountPs.setString(1, accountId.value());
                accountPs.executeUpdate();
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } catch (SQLException e) {
            throw new DriveException("Failed to delete account: " + accountId.value(), e);
        }
    }
}
