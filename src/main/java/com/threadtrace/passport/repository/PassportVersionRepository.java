package com.threadtrace.passport.repository;

import com.threadtrace.passport.domain.PassportVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PassportVersionRepository extends JpaRepository<PassportVersionEntity, UUID> {
    Optional<PassportVersionEntity> findByPassportUidAndCurrentTrue(String passportUid);
    Optional<PassportVersionEntity> findByPassportUidAndVersionNumber(String passportUid, Integer versionNumber);
    List<PassportVersionEntity> findByPassportUidOrderByVersionNumberDesc(String passportUid);
    List<PassportVersionEntity> findByCurrentTrue();
}
