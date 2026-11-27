package com.threadtrace.integrity.api;

import com.threadtrace.integrity.api.HashChainService.LotHashVerificationReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/integrity")
@Tag(name = "FR10: Cryptographic Hash-Chain Integrity")
public class IntegrityVerificationController {

    private final HashChainService hashChainService;

    public IntegrityVerificationController(HashChainService hashChainService) {
        this.hashChainService = hashChainService;
    }

    @GetMapping("/lots/{lotId}/verify")
    @Operation(summary = "Verify that the immutable SHA-256 event hash chain of a lot has not been altered (FR10)")
    public LotHashVerificationReport verifyLotIntegrity(@PathVariable UUID lotId) {
        return hashChainService.verifyLotChain(lotId);
    }
}
