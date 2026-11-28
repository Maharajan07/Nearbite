package com.nearbite.auth;

import com.nearbite.user.UserRole;
import java.util.UUID;

public record AuthenticatedUser(
        UUID userId,
        String phone,
        UserRole role,
        String name,
        String language
) {
}
