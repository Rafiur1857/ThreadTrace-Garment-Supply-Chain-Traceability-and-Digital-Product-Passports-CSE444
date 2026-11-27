package com.threadtrace;

import com.threadtrace.integrity.api.HashChainService;
import com.threadtrace.integrity.api.HashChainService.LotHashVerificationReport;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.repository.LotRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc
class LocalProfileEndToEndTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LotRepository lotRepository;

    @Autowired
    private HashChainService hashChainService;

    @Test
    @DisplayName("Local H2 Profile: Boots cleanly, executes H2 Recursive CTE traces, serves Public DPP with 0 leaks, and enforces cross-brand 403")
    void localProfileEndToEndVerification() throws Exception {
        // 1. Actuator health is UP without Redis or PostgreSQL
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));

        // 2. Recursive CTE Backward Trace (LOT-CTN-104 -> LOT-CUT-103 -> LOT-FAB-102 -> LOT-YARN-101)
        LotEntity carton = lotRepository.findByLotNumber("LOT-CTN-104").orElseThrow();
        mockMvc.perform(get("/api/v1/trace/backward/" + carton.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rootLotNumber").value("LOT-CTN-104"))
                .andExpect(jsonPath("$.direction").value("BACKWARD"))
                .andExpect(jsonPath("$.maxDepthReached").value(3))
                .andExpect(jsonPath("$.hops.length()").value(3));

        // 3. Recursive CTE Forward Trace (LOT-YARN-101 -> LOT-FAB-102 -> LOT-CUT-103 -> LOT-CTN-104)
        LotEntity yarn = lotRepository.findByLotNumber("LOT-YARN-101").orElseThrow();
        mockMvc.perform(get("/api/v1/trace/forward/" + yarn.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rootLotNumber").value("LOT-YARN-101"))
                .andExpect(jsonPath("$.direction").value("FORWARD"))
                .andExpect(jsonPath("$.maxDepthReached").value(3))
                .andExpect(jsonPath("$.hops.length()").value(3));

        // 4. Public HTML & JSON Digital Product Passports return 200 with ZERO confidential fields
        MvcResult htmlRes = mockMvc.perform(get("/passports/DPP-ST-100-LOT-CTN-104"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(htmlRes.getResponse().getContentAsString())
                .contains("DPP-ST-100-LOT-CTN-104")
                .doesNotContain("4.8500")
                .doesNotContain("BSCIC Industrial Estate")
                .doesNotContain("Holding 88");

        MvcResult jsonRes = mockMvc.perform(get("/api/v1/passports/public/DPP-ST-100-LOT-CTN-104"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passportUid").value("DPP-ST-100-LOT-CTN-104"))
                .andExpect(jsonPath("$.verifiedOrganicPct").value(100.0))
                .andExpect(jsonPath("$.confidentialAuditorDetails").isEmpty())
                .andReturn();
        assertThat(jsonRes.getResponse().getContentAsString())
                .doesNotContain("unitPriceUsd")
                .doesNotContain("BSCIC Industrial Estate")
                .doesNotContain("Holding 88")
                .doesNotContain("workerCount");

        // 5. QA3 Cross-Brand Isolation: ALPINE-BRAND attempting to access NORDIC-BRAND passport -> HTTP 403
        mockMvc.perform(get("/api/v1/passports/DPP-ST-100-LOT-CTN-104")
                        .header("X-Audience-Role", "BRAND")
                        .header("X-Brand-Tenant", "ALPINE-BRAND"))
                .andExpect(status().isForbidden());

        // Same-brand access (NORDIC-BRAND) succeeds with HTTP 200
        mockMvc.perform(get("/api/v1/passports/DPP-ST-100-LOT-CTN-104")
                        .header("X-Audience-Role", "BRAND")
                        .header("X-Brand-Tenant", "NORDIC-BRAND"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.brandTenantId").value("NORDIC-BRAND"));

        // Auditor access succeeds with confidential supplier details populated
        mockMvc.perform(get("/api/v1/passports/DPP-ST-100-LOT-CTN-104")
                        .header("X-Audience-Role", "AUDITOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confidentialAuditorDetails").isNotEmpty())
                .andExpect(jsonPath("$.hashChainVerified").value(true));

        // 6. Bug Fix 2: SHA-256 hash chain is 100% INTACT (VERIFIED) for all valid seeded lots
        for (String lotNumber : List.of(
                "LOT-YARN-101", "LOT-FAB-102", "LOT-CUT-103", "LOT-CTN-104",
                "LOT-ALP-101", "LOT-ALP-CTN-102")) {
            LotEntity lot = lotRepository.findByLotNumber(lotNumber).orElseThrow();
            LotHashVerificationReport report = hashChainService.verifyLotChain(lot.getId());
            assertThat(report.chainIntact())
                    .as("SHA-256 hash chain should be intact for seeded lot %s", lotNumber)
                    .isTrue();
            assertThat(report.events()).isNotEmpty();
            assertThat(report.events()).allMatch(HashChainService.EventVerificationItem::valid);
        }
    }
}
