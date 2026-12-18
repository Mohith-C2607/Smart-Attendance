# attendance-backend

Spring Boot 3.3 / Java 17 REST + STOMP API for the AR Smart Attendance System.
Talks to PostgreSQL and to `attendance-ai`. Biometric templates are stored AES-256-GCM encrypted; face images are never stored.

## Run

    export DB_USER=... DB_PASSWORD=... JWT_SECRET=$(openssl rand -base64 48) TEMPLATE_KEY=$(openssl rand -base64 32)
    export AI_INTERNAL_KEY=... ADMIN_EMAIL=you@example.com ADMIN_PASSWORD=...   # first start only
    mvn spring-boot:run          # Flyway creates/updates the schema on start
    mvn test

The app refuses to start if a required secret is missing or too short.

## Existing database
`V1__baseline.sql` runs with `baseline-version=0`. It creates every new table and, for `users`, only adds
`status` (existing accounts become ACTIVE) and `created_at`. **Back up first.** `ddl-auto` is now `validate`,
so a mismatch between an entity and a column fails at startup with a clear message. Review your existing ADMIN rows
once: public registration used to be able to create them.

## Endpoints (all under /api, JWT Bearer except login/register)
| Area | Calls | Who |
| --- | --- | --- |
| Auth | `POST auth/login`, `POST auth/register` (creates a PENDING Teacher), `GET auth/me`, `POST auth/change-password` | all |
| Users | `GET/POST users`, `PATCH users/{id}/status` (approve = ACTIVE, or DISABLED), `POST users/{id}/reset-password` | Admin |
| Classes | `GET classes`, `GET classes/{id}`, `POST/PUT/DELETE classes` (DELETE archives), `PUT classes/{id}/teachers`, `GET/POST classes/{id}/students`, `DELETE classes/{id}/students/{sid}` | read: assigned Teacher or Admin; write: Admin |
| Students | `GET students?q=&page=&size=`, `GET/PUT students/{id}`, `POST students`, `POST students/import` (CSV: roll_no,name,email), `POST students/{id}/enroll` (images x3-5, `consent=true`, optional `force`), `DELETE students/{id}/template` | read: scoped; write: Admin |
| Sheets | `GET sheets` (the teacher's sessions with their saved Excel sheet), `POST sheets/session/{id}` (build, save, replace), `GET sheets/session/{id}/file` (download .xlsx) | session access |
| Sessions | `POST sessions/{id}/detect` (boxes only, for the 1 s live view), `POST sessions`, `GET sessions?classId=`, `GET sessions/{id}`, `POST sessions/{id}/scan` (image), `POST sessions/{id}/finalize`, `GET sessions/{id}/audit` | assigned Teacher or Admin |
| Attendance | `PATCH attendance/{id}` `{status, reason}` | session owner or Admin |
| Reports | `GET reports/classes/{id}?from=&to=&min=&format=json\|csv\|pdf`, `GET reports/dashboard` | class access / Admin |
| Live | WebSocket `/ws`, STOMP header `Authorization: Bearer <jwt>`, subscribe `/topic/sessions/{id}` | assigned Teacher or Admin |

Errors are always `{status, message, timestamp}` plus an optional `code` (for example `DUPLICATE_FACE`, `AI_UNAVAILABLE`, `PENDING_APPROVAL`, `SESSION_FINALIZED`).

## Behaviour worth knowing
- A new session creates an ABSENT row for every active student; scans upgrade rows to PRESENT, keeping the highest score. A manual change always wins over later scans.
- Faces claimed twice for one student come back `flagged` and appear in the session's `review` list; nobody is auto-accepted.
- Report percentage = (PRESENT + LATE) / (PRESENT + LATE + ABSENT) over FINALIZED sessions; EXCUSED is left out.
- If `attendance-ai` runs a different model than a stored template, that template is skipped and reported as OUTDATED until the student is re-enrolled.
- Sessions older than 3 years are deleted nightly (`app.retention-years`).
- Login limit is kept in memory: 5 failures per 15 minutes per email and IP, on one instance. Behind a proxy, set `server.forward-headers-strategy=framework` so the real client IP is used.
