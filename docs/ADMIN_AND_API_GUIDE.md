# Meeting Management System (MMS) — Admin, Security & Deployment Guide (v1.5.0)

This guide is for system administrators, backend engineers, and DevOps teams deploying, configuring, securing, and troubleshooting the **Meeting Management System** Spring Boot API.

> **Companion Docs**: [Backend README](../README.md) • [Frontend Repository](https://github.com/VibolSen/frontend_meeting) • [End-User Guide](https://github.com/VibolSen/frontend_meeting/blob/master/docs/USER_GUIDE.md)

---

## Table of Contents
1. [Environment & Database Setup](#1-environment--database-setup)
2. [Configuration & Secrets Management](#2-configuration--secrets-management)
3. [Seeded Accounts & First-Time Setup](#3-seeded-accounts--first-time-setup)
4. [Authentication, RBAC & Kiosk Security Matrix](#4-authentication-rbac--kiosk-security-matrix)
5. [Background Schedulers & Automated Jobs](#5-background-schedulers--automated-jobs)
6. [Telegram Bot, SMTP Mail & Calendar Sync Setup](#6-telegram-bot-smtp-mail--calendar-sync-setup)
7. [Build, Testing & Production Deployment](#7-build-testing--production-deployment)
8. [Troubleshooting & Health Checks](#8-troubleshooting--health-checks)

---

## 1. Environment & Database Setup

### System Requirements
- **Java**: JDK 25+ (`JAVA_HOME` configured)
- **Database**: MySQL 8.0+ (or MySQL 9.x) listening on `localhost:3306`
- **Build Tool**: Included Maven Wrapper (`.\mvnw.cmd` on Windows, `./mvnw` on Linux/macOS)

### Database Provisioning
The JDBC connection URL includes `createDatabaseIfNotExist=true`, and Hibernate (`spring.jpa.hibernate.ddl-auto=update`) automatically creates and updates all **40 entity tables** on startup. For production environments:
1. Create a dedicated least-privilege MySQL user for the `meetingmanagements` schema.
2. Enable TLS (`useSSL=true`) and set `spring.jpa.hibernate.ddl-auto=validate` once your schema migrations are managed externally.

---

## 2. Configuration & Secrets Management

`src/main/resources/application.properties` automatically loads optional local overrides from:
```properties
spring.config.import=optional:classpath:application-local.properties
```

`application-local.properties` is listed in `.gitignore`. **Never commit production secrets** (database passwords, JWT secrets, Telegram bot tokens, or SMTP passwords) into `application.properties`.

### Recommended Environment Variables (Production)
| Variable | Purpose | Recommended Production Value |
| :--- | :--- | :--- |
| `DB_USERNAME` | MySQL username | Dedicated service user (not `root`) |
| `DB_PASSWORD` | MySQL password | Strong secret from vault/env |
| `JWT_SECRET` | HS512 JWT signing key | Random 64+ character hex/base64 secret |
| `JWT_EXPIRATION_MS` | Access token TTL (ms) | `86400000` (24h) or shorter (`3600000`) |
| `CORS_ALLOWED_ORIGINS` | Allowed frontend origins | Comma-separated production URL(s), e.g. `https://meetings.company.com` |
| `KIOSK_TOKEN` | Doorway tablet header (`X-Kiosk-Token`) | Strong random token matching `NEXT_PUBLIC_KIOSK_TOKEN` |
| `UPLOAD_DIR` | Attachment storage directory | Persistent mounted volume path |
| `TELEGRAM_BOT_ENABLED` | Enable Telegram notifications | `true` or `false` |
| `TELEGRAM_BOT_TOKEN` | BotFather API token | Secret token from `@BotFather` |
| `TELEGRAM_BOT_USERNAME` | Telegram bot handle | Your bot username (without `@`) |
| `TELEGRAM_DEFAULT_CHAT_ID` | Default Facilities alert channel/chat | Admin/Facilities group chat ID |
| `MAIL_ENABLED` | Enable SMTP email alerts | `true` when SMTP is configured |

---

## 3. Seeded Accounts & First-Time Setup

On initial boot against an empty database, `DataInitializer` seeds default departments, sample rooms, inventory materials, and demo accounts for local testing.

> **Production Checklist**: Immediately change default passwords or disable/delete seeded demo accounts before exposing the application beyond localhost.

Public self-registration (`POST /api/auth/register`) is intentionally disabled; all accounts must be provisioned by an `ADMIN` via `POST /api/users` or Excel/CSV import in the frontend Admin console.

---

## 4. Authentication, RBAC & Kiosk Security Matrix

### Auth Mechanisms
1. **JWT Bearer Authentication** (`Authorization: Bearer <token>`): Validated by `JwtAuthenticationFilter` with `tokenVersion` checks so `POST /api/auth/revoke-sessions` immediately invalidates older tokens.
2. **Room Kiosk Token** (`X-Kiosk-Token: <token>`): Grants `ROLE_KIOSK` strictly for doorway tablet actions (check-in, end early, ad-hoc booking, and room issue reporting).

### Role Permissions Matrix
| Endpoint Group | Public | `KIOSK` | `EMPLOYEE` | `ORGANIZER` | `SUPPORT_STAFF` | `ADMIN` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `/api/auth/login`, `/api/system/info`, `/api/system/settings` | Yes | Yes | Yes | Yes | Yes | Yes |
| `/api/rooms/{id}/display-status`, `/api/calendar-sync/feed/{userId}.ics` | Yes | Yes | Yes | Yes | Yes | Yes |
| Meetings read/create, RSVP, collaboration, waitlist, find-a-time | No | Limited* | Yes* | Yes | Yes | Yes |
| `POST /api/rooms/{roomId}/issues` | No | Yes | Yes | Yes | Yes | Yes |
| `GET /api/staff/me/assignments`, `/api/staff/shifts` | No | No | No | No | Yes | Yes |
| `PATCH /api/meetings/{id}/approve`, `/reject` | No | No | No | No | No | Yes |
| Rooms/Materials/Staff/Departments/Users CRUD | No | No | Read | Read | Read | Full |
| `/api/analytics/**`, `/api/audit-logs/**`, `/api/governance/**`, `/api/developer/**` | No | No | No | No | No | Yes |
| `/api/telegram/config`, `/api/telegram/test`, `/api/privacy/retention-purge` | No | No | No | No | No | Yes |

*\*Non-admin users with `bookingAccess = VIEW_ONLY` cannot create meetings; non-admin users cannot impersonate another organizer or access another user's private `telegramChatId` or notifications.*

### Built-In Security Guarantees
- **Centralized PII Masking**: `UserService.mapToDTO()` masks `telegramChatId` across all user and nested meeting DTO responses unless the caller is `ADMIN` or the record owner.
- **IDOR Protection**: Notifications, Telegram user preferences, meeting edits/cancellations, RSVPs, waitlists, and issue reporter attribution verify caller identity from `SecurityContextHolder`.
- **Clean Error Responses**: `GlobalExceptionHandler` maps validation, bad requests (`400`), auth failures (`401`), access denials (`403`), missing resources/routes (`404`), unsupported methods (`405`), unacceptable media types (`406`), and conflicts/FK violations (`409`) cleanly without leaking SQL schema internals.

---

## 5. Background Schedulers & Automated Jobs

- **`MeetingAutoReleaseScheduler`**: Periodically checks confirmed meetings that passed the configured check-in grace period without check-in, auto-releases the room, restores reserved equipment, and notifies the organizer.
- **`MeetingReminderScheduler`**: Sends pre-meeting reminders across configured channels (`IN_APP`, `EMAIL`, `TELEGRAM`) according to each user's reminder lead time.
- **`DailyDigestAndEscalationScheduler`**: Dispatches daily schedule summaries and escalates overdue action items / setup tasks.

---

## 6. Telegram Bot, SMTP Mail & Calendar Sync Setup

### Telegram Bot
1. Create a bot via `@BotFather` and copy the bot token.
2. Set `TELEGRAM_BOT_TOKEN` and `TELEGRAM_BOT_USERNAME` in environment variables or `application-local.properties` (or configure live via **Admin → Settings → Notifications**).
3. To enable interactive commands (`/help`, `/status`, `/tasks`, `/book`, `/rsvp`, `/cancel`), register your public HTTPS webhook URL with Telegram pointing to:
   ```text
   https://<your-domain>/api/telegram/webhook
   ```
4. Test commands locally anytime as an Admin using `POST /api/telegram/webhook/simulate`.

### SMTP Email
Set `MAIL_ENABLED=true` and configure `spring.mail.host`, `spring.mail.port`, `spring.mail.username`, and `spring.mail.password` in `application-local.properties` or environment variables.

### Calendar Sync
- Every user's live iCalendar feed is available at `GET /api/calendar-sync/feed/{userId}.ics`.
- Note: Use `Accept: text/calendar` or `Accept: */*` (sending `Accept: application/json` returns `406 Not Acceptable`).

---

## 7. Build, Testing & Production Deployment

### Run Full Clean Build & Tests
```powershell
# Windows
.\mvnw.cmd clean test

# Build executable JAR
.\mvnw.cmd clean package -DskipTests
```

### Run Production JAR
```bash
java -jar target/meetingManagements-1.5.0.jar
```

### Recommended Reverse Proxy Settings
- Terminate HTTPS at Nginx, Caddy, or a cloud load balancer.
- Set `client_max_body_size 15M;` to match `spring.servlet.multipart.max-request-size=12MB`.
- Forward `X-Forwarded-For` and `X-Forwarded-Proto` headers for accurate audit log IP attribution.

---

## 8. Troubleshooting & Health Checks

- **Health Endpoint**: `GET http://localhost:8080/actuator/health` (returns `{"status":"UP"}`).
- **Port `8080` Already in Use**: Check what process holds port `8080` (`netstat -ano | findstr :8080` on Windows or `lsof -i :8080` on macOS/Linux) and stop any conflicting service/Docker container, or override with `--server.port=8081`.
- **CORS Blocked in Browser**: Add your frontend origin to `CORS_ALLOWED_ORIGINS` (e.g. `http://localhost:3000,https://your-frontend.example.com`).
- **MySQL Connection Refused**: Verify MySQL is running on port `3306` and credentials in `application-local.properties` or `DB_USERNAME` / `DB_PASSWORD` match your database.
- **Attachments Not Persisting Across Redeploys**: Point `UPLOAD_DIR` to a persistent directory outside the ephemeral container/build folder.
