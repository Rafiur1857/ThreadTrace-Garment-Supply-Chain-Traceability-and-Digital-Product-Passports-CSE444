package com.threadtrace.lineage.trace;

import com.threadtrace.common.error.ResourceNotFoundException;
import com.threadtrace.lineage.composite.CompositeTransformedLotNode;
import com.threadtrace.lineage.composite.LeafSourceLotNode;
import com.threadtrace.lineage.composite.LineageContributionEdge;
import com.threadtrace.lineage.composite.LineageNode;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.domain.LotEventEntity;
import com.threadtrace.lineage.domain.LotEventType;
import com.threadtrace.lineage.domain.LotLineageEdgeEntity;
import com.threadtrace.lineage.repository.LotEventRepository;
import com.threadtrace.lineage.repository.LotLineageEdgeRepository;
import com.threadtrace.lineage.repository.LotRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Requirement FR3 & QA1: High-speed backward and forward trace using PostgreSQL
 * WITH RECURSIVE CTEs over indexed lot_lineage_edges, returning in < 2 seconds
 * on 200,000 lots and 2,000,000 events across 6+ process levels.
 */
@Repository
public class RecursiveLineageQueryDao {

    private final JdbcTemplate jdbcTemplate;
    private final LotRepository lotRepository;
    private final LotEventRepository lotEventRepository;
    private final LotLineageEdgeRepository lineageEdgeRepository;

    public RecursiveLineageQueryDao(
            JdbcTemplate jdbcTemplate,
            LotRepository lotRepository,
            LotEventRepository lotEventRepository,
            LotLineageEdgeRepository lineageEdgeRepository
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.lotRepository = lotRepository;
        this.lotEventRepository = lotEventRepository;
        this.lineageEdgeRepository = lineageEdgeRepository;
    }

    public record TraceHopDto(
            int depth,
            UUID fromLotId,
            String fromLotNumber,
            UUID toLotId,
            String toLotNumber,
            String processStep,
            BigDecimal contributedMassKg,
            int contributedPieces,
            String facilityCode,
            String countryCode,
            String pathDisplay
    ) {}

    public record TraceResultDto(
            UUID rootLotId,
            String rootLotNumber,
            String direction,
            int maxDepthReached,
            long executionTimeMs,
            List<TraceHopDto> hops
    ) {}

    @Transactional(readOnly = true)
    public TraceResultDto traceBackward(UUID targetLotId) {
        long startNanos = System.nanoTime();
        LotEntity root = lotRepository.findById(targetLotId)
                .orElseThrow(() -> new ResourceNotFoundException("Lot not found: " + targetLotId));

        String sql = """
            WITH RECURSIVE backward_lineage (
                depth,
                from_lot_id,
                to_lot_id,
                process_step,
                contributed_mass_kg,
                contributed_pieces,
                visited_ids,
                path_display
            ) AS (
                SELECT
                    1 AS depth,
                    e.child_lot_id AS from_lot_id,
                    e.parent_lot_id AS to_lot_id,
                    e.process_step,
                    e.contributed_mass_kg,
                    e.contributed_pieces,
                    CAST('|' || CAST(e.child_lot_id AS VARCHAR) || '|' || CAST(e.parent_lot_id AS VARCHAR) || '|' AS VARCHAR(4000)) AS visited_ids,
                    CAST(c.lot_number || ' <- ' || p.lot_number AS VARCHAR(4000)) AS path_display
                FROM lot_lineage_edges e
                JOIN lots c ON c.id = e.child_lot_id
                JOIN lots p ON p.id = e.parent_lot_id
                WHERE e.child_lot_id = ?

                UNION ALL

                SELECT
                    bl.depth + 1,
                    e.child_lot_id,
                    e.parent_lot_id,
                    e.process_step,
                    e.contributed_mass_kg,
                    e.contributed_pieces,
                    CAST(bl.visited_ids || CAST(e.parent_lot_id AS VARCHAR) || '|' AS VARCHAR(4000)),
                    CAST(bl.path_display || ' <- ' || p.lot_number AS VARCHAR(4000))
                FROM lot_lineage_edges e
                JOIN backward_lineage bl ON e.child_lot_id = bl.to_lot_id
                JOIN lots p ON p.id = e.parent_lot_id
                WHERE bl.visited_ids NOT LIKE '%|' || CAST(e.parent_lot_id AS VARCHAR) || '|%'
                  AND bl.depth < 12
            )
            SELECT
                bl.depth,
                bl.from_lot_id,
                c.lot_number AS from_lot_number,
                bl.to_lot_id,
                p.lot_number AS to_lot_number,
                bl.process_step,
                bl.contributed_mass_kg,
                bl.contributed_pieces,
                f.facility_code,
                f.country_code,
                bl.path_display
            FROM backward_lineage bl
            JOIN lots c ON c.id = bl.from_lot_id
            JOIN lots p ON p.id = bl.to_lot_id
            JOIN facilities f ON f.id = p.facility_id
            ORDER BY bl.depth ASC, p.lot_number ASC
            """;

        List<TraceHopDto> hops = jdbcTemplate.query(sql, (rs, rowNum) -> new TraceHopDto(
                rs.getInt("depth"),
                UUID.fromString(rs.getString("from_lot_id")),
                rs.getString("from_lot_number"),
                UUID.fromString(rs.getString("to_lot_id")),
                rs.getString("to_lot_number"),
                rs.getString("process_step"),
                rs.getBigDecimal("contributed_mass_kg"),
                rs.getInt("contributed_pieces"),
                rs.getString("facility_code"),
                rs.getString("country_code"),
                rs.getString("path_display")
        ), targetLotId);

        int maxDepth = hops.stream().mapToInt(TraceHopDto::depth).max().orElse(0);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new TraceResultDto(root.getId(), root.getLotNumber(), "BACKWARD", maxDepth, elapsedMs, hops);
    }

    @Transactional(readOnly = true)
    public TraceResultDto traceForward(UUID sourceLotId) {
        long startNanos = System.nanoTime();
        LotEntity root = lotRepository.findById(sourceLotId)
                .orElseThrow(() -> new ResourceNotFoundException("Lot not found: " + sourceLotId));

        String sql = """
            WITH RECURSIVE forward_lineage (
                depth,
                from_lot_id,
                to_lot_id,
                process_step,
                contributed_mass_kg,
                contributed_pieces,
                visited_ids,
                path_display
            ) AS (
                SELECT
                    1 AS depth,
                    e.parent_lot_id AS from_lot_id,
                    e.child_lot_id AS to_lot_id,
                    e.process_step,
                    e.contributed_mass_kg,
                    e.contributed_pieces,
                    CAST('|' || CAST(e.parent_lot_id AS VARCHAR) || '|' || CAST(e.child_lot_id AS VARCHAR) || '|' AS VARCHAR(4000)) AS visited_ids,
                    CAST(p.lot_number || ' -> ' || c.lot_number AS VARCHAR(4000)) AS path_display
                FROM lot_lineage_edges e
                JOIN lots p ON p.id = e.parent_lot_id
                JOIN lots c ON c.id = e.child_lot_id
                WHERE e.parent_lot_id = ?

                UNION ALL

                SELECT
                    fl.depth + 1,
                    e.parent_lot_id,
                    e.child_lot_id,
                    e.process_step,
                    e.contributed_mass_kg,
                    e.contributed_pieces,
                    CAST(fl.visited_ids || CAST(e.child_lot_id AS VARCHAR) || '|' AS VARCHAR(4000)),
                    CAST(fl.path_display || ' -> ' || c.lot_number AS VARCHAR(4000))
                FROM lot_lineage_edges e
                JOIN forward_lineage fl ON e.parent_lot_id = fl.to_lot_id
                JOIN lots c ON c.id = e.child_lot_id
                WHERE fl.visited_ids NOT LIKE '%|' || CAST(e.child_lot_id AS VARCHAR) || '|%'
                  AND fl.depth < 12
            )
            SELECT
                fl.depth,
                fl.from_lot_id,
                p.lot_number AS from_lot_number,
                fl.to_lot_id,
                c.lot_number AS to_lot_number,
                fl.process_step,
                fl.contributed_mass_kg,
                fl.contributed_pieces,
                f.facility_code,
                f.country_code,
                fl.path_display
            FROM forward_lineage fl
            JOIN lots p ON p.id = fl.from_lot_id
            JOIN lots c ON c.id = fl.to_lot_id
            JOIN facilities f ON f.id = c.facility_id
            ORDER BY fl.depth ASC, c.lot_number ASC
            """;

        List<TraceHopDto> hops = jdbcTemplate.query(sql, (rs, rowNum) -> new TraceHopDto(
                rs.getInt("depth"),
                UUID.fromString(rs.getString("from_lot_id")),
                rs.getString("from_lot_number"),
                UUID.fromString(rs.getString("to_lot_id")),
                rs.getString("to_lot_number"),
                rs.getString("process_step"),
                rs.getBigDecimal("contributed_mass_kg"),
                rs.getInt("contributed_pieces"),
                rs.getString("facility_code"),
                rs.getString("country_code"),
                rs.getString("path_display")
        ), sourceLotId);

        int maxDepth = hops.stream().mapToInt(TraceHopDto::depth).max().orElse(0);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new TraceResultDto(root.getId(), root.getLotNumber(), "FORWARD", maxDepth, elapsedMs, hops);
    }

    /**
     * Builds the in-memory Composite Pattern tree (LineageNode) for Visitor roll-ups.
     */
    @Transactional(readOnly = true)
    public LineageNode buildCompositeLineageTree(UUID lotId) {
        LotEntity lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new ResourceNotFoundException("Lot not found: " + lotId));

        List<LotEventEntity> events = lotEventRepository.findByLotIdOrderBySequenceNoAsc(lotId);
        BigDecimal totalWater = events.stream()
                .map(LotEventEntity::getWaterLiters)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalEnergy = events.stream()
                .map(LotEventEntity::getEnergyKwh)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        String latestStep = events.isEmpty() ? "UNKNOWN" : events.get(events.size() - 1).getProcessStep();
        boolean hasReceive = events.stream().anyMatch(e -> e.getEventType() == LotEventType.RECEIVE);

        List<LotLineageEdgeEntity> parentEdges = lineageEdgeRepository.findByChildLotId(lotId);
        if (parentEdges.isEmpty()) {
            return new LeafSourceLotNode(
                    lot.getId(),
                    lot.getLotNumber(),
                    lot.getStyleCode(),
                    lot.getBrandTenantId(),
                    lot.getFacilityId(),
                    latestStep,
                    lot.getLifecycleStatus(),
                    lot.getEquivalentMassKg(),
                    lot.getPieceCount(),
                    totalWater,
                    totalEnergy,
                    lot.getClaimedOrganicPct(),
                    lot.getClaimedRecycledPct(),
                    hasReceive,
                    lot.isComplianceFlagged(),
                    lot.getComplianceFlagReason()
            );
        }

        List<LineageContributionEdge> contributions = new ArrayList<>(parentEdges.size());
        for (LotLineageEdgeEntity edge : parentEdges) {
            LineageNode parentNode = buildCompositeLineageTree(edge.getParentLotId());
            contributions.add(new LineageContributionEdge(
                    parentNode,
                    edge.getProcessStep(),
                    edge.getContributedMassKg(),
                    edge.getContributedPieces()
            ));
        }

        return new CompositeTransformedLotNode(
                lot.getId(),
                lot.getLotNumber(),
                lot.getStyleCode(),
                lot.getBrandTenantId(),
                lot.getFacilityId(),
                latestStep,
                lot.getLifecycleStatus(),
                lot.getEquivalentMassKg(),
                lot.getPieceCount(),
                totalWater,
                totalEnergy,
                lot.getClaimedOrganicPct(),
                lot.getClaimedRecycledPct(),
                lot.isComplianceFlagged(),
                lot.getComplianceFlagReason(),
                contributions
        );
    }
}
