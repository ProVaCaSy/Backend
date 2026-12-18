package de.hse.provacasy.absence;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import de.hse.provacasy.user.User;

public interface AbsenceRepository extends JpaRepository<Absence, Long> {

    @Query("""
            select a from Absence a
            join fetch a.user
            where a.startDate <= :to and a.endDate >= :from
            order by a.startDate
            """)
    List<Absence> findInPeriod(@Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select a from Absence a join fetch a.user
            where a.user.id = :userId and a.startDate <= :to and a.endDate >= :from
            order by a.startDate
            """)
    List<Absence> findInPeriodForUser(@Param("userId") UUID userId,
                                     @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("""
            select a from Absence a
            join fetch a.user
            where a.startDate <= :to and a.endDate >= :from and a.status = :status
            order by a.startDate
            """)
    List<Absence> findInPeriodWithStatus(@Param("from") LocalDate from, @Param("to") LocalDate to,
                                         @Param("status") AbsenceStatus status);

    List<Absence> findByStatusOrderByStartDateAsc(AbsenceStatus status);

    // Status als Parameter: Als Konstante in JPQL schreibt Hibernate den falschen PostgreSQL Typ (absencestatus).
    default boolean existsOverlap(User user, LocalDate start, LocalDate end) {
        return countOverlaps(user, start, end, AbsenceStatus.REJECTED) > 0;
    }

    default boolean existsOverlapExcluding(User user, LocalDate start, LocalDate end, Long excludedId) {
        return countOverlapsExcluding(user, start, end, excludedId, AbsenceStatus.REJECTED) > 0;
    }

    @Query("""
            select count(a) from Absence a
            where a.user = :user
              and a.status <> :ignored
              and a.startDate <= :end and a.endDate >= :start
            """)
    long countOverlaps(@Param("user") User user, @Param("start") LocalDate start,
                       @Param("end") LocalDate end, @Param("ignored") AbsenceStatus ignored);

    @Query("""
            select count(a) from Absence a
            where a.user = :user
              and a.id <> :excludedId
              and a.status <> :ignored
              and a.startDate <= :end and a.endDate >= :start
            """)
    long countOverlapsExcluding(@Param("user") User user, @Param("start") LocalDate start,
                                @Param("end") LocalDate end, @Param("excludedId") Long excludedId,
                                @Param("ignored") AbsenceStatus ignored);
}
