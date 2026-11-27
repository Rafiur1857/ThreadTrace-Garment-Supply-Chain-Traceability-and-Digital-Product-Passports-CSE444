package com.threadtrace.common.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Validated
@ConfigurationProperties(prefix = "threadtrace")
public record ThreadTraceProperties(
        @NotNull @Valid MassBalanceConfig massBalance,
        @NotNull @Valid FootprintConfig footprint,
        @NotNull @Valid EvidenceConfig evidence,
        @NotNull @Valid PassportConfig passport
) {

    public enum ViolationPolicy {
        BLOCK,
        FLAG_QUARANTINE
    }

    public record MassBalanceConfig(
            @NotNull ViolationPolicy violationPolicy,
            @NotEmpty Map<String, @DecimalMin("0.0") @DecimalMax("0.50") BigDecimal> maxLossRatioByStep
    ) {
        public BigDecimal getAllowedLossRatio(String processStep) {
            return maxLossRatioByStep.getOrDefault(processStep.toUpperCase(), new BigDecimal("0.05"));
        }
    }

    public record FootprintConfig(
            @NotBlank String defaultAllocationStrategy,
            @NotNull @DecimalMin("0.0") BigDecimal co2eKgPerKwh,
            @NotNull @DecimalMin("0.0") BigDecimal co2eKgPerLiterWater,
            @NotEmpty Map<String, ProcessStepFactor> processStepFactors
    ) {
        public BigDecimal getBaseCo2ePerKg(String processStep) {
            ProcessStepFactor factor = processStepFactors.get(processStep.toUpperCase());
            return factor != null ? factor.baseCo2ePerKg() : new BigDecimal("0.10");
        }
    }

    public record ProcessStepFactor(
            @NotNull @DecimalMin("0.0") BigDecimal baseCo2ePerKg
    ) {
    }

    public record EvidenceConfig(
            @NotBlank String storageMode,
            @NotBlank String localDirectory,
            @Min(1) int expiryWarningDays,
            @NotEmpty List<String> supportedCertificateTypes
    ) {
    }

    public record PassportConfig(
            @NotBlank String publicBaseUrl,
            @Min(60) long cacheTtlSeconds,
            @NotBlank String defaultCareInstructions,
            @NotBlank String defaultEndOfLifeGuidance
    ) {
    }
}
