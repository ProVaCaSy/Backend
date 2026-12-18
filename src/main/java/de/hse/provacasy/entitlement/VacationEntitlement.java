package de.hse.provacasy.entitlement;

import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapsId;
import jakarta.persistence.Table;

import de.hse.provacasy.user.User;

import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "vacation_entitlement")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VacationEntitlement {

    @EmbeddedId
    private VacationEntitlementId id;

    // user_id ist Teil des Schlüssels und zugleich Fremdschlüssel, @MapsId verhindert eine doppelte Spalte.
    @MapsId("userId")
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Setter
    @Column(name = "days", nullable = false)
    private Short days;

    public VacationEntitlement(User user, short year, short days) {
        this.id = new VacationEntitlementId(user.getId(), year);
        this.user = user;
        this.days = days;
    }

    // Über diesen Getter mappt MapStruct year ins DTO.
    public Short getYear() {
        return id.getYear();
    }
}
