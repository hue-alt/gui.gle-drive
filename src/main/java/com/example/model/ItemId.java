package com.example.model;

public record ItemId(String value) {
    public ItemId {
        if(value == null || value.isBlank()) {
            throw new IllegalArgumentException();
        }
    }

    public static ItemId root(){
        return new ItemId("root");
    }
}
