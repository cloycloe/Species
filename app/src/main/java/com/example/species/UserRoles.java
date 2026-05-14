package com.example.species;

public final class UserRoles {
    public static final String USER = "user";
    public static final String ADMIN = "admin";
    public static final String SUPER_ADMIN = "super_admin";

    private UserRoles() {
    }

    public static String normalize(String role) {
        if (role == null) {
            return USER;
        }
        String trimmed = role.trim().toLowerCase();
        if (ADMIN.equals(trimmed) || SUPER_ADMIN.equals(trimmed)) {
            return trimmed;
        }
        return USER;
    }

    public static boolean canManageSpecies(String role) {
        String normalized = normalize(role);
        return ADMIN.equals(normalized) || SUPER_ADMIN.equals(normalized);
    }
}
