package de.hse.provacasy.holiday;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {

    List<PublicHoliday> findByHolidayDateBetweenOrderByHolidayDate(LocalDate from, LocalDate to);

    boolean existsByHolidayDateBetween(LocalDate from, LocalDate to);
}
