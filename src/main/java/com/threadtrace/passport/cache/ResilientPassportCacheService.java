package com.threadtrace.passport.cache;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.threadtrace.common.config.ThreadTraceProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;

/**
 * Requirement QA4 (Passport delivery): Serves the public passport page in < 2 seconds
 * and continues serving from cache (Redis + in-memory Caffeine fallback) even when
 * the PostgreSQL database is completely down.
 */
@Service
public class ResilientPassportCacheService {

    private static final Logger log = LoggerFactory.getLogger(ResilientPassportCacheService.class);
    private static final String REDIS_KEY_PREFIX = "threadtrace:passport:public:";

    public record CachedPublicPassport(String publicJson, String etagHash, int versionNumber) {}

    private final StringRedisTemplate redisTemplate;
    private final Duration ttl;
    private final Cache<String, CachedPublicPassport> localFallbackCache;

    public ResilientPassportCacheService(
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            ThreadTraceProperties properties
    ) {
        this.redisTemplate = redisTemplate;
        this.ttl = Duration.ofSeconds(properties.passport().cacheTtlSeconds());
        this.localFallbackCache = Caffeine.newBuilder()
                .maximumSize(10_000)
                .expireAfterWrite(this.ttl)
                .build();
    }

    public void putPublicPassport(String passportUid, CachedPublicPassport cached) {
        localFallbackCache.put(passportUid, cached);
        if (redisTemplate != null) {
            try {
                String serialized = cached.versionNumber() + "|" + cached.etagHash() + "|" + cached.publicJson();
                redisTemplate.opsForValue().set(REDIS_KEY_PREFIX + passportUid, serialized, ttl);
            } catch (Exception e) {
                log.debug("Redis unavailable during cache write; relying on Caffeine in-memory cache: {}", e.getMessage());
            }
        }
    }

    public Optional<CachedPublicPassport> getPublicPassport(String passportUid) {
        if (redisTemplate != null) {
            try {
                String raw = redisTemplate.opsForValue().get(REDIS_KEY_PREFIX + passportUid);
                if (raw != null) {
                    int firstSep = raw.indexOf('|');
                    int secondSep = raw.indexOf('|', firstSep + 1);
                    if (firstSep > 0 && secondSep > firstSep) {
                        int version = Integer.parseInt(raw.substring(0, firstSep));
                        String etag = raw.substring(firstSep + 1, secondSep);
                        String json = raw.substring(secondSep + 1);
                        CachedPublicPassport parsed = new CachedPublicPassport(json, etag, version);
                        localFallbackCache.put(passportUid, parsed);
                        return Optional.of(parsed);
                    }
                }
            } catch (Exception e) {
                log.debug("Redis unavailable during cache read; falling back to local cache: {}", e.getMessage());
            }
        }
        return Optional.ofNullable(localFallbackCache.getIfPresent(passportUid));
    }
}
