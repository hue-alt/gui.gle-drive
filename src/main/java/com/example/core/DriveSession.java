package com.example.core;

import com.example.model.AccountId;
import com.example.model.ItemId;

import java.util.Deque;
import java.util.LinkedList;

public class DriveSession {
    private final AccountId accountId;
    private ItemId currentFolderId = ItemId.root();
    private DriveSection activeSection = DriveSection.MYSECTION;
    private Deque<ItemId> beforeItems = new LinkedList<>();
    private Deque<ItemId> afterItems = new LinkedList<>();
    private String searchQuery = "";

    public DriveSession(AccountId accountId) {
        this.accountId = accountId;
    }

    public void enterFolder(ItemId nextFolder) {
        if (nextFolder.equals(currentFolderId)) {
            return;
        }
        beforeItems.push(currentFolderId);
        currentFolderId = nextFolder;
        afterItems.clear();
    }

    public boolean canGoBack() {
        return !beforeItems.isEmpty();
    }

    public boolean canGoForward() {
        return !afterItems.isEmpty();
    }

    public boolean goBack() {
        if (!canGoBack()) {
            return false;
        }
        afterItems.push(currentFolderId);
        currentFolderId = beforeItems.pop();
        return true;
    }

    public boolean goForward() {
        if (!canGoForward()) {
            return false;
        }
        beforeItems.push(currentFolderId);
        currentFolderId = afterItems.pop();
        return true;
    }

    public void switchSection(DriveSection section) {
        this.activeSection = section;
    }

    public AccountId getAccountId() {
        return accountId;
    }

    public ItemId getCurrentFolderId() {
        return currentFolderId;
    }

    public DriveSection getActiveSection() {
        return activeSection;
    }

    public String getSearchQuery() {
        return searchQuery;
    }

    public void setSearchQuery(String searchQuery) {
        this.searchQuery = searchQuery;
    }
}
