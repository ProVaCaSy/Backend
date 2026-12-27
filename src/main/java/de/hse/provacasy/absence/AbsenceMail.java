package de.hse.provacasy.absence;

import java.time.LocalDate;

record AbsenceMail(
        Long id,
        Short version,
        String recipient,
        LocalDate startDate,
        LocalDate endDate,
        AbsenceStatus status,
        boolean cancelled) {

    static AbsenceMail created(Absence absence) {
        return new AbsenceMail(
                absence.getId(),
                absence.getVersion(),
                absence.getUser().getEmail(),
                absence.getStartDate(),
                absence.getEndDate(),
                absence.getStatus(),
                false
        );
    }
}