package de.hs_esslingen.provacasy_backend.holiday;

import java.time.LocalDate;
import java.util.List;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Stores one complete year atomically before it may be cached in memory. */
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

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<PublicHoliday> load(int year) {
        LocalDate from = LocalDate.of(year, 1, 1);
        LocalDate to = LocalDate.of(year, 12, 31);
        List<PublicHoliday> stored = repository.findByHolidayDateBetweenOrderByHolidayDate(from, to);
        if (importedYears.existsById((short) year) && !stored.isEmpty()) {
            return stored;
        }
        List<PublicHoliday> fetched = client.fetchHolidays(year);
        // Replace partial data from earlier imports only after the external response is valid.
        if (!stored.isEmpty()) {
            repository.deleteAllInBatch(stored);
            // Bulk deletion bypasses JPA's persistence context.
            entityManager.clear();
        }
        repository.saveAllAndFlush(fetched);
        importedYears.saveAndFlush(new PublicHolidayImportYear(year));
        return fetched;
    }
}
