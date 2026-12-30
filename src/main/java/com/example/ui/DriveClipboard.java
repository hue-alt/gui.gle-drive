package com.example.ui;

import com.example.model.ItemId;

//In-memory clipboard for cut (move) and copy operations inside the Drive UI.

public final class DriveClipboard {
    public enum Mode {
        CUT,
        COPY
    }

    public record Entry(ItemId itemId, Mode mode) {
    }

    private Entry entry;

    public void cut(ItemId itemId) {
        entry = itemId != null ? new Entry(itemId, Mode.CUT) : null;
    }

    public void copy(ItemId itemId) {
        entry = itemId != null ? new Entry(itemId, Mode.COPY) : null;
    }

    public Entry getEntry() {
        return entry;
    }

    public boolean isEmpty() {
        return entry == null;
    }

    public ItemId getCutItemId() {
        return entry != null && entry.mode() == Mode.CUT ? entry.itemId() : null;
    }

    public boolean contains(ItemId itemId) {
        return entry != null && entry.itemId().equals(itemId);
    }

    public boolean isCut(ItemId itemId) {
        return entry != null && entry.mode() == Mode.CUT && entry.itemId().equals(itemId);
    }

    public Mode clear() {
        Mode previousMode = entry != null ? entry.mode() : null;
        entry = null;
        return previousMode;
    }
}
