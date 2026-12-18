package de.hse.provacasy.absence;

import java.time.Instant;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import de.hse.provacasy.user.User;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "absence")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Absence {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", nullable = false, updatable = false)
    private Long id;

    @Setter
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Setter
    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Setter
    @Column(name = "title")
    private String title;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_from", nullable = false, updatable = false)
    private User createdFrom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_from")
    private User updatedFrom;

    // Die Spalte hat den PostgreSQL Typ absence_status, ohne NAMED_ENUM schickt Hibernate Text.
    @Setter
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "status", nullable = false)
    private AbsenceStatus status;

    // Dient zugleich als SEQUENCE der ICS Datei.
    @Version
    @Column(name = "version", nullable = false)
    private Short version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    // Kein @UpdateTimestamp: absence_updated_check erlaubt updated_at nur zusammen mit updated_from.
    @Column(name = "updated_at")
    private Instant updatedAt;

    public Absence(User user, User createdFrom, LocalDate startDate, LocalDate endDate, String title, AbsenceStatus status) {
        this.user = user;
        this.createdFrom = createdFrom;
        this.startDate = startDate;
        this.endDate = endDate;
        this.title = title;
        this.status = status;
    }

    public void markUpdated(User updatedFrom) {
        this.updatedFrom = updatedFrom;
        this.updatedAt = Instant.now();
    }
}
