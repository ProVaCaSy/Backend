package de.hse.provacasy.holiday;

import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicHolidayYearLoader {
    private final PublicHolidayRepository repository;
    private final PublicHolidayImportYearRepository importedYears;
    private final HolidayApiClient client;
    private final EntityManager entityManager;

    public PublicHolidayYearLoader(PublicHolidayRepository repository,
            PublicHolidayImportYearRepository importedYears, HolidayApiClient client, EntityManager entityManager) {
        this.repository = repository;
        this.importedYears = importedYears;
        this.client = client;
        this.entityManager = entityManager;
    }

    // Eigenständige Transaktion verwenden, damit der Import
    // vollständig abgeschlossen wird, bevor das Ergebnis gecacht wird
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<PublicHoliday> load(int year) {
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);

        List<PublicHoliday> stored = repository.findByHolidayDateBetweenOrderByHolidayDate(from, to);

        if (importedYears.existsById((short) year) && !stored.isEmpty()) {
            return stored;
        }

        // Neue Daten zuerst abrufen und validieren,
        // bevor vorhandene Daten verändert werden
        List<PublicHoliday> fetched = client.fetchHolidays(year);

        if (!stored.isEmpty()) {
            repository.deleteAllInBatch(stored);
            
            // Bulk-Löschung umgeht den JPA-Persistence-Context.
            // Veraltete verwaltete Entities deshalb entfernen.
            entityManager.clear();
        }

        repository.saveAllAndFlush(fetched);

        importedYears.saveAndFlush(new PublicHolidayImportYear(year));
        return fetched;
    }
}
