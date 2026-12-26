package com.twiggy.genie.auth;

import java.util.UUID;

public record UserSummary(
        UUID id,
        String fullName,
        String email,
        String role
) {}
