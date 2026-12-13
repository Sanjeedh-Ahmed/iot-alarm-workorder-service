# AI usage

I used **Claude Code** as a coding assistant. I led the design and made the decisions; the AI wrote
code to that design and explained options when I asked.

## What I did

- **Data model design:** technicians are users, with one `users` table like the Facilio platform; work
  order history records *who* made each change; all times stored in UTC milliseconds; alarm rules are
  data, not code; one alarm gives at most one work order.
- **API design:** full CRUD for every resource; the work order lifecycle as separate actions (assign,
  start, close); `X-User-Id` to identify who acts; clear status codes (400, 401, 404, 409).
- **Code standards:** the structure I use at work: Context classes, thin controllers, service and
  repository layers, one exception type with error codes. Readable code over clever code.
- **Design changes during review:**
  - Spring Data JPA for the simple CRUD tables, plain SQL where the queries carry the logic.
  - Alarm rules always checked on the newest reading, so late messages are kept but cannot act on
    old data, and can still complete a 5-minute breach.
- **Reviewing and simplifying:** I reviewed each part and removed what wasn't needed or wasn't readable,
  e.g. a rate limiter, fake test classes, and a separate Dockerfile in favour of one compose file.

## What the AI did

- Wrote the code and tests to my design, and changed them when I asked.
- Explained options and trade-offs when I asked (e.g. JPA vs JdbcTemplate, how late messages behave).
- Ran the test suite and the live checks.

## How I checked it

- All 154 tests pass (against a real MySQL via Testcontainers).
- I ran the app in Docker and the simulator live: leak, FCU fault and 5-minute temperature alarms,
  with work orders created automatically and no duplicates on a second run.
