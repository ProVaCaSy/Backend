# ProVaCaSy Backend

Backend der **Professoren Vacation Calendar System** (ProVaCaSy) Webanwendung der Fakultät Informationstechnik der Hochschule Esslingen. Das System verwaltet die Abwesenheiten (Urlaub, Dienstreisen, Konferenzen usw.) von Professorinnen und Professoren, damit Sekretariat und Dekanat jederzeit sehen, wer wann erreichbar ist.

Projekt im Studiengang Software Engineering (SWB 4), WS 26/27. Team: Osman Sallamaci, Tommy Luu, Dominique Sluga. Kunde: Prof. Dr. Jörg Nitzsche.

## Technologien

| Bereich | Technologie |
| --- | --- |
| Sprache / Framework | Java 21, Spring Boot 4.1.1, Maven |
| Datenbank | PostgreSQL 17 (nur PostgreSQL, keine H2), Schema über Flyway-Migrationen |
| Persistenz | Spring Data JPA / Hibernate |
| Authentifizierung | Keycloak 26.8.1 (OAuth2 Resource Server, Token-Prüfung über JWKS) |
| API | API-First mit OpenAPI (`src/main/resources/openapi/provacasy-api.yaml`), Interfaces und DTOs per OpenAPI Generator beim Maven-Build, Zalando-Richtlinien |
| Mapping | MapStruct |
| Mail | Spring Mail, ICS-Dateien (lokal: MailHog) |
| Feiertage | externe Feiertags-API, gespeichert in der Datenbank, Spring Cache |
| Qualität | GitHub Actions, SonarQube, JaCoCo |

## Funktionen

- Abwesenheiten anlegen, ändern und löschen (Professoren für sich selbst, Sekretariat und Dekanat auch für andere)
- Genehmigungsablauf: Professoren-Einträge sind zunächst offen, Einträge von Sekretariat/Dekanat sind sofort genehmigt, Anträge können abgelehnt werden
- Schutz vor Doppelbuchungen (Service-Prüfung und Constraint in der Datenbank)
- Urlaubstage ohne Wochenenden und Feiertage; 24.12. und 31.12. zählen als ganze Feiertage
- Urlaubskontingent (Standard 30 Tage), Überschreitung wird nicht blockiert, sondern in der Statistik markiert; Anpassung des Kontingents durch Sekretariat/Dekanat
- Statistik und Export
- Mail an die betroffene Person mit ICS-Datei und Kalenderlink beim Anlegen und Löschen
- Rollen: Professor, Sekretariat, Dekanat (aus den Keycloak-Gruppen `professors`, `staff`, `dekanat`)

## Projektstruktur

Basispaket `de.hse.provacasy`:

| Paket | Inhalt |
| --- | --- |
| `absence`, `entitlement`, `holiday`, `statistics`, `user` | Fachpakete mit Controllern, Services und den zugehörigen Datenklassen, Repositories und Mappern |
| `api`, `dto` | Aus OpenAPI generierte Schnittstellen und Java-Modelle mit dem Suffix `DTO` |
| `exception` | Exceptions und Fehlerbehandlung |
| `security` | Keycloak-Anbindung und Rollen |
| `config` | Technische Konfiguration |

Details und Regeln: [docs/architecture.md](docs/architecture.md).

## Lokal starten

Voraussetzungen: JDK 21, Maven, Docker.

1. Entwicklungsumgebung starten (PostgreSQL, Keycloak mit Realm `hse`, MailHog) mit der Compose-Datei `docker-compose.dev.yml` aus dem Deployment-Repository.
2. Backend starten:

   ```bash
   ./mvnw spring-boot:run
   ```

   Unter Windows (PowerShell): `.\mvnw.cmd spring-boot:run`

Das Backend läuft lokal auf http://localhost:8081, weil Keycloak in der Entwicklungsumgebung Port 8080 belegt. Im Container setzt `docker-compose.yml` den Port auf 8080.

Die Standardwerte in `application.properties` passen zur Entwicklungsumgebung. Sie lassen sich über Umgebungsvariablen überschreiben:

| Variable | Standard |
| --- | --- |
| `SERVER_PORT` | `8081` |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/provacasy` |
| `SPRING_DATASOURCE_USERNAME` | `provacasy` |
| `SPRING_DATASOURCE_PASSWORD` | `provacasy` |
| `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_ISSUER_URI` | `http://localhost:8080/realms/hse` |
| `SPRING_MAIL_HOST` | `localhost` |
| `SPRING_MAIL_PORT` | `1025` |
| `APP_MAIL_FROM` | `noreply@provacasy.test` |
| `APP_FRONTEND_URL` | Erste URL aus `APP_CORS_ALLOWED_ORIGINS`, lokal `http://localhost:5173` |

Das Datenbankschema legt Flyway beim Start an (`ddl-auto=validate`).

## Mailversand mit MailHog prüfen

1. Im Deployment-Repository `docker compose -f docker-compose.dev.yml up -d` ausführen und das Backend wie oben beschrieben starten.
2. Das Frontend mit `VITE_USE_MOCKS=false npm run dev` starten und über Keycloak als Professor anmelden.
3. Eine eigene Abwesenheit anlegen. In [MailHog](http://localhost:8025) die Nachricht „ProVaCaSy – Abwesenheit eingetragen“ öffnen. Empfänger, Zeitraum und Kalenderlink prüfen. Der Link enthält das Startdatum, zum Beispiel `/calendar?date=2026-12-17`.
4. Die noch offene Abwesenheit löschen. Die Nachricht „ProVaCaSy – Abwesenheit gelöscht“ geht an dieselbe Person.

Beide Nachrichten enthalten `abwesenheit.ics`. Beim Anlegen hat der Termin die Methode `REQUEST` und den Status `TENTATIVE`. Legt das Sekretariat oder Dekanat die Abwesenheit für eine andere Person an, erhält diese direkt einen bestätigten Termin (`CONFIRMED`).

Die Absage (`CANCEL`) verwendet dieselbe `UID` aus der Abwesenheits-ID. Die `SEQUENCE` entspricht beim Anlegen der Datenbankversion und bei der Absage der letzten Version plus eins. Bei ganztägigen Terminen bezeichnet `DTEND` den ersten Tag nach der Abwesenheit.

Das Backend versendet die Mail erst nach dem Datenbank-Commit. Bei einem Rollback entfällt der Versand. Bei SMTP-Fehlern bleibt die Änderung gespeichert. Das Backend protokolliert den Fehler und wiederholt den Versand nicht automatisch.

## Tests

```bash
./mvnw verify
```

Die Testpakete lassen sich einzeln ausführen.

```bash
./mvnw test -Dtest='**/unit/**/*Test.java'
./mvnw test -Dtest='**/web/**/*Test.java'
./mvnw test -Dtest='**/integration/**/*Test*.java'
```

Die Integrationstests benötigen Docker für die PostgreSQL-Testcontainer und für den Anwendungskontext eine konfigurierte PostgreSQL-Datenbank.

Die Mailtests in `AbsenceIntegrationTest` verwenden einen simulierten Mailversand und benötigen kein laufendes MailHog.

```bash
./mvnw test -Dtest=AbsenceIntegrationTest
```

## Lizenz

MIT
