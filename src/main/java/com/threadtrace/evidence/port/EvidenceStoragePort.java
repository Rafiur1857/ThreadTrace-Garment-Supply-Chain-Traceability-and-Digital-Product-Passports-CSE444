package com.threadtrace.evidence.port;

/**
 * Hexagonal Storage Port for FR5: Abstracts whether certificate files are stored
 * on local disk or in an S3-compatible object store (MinIO).
 */
public interface EvidenceStoragePort {

    record StoredFileMetadata(String storageKey, String sha256Hex, long sizeBytes) {}

    StoredFileMetadata storeCertificateFile(String certificateCode, String fileName, byte[] content);

    byte[] readCertificateFile(String storageKey);
}
