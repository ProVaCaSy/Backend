-- A year is complete only after all holidays have been stored successfully.
CREATE TABLE public_holiday_import_year (
    year smallint PRIMARY KEY,
    CONSTRAINT public_holiday_import_year_check CHECK (year BETWEEN 2000 AND 9999)
);
