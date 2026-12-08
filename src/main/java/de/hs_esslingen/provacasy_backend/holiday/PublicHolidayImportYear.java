package de.hs_esslingen.provacasy_backend.holiday;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "public_holiday_import_year")
public class PublicHolidayImportYear {

    @Id
    @Column(name = "year", nullable = false)
    private Short year;

    protected PublicHolidayImportYear() {
    }

    public PublicHolidayImportYear(int year) {
        this.year = (short) year;
    }
}
