package de.hse.provacasy.entitlement;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VacationEntitlementRepository extends JpaRepository<VacationEntitlement, VacationEntitlementId> {

    List<VacationEntitlement> findByIdYear(Short year);

    @Query("""
            select v from VacationEntitlement v
            where v.id.userId = :userId and v.id.year < :year
            order by v.id.year desc
            limit 1
            """)
    Optional<VacationEntitlement> findLatestBefore(@Param("userId") UUID userId, @Param("year") Short year);
}
