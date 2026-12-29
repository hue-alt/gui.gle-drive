package com.example.core;

public record PageChanges(SyncChanges changes, String nextPageToken, String newStartPageToken) {
}
