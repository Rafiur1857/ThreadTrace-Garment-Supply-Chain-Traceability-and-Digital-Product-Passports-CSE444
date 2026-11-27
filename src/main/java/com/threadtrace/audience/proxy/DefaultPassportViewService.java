package com.threadtrace.audience.proxy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.threadtrace.audience.domain.AudienceRole;
import com.threadtrace.audience.domain.CallerAudienceContext;
import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot;
import com.threadtrace.passport.cache.ResilientPassportCacheService;
import com.threadtrace.passport.cache.ResilientPassportCacheService.CachedPublicPassport;
import com.threadtrace.passport.domain.PassportVersionEntity;
import com.threadtrace.passport.repository.PassportVersionRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

/**
 * GoF Design Pattern #6: Proxy Pattern — RealSubject.
 * Loads versioned passports from cache (for PUBLIC requests, even if DB is offline) or PostgreSQL.
 */
@Service
public class DefaultPassportViewService implements PassportViewService {

    private final PassportVersionRepository passportVersionRepository;
    private final ResilientPassportCacheService cacheService;
    private final ObjectMapper objectMapper;

    public DefaultPassportViewService(
            PassportVersionRepository passportVersionRepository,
            ResilientPassportCacheService cacheService,
            ObjectMapper objectMapper
    ) {
        this.passportVersionRepository = passportVersionRepository;
        this.cacheService = cacheService;
        this.objectMapper = objectMapper;
    }

    @Override
    public PassportEnvelope getCurrentPassport(String passportUid, CallerAudienceContext caller) {
        if (caller.role() == AudienceRole.PUBLIC) {
            Optional<CachedPublicPassport> cached = cacheService.getPublicPassport(passportUid);
            if (cached.isPresent()) {
                CachedPublicPassport c = cached.get();
                return new PassportEnvelope(
                        deserialize(c.publicJson()),
                        c.publicJson(),
                        c.etagHash(),
                        c.versionNumber()
                );
            }
        }

        PassportVersionEntity entity = passportVersionRepository.findByPassportUidAndCurrentTrue(passportUid)
                .orElseThrow(() -> new ResourceNotFoundException("Passport not found: " + passportUid));

        cacheService.putPublicPassport(
                passportUid,
                new CachedPublicPassport(entity.getPublicJson(), entity.getEtagHash(), entity.getVersionNumber())
        );

        return selectPayloadForRole(entity, caller.role());
    }

    @Override
    public PassportEnvelope getPassportVersion(String passportUid, int versionNumber, CallerAudienceContext caller) {
        PassportVersionEntity entity = passportVersionRepository
                .findByPassportUidAndVersionNumber(passportUid, versionNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Passport " + passportUid + " version " + versionNumber + " not found."));
        return selectPayloadForRole(entity, caller.role());
    }

    @Override
    public List<Integer> listVersionNumbers(String passportUid, CallerAudienceContext caller) {
        return passportVersionRepository.findByPassportUidOrderByVersionNumberDesc(passportUid)
                .stream()
                .map(PassportVersionEntity::getVersionNumber)
                .toList();
    }

    private PassportEnvelope selectPayloadForRole(PassportVersionEntity entity, AudienceRole role) {
        String selectedJson = switch (role) {
            case PUBLIC -> entity.getPublicJson();
            case BRAND -> entity.getBrandJson();
            case AUDITOR -> entity.getAuditorJson();
        };
        return new PassportEnvelope(
                deserialize(selectedJson),
                selectedJson,
                entity.getEtagHash(),
                entity.getVersionNumber()
        );
    }

    private DigitalProductPassportSnapshot deserialize(String json) {
        try {
            return objectMapper.readValue(json, DigitalProductPassportSnapshot.class);
        } catch (Exception e) {
            throw new IllegalStateException("Could not parse stored passport JSON", e);
        }
    }
}
