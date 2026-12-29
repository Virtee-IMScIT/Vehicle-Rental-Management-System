# Testing report (v6.1)

## Environment where v6.1 was prepared
Linux sandbox with OpenJDK 21 (**headless** JRE), **no MySQL/MariaDB server, no Maven, no network, no display**.
Consequences, stated plainly:
- The application was compiled and all logic that does not need a database was tested.
- **No SQL was executed against a real MySQL server, no Swing window was opened, `mvn clean package` was not run.**
- The database-backed tests (including the concurrent-booking test) were written, compile, and were run only far enough to confirm
  that they refuse to run without a database. They have **not** produced a pass/fail result for the booking logic.

## Results actually obtained

| Check | Command | Actual result |
|---|---|---|
| Compile all sources | `./build.sh` (JDK 21, `-source 11`) | 50 source files, 0 errors |
| Logic / validation / permission / config / bill tests | `./run-tests.sh` | **194 passed, 0 failed** (125 from v6 + 69 new) |
| Fresh-extraction check | unzip the ZIP elsewhere, `./run-tests.sh` | 194 passed, 0 failed (repeated after the final packaging) |
| Database integration tests | `./run-integration-tests.sh` | **Not run** - prints `SKIPPED - no database reachable, NOTHING WAS TESTED`, exit code 2 |
| MySQL connectivity | `DBConnection.checkConnection()` | No server available. Verified only the error paths with the real driver: no config → "not configured"; unreachable port → "Cannot reach the MySQL server"; driver missing → clear message; password never in any message |
| Maven | `mvn clean package` | **Not run** (Maven not installed, no network). `pom.xml` checked for well-formed XML only; its two dependency versions match the bundled jars (mysql-connector-j 8.0.33, bcprov 1.77) |
| Application launch / user roles / payment & billing screens | - | **Not possible here** (no display, no database). Payment *rules* and bill text are covered by unit tests; the screens are not |

### What the 69 new tests cover (all pure logic, no database)
- **Date rules** (`AvailabilityRules`): identical / partial / enclosing / adjacent bookings; same-day turnover; maintenance windows
  (inclusive end day, open-ended, overran jobs); and a 20,000-pair randomised check that the interval-overlap rule used by the application is
  exactly "the two bookings share a night" - the rule the `booking_days` primary key enforces in the database.
- **Status rules** (`StatusRules`): allowed/refused maintenance transitions; physical vehicle status after pick-up, return and maintenance changes.
- **Scenario model** (clearly labelled *logic-level, not the database*; it runs the same pure rules the DAOs use): (1) book an available vehicle,
  (2) book a globally *Rented* vehicle for non-overlapping future dates, (3) reject overlapping bookings, (4) reject maintenance conflicts in both
  directions, (5) cancel, (6) complete, (7) 3,000 random request sequences never yield two bookings sharing a night, (8) availability after each change.
- **Static checks**: booking creation no longer sets the vehicle to Rented; it inserts `booking_days`; the SQL has the primary key and the new column.

### What `test/IntegrationTest.java` covers (needs MySQL - NOT yet run)
The eight scenarios you listed, against the real database and DAOs: 1 booking an available vehicle (+ customer isolation, verified/unverified advance);
2 booking a vehicle that is globally *Rented* for non-overlapping future dates; 3 overlapping bookings rejected (and the database rejecting a duplicate
night directly, error 1062); 4 maintenance conflicts (both directions, transitions, in-progress job, delete); 5 cancel; 6 complete (incl. late fine);
7 **concurrent booking attempts** (8 threads on identical dates → exactly one winner; 10 threads on shifted overlapping dates → no night reserved twice);
8 availability after booking/maintenance changes. **Please run it** (`./run-integration-tests.sh`, ideally on a scratch database) and send me any failure.

## Please verify manually (needs MySQL 8 + a display)
Run `sql/vrms_database.sql` (new tables/columns - drop the old demo database first), configure `config/db.properties`, then `./run-integration-tests.sh`, then `./run.sh` and tick:

**Setup** - [ ] script runs twice without errors - [ ] app starts; wrong DB password shows the "Database login failed" message and exits

**Availability (new)**
- [ ] Customer Dashboard: change From/To + Filter → statuses change (Available / Reserved / Maintenance)
- [ ] Book vehicle X for next week as customer1; as customer2 the same dates show *Reserved*, other dates *Available*
- [ ] Staff: confirm pick-up of a booking that starts today → vehicle shows *Rented*; another customer can still book it for later dates
- [ ] Cancel a booking → the dates become bookable again; completing a booking → vehicle *Available*, dates freed
- [ ] Maintenance: schedule a job over an existing booking → refused with the booking listed; schedule in a free period → bookings in it refused;
      start / complete flow; "Complete" on a Scheduled job is refused; vehicle out on rent cannot be started on maintenance
- [ ] Two app windows (or two machines) booking the same vehicle/dates at once → one succeeds, the other gets the "already reserved / just confirmed" message

**Everything from the v6 checklist still applies** - [ ] login/lock-out/captcha - [ ] registration - [ ] change password (all roles) - [ ] customer isolation
- [ ] customers / vehicles / users CRUD with confirmations - [ ] payments: partial, over-balance refused, duplicate blocked, verify / reject
- [ ] bills (verified vs awaiting verification, late fine) - [ ] reports - [ ] `SELECT username, password FROM users;` shows only `$2y$10$…` hashes

Known untested artefacts: `build.bat` / `run.bat` (Windows), `pom.xml` (Maven), behaviour on JDK 11 itself (compiled with JDK 21 using `-source 11`), and all screenshots.
