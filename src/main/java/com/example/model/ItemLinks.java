package com.example.model;

public record ItemLinks(String webViewLink, String webContentLink) {
    public ItemLinks {
        webViewLink = normalize(webViewLink);
        webContentLink = normalize(webContentLink);
    }

    public boolean hasWebViewLink() {
        return webViewLink != null;
    }

    public boolean hasWebContentLink() {
        return webContentLink != null;
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
