package de.hse.provacasy.integration.absence;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.mail.Multipart;
import jakarta.mail.internet.MimeMessage;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;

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
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import de.hse.provacasy.absence.Absence;
import de.hse.provacasy.absence.AbsenceRepository;
import de.hse.provacasy.absence.AbsenceStatus;

@SpringBootTest(properties = "app.frontend-url=https://app.example.org")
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

    @MockitoBean
    private JavaMailSenderImpl mailSender;

    private final UUID professorId = UUID.randomUUID();

    @BeforeEach
    void setUp() {

        when(mailSender.createMimeMessage()).thenAnswer(call -> new JavaMailSenderImpl().createMimeMessage());
        // Clean the isolated test database
        absenceRepository.deleteAll();
    }

    @Test
    void fullLifecycle()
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

        var messages = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender, times(2)).send(messages.capture());
        var createdMail = messages.getAllValues().getFirst();
        var deletedMail = messages.getAllValues().getLast();
        assertNotification(createdMail, "noch nicht genehmigt", absenceId, "REQUEST", 0, "20261205");
        assertNotification(deletedMail, "gelöscht", absenceId, "CANCEL", 2, "20261208");

        // 5. Verify calendar is empty
        mockMvc.perform(get("/api/absences")
                .param("from", "2026-12-01")
                .param("to", "2026-12-31")
                .with(professor(professorId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void secretariatEntryNotifiesAffectedProfessor() throws Exception {
        createAbsence("2026-11-01", "2026-11-02");
        clearInvocations(mailSender);
        var secretary = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                .claim("given_name", "Anna").claim("family_name", "Beispiel")
                .claim("email", UUID.randomUUID() + "@example.com"))
                .authorities(new SimpleGrantedAuthority("ROLE_SECRETARIAT"));
        mockMvc.perform(post("/api/absences").with(secretary)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"user_id":"%s","start_date":"2026-12-01","end_date":"2026-12-04","title":"Vacation"}
                        """.formatted(professorId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        var message = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(message.capture());
        var mail = message.getValue();
        mail.saveChanges();
        assertEquals(1, mail.getAllRecipients().length);
        assertEquals(professorId + "@example.com", mail.getAllRecipients()[0].toString());
        var parts = (Multipart) mail.getContent();
        assertTrue(parts.getBodyPart(0).getContent().toString().contains("eingetragen und genehmigt"));
        assertTrue(calendarText(parts).lines().anyMatch("STATUS:CONFIRMED"::equals));
    }

    @Test
    @Transactional
    void rollbackDoesNotSendMail() throws Exception {
        Long id = createAbsence("2026-12-01", "2026-12-04");
        verify(mailSender, never()).send(any(MimeMessage.class));

        TestTransaction.flagForRollback();
        TestTransaction.end();

        assertFalse(absenceRepository.existsById(id));
        verify(mailSender, never()).send(any(MimeMessage.class));
    }

    @Test
    void smtpFailureKeepsCommittedAbsence() throws Exception {
        doThrow(new MailSendException("SMTP unavailable"))
                .when(mailSender).send(any(MimeMessage.class));

        Long id = createAbsence("2026-12-01", "2026-12-04");

        verify(mailSender).send(any(MimeMessage.class));
        assertTrue(absenceRepository.existsById(id));
    }

    @Test
    void rejectsOverlap()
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
        verify(mailSender).send(any(MimeMessage.class));
    }

    @Test
    void rejectsOverlappingUpdate()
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
    void professorCannotDeleteOthers()
            throws Exception {

        Long absenceId =
                createAbsence("2026-12-01", "2026-12-04");

        UUID otherProfessorId = UUID.randomUUID();

        mockMvc.perform(delete("/api/absences/{id}", absenceId)
                .with(professor(otherProfessorId)))
                .andExpect(status().isForbidden());

        assertTrue(absenceRepository.existsById(absenceId));
        verify(mailSender).send(any(MimeMessage.class));
    }

    private void assertNotification(MimeMessage message, String status, Long id, String method,
                                    int sequence, String exclusiveEnd) throws Exception {
        message.saveChanges();
        assertEquals(1, message.getAllRecipients().length);
        assertEquals(professorId + "@example.com", message.getAllRecipients()[0].toString());
        var parts = (Multipart) message.getContent();
        String body = (String) parts.getBodyPart(0).getContent();
        assertTrue(body.contains(status));
        assertTrue(body.contains("https://app.example.org/calendar?date=2026-12-01"));
        var lines = calendarText(parts).lines().toList();
        assertTrue(lines.contains("UID:absence-" + id + "@provacasy"));
        assertTrue(lines.contains("METHOD:" + method));
        assertTrue(lines.contains("SEQUENCE:" + sequence));
        assertTrue(lines.contains("DTSTART;VALUE=DATE:20261201"));
        assertTrue(lines.contains("DTEND;VALUE=DATE:" + exclusiveEnd));
        assertTrue(lines.contains(method.equals("CANCEL") ? "STATUS:CANCELLED" : "STATUS:TENTATIVE"));
    }

    private String calendarText(Multipart parts) throws Exception {
        assertEquals(2, parts.getCount());
        var attachment = parts.getBodyPart(1);
        assertEquals("abwesenheit.ics", attachment.getFileName());
        assertTrue(attachment.isMimeType("text/calendar"));
        try (var stream = attachment.getInputStream()) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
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
