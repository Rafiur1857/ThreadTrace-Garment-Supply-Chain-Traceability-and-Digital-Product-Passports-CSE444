package com.threadtrace.audience.proxy;

import com.threadtrace.audience.domain.CallerAudienceContext;
import com.threadtrace.passport.builder.DigitalProductPassportSnapshot;

import java.util.List;

/**
 * GoF Design Pattern #6: Proxy Pattern — Subject Interface (Serves FR8, QA3).
 */
public interface PassportViewService {

     record PassportEnvelope(
            DigitalProductPassportSnapshot passport,
            String rawJson,
            String etagHash,
            int versionNumber
    ) {}

    PassportEnvelope getCurrentPassport(String passportUid, CallerAudienceContext caller);

    PassportEnvelope getPassportVersion(String passportUid, int versionNumber, CallerAudienceContext caller);

    List<Integer> listVersionNumbers(String passportUid, CallerAudienceContext caller);
}
