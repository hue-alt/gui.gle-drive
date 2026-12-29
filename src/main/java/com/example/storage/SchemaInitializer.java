package com.example.storage;

import com.example.core.exception.DriveException;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

public final class SchemaInitializer {
    private static final String CREATE_ACCOUNTS_TABLE = """
            CREATE TABLE IF NOT EXISTS accounts (
                account_id TEXT PRIMARY KEY,
                email TEXT,
                display_name TEXT,
                avatar_url TEXT,
                storage_used INTEGER,
                storage_limit INTEGER,
                start_page_token TEXT,
                last_synced_at TEXT
            )
            """;

    private static final String drive_items = """
            CREATE TABLE IF NOT EXISTS drive_items (
                account_id TEXT NOT NULL,
                id TEXT NOT NULL,
                name TEXT NOT NULL,
                mime_type TEXT NOT NULL,
                item_type TEXT NOT NULL,
                size_bytes INTEGER,
                modified_time TEXT,
                parent_id TEXT,
                trashed INTEGER NOT NULL,
                starred INTEGER NOT NULL,
                web_view_link TEXT,
                thumbnail_link TEXT,
                md5_checksum TEXT,
                PRIMARY KEY (account_id, id)
            )
            """;

    private static final String parent_index = """
            CREATE INDEX IF NOT EXISTS idx_drive_items_parent
            ON drive_items (account_id, parent_id, trashed)
            """;

    private static final String name_index = """
            CREATE INDEX IF NOT EXISTS idx_drive_items_name
            ON drive_items (account_id, name COLLATE NOCASE)
            """;

    private static final String starred_index = """
            CREATE INDEX IF NOT EXISTS idx_drive_items_starred
            ON drive_items (account_id, starred, trashed)
            """;

    public static void initialize(DatabaseManager databaseManager) {
        try(Connection connection = databaseManager.getConnection(); Statement statement = connection.createStatement()){
            statement.execute(CREATE_ACCOUNTS_TABLE);
            statement.execute(drive_items);
            statement.execute(parent_index);
            statement.execute(name_index);
            statement.execute(starred_index);
        } catch (SQLException e) {
            throw new DriveException("Failed to initialize database schema", e);
        }
    }
}
