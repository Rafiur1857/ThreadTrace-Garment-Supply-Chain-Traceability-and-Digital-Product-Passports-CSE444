package com.threadtrace.lineage.api;

import com.threadtrace.common.config.ThreadTraceProperties;
import com.threadtrace.common.config.ThreadTraceProperties.ViolationPolicy;
import com.threadtrace.common.error.DomainRuleViolationException;
import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.integrity.api.HashChainService;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotEventEntity;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotLineageEdgeEntity;
import com.threadtrace.lineage.domain.LotStatus;
import com.threadtrace.lineage.domain.UnitOfMeasure;
import com.threadtrace.lineage.repository.LotEventRepository;
import com.threadtrace.lineage.repository.LotLineageEdgeRepository;
import com.threadtrace.lineage.repository.LotRepository;
import com.threadtrace.lineage.state.LotLifecycleState;
import com.threadtrace.lineage.state.LotStateRegistry;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Requirement FR2, FR4 & FR10: Records immutable lot events (receive, cut, sew, wash/dye,
 * finish, pack, ship, correction), supports lot splits (1->N) and merges (N->1),
 * validates process loss (mass balance), transitions lot state via the State pattern,
 * and chains events via SHA-256 hashes.
 */
@Service
public class LotEventCommandService {

    private final LotRepository lotRepository;
    private final LotEventRepository lotEventRepository;
    private final LotLineageEdgeRepository lineageEdgeRepository;
    private final LotStateRegistry lotStateRegistry;
    private final HashChainService hashChainService;
    private final ThreadTraceProperties properties;

    public LotEventCommandService(
            LotRepository lotRepository,
            LotEventRepository lotEventRepository,
            LotLineageEdgeRepository lineageEdgeRepository,
            LotStateRegistry lotStateRegistry,
            HashChainService hashChainService,
            ThreadTraceProperties properties
    ) {
        this.lotRepository = lotRepository;
        this.lotEventRepository = lotEventRepository;
        this.lineageEdgeRepository = lineageEdgeRepository;
        this.lotStateRegistry = lotStateRegistry;
        this.hashChainService = hashChainService;
        this.properties = properties;
    }

    public record ReceiveLotCommand(
            @NotBlank String lotNumber,
            @NotBlank String styleCode,
            @NotBlank String brandTenantId,
            @NotNull UUID facilityId,
            @NotBlank String materialDescription,
            @NotBlank String fiberComposition,
            @NotNull @DecimalMin("0.0001") BigDecimal quantity,
            @NotNull UnitOfMeasure unitOfMeasure,
            @NotNull @DecimalMin("0.0001") BigDecimal equivalentMassKg,
            @NotNull @Min(0) Integer pieceCount,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal claimedOrganicPct,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal claimedRecycledPct,
            @NotNull @DecimalMin("0.0") BigDecimal waterLiters,
            @NotNull @DecimalMin("0.0") BigDecimal energyKwh,
            String notes
    ) {}

    public record RecordLotStepCommand(
            @NotNull UUID lotId,
            @NotNull LotEventType eventType,
            @NotBlank String processStep,
            @NotNull UUID facilityId,
            UUID productionLineId,
            @NotNull @DecimalMin("0.0001") BigDecimal inputQuantity,
            @NotNull @DecimalMin("0.0001") BigDecimal outputQuantity,
            @NotNull UnitOfMeasure unitOfMeasure,
            @NotNull @DecimalMin("0.0001") BigDecimal inputMassKg,
            @NotNull @DecimalMin("0.0001") BigDecimal outputMassKg,
            @NotNull @Min(0) Integer outputPieces,
            @NotNull @DecimalMin("0.0") BigDecimal waterLiters,
            @NotNull @DecimalMin("0.0") BigDecimal energyKwh,
            String notes
    ) {}

    public record SplitChildSpec(
            @NotBlank String childLotNumber,
            @NotNull @DecimalMin("0.0001") BigDecimal outputQuantity,
            @NotNull UnitOfMeasure unitOfMeasure,
            @NotNull @DecimalMin("0.0001") BigDecimal outputMassKg,
            @NotNull @Min(0) Integer outputPieces
    ) {}

    public record SplitLotCommand(
            @NotNull UUID parentLotId,
            @NotNull LotEventType eventType,
            @NotBlank String processStep,
            @NotNull UUID facilityId,
            UUID productionLineId,
            @NotNull @DecimalMin("0.0") BigDecimal waterLiters,
            @NotNull @DecimalMin("0.0") BigDecimal energyKwh,
            @NotEmpty List<@Valid SplitChildSpec> children,
            String notes
    ) {}

    public record MergeParentContribution(
            @NotNull UUID parentLotId,
            @NotNull @DecimalMin("0.0001") BigDecimal contributedMassKg,
            @NotNull @Min(0) Integer contributedPieces
    ) {}

    public record MergeLotsCommand(
            @NotBlank String mergedLotNumber,
            @NotBlank String styleCode,
            @NotBlank String brandTenantId,
            @NotNull LotEventType eventType,
            @NotBlank String processStep,
            @NotNull UUID facilityId,
            UUID productionLineId,
            @NotBlank String materialDescription,
            @NotBlank String fiberComposition,
            @NotEmpty List<@Valid MergeParentContribution> parentContributions,
            @NotNull @DecimalMin("0.0001") BigDecimal outputQuantity,
            @NotNull UnitOfMeasure unitOfMeasure,
            @NotNull @DecimalMin("0.0001") BigDecimal outputMassKg,
            @NotNull @Min(0) Integer outputPieces,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal claimedOrganicPct,
            @NotNull @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal claimedRecycledPct,
            @NotNull @DecimalMin("0.0") BigDecimal waterLiters,
            @NotNull @DecimalMin("0.0") BigDecimal energyKwh,
            String notes
    ) {}

    @Transactional
    public LotEntity receiveLot(ReceiveLotCommand cmd) {
        lotRepository.findByLotNumber(cmd.lotNumber()).ifPresent(existing -> {
            throw new DomainRuleViolationException(
                    "DUPLICATE_LOT_NUMBER",
                    "Lot '" + cmd.lotNumber() + "' already exists.");
        });

        UUID lotId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        String eventHash = hashChainService.computeEventHash(
                HashChainService.GENESIS_HASH,
                lotId,
                1,
                LotEventType.RECEIVE,
                "RECEIVE",
                cmd.quantity(),
                cmd.quantity(),
                cmd.unitOfMeasure(),
                now
        );

        LotEntity lot = new LotEntity(
                lotId,
                cmd.lotNumber(),
                cmd.styleCode(),
                cmd.brandTenantId(),
                cmd.facilityId(),
                cmd.materialDescription(),
                cmd.fiberComposition(),
                LotStatus.RECEIVED,
                cmd.quantity(),
                cmd.unitOfMeasure(),
                cmd.equivalentMassKg(),
                cmd.pieceCount(),
                cmd.claimedOrganicPct(),
                cmd.claimedRecycledPct(),
                cmd.claimedOrganicPct(),
                cmd.claimedRecycledPct(),
                false,
                null,
                eventHash
        );
        lotRepository.save(lot);

        LotEventEntity receiveEvent = new LotEventEntity(
                UUID.randomUUID(),
                lotId,
                1,
                LotEventType.RECEIVE,
                "RECEIVE",
                cmd.facilityId(),
                null,
                cmd.quantity(),
                cmd.quantity(),
                cmd.unitOfMeasure(),
                cmd.equivalentMassKg(),
                cmd.equivalentMassKg(),
                cmd.pieceCount(),
                cmd.waterLiters(),
                cmd.energyKwh(),
                cmd.notes(),
                HashChainService.GENESIS_HASH,
                eventHash,
                now
        );
        lotEventRepository.save(receiveEvent);
        return lot;
    }

    @Transactional
    public LotEventEntity recordStepEvent(RecordLotStepCommand cmd) {
        LotEntity lot = lotRepository.findById(cmd.lotId())
                .orElseThrow(() -> new ResourceNotFoundException("Lot not found: " + cmd.lotId()));

        MassBalanceCheckResult check = evaluateMassBalance(
                cmd.processStep(), cmd.inputMassKg(), cmd.outputMassKg());

        if (check.violated() && properties.massBalance().violationPolicy() == ViolationPolicy.BLOCK
                && cmd.eventType() != LotEventType.CORRECTION) {
            throw new DomainRuleViolationException("MASS_BALANCE_VIOLATION", check.reason());
        }

        LotLifecycleState currentState = lotStateRegistry.getState(lot.getLifecycleStatus());
        LotStatus nextStatus = currentState.validateAndTransition(cmd.eventType(), check.violated());

        int nextSeq = lotEventRepository.countByLotId(lot.getId()) + 1;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        String newHash = hashChainService.computeEventHash(
                lot.getLatestEventHash(),
                lot.getId(),
                nextSeq,
                cmd.eventType(),
                cmd.processStep(),
                cmd.inputQuantity(),
                cmd.outputQuantity(),
                cmd.unitOfMeasure(),
                now
        );

        LotEventEntity event = new LotEventEntity(
                UUID.randomUUID(),
                lot.getId(),
                nextSeq,
                cmd.eventType(),
                cmd.processStep().toUpperCase(),
                cmd.facilityId(),
                cmd.productionLineId(),
                cmd.inputQuantity(),
                cmd.outputQuantity(),
                cmd.unitOfMeasure(),
                cmd.inputMassKg(),
                cmd.outputMassKg(),
                cmd.outputPieces(),
                cmd.waterLiters(),
                cmd.energyKwh(),
                cmd.notes(),
                lot.getLatestEventHash(),
                newHash,
                now
        );
        lotEventRepository.save(event);

        lot.applyEventUpdate(
                nextStatus,
                cmd.outputQuantity(),
                cmd.unitOfMeasure(),
                cmd.outputMassKg(),
                cmd.outputPieces(),
                lot.getVerifiedOrganicPct(),
                lot.getVerifiedRecycledPct(),
                check.violated(),
                check.reason(),
                newHash
        );
        lotRepository.save(lot);
        return event;
    }

    @Transactional
    public List<LotEntity> splitLot(SplitLotCommand cmd) {
        LotEntity parent = lotRepository.findById(cmd.parentLotId())
                .orElseThrow(() -> new ResourceNotFoundException("Parent lot not found: " + cmd.parentLotId()));

        BigDecimal totalChildMass = cmd.children().stream()
                .map(SplitChildSpec::outputMassKg)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int totalChildPieces = cmd.children().stream()
                .mapToInt(SplitChildSpec::outputPieces)
                .sum();

        MassBalanceCheckResult check = evaluateMassBalance(
                cmd.processStep(), parent.getEquivalentMassKg(), totalChildMass);

        if (check.violated() && properties.massBalance().violationPolicy() == ViolationPolicy.BLOCK) {
            throw new DomainRuleViolationException("MASS_BALANCE_SPLIT_VIOLATION", check.reason());
        }

        LotLifecycleState parentState = lotStateRegistry.getState(parent.getLifecycleStatus());
        LotStatus nextParentStatus = parentState.validateAndTransition(cmd.eventType(), check.violated());

        int parentSeq = lotEventRepository.countByLotId(parent.getId()) + 1;
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        String parentEventHash = hashChainService.computeEventHash(
                parent.getLatestEventHash(),
                parent.getId(),
                parentSeq,
                cmd.eventType(),
                cmd.processStep(),
                parent.getEquivalentMassKg(),
                totalChildMass,
                UnitOfMeasure.KG,
                now
        );

        LotEventEntity splitEvent = new LotEventEntity(
                UUID.randomUUID(),
                parent.getId(),
                parentSeq,
                cmd.eventType(),
                cmd.processStep().toUpperCase(),
                cmd.facilityId(),
                cmd.productionLineId(),
                parent.getEquivalentMassKg(),
                totalChildMass,
                UnitOfMeasure.KG,
                parent.getEquivalentMassKg(),
                totalChildMass,
                totalChildPieces,
                cmd.waterLiters(),
                cmd.energyKwh(),
                cmd.notes(),
                parent.getLatestEventHash(),
                parentEventHash,
                now
        );
        lotEventRepository.save(splitEvent);

        parent.applyEventUpdate(
                nextParentStatus,
                BigDecimal.ZERO,
                parent.getUnitOfMeasure(),
                totalChildMass,
                totalChildPieces,
                parent.getVerifiedOrganicPct(),
                parent.getVerifiedRecycledPct(),
                check.violated(),
                check.reason(),
                parentEventHash
        );
        lotRepository.save(parent);

        List<LotEntity> createdChildren = new ArrayList<>(cmd.children().size());
        for (SplitChildSpec childSpec : cmd.children()) {
            UUID childId = UUID.randomUUID();
            BigDecimal massShare = totalChildMass.compareTo(BigDecimal.ZERO) > 0
                    ? childSpec.outputMassKg().divide(totalChildMass, 6, RoundingMode.HALF_UP)
                    : BigDecimal.ZERO;

            String childGenesisHash = hashChainService.computeEventHash(
                    HashChainService.GENESIS_HASH,
                    childId,
                    1,
                    cmd.eventType(),
                    cmd.processStep(),
                    childSpec.outputQuantity(),
                    childSpec.outputQuantity(),
                    childSpec.unitOfMeasure(),
                    now
            );

            LotEntity childLot = new LotEntity(
                    childId,
                    childSpec.childLotNumber(),
                    parent.getStyleCode(),
                    parent.getBrandTenantId(),
                    cmd.facilityId(),
                    parent.getMaterialDescription(),
                    parent.getFiberComposition(),
                    nextParentStatus,
                    childSpec.outputQuantity(),
                    childSpec.unitOfMeasure(),
                    childSpec.outputMassKg(),
                    childSpec.outputPieces(),
                    parent.getClaimedOrganicPct(),
                    parent.getClaimedRecycledPct(),
                    parent.getVerifiedOrganicPct(),
                    parent.getVerifiedRecycledPct(),
                    check.violated(),
                    check.reason(),
                    childGenesisHash
            );
            lotRepository.save(childLot);

            LotEventEntity childEvent = new LotEventEntity(
                    UUID.randomUUID(),
                    childId,
                    1,
                    cmd.eventType(),
                    cmd.processStep().toUpperCase(),
                    cmd.facilityId(),
                    cmd.productionLineId(),
                    childSpec.outputQuantity(),
                    childSpec.outputQuantity(),
                    childSpec.unitOfMeasure(),
                    childSpec.outputMassKg(),
                    childSpec.outputMassKg(),
                    childSpec.outputPieces(),
                    cmd.waterLiters().multiply(massShare).setScale(4, RoundingMode.HALF_UP),
                    cmd.energyKwh().multiply(massShare).setScale(4, RoundingMode.HALF_UP),
                    "Split from parent lot " + parent.getLotNumber(),
                    HashChainService.GENESIS_HASH,
                    childGenesisHash,
                    now
            );
            lotEventRepository.save(childEvent);

            LotLineageEdgeEntity edge = new LotLineageEdgeEntity(
                    UUID.randomUUID(),
                    parent.getId(),
                    childId,
                    splitEvent.getId(),
                    cmd.processStep().toUpperCase(),
                    childSpec.outputMassKg(),
                    childSpec.outputPieces()
            );
            lineageEdgeRepository.save(edge);
            createdChildren.add(childLot);
        }

        return createdChildren;
    }

    @Transactional
    public LotEntity mergeLots(MergeLotsCommand cmd) {
        BigDecimal totalInputMass = BigDecimal.ZERO;
        BigDecimal weightedOrganicMass = BigDecimal.ZERO;
        BigDecimal weightedRecycledMass = BigDecimal.ZERO;

        List<LotEntity> parentLots = new ArrayList<>(cmd.parentContributions().size());
        for (MergeParentContribution contrib : cmd.parentContributions()) {
            LotEntity parent = lotRepository.findById(contrib.parentLotId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent lot not found: " + contrib.parentLotId()));
            if (parent.getLifecycleStatus() == LotStatus.QUARANTINED) {
                throw new DomainRuleViolationException(
                        "MERGE_PARENT_QUARANTINED",
                        "Cannot merge quarantined lot: " + parent.getLotNumber());
            }
            parentLots.add(parent);
            totalInputMass = totalInputMass.add(contrib.contributedMassKg());
            weightedOrganicMass = weightedOrganicMass.add(
                    contrib.contributedMassKg().multiply(parent.getVerifiedOrganicPct()));
            weightedRecycledMass = weightedRecycledMass.add(
                    contrib.contributedMassKg().multiply(parent.getVerifiedRecycledPct()));
        }

        BigDecimal maxCertifiedOrganicPct = totalInputMass.compareTo(BigDecimal.ZERO) > 0
                ? weightedOrganicMass.divide(totalInputMass, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        BigDecimal maxCertifiedRecycledPct = totalInputMass.compareTo(BigDecimal.ZERO) > 0
                ? weightedRecycledMass.divide(totalInputMass, 2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        MassBalanceCheckResult massCheck = evaluateMassBalance(
                cmd.processStep(), totalInputMass, cmd.outputMassKg());

        boolean overClaimedOrganic = cmd.claimedOrganicPct().compareTo(maxCertifiedOrganicPct) > 0;
        boolean overClaimedRecycled = cmd.claimedRecycledPct().compareTo(maxCertifiedRecycledPct) > 0;
        boolean flagged = massCheck.violated() || overClaimedOrganic || overClaimedRecycled;

        StringBuilder reasonBuilder = new StringBuilder();
        if (massCheck.violated()) {
            reasonBuilder.append(massCheck.reason()).append(" ");
        }
        if (overClaimedOrganic) {
            reasonBuilder.append(String.format(
                    "Over-claimed organic content: claimed %.2f%% exceeds certified lineage input %.2f%%. ",
                    cmd.claimedOrganicPct(), maxCertifiedOrganicPct));
        }
        if (overClaimedRecycled) {
            reasonBuilder.append(String.format(
                    "Over-claimed recycled content: claimed %.2f%% exceeds certified lineage input %.2f%%.",
                    cmd.claimedRecycledPct(), maxCertifiedRecycledPct));
        }
        String flagReason = flagged ? reasonBuilder.toString().trim() : null;

        if (flagged && properties.massBalance().violationPolicy() == ViolationPolicy.BLOCK) {
            throw new DomainRuleViolationException("MERGE_COMPLIANCE_VIOLATION", flagReason);
        }

        UUID mergedLotId = UUID.randomUUID();
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS);
        String eventHash = hashChainService.computeEventHash(
                HashChainService.GENESIS_HASH,
                mergedLotId,
                1,
                cmd.eventType(),
                cmd.processStep(),
                totalInputMass,
                cmd.outputQuantity(),
                cmd.unitOfMeasure(),
                now
        );

        LotStatus initialStatus = flagged ? LotStatus.QUARANTINED
                : (cmd.eventType() == LotEventType.PACK ? LotStatus.PACKED : LotStatus.IN_PRODUCTION);

        // FR4: Verified claims are strictly capped at certified lineage input
        BigDecimal verifiedOrganic = cmd.claimedOrganicPct().min(maxCertifiedOrganicPct);
        BigDecimal verifiedRecycled = cmd.claimedRecycledPct().min(maxCertifiedRecycledPct);

        LotEntity mergedLot = new LotEntity(
                mergedLotId,
                cmd.mergedLotNumber(),
                cmd.styleCode(),
                cmd.brandTenantId(),
                cmd.facilityId(),
                cmd.materialDescription(),
                cmd.fiberComposition(),
                initialStatus,
                cmd.outputQuantity(),
                cmd.unitOfMeasure(),
                cmd.outputMassKg(),
                cmd.outputPieces(),
                cmd.claimedOrganicPct(),
                cmd.claimedRecycledPct(),
                verifiedOrganic,
                verifiedRecycled,
                flagged,
                flagReason,
                eventHash
        );
        lotRepository.save(mergedLot);

        LotEventEntity mergeEvent = new LotEventEntity(
                UUID.randomUUID(),
                mergedLotId,
                1,
                cmd.eventType(),
                cmd.processStep().toUpperCase(),
                cmd.facilityId(),
                cmd.productionLineId(),
                totalInputMass,
                cmd.outputQuantity(),
                cmd.unitOfMeasure(),
                totalInputMass,
                cmd.outputMassKg(),
                cmd.outputPieces(),
                cmd.waterLiters(),
                cmd.energyKwh(),
                cmd.notes(),
                HashChainService.GENESIS_HASH,
                eventHash,
                now
        );
        lotEventRepository.save(mergeEvent);

        for (MergeParentContribution contrib : cmd.parentContributions()) {
            LotLineageEdgeEntity edge = new LotLineageEdgeEntity(
                    UUID.randomUUID(),
                    contrib.parentLotId(),
                    mergedLotId,
                    mergeEvent.getId(),
                    cmd.processStep().toUpperCase(),
                    contrib.contributedMassKg(),
                    contrib.contributedPieces()
            );
            lineageEdgeRepository.save(edge);
        }

        return mergedLot;
    }

    @Transactional(readOnly = true)
    public Page<LotEntity> listLots(Pageable pageable) {
        return lotRepository.findAll(pageable);
    }

    @Transactional(readOnly = true)
    public Page<LotEventEntity> listEventsForLot(UUID lotId, Pageable pageable) {
        return lotEventRepository.findByLotId(lotId, pageable);
    }

    public record MassBalanceCheckResult(boolean violated, String reason) {}

    public MassBalanceCheckResult evaluateMassBalance(
            String processStep,
            BigDecimal inputMassKg,
            BigDecimal outputMassKg
    ) {
        if (outputMassKg.compareTo(inputMassKg) > 0) {
            return new MassBalanceCheckResult(
                    true,
                    String.format("Mass balance violation at %s: output mass %.4f kg exceeds input mass %.4f kg.",
                            processStep, outputMassKg, inputMassKg)
            );
        }
        BigDecimal allowedLossRatio = properties.massBalance().getAllowedLossRatio(processStep);
        BigDecimal actualLossRatio = inputMassKg.subtract(outputMassKg)
                .divide(inputMassKg, 4, RoundingMode.HALF_UP);
        if (actualLossRatio.compareTo(allowedLossRatio) > 0) {
            return new MassBalanceCheckResult(
                    true,
                    String.format("Process loss violation at %s: actual loss %.2f%% exceeds allowed maximum %.2f%%.",
                            processStep,
                            actualLossRatio.multiply(new BigDecimal("100")),
                            allowedLossRatio.multiply(new BigDecimal("100")))
            );
        }
        return new MassBalanceCheckResult(false, null);
    }
}
