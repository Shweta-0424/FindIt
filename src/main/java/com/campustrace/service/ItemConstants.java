package com.campustrace.service;

import java.util.Set;

public final class ItemConstants {

    public static final Set<String> CATEGORIES = Set.of(
            "Electronics",
            "Documents",
            "Clothing",
            "Accessories",
            "Books & Stationery",
            "Keys",
            "Bags",
            "Sports Equipment",
            "Other"
    );

    public static final Set<String> LOST_STATUSES = Set.of("active", "matched", "returned");
    public static final Set<String> FOUND_STATUSES = Set.of("available", "claimed", "returned");

    private ItemConstants() {
    }
}
