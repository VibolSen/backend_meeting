# Meeting Management System (MMS) — Enterprise Backend API (v1.5.0)

A centralized **Spring Boot 4.2.0** REST API service engineered to manage the complete lifecycle of enterprise corporate meetings: real-time zero-conflict room scheduling, multi-tier boardroom approvals with audit history, smart slot finding, room waitlists, blackout dates, recurring meeting series, collaboration tools (templates, time-boxed agendas, live polls, feedback, chat, meeting minutes & unified tasks), equipment & catering operations, support staff shift/workload orchestration, digital signage room kiosks, interactive Telegram bot commands, calendar `.ics` sync, and enterprise governance & security controls.

---

## 🔗 Companion Frontend Repository & Guides

This backend API is paired with the Next.js web application:

- **Frontend Repository**: 👉 **[VibolSen/frontend_meeting](https://github.com/VibolSen/frontend_meeting)** (Local: `../frontend_meeting`)
- **Backend Admin, Security & Deployment Guide**: 👉 **[`docs/ADMIN_AND_API_GUIDE.md`](./docs/ADMIN_AND_API_GUIDE.md)**
- **End-User Guide (Frontend)**: 👉 **[`docs/USER_GUIDE.md`](https://github.com/VibolSen/frontend_meeting/blob/master/docs/USER_GUIDE.md)**
- **Stack**: Next.js 16 (App Router), React 19, TypeScript, Tailwind CSS v4, Framer Motion
- **Default URL**: `http://localhost:3000`
- **Highlights**: Role-governed workspaces (`ADMIN`, `ORGANIZER`, `EMPLOYEE`, `SUPPORT_STAFF`), Right-Side Slide-Over 4-Step Booking Drawer, Master Timeline Gantt view, Sticky Settings & Developer Hub, Bilingual English/Khmer UI, and wall-mounted Room Kiosks (`/room-display/[roomId]`).
- **Quick Start**:
  ```bash
  git clone https://github.com/VibolSen/frontend_meeting.git
  cd frontend_meeting
  npm install
  npm run dev
  ```

---

## 🚀 Key Enterprise Capabilities

### 1. Real-Time Zero-Conflict Engine & Smart Scheduling
- Validates `[startTime, endTime)` intervals against active meetings, room maintenance status, and configured **Blackout Dates** (`/api/blackouts`).
- **Find-a-Time Solver** (`/api/scheduling/find-a-time`) recommends optimal conflict-free slots and rooms based on attendee availability and capacity.
- **Room Waitlist** (`/api/waitlist`) automatically promotes queued requests when an occupied room slot cancels.
- **Booking Delegates** (`/api/delegates`) and **Multi-Site / WCAG 2.1 AA Accessibility** room attributes (`siteName`, `timezone`, `wheelchairAccessible`, `hearingLoop`, `brailleSignage`).
- **Attendee Capacity Enforcement**: Prevents overbooking beyond physical room capacity.

### 2. Multi-Tier Approvals, Recurring Series & Governance
- **Dynamic Approval Threshold**: Standard rooms auto-confirm instantly; rooms meeting or exceeding the configured approval threshold route to `PENDING` for Admin review, with **spontaneous/last-minute auto-confirm** policy support.
- **Approval History Audit**: Tracks every approver, decision (`APPROVED`, `REJECTED`), timestamp, and comment (`GET /api/meetings/{id}/approvals`).
- **Recurring Meeting Engine**: Supports `DAILY`, `WEEKLY`, `BI_WEEKLY`, and `MONTHLY` series with pre-flight conflict preview (`POST /api/meetings/recurring/preview`) and optional conflict-skipping.
- **Policy Rules Engine** (`/api/governance/policy-rules`) and runtime **System Settings** (`/api/system/settings`).

### 3. Collaboration, Minutes (MOM) & Unified Task Model
- **Meeting Templates** (`/api/templates`), **Time-Boxed Agenda Builder** (`/api/meetings/{id}/agenda`), **Live Polls & Voting** (`/api/meetings/{id}/polls`), **Meeting Chat** (`/api/meetings/{id}/chat`), **Post-Meeting Feedback** (`/api/meetings/{id}/feedback`), **Minutes** (`/api/meetings/{id}/minutes`), and **Authenticated File Attachments** (`/api/meetings/{id}/attachments`).
- **Unified Tasks & Action Items** (`/api/actions`): Supports `ACTION_ITEM`, `SETUP`, `TEARDOWN`, and `SUPPORT` task types with overdue tracking and recurring carry-over.

### 4. Support Staff Portal, Operations & Facilities
- **Dedicated `SUPPORT_STAFF` Role**: Personal assignment inbox (`/api/staff/me/assignments`), shift management (`/api/staff/shifts`), weekly workload metrics (`/api/staff/workload`), and balanced staff auto-recommendation (`/api/staff/recommended`).
- **Operations Hub** (`/api/operations/*`): Vendor registry, catering orders, equipment check-out/return with overdue detection, and automated room housekeeping tasks.
- **Material Auto-Restoration**: Automatically restores reserved inventory when meetings cancel or end early.
- **Facility Room Issues** (`/api/rooms/{roomId}/issues`, `/api/issues`): High/Critical incidents automatically flag rooms `UNDER_MAINTENANCE` and dispatch facility alerts.

### 5. Digital Signage Kiosks, Calendar Sync & Interactive Telegram Bot
- **Room Display Kiosks**: Public live status endpoint (`GET /api/rooms/{id}/display-status`) plus dedicated `X-Kiosk-Token` header authorization for doorway tablet check-in, early end, ad-hoc booking, and issue reporting.
- **Calendar Sync**: Personal iCalendar feed (`GET /api/calendar-sync/feed/{userId}.ics`) and external Google/Outlook connection tracking (`/api/calendar-sync/connections`).
- **Multi-Channel Notifications** (`IN_APP`, `EMAIL`, `TELEGRAM`) with customizable templates, daily digests/escalations (`DailyDigestAndEscalationScheduler`), room auto-release (`MeetingAutoReleaseScheduler`), and interactive Telegram bot commands (`/book`, `/status`, `/rsvp`, `/cancel`, `/tasks`, `/help` via `/api/telegram/webhook`).

### 6. Enterprise Analytics, Events, Visitors, Security & Developer Platform
- **Analytics** (`/api/analytics/*`): Utilization overview, room/department breakdowns, peak heatmaps, **Cost & Chargeback**, **Meeting Load**, **CSV Export**, and **Scheduled Reports**.
- **Events & Visitor Management** (`/api/events`, `/api/visitors`): Multi-room event coordination, visitor passes with QR check-in/out, and live emergency headcount.
- **Security & Privacy** (`/api/privacy/*`, `/api/audit-logs`): TOTP **2FA**, **SSO** provider configuration, **GDPR Personal Data Export**, automated **Data Retention Purge**, private/confidential meeting masking, JWT session revocation, and centralized PII masking (`telegramChatId`).
- **Developer Platform** (`/api/developer/*`): Scoped API keys and outbound event webhooks.

---

## 🛠️ Technology Stack

| Layer | Technology | Version / Specification |
| :--- | :--- | :--- |
| **Language** | Java | JDK 25 |
| **Framework** | Spring Boot | 4.2.0 |
| **Security** | Spring Security & JWT | Bearer JWT (`ADMIN`, `ORGANIZER`, `EMPLOYEE`, `SUPPORT_STAFF`) + `X-Kiosk-Token` |
| **Persistence** | Spring Data JPA / Hibernate | Hibernate ORM 7.4.x (`40` JPA repositories) |
| **Database** | MySQL | 8.0+ |
| **Validation** | Jakarta Bean Validation | 3.0 |
| **HTTP Client** | Spring `RestClient` | Telegram Bot API & webhook dispatch |
| **Monitoring** | Spring Boot Actuator | `/actuator/health` |
| **Testing** | JUnit 5 & Mockito | Unit & Spring Boot context integration tests |

---

## 🗄️ Domain Model Overview (40 JPA Entities / Repositories)

- **Identity & Organization**: `Department`, `User`, `BookingDelegate`, `SystemSetting`, `PolicyRule`, `AuditLog`
- **Rooms, Scheduling & Approvals**: `Room`, `Meeting`, `RecurringSeries`, `MeetingAttendee`, `Approval`, `BlackoutDate`, `RoomWaitlist`, `RoomIssue`
- **Collaboration & Tasks**: `MeetingTemplate`, `AgendaItem`, `MeetingPoll`, `MeetingPollOption`, `MeetingPollVote`, `MeetingChatMessage`, `MeetingFeedback`, `MeetingMinutes`, `MeetingAttachment`, `ActionItem`
- **Logistics, Staff & Operations**: `Material`, `MeetingMaterial`, `Staff`, `MeetingStaff`, `StaffShift`, `Vendor`, `CateringOrder`, `EquipmentCheckout`, `HousekeepingTask`
- **Notifications, Calendar & Enterprise**: `Notification`, `NotificationTemplate`, `CalendarConnection`, `ScheduledReport`, `EventGroup`, `VisitorPass`, `ApiKeyRecord`, `WebhookEndpoint`

---

## 📡 REST API Reference

Base URL: `http://localhost:8080`

### 1. Auth & System (`/api/auth`, `/api/system`)
| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/auth/login` | Public | Authenticate credentials and issue JWT |
| `GET` | `/api/auth/me` | Authenticated | Current user profile & permissions |
| `POST` | `/api/auth/revoke-sessions` | Authenticated | Invalidate other active JWT sessions |
| `GET` | `/api/system/info` | Public | App version (`1.5.0`), environment & uptime |
| `GET` | `/api/system/settings` | Public | Public booking policies & operating hours |
| `GET` / `PUT` | `/api/system/settings/all`, `/batch` | Admin | Manage all runtime system settings |

### 2. Meetings, Approvals, Recurring & Collaboration (`/api/meetings`, `/api/actions`, `/api/templates`)
| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` / `POST` | `/api/meetings` | Authenticated | List or create meetings (with conflict & capacity checks) |
| `PUT` / `PATCH` | `/api/meetings/{id}`, `/cancel`, `/check-in`, `/end-early` | Organizer / Admin / Kiosk | Lifecycle actions & stock restoration |
| `PATCH` / `GET` | `/api/meetings/{id}/approve`, `/reject`, `/approvals` | Admin / Authenticated | Boardroom approval workflow & decision history |
| `POST` / `GET` / `PATCH` | `/api/meetings/recurring/preview`, `/recurring`, `/recurring/{seriesId}/cancel` | Authenticated | Recurring series preview, creation & cancellation |
| `PATCH` | `/api/meetings/{id}/attendee/{userId}/rsvp` | Attendee | Update RSVP (`ACCEPTED`, `DECLINED`) |
| `GET` / `POST` | `/api/meetings/{id}/minutes`, `/attachments`, `/agenda`, `/polls`, `/feedback`, `/chat` | Authenticated | Full meeting collaboration suite |
| `GET` / `POST` / `PATCH` / `DELETE` | `/api/actions/**`, `/api/meetings/{id}/actions` | Authenticated | Unified tasks (`ACTION_ITEM`, `SETUP`, `TEARDOWN`, `SUPPORT`) |
| `GET` / `POST` / `DELETE` | `/api/templates` | Authenticated / Admin | Reusable meeting templates |

### 3. Smart Scheduling & Calendar Sync (`/api/scheduling`, `/api/blackouts`, `/api/waitlist`, `/api/delegates`, `/api/calendar-sync`)
| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/scheduling/find-a-time` | Authenticated | Smart slot & room recommendation solver |
| `GET` / `POST` / `DELETE` | `/api/blackouts` | Authenticated / Admin | Facility blackout dates |
| `GET` / `POST` / `DELETE` | `/api/waitlist` | Authenticated | Room waitlist join & management |
| `GET` / `POST` / `DELETE` | `/api/delegates` | Authenticated | Assistant booking delegation |
| `GET` | `/api/calendar-sync/feed/{userId}.ics` | Public | Live iCalendar (`.ics`) feed |
| `GET` / `POST` / `DELETE` | `/api/calendar-sync/connections` | Authenticated | Google / Outlook calendar sync links |

### 4. Rooms, Kiosks, Issues, Logistics & Operations (`/api/rooms`, `/api/issues`, `/api/materials`, `/api/staff`, `/api/operations`)
| Method | Endpoint | Access | Description |
| :--- | :--- | :--- | :--- |
| `GET` / `POST` / `PUT` / `DELETE` | `/api/rooms`, `/api/rooms/{id}/availability`, `/api/rooms/available` | Authenticated / Admin | Room directory & real-time availability |
| `GET` | `/api/rooms/{id}/display-status` | Public | Wall-mounted room kiosk status & countdown |
| `POST` / `GET` / `PATCH` | `/api/rooms/{roomId}/issues`, `/api/issues`, `/api/issues/{id}/status` | Authenticated / Kiosk / Admin | Facility issue reporting & resolution |
| `GET` / `POST` / `PUT` / `DELETE` | `/api/materials`, `/api/staff`, `/api/staff/available` | Authenticated / Admin | Equipment inventory & support staff roster |
| `GET` / `POST` / `DELETE` | `/api/staff/me/assignments`, `/workload`, `/recommended`, `/shifts` | Support Staff / Authenticated | Support portal, shifts & workload balancing |
| `GET` / `POST` / `PUT` / `DELETE` | `/api/operations/vendors`, `/checkouts`, `/catering`, `/housekeeping` | Authenticated / Admin | Vendors, equipment checkout, catering & housekeeping |

### 5. Users, Notifications, Telegram, Analytics, Governance, Privacy, Events & Developer
| Domain | Base Path | Key Capabilities |
| :--- | :--- | :--- |
| **Users & Departments** | `/api/users`, `/api/departments` | User provisioning, roles, `FULL_ACCESS`/`VIEW_ONLY`, department quotas |
| **Notifications** | `/api/notifications` | In-app inbox, channel tracking (`IN_APP`/`EMAIL`/`TELEGRAM`), read status |
| **Telegram Bot** | `/api/telegram` | Status, Admin config, templates, test alerts, interactive `/webhook` |
| **Analytics & Audit** | `/api/analytics`, `/api/audit-logs` | Overview, heatmaps, cost/chargeback, meeting load, scheduled reports, CSV exports |
| **Governance & Privacy** | `/api/governance/policy-rules`, `/api/privacy` | Policy rule toggles, TOTP 2FA, SSO config, GDPR data export, retention purge |
| **Events, Visitors & Dev** | `/api/events`, `/api/visitors`, `/api/developer` | Multi-room events, visitor passes & emergency headcount, API keys & webhooks |

---

## ⚙️ Configuration & Environment Variables

Base configuration lives in `src/main/resources/application.properties` and automatically imports optional local overrides from `application-local.properties` (git-ignored):

```properties
server.port=8080

# Database
spring.datasource.url=jdbc:mysql://localhost:3306/meetingmanagements?createDatabaseIfNotExist=true&useSSL=false&serverTimezone=UTC&allowPublicKeyRetrieval=true
spring.datasource.username=${DB_USERNAME:root}
spring.datasource.password=${DB_PASSWORD:your_db_password}

# JWT Security
jwt.secret=${JWT_SECRET:replace_with_a_strong_64_char_secret}
jwt.expiration-ms=${JWT_EXPIRATION_MS:86400000}

# CORS & Uploads
app.cors.allowed-origins=${CORS_ALLOWED_ORIGINS:http://localhost:3000,http://127.0.0.1:3000}
app.upload.dir=${UPLOAD_DIR:uploads}

# Kiosk Gateway Token
app.kiosk.token=${KIOSK_TOKEN:mms-kiosk-local-token}

# Telegram & Mail (Optional)
telegram.bot.enabled=${TELEGRAM_BOT_ENABLED:true}
telegram.bot.token=${TELEGRAM_BOT_TOKEN:}
telegram.bot.username=${TELEGRAM_BOT_USERNAME:MMS_Meeting_Alert_Bot}
telegram.bot.default-chat-id=${TELEGRAM_DEFAULT_CHAT_ID:}
mail.enabled=${MAIL_ENABLED:false}
```

> **Security Note:** Store production or personal credentials in environment variables or a git-ignored `src/main/resources/application-local.properties` file rather than committing secrets to version control.

---

## 🔨 Build, Test & Run

### Prerequisites
- **JDK 25** (`JAVA_HOME` configured)
- **MySQL 8.0+** running on port `3306`

### Commands
```powershell
# Run clean compilation and test suite
.\mvnw.cmd clean test

# Start the backend server (Windows)
.\mvnw.cmd spring-boot:run

# Linux / macOS
./mvnw spring-boot:run
```

Once running:
- API Root: `http://localhost:8080`
- System Info: `http://localhost:8080/api/system/info`
- Health Check: `http://localhost:8080/actuator/health`
- Frontend App: `http://localhost:3000` (see **[VibolSen/frontend_meeting](https://github.com/VibolSen/frontend_meeting)**)
