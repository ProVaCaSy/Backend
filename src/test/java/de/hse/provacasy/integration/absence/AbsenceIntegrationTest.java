package de.hse.provacasy.integration.absence;

import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceRepository;
import de.hse.provacasy.absence.AbsenceStatus;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AbsenceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AbsenceRepository absenceRepository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    private final UUID professorId = UUID.randomUUID();

    @BeforeEach
    void setUp() {

        // Clean the isolated test database
        absenceRepository.deleteAll();
    }

    @Test
    void shouldCreateListUpdateAndDeleteAbsence()
            throws Exception {

        // 1. CREATE
        Long absenceId = createAbsence(
                "2026-12-01",
                "2026-12-04"
        );

        Absence created = absenceRepository
                .findById(absenceId)
                .orElseThrow();

        assertEquals(AbsenceStatus.OPEN, created.getStatus());
        assertEquals((short) 0, created.getVersion());
        assertNotNull(created.getCreatedAt());
        assertNull(created.getUpdatedAt());

        // 2. READ
        mockMvc.perform(get("/api/absences")
                .param("from", "2026-12-01")
                .param("to", "2026-12-31")
                .param("status", "OPEN")
                .with(professor(professorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(absenceId))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].version").value(0));

        // 3. UPDATE
        String updateRequest = """
                {
                    "start_date": "2026-12-01",
                    "end_date": "2026-12-07",
                    "title": "Updated vacation"
                }
                """;

        mockMvc.perform(put("/api/absences/{id}", absenceId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateRequest)
                .with(professor(professorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title")
                        .value("Updated vacation"))
                .andExpect(jsonPath("$.end_date")
                        .value("2026-12-07"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.updated_from")
                        .value(professorId.toString()))
                .andExpect(jsonPath("$.updated_at").exists());

        Absence updated = absenceRepository
                .findById(absenceId)
                .orElseThrow();

        assertEquals((short) 1, updated.getVersion());

        assertEquals(
                LocalDate.of(2026, 12, 7),
                updated.getEndDate()
        );

        assertNotNull(updated.getUpdatedAt());

        // 4. DELETE
        mockMvc.perform(delete("/api/absences/{id}", absenceId)
                .with(professor(professorId)))
                .andExpect(status().isNoContent());

        assertFalse(absenceRepository.existsById(absenceId));

        // 5. Verify calendar is empty
        mockMvc.perform(get("/api/absences")
                .param("from", "2026-12-01")
                .param("to", "2026-12-31")
                .with(professor(professorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void shouldRejectOverlappingAbsence()
            throws Exception {

        createAbsence("2026-12-01", "2026-12-04");

        mockMvc.perform(post("/api/absences")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequest(
                        "2026-12-03", "2026-12-07"))
                .with(professor(professorId)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        assertEquals(1L, absenceRepository.count());
    }

    @Test
    void shouldRejectOverlappingUpdate()
            throws Exception {

        Long firstId =
                createAbsence("2026-12-01", "2026-12-04");

        createAbsence("2026-12-08", "2026-12-10");

        String updateRequest = """
                {
                    "start_date": "2026-12-01",
                    "end_date": "2026-12-09",
                    "title": "Overlapping vacation"
                }
                """;

        mockMvc.perform(put("/api/absences/{id}", firstId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateRequest)
                .with(professor(professorId)))
                .andExpect(status().isConflict());

        Absence unchanged = absenceRepository
                .findById(firstId)
                .orElseThrow();

        assertEquals(
                LocalDate.of(2026, 12, 4),
                unchanged.getEndDate()
        );

        assertEquals((short) 0, unchanged.getVersion());
    }

    @Test
    void shouldPreventOtherProfessorFromDeletingAbsence()
            throws Exception {

        Long absenceId =
                createAbsence("2026-12-01", "2026-12-04");

        UUID otherProfessorId = UUID.randomUUID();

        mockMvc.perform(delete("/api/absences/{id}", absenceId)
                .with(professor(otherProfessorId)))
                .andExpect(status().isForbidden());

        assertTrue(absenceRepository.existsById(absenceId));
    }

    private Long createAbsence(
            String startDate,
            String endDate) throws Exception {

        String location = mockMvc.perform(post("/api/absences")
                .contentType(MediaType.APPLICATION_JSON)
                .content(createRequest(startDate, endDate))
                .with(professor(professorId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.version").value(0))
                .andReturn()
                .getResponse()
                .getHeader("Location");

        assertNotNull(location);

        return Long.parseLong(
                location.substring(location.lastIndexOf('/') + 1)
        );
    }

    private String createRequest(
            String startDate,
            String endDate) {

        return """
                {
                    "start_date": "%s",
                    "end_date": "%s",
                    "title": "Vacation"
                }
                """.formatted(startDate, endDate);
    }

    private RequestPostProcessor professor(UUID userId) {

        return jwt()
                .jwt(token -> token
                        .subject(userId.toString())
                        .claim("given_name", "Max")
                        .claim("family_name", "Mustermann")
                        .claim("email",
                                userId + "@example.com"))
                .authorities(
                        new SimpleGrantedAuthority("ROLE_PROFESSOR")
                );
    }
}
