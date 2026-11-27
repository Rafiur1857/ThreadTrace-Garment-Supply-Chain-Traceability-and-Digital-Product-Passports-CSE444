package com.threadtrace.audience.domain;

public record CallerAudienceContext(
        AudienceRole role,
        String brandTenantId
) {
    public static CallerAudienceContext publicConsumer() {
        return new CallerAudienceContext(AudienceRole.PUBLIC, null);
    }
}
