package de.hs_esslingen.provacasy_backend.user;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {
    List<User> findByFacultyMemberTrueOrderByLastNameAscFirstNameAscIdAsc();

    // Suche für die Personenauswahl des Sekretariats (GET /api/users?search=).
    // lower(...) auf beiden Seiten: Groß und Kleinschreibung spielt keine Rolle.
    // concat('%', :term, '%'): Der Suchtext darf irgendwo im Namen stehen ("ost" findet "Jost").
    // Der volle Name ("Klaus Jost") wird mit durchsucht, damit auch Vor- und Nachname zusammen passen.
    // Nur Mitglieder der Fakultät: Studierende und Gäste tauchen nicht auf.
    @Query("""
            select u from User u
            where u.facultyMember = true
              and (lower(u.firstName) like lower(concat('%', :term, '%'))
                or lower(u.lastName) like lower(concat('%', :term, '%'))
                or lower(concat(u.firstName, ' ', u.lastName)) like lower(concat('%', :term, '%')))
            order by u.lastName, u.firstName, u.id
            """)
    List<User> searchFacultyMembers(@Param("term") String term);
}
