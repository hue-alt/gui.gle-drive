package com.example.core.exception;

import com.example.model.ItemId;

public class DriveItemNotFoundException extends DriveException {
    private final ItemId itemId;

    public DriveItemNotFoundException(ItemId itemId) {
        super("Nie znaleziono elementu o ID: " + itemId.value());
        this.itemId = itemId;
    }

    public ItemId itemId() {
        return itemId;
    }
}
