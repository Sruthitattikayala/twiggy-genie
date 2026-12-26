package com.twiggy.genie.auth;

public record AuthResponse(
        String token,
        String tokenType,
        long expiresInSeconds,
        UserSummary user
) {}
