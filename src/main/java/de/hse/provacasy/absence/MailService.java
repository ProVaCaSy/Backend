package de.hse.provacasy.absence;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class MailService {
    private static final Logger LOG = LoggerFactory.getLogger(MailService.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final JavaMailSender mailSender;
    private final String from;
    private final String calendarUrl;

    public MailService(JavaMailSender mailSender, @Value("${app.mail.from}") String from,
                       @Value("${app.frontend-url}") String frontendUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.calendarUrl = frontendUrl.split(",", 2)[0].strip().replaceFirst("/$", "") + "/calendar?date=";
    }

    @TransactionalEventListener
    public void handleAbsenceMail(AbsenceMail mail) {
        try {
            var message = mailSender.createMimeMessage();
            var helper = new MimeMessageHelper(message, MimeMessageHelper.MULTIPART_MODE_MIXED, "UTF-8");
            helper.setFrom(from);
            helper.setTo(new InternetAddress(mail.recipient(), true));
            helper.setSubject("ProVaCaSy – Abwesenheit " + (mail.cancelled() ? "gelöscht" : "eingetragen"));
            helper.setText("Ihre Abwesenheit vom %s bis %s %s%n%nZum Kalender: %s%s%n"
                    .formatted(DATE.format(mail.startDate()), DATE.format(mail.endDate()), description(mail),
                            calendarUrl, mail.startDate()));

            String method = mail.cancelled() ? "CANCEL" : "REQUEST";
            byte[] attachment = calendar(mail, method).getBytes(StandardCharsets.UTF_8);
            helper.addAttachment("abwesenheit.ics", new ByteArrayResource(attachment),
                    "text/calendar; charset=UTF-8; method=" + method);
            mailSender.send(message);
        } catch (MessagingException | MailException ex) {
            LOG.warn("Mail für Abwesenheit {} konnte nicht versendet werden ({})",
                    mail.id(), ex.getClass().getSimpleName());
        }
    }

    private String description(AbsenceMail mail) {
        if (mail.cancelled()) {
            return "wurde gelöscht.";
        }
        return mail.status() == AbsenceStatus.APPROVED
                ? "wurde eingetragen und genehmigt."
                : "wurde eingetragen und ist noch nicht genehmigt.";
    }

    private String calendar(AbsenceMail mail, String method) {
        String status = mail.status() == AbsenceStatus.APPROVED ? "CONFIRMED" : "TENTATIVE";
        // Beim DELETE erhöht JPA die Version nicht. Die Absage braucht die nächste SEQUENCE.
        int sequence = mail.version() + (mail.cancelled() ? 1 : 0);
        return String.join("\r\n",
                "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//ProVaCaSy//Abwesenheiten//DE",
                "METHOD:" + method, "BEGIN:VEVENT",
                "UID:absence-" + mail.id() + "@provacasy",
                "SEQUENCE:" + sequence,
                "DTSTAMP:" + UTC.format(Instant.now()),
                "DTSTART;VALUE=DATE:" + DateTimeFormatter.BASIC_ISO_DATE.format(mail.startDate()),
                "DTEND;VALUE=DATE:" + DateTimeFormatter.BASIC_ISO_DATE.format(mail.endDate().plusDays(1)),
                "ORGANIZER:mailto:" + from,
                "ATTENDEE:mailto:" + mail.recipient(),
                "SUMMARY:Abwesenheit",
                "STATUS:" + (mail.cancelled() ? "CANCELLED" : status),
                "END:VEVENT", "END:VCALENDAR", "");
    }
}
