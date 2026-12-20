package de.hse.provacasy.holiday;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PublicHolidayRepository extends JpaRepository<PublicHoliday, LocalDate> {

    @Query("select h from PublicHoliday h where h.holidayDate between :from and :to order by h.holidayDate")
    List<PublicHoliday> findBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    boolean existsByHolidayDateBetween(LocalDate from, LocalDate to);
}
