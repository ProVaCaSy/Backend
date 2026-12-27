package de.hse.provacasy.absence;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;

@Service
public class MailService {

    private static final Logger LOG =
            LoggerFactory.getLogger(MailService.class);

    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("dd.MM.yyyy");

    private final JavaMailSender mailSender;
    private final String from;
    private final String calendarUrl;

    public MailService(
            JavaMailSender mailSender,
            @Value("${app.mail.from}") String from,
            @Value("${app.frontend-url}") String frontendUrl) {
        this.mailSender = mailSender;
        this.from = from;
        this.calendarUrl = frontendUrl.split(",", 2)[0]
                .strip().replaceFirst("/$", "") + "/calendar?date=";
    }

    @TransactionalEventListener
    public void handleAbsenceMail(AbsenceMail mail) {
        if (mail.cancelled()) {
            sendAbsenceDeleted(mail.recipient(), mail.startDate(), mail.endDate());
            return;
        }

        sendAbsenceCreated(
                mail.recipient(),
                mail.startDate(),
                mail.endDate(),
                mail.status()
        );
    }

    public void sendAbsenceCreated(
            String recipient,
            LocalDate startDate,
            LocalDate endDate,
            AbsenceStatus status) {

        String description = status == AbsenceStatus.APPROVED
                ? "wurde eingetragen und genehmigt."
                : "wurde eingetragen und ist noch nicht genehmigt.";

        sendMail(
                recipient,
                "ProVaCaSy – Abwesenheit eingetragen",
                startDate,
                endDate,
                description
        );
    }

    public void sendAbsenceDeleted(
            String recipient,
            LocalDate startDate,
            LocalDate endDate) {

        sendMail(
                recipient,
                "ProVaCaSy – Abwesenheit gelöscht",
                startDate,
                endDate,
                "wurde gelöscht."
        );
    }

    private void sendMail(
            String recipient,
            String subject,
            LocalDate startDate,
            LocalDate endDate,
            String description) {

        SimpleMailMessage message = new SimpleMailMessage();

        message.setFrom(from);
        message.setTo(recipient);
        message.setSubject(subject);

        message.setText("""
                Ihre Abwesenheit vom %s bis %s %s

                Zum Kalender: %s
                """.formatted(
                        DATE.format(startDate),
                        DATE.format(endDate),
                        description,
                        calendarUrl + startDate
                ));

        try {
            mailSender.send(message);
        } catch (MailException ex) {
            LOG.warn("Mailversand fehlgeschlagen ({})",
                    ex.getClass().getSimpleName());
        }
    }
}