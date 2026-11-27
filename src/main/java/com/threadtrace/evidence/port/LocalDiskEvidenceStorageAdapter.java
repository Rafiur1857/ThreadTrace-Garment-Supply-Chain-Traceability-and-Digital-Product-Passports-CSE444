package com.threadtrace.evidence.port;

import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.integrity.api.HashChainService;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HexFormat;
import java.security.MessageDigest;

@Component
public class LocalDiskEvidenceStorageAdapter implements EvidenceStoragePort {

    private final Path baseDir;

    public LocalDiskEvidenceStorageAdapter(ThreadTraceProperties properties) {
        this.baseDir = Paths.get(properties.evidence().localDirectory()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.baseDir);
        } catch (IOException e) {
            throw new IllegalStateException("Could not initialize evidence storage directory: " + this.baseDir, e);
        }
    }

    @Override
    public StoredFileMetadata storeCertificateFile(String certificateCode, String fileName, byte[] content) {
        try {
            String safeName = certificateCode.replaceAll("[^a-zA-Z0-9_-]", "_") + "_"
                    + fileName.replaceAll("[^a-zA-Z0-9._-]", "_");
            Path target = baseDir.resolve(safeName);
            Files.write(target, content);
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String sha256 = HexFormat.of().formatHex(md.digest(content));
            return new StoredFileMetadata(safeName, sha256, content.length);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to store evidence file on disk", e);
        }
    }

    @Override
    public byte[] readCertificateFile(String storageKey) {
        try {
            Path target = baseDir.resolve(storageKey).normalize();
            if (!target.startsWith(baseDir)) {
                throw new IllegalArgumentException("Invalid storage key path traversal attempt");
            }
            return Files.readAllBytes(target);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read evidence file: " + storageKey, e);
        }
    }
}
