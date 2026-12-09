package de.hs_esslingen.provacasy_backend.absence;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import de.hs_esslingen.provacasy_backend.dto.AbsenceStatus;
import de.hs_esslingen.provacasy_backend.exception.ConflictException;
import de.hs_esslingen.provacasy_backend.security.KeycloakJwtAuthenticationConverter;
import de.hs_esslingen.provacasy_backend.security.SecurityConfig;

// Web Test für die Entscheidungen des Dekanats: Wer darf, und welcher Statuscode kommt zurück.
@WebMvcTest(AbsenceController.class)
@Import({ SecurityConfig.class, KeycloakJwtAuthenticationConverter.class })
class AbsenceDecisionControllerTest {

    private static final String APPROVE_URL = "/api/absences/42/approve";
    private static final String REJECT_URL = "/api/absences/42/reject";
    private static final String APPROVE_ALL_URL = "/api/absences/approve-all";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AbsenceService absenceService;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void deanShouldApproveAbsence() throws Exception {
        var dto = new de.hs_esslingen.provacasy_backend.dto.Absence();
        dto.setId(42L);
        dto.setStatus(AbsenceStatus.APPROVED);
        when(absenceService.approveAbsence(eq(42L), any(JwtAuthenticationToken.class))).thenReturn(dto);

        mockMvc.perform(post(APPROVE_URL).with(role("DEAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void deanShouldRejectAbsence() throws Exception {
        var dto = new de.hs_esslingen.provacasy_backend.dto.Absence();
        dto.setId(42L);
        dto.setStatus(AbsenceStatus.REJECTED);
        when(absenceService.rejectAbsence(eq(42L), any(JwtAuthenticationToken.class))).thenReturn(dto);

        mockMvc.perform(post(REJECT_URL).with(role("DEAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));
    }

    @Test
    void deanShouldApproveAll() throws Exception {
        when(absenceService.approveAllAbsences(any(JwtAuthenticationToken.class))).thenReturn(List.of());

        mockMvc.perform(post(APPROVE_ALL_URL).with(role("DEAN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void decisionOnAbsenceThatIsNotOpenShouldReturn409() throws Exception {
        when(absenceService.approveAbsence(eq(42L), any(JwtAuthenticationToken.class)))
                .thenThrow(new ConflictException("Only open absences can be approved."));

        mockMvc.perform(post(APPROVE_URL).with(role("DEAN")))
                .andExpect(status().isConflict());
    }

    // Nur das Dekanat entscheidet. Professor und Sekretariat bekommen 403.
    @ParameterizedTest
    @CsvSource({
        "PROFESSOR, " + APPROVE_URL, "SECRETARIAT, " + APPROVE_URL,
        "PROFESSOR, " + REJECT_URL, "SECRETARIAT, " + REJECT_URL,
        "PROFESSOR, " + APPROVE_ALL_URL, "SECRETARIAT, " + APPROVE_ALL_URL
    })
    void onlyDeanShouldDecide(String role, String url) throws Exception {
        mockMvc.perform(post(url).with(role(role)))
                .andExpect(status().isForbidden());

        verifyNoInteractions(absenceService);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
