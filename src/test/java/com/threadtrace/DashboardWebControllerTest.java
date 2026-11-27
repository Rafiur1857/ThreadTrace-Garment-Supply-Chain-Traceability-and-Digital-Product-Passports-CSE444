package com.threadtrace;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.threadtrace.lineage.domain.LotEntity;
import com.threadtrace.lineage.repository.LotRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("local")
@AutoConfigureMockMvc
class DashboardWebControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LotRepository lotRepository;

    @Test
    @DisplayName("UI: Overview (/), /login, and Public Passport v1/v2 load with 200 and zero confidential fields")
    void publicOverviewLoginAndVersionedPassport() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk());

        // Public passport v1 & v2 require NO LOGIN and never leak confidential supplier details
        MvcResult v1 = mockMvc.perform(get("/passports/DPP-ST-100-LOT-CTN-104").param("version", "1"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(v1.getResponse().getContentAsString())
                .contains("EU DPP v1")
                .contains("v2")
                .doesNotContain("4.8500")
                .doesNotContain("BSCIC Industrial Estate")
                .doesNotContain("Holding 88");

        mockMvc.perform(get("/passports/DPP-ST-100-LOT-CTN-104").param("version", "2"))
                .andExpect(status().isOk());

        // Unauthenticated browser requests (Accept: text/html) redirect 302 to /login; API clients receive 401
        mockMvc.perform(get("/ui/trace").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
        mockMvc.perform(get("/ui/trace").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("UI RBAC: Admin, EU Auditor, and Brand role logins + cross-brand 403 refusal + interactive UI actions")
    void roleLoginsWorkbenchesAndCrossBrandIsolation() throws Exception {
        // 1. Admin Form Login -> full access to all 5 workbench tabs
        MockHttpSession adminSession = loginAs("admin", "admin123");
        mockMvc.perform(get("/ui/trace").session(adminSession)).andExpect(status().isOk());
        mockMvc.perform(get("/ui/operations").session(adminSession)).andExpect(status().isOk());
        mockMvc.perform(get("/ui/compliance").session(adminSession)).andExpect(status().isOk());
        mockMvc.perform(get("/ui/import").session(adminSession)).andExpect(status().isOk());
        mockMvc.perform(get("/ui/passports").session(adminSession)).andExpect(status().isOk());

        // Interactive UI actions: sample CSV bulk import + 30-day expiry scan
        mockMvc.perform(post("/ui/api/import/sample-csv").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.acceptedCount").value(2))
                .andExpect(jsonPath("$.rejectedCount").value(2));

        // Bug Fix 1: POST /api/ui/evidence/scan-expiry returns alerts JSON and /ui/compliance reloads cleanly with HTTP 200
        mockMvc.perform(post("/api/ui/evidence/scan-expiry").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.eventsPublished").isNumber())
                .andExpect(jsonPath("$.alerts").isArray())
                .andExpect(jsonPath("$.alerts[0].alertType").isNotEmpty())
                .andExpect(jsonPath("$.alerts[0].certificateCode").isNotEmpty())
                .andExpect(jsonPath("$.alerts[0].detailMessage").isNotEmpty());

        MvcResult complianceAfterScan = mockMvc.perform(get("/ui/compliance").session(adminSession))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(complianceAfterScan.getResponse().getContentAsString())
                .contains("CERTIFICATE_EXPIRED")
                .contains("CERT-EXP-900")
                .contains("Linked Lot Certificates")
                .contains("CHAIN INTACT");

        // 2. EU Auditor Form Login -> can preview unredacted AUDITOR details
        MockHttpSession auditorSession = loginAs("eu-auditor", "auditor123");
        mockMvc.perform(get("/ui/api/passports/DPP-ST-100-LOT-CTN-104/preview")
                        .param("role", "AUDITOR")
                        .session(auditorSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.passport.confidentialAuditorDetails").isNotEmpty());

        // 3. Alpine Brand Form Login -> blocked from NORDIC-BRAND passport & AUDITOR preview (HTTP 403), even if spoofing tenant
        MockHttpSession alpineSession = loginAs("alpine-brand", "brand123");
        mockMvc.perform(get("/ui/api/passports/DPP-ST-100-LOT-CTN-104/preview")
                        .param("role", "BRAND")
                        .param("tenant", "NORDIC-BRAND")
                        .session(alpineSession))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/ui/api/passports/DPP-ST-100-LOT-CTN-104/preview")
                        .param("role", "AUDITOR")
                        .session(alpineSession))
                .andExpect(status().isForbidden());

        // Bug Fix 4: Brand role sees read-only party notice and strictly brand-scoped lots/passports
        MvcResult alpineOps = mockMvc.perform(get("/ui/operations").session(alpineSession))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(alpineOps.getResponse().getContentAsString())
                .contains("Read-Only for Brand Accounts")
                .contains("LOT-ALP-101")
                .doesNotContain("LOT-CTN-104")
                .doesNotContain("LOT-YARN-101");

        mockMvc.perform(get("/ui/api/passports/current").session(alpineSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].brandTenantId").value("ALPINE-BRAND"));

        // Cross-brand trace request shows 403 Access Denied banner on /ui/trace
        LotEntity nordicCarton = lotRepository.findByLotNumber("LOT-CTN-104").orElseThrow();
        MvcResult crossTrace = mockMvc.perform(get("/ui/trace")
                        .param("lotId", nordicCarton.getId().toString())
                        .session(alpineSession))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(crossTrace.getResponse().getContentAsString()).contains("403 Access Denied");
    }

    @Test
    @DisplayName("Bug Fix 3: QR code PNG dynamically encodes incoming LAN/tunnel host instead of hardcoded localhost")
    void qrCodeUsesDynamicIncomingHost() throws Exception {
        MvcResult qrRes = mockMvc.perform(get("/passports/DPP-ST-100-LOT-CTN-104/qr.png")
                        .header("X-Forwarded-Proto", "https")
                        .header("X-Forwarded-Host", "demo.threadtrace.org"))
                .andExpect(status().isOk())
                .andReturn();

        BufferedImage img = ImageIO.read(new ByteArrayInputStream(qrRes.getResponse().getContentAsByteArray()));
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(img)));
        Result decoded = new MultiFormatReader().decode(bitmap);
        assertThat(decoded.getText()).isEqualTo("https://demo.threadtrace.org/passports/DPP-ST-100-LOT-CTN-104");

        MvcResult lanQr = mockMvc.perform(get("http://192.168.1.55:8080/passports/DPP-ST-100-LOT-CTN-104/qr.png"))
                .andExpect(status().isOk())
                .andReturn();
        BufferedImage lanImg = ImageIO.read(new ByteArrayInputStream(lanQr.getResponse().getContentAsByteArray()));
        Result lanDecoded = new MultiFormatReader().decode(
                new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(lanImg))));
        assertThat(lanDecoded.getText()).isEqualTo("http://192.168.1.55:8080/passports/DPP-ST-100-LOT-CTN-104");
    }

    private MockHttpSession loginAs(String user, String pass) throws Exception {
        MvcResult res = mockMvc.perform(formLogin("/login").user(user).password(pass))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }
}
