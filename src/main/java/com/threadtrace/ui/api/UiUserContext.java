package com.threadtrace.ui.api;

import com.threadtrace.audience.domain.AudienceRole;
import com.threadtrace.audience.domain.CallerAudienceContext;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Resolved UI user context for Thymeleaf templates and UI endpoints (resides in com.threadtrace.ui.api).
 */
public record UiUserContext(
        String username,
        String displayName,
        String role,
        String brandTenantId,
        boolean authenticated
) {
    public boolean isAdmin() { return "ADMIN".equals(role); }
    public boolean isAuditor() { return "AUDITOR".equals(role); }
    public boolean isBrand() { return "BRAND".equals(role); }
    public boolean isPrivileged() { return isAdmin() || isAuditor(); }

    public CallerAudienceContext toAudienceContext() {
        if (isAuditor() || isAdmin()) {
            return new CallerAudienceContext(AudienceRole.AUDITOR, null);
        }
        if (isBrand()) {
            return new CallerAudienceContext(AudienceRole.BRAND, brandTenantId);
        }
        return CallerAudienceContext.publicConsumer();
    }

    public static UiUserContext current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return new UiUserContext("guest", "Guest Viewer", "PUBLIC", null, false);
        }
        String username = auth.getName();
        String role = auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .findFirst()
                .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                .orElse("PUBLIC");

        return switch (username.toLowerCase()) {
            case "admin" -> new UiUserContext(username, "System Administrator", "ADMIN", null, true);
            case "eu-auditor" -> new UiUserContext(username, "EU Compliance Auditor", "AUDITOR", null, true);
            case "nordic-brand" -> new UiUserContext(username, "Nordic Brand Manager", "BRAND", "NORDIC-BRAND", true);
            case "alpine-brand" -> new UiUserContext(username, "Alpine Brand Manager", "BRAND", "ALPINE-BRAND", true);
            default -> new UiUserContext(username, username, role, null, true);
        };
    }
}
