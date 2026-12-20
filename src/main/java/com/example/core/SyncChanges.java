package com.example.core;

import com.example.model.DriveItem;
import com.example.model.ItemId;

import java.util.List;

public record SyncChanges(List<DriveItem> upserted, List<ItemId> removedIds) {

}
