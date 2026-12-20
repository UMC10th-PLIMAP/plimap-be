package com.example.plimap.domain.place.enums;

public enum HotPlaceSort {
    POPULAR,
    LATEST;

    public static HotPlaceSort fromQuery(String value) {
        if (value == null) {
            return POPULAR;
        }
        return switch (value) {
            case "popular" -> POPULAR;
            case "latest" -> LATEST;
            default -> throw new IllegalArgumentException("Unsupported hot place sort: " + value);
        };
    }
}
