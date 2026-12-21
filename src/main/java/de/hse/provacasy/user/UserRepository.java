package de.hse.provacasy.user;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("select u from User u where u.facultyMember = true order by u.lastName, u.firstName, u.id")
    List<User> findFacultyMembers();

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
