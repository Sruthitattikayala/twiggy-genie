package com.twiggy.genie.mcp;

import com.twiggy.genie.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Extracts the authenticated user's UUID strictly from the validated JWT in Spring SecurityContext.
 */
@Component
public class McpSecurityContext {

    public UUID currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth instanceof JwtAuthenticationToken jwtAuth) {
            return parseSubject(jwtAuth.getToken());
        }
        if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
            return parseSubject(jwt);
        }
        throw new ApiException(HttpStatus.UNAUTHORIZED, "Authenticated JWT is required for MCP tool execution");
    }

    private UUID parseSubject(Jwt jwt) {
        String sub = jwt.getSubject();
        if (sub == null || sub.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "JWT subject claim is missing");
        }
        try {
            return UUID.fromString(sub.trim());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "JWT subject is not a valid user UUID");
        }
    }
}
