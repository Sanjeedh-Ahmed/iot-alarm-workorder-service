# Marina Tower – IoT + Maintenance Service

A small service for one building, Marina Tower. It receives sensor messages from 3 device vendors,
stores them as readings, raises alarms from configurable rules, and turns each new alarm into a
maintenance work order that technicians assign, start and close.

**Stack:** Java 17, Spring Boot 4, MySQL 8.4, Docker Compose. Spring Data JPA for the simple
CRUD tables, JdbcTemplate (plain SQL) for readings, alarms and work orders.

---

## 1. Run it

You need Docker. That's all.

```bash
cp .env.example .env        # then set DB_PASSWORD and API_KEY in .env
docker compose up           # starts MySQL, waits until it is ready, then starts the app
```

The app runs at `http://localhost:8080`. The first start takes 1–2 minutes (Maven downloads libraries
once). Tables and seed data are created automatically.

Every request needs the API key:

```bash
curl -H "X-API-Key: <API_KEY from .env>" http://localhost:8080/assets
```

| Command | What it does |
|---|---|
| `docker compose down` | stop everything |
| `docker compose down -v` | stop everything and delete the database (fresh start) |

If port 8080 is taken, set `APP_PORT=8081` in `.env`.

## 2. Demo: the simulator

```bash
./simulator/simulate.sh                                   # app on localhost:8080
BASE_URL=http://localhost:8081 ./simulator/simulate.sh    # app on another port
```

It pretends to be the 5 devices and sends, in each vendor's own format:

1. normal readings from all 5 devices → no alarms
2. a **water leak** on LEAK-201 → CRITICAL alarm + work order
3. an **FCU fault** (code 05) on FCU-302 → HIGH alarm + work order
4. **TMP-101 above 28 °C for more than 5 minutes** → MEDIUM alarm + work order
5. prints the active alarms and open work orders

It does not wait 5 real minutes: every message carries its own time, and the rule reads those times.
Run it a second time: no new alarms or work orders appear (no duplicates while an alarm is active).

Then walk a work order through its lifecycle (`X-User-Id` says who is acting):

```bash
H='-H X-API-Key:<key> -H Content-Type:application/json'
curl $H -H 'X-User-Id: 2' -X POST localhost:8080/work-orders/1/assign -d '{"technicianId": 4}'
curl $H -H 'X-User-Id: 4' -X POST localhost:8080/work-orders/1/start
curl $H -H 'X-User-Id: 4' -X POST localhost:8080/work-orders/1/close -d '{"notes": "Fixed the pipe joint"}'
curl $H localhost:8080/work-orders/1          # includes the full history: who did what, when
```

## 3. API

All endpoints need `X-API-Key`. Work order changes also need `X-User-Id`.

| Area | Endpoints |
|---|---|
| **Ingest** | `POST /ingest/{deviceType}` – `temperature`, `leak`, `fcu` |
| **Readings** | `GET /assets/{id}/readings?from=&to=` (epoch millis, newest first) · `GET /assets/{id}/latest` (newest value of each metric) |
| **Alarms** (read-only) | `GET /alarms?status=active` · `GET /alarms/{id}` |
| **Alarm rules** | `GET/POST /rules` · `GET/PUT/DELETE /rules/{id}` |
| **Work orders** | `GET /work-orders?status=&priority=` · `GET /work-orders/{id}` (with history) · `POST /work-orders` · `PUT /work-orders/{id}` · `POST /work-orders/{id}/assign` · `/start` · `/close` |
| **Assets** | `GET/POST /assets` · `GET/PUT/DELETE /assets/{id}` |
| **Asset types** | `GET/POST /asset-types` · `GET/PUT/DELETE /asset-types/{id}` |
| **Locations** | `/buildings`, `/floors?buildingId=`, `/rooms?floorId=` – each with `GET/POST` and `GET/PUT/DELETE /{id}` |
| **Users** | `GET/POST /users` · `GET/PUT/DELETE /users/{id}` |

**Device formats**

| Endpoint | Content-Type | Example body |
|---|---|---|
| `/ingest/temperature` | `application/json` | `{"devId":"TMP-101","ts":1796710500,"t":29.4,"bat":87}` – time in epoch seconds |
| `/ingest/leak` | `text/plain` | `LEAK-201\|2026-12-08T10:15:00Z\|1\|3.6V` – id, UTC time, state, battery |
| `/ingest/fcu` | `application/json` | `{"serial":"FCU-301","time":"2026-12-08 14:15:00","data":"01001A"}` – Gulf time (UTC+4); data = 3 hex bytes: fan, fault code, setpoint (`1A` = 26 °C) |

**Status codes** – 200 OK, 201 created, 204 deleted, 400 invalid input, 401 missing/wrong API key,
404 not found, 409 conflict (duplicate, wrong lifecycle step, still in use). Every error has the same JSON:

```json
{"timestamp":"…","status":409,"errorCode":"CONFLICT",
 "message":"Cannot close work order 7: it is OPEN, it must be IN_PROGRESS first","path":"/work-orders/7/close"}
```

## 4. How it works

```
device message
   │  POST /ingest/{type}
   ▼
Converter (one class per vendor)  ── bad message → 400, nothing stored
   │  readings: metric, value, unit, device time
   ▼
ReadingService ── saves the readings
   │
   ▼
AlarmService ── for each enabled rule on that metric, using the NEWEST reading:
   │              broken + no active alarm (+ held long enough) → raise alarm
   │              broken + active alarm                         → nothing (no duplicate)
   │              normal + active alarm                         → clear alarm
   ▼
WorkOrderService ── new alarm → work order (OPEN, priority = rule severity, created by System)
                    alarm cleared → note on the work order, which stays open
```

Saving the readings, the alarm and the work order happens in one transaction: all or nothing.

## 5. Decisions and assumptions

**Time**
- All times are stored as UTC epoch milliseconds: `ttime` = device time, `received_time` = server time.
- The FCU sends Gulf time (UTC+4) without a zone; it is converted to UTC on arrival.

**Alarms**
- Rules are data (table `alarm_rule`), managed through `/rules`: metric, operator (`> >= < <= = !=`),
  threshold, duration in minutes, severity. Seeded with the 4 rules from the brief (low battery is two
  rules: `battery < 20` % for temperature sensors, `battery_voltage < 3.0` V for the leak sensor).
- **The 5 minutes use device time, not the server clock.** "Broken for 5 minutes" = the time since the
  first bad reading after the last normal one.
- **Only the newest reading decides the alarm state.** Every reading is stored; the rules are checked on
  the newest reading for that device and metric. A late (out-of-order) message can never raise or clear
  an alarm from old data, but it still counts in the 5-minute check.
- **No duplicate alarms:** the code checks for an active alarm, and the database allows only one ACTIVE
  alarm per rule + asset (unique key on a generated column), so two messages at the same moment cannot
  both raise one.
- Rules are disabled, not deleted, once they have alarms (`DELETE` → 409). Disabling a rule clears its
  active alarms.

**Work orders**
- One alarm → at most one work order (`alarm_id` is unique).
- Lifecycle: OPEN → ASSIGNED → IN_PROGRESS → CLOSED, forward only. Any other move → 409 with a message
  that says what is needed. Closing needs notes.
- When the alarm clears, a note is added but the work order is **not** closed: a technician decides.
- Every change is recorded in `work_order_history` with who did it and when.
- Work orders are never deleted: a maintenance record must stay.

**Users**
- Technicians are users (`users` table, role TECHNICIAN + skill). Seeded: System, Facility Admin,
  Ahmed (HVAC), Ravi (Plumbing).
- The caller says who they are with `X-User-Id`. There is no login or role check (out of scope).

**Data**
- One building (Marina Tower), but buildings, floors and rooms are tables with full CRUD.
- An asset sits at building, floor or room level. Device ids must start with their type's prefix
  (`TMP-`, `LEAK-`, `FCU-`).
- Assets, users, rules, locations and asset types cannot be deleted while something refers to them (409).
- Devices are trusted (assumption from the brief); the API key protects the endpoints.

**Code**
- Spring Data JPA for the 6 simple CRUD tables (building, floor, room, users, asset_type, alarm_rule).
- JdbcTemplate with explicit SQL for readings, alarms, work orders and assets, where the queries carry
  the logic (time windows, latest per metric, guarded status updates, joins).
- Layers: controller (thin) → service (rules and validation) → repository (data access).

## 6. Tests

```bash
./mvnw test        # needs Docker: tests run against a real MySQL 8.4 (Testcontainers)
```

154 tests, including: each vendor format and bad messages (400), no duplicate alarms, the 5-minute
rule, late messages, auto-clear with a note, the full work order lifecycle and its 409s, CRUD and
"still in use" deletes, and the API key (401).

## 7. Project layout

```
src/main/java/com/marinatower/
  common/           errors, exception handler, API key filter, time helpers
  ingest/           POST /ingest + one converter per vendor
  reading/          readings: storage and read API
  modules/
    alarm/          rules + alarm engine
    workorder/      work orders + history
    asset/          assets + asset types
    location/       buildings, floors, rooms
    user/           users
simulator/simulate.sh
docker-compose.yml
```

Each module: `context/` (data classes), `dto/` (request bodies), `repo/`, `service/`, `controller/`.

## 8. What I would add for production

- **Real login** (tokens or per-user keys) instead of trusting `X-User-Id`, plus role checks.
- **Rate limiting** at the API gateway, so a faulty device cannot flood the service.
- **Data access control**: a technician sees only the work orders assigned to them.
- **Paging** on list endpoints, and data retention / partitioning for the readings table.
- **Notifications** (e.g. to the assigned technician) when a work order is created or assigned.

## 9. AI usage

I used **Claude Code** as a coding assistant. I led the design and made the decisions; the AI wrote
code and tests to that design and ran the checks.

- **I did:** the data model, the API design, the code standards, and the design changes (JPA for simple
  CRUD, rules checked on the newest reading); I reviewed each part and removed what wasn't needed.
- **The AI did:** wrote the code and tests, explained trade-offs when asked, ran the tests and live checks.
- **Checked by:** 154 passing tests on a real MySQL, and a live simulator run in Docker.

Full note: [AI_USAGE.md](AI_USAGE.md)
