package com.example.core;

import com.example.model.AccountId;
import com.example.model.ItemId;

public record DriveQuery(AccountId accountId, ItemId parentId, String searchText,
                         boolean includeTrashed, boolean starredOnly, SortOptions sortField, SortDirection sortDirection) {

}
