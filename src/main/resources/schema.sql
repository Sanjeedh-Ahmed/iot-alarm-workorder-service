-- Marina Tower database schema (MySQL 8).
-- Spring runs this file on every startup (spring.sql.init.mode=always),
-- so every statement must be safe to re-run: CREATE TABLE IF NOT EXISTS.
-- All times are BIGINT epoch milliseconds in UTC, like bmsconsole.

-- ---------------------------------------------------------------------------
-- Portfolio hierarchy: Building -> Floor -> Room
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS building (
    id   BIGINT       NOT NULL AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_building_name (name)
);

CREATE TABLE IF NOT EXISTS floor (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    building_id BIGINT       NOT NULL,
    name        VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_floor_name (building_id, name),
    -- Lets room/asset reference "this floor in this building" as a pair (see below).
    UNIQUE KEY uk_floor_building (id, building_id),
    CONSTRAINT fk_floor_building FOREIGN KEY (building_id) REFERENCES building (id)
);

CREATE TABLE IF NOT EXISTS room (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    floor_id    BIGINT       NOT NULL,
    building_id BIGINT       NOT NULL,  -- copied from the floor, kept for simple queries
    name        VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_room_name (floor_id, name),
    UNIQUE KEY uk_room_floor (id, floor_id),
    -- The pair (floor_id, building_id) must exist in floor, so a room can never
    -- claim a building different from its floor's building.
    CONSTRAINT fk_room_floor FOREIGN KEY (floor_id, building_id) REFERENCES floor (id, building_id)
);

-- ---------------------------------------------------------------------------
-- Assets
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS asset_type (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    code             VARCHAR(30)  NOT NULL,   -- TEMPERATURE, LEAK, FCU
    name             VARCHAR(100) NOT NULL,
    device_id_prefix VARCHAR(20)  NOT NULL,   -- every device id of this type starts with it
    ingest_type      VARCHAR(30)  NOT NULL,   -- converter / endpoint: /ingest/{ingest_type}
    PRIMARY KEY (id),
    UNIQUE KEY uk_asset_type_code (code),
    UNIQUE KEY uk_asset_type_prefix (device_id_prefix)
);

-- An asset is mapped to ONE level of the hierarchy: a building, a floor or a room.
--   room_id set  -> floor_id and building_id are that room's floor and building
--   floor_id set -> building_id is that floor's building
--   only building_id set -> mapped to the building itself
CREATE TABLE IF NOT EXISTS asset (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    device_id   VARCHAR(64)  NOT NULL,
    asset_type_id BIGINT     NOT NULL,
    name        VARCHAR(100) NOT NULL,
    building_id BIGINT       NOT NULL,
    floor_id    BIGINT       NULL,
    room_id     BIGINT       NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_asset_device_id (device_id),
    CONSTRAINT fk_asset_type     FOREIGN KEY (asset_type_id) REFERENCES asset_type (id),
    CONSTRAINT fk_asset_building FOREIGN KEY (building_id) REFERENCES building (id),
    -- Floor must belong to the asset's building, room to the asset's floor.
    CONSTRAINT fk_asset_floor    FOREIGN KEY (floor_id, building_id) REFERENCES floor (id, building_id),
    CONSTRAINT fk_asset_room     FOREIGN KEY (room_id, floor_id)     REFERENCES room (id, floor_id),
    -- A room-level asset must also carry its floor (otherwise fk_asset_room is not checked).
    CONSTRAINT chk_asset_room_needs_floor CHECK (room_id IS NULL OR floor_id IS NOT NULL)
);

-- ---------------------------------------------------------------------------
-- Readings: one row per metric value (a new metric needs no schema change)
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS reading (
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    asset_id      BIGINT      NOT NULL,
    metric        VARCHAR(50) NOT NULL,
    value         DOUBLE      NOT NULL,
    unit          VARCHAR(10) NULL,
    ttime         BIGINT      NOT NULL,   -- device time, UTC millis: what rules use
    received_time BIGINT      NOT NULL,   -- server time, UTC millis: shows late / out-of-order data
    PRIMARY KEY (id),
    -- Every main query is "this asset + metric, by time": history, latest, 5-minute rule.
    KEY idx_reading_asset_metric_ttime (asset_id, metric, ttime),
    CONSTRAINT fk_reading_asset FOREIGN KEY (asset_id) REFERENCES asset (id)
);

-- ---------------------------------------------------------------------------
-- Alarm rules: stored as data, managed through the /rules API.
-- One condition per rule: <metric> <operator> <threshold>, optionally held for
-- duration_minutes (measured with reading times, not arrival time).
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS alarm_rule (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    name             VARCHAR(100) NOT NULL,
    metric           VARCHAR(50)  NOT NULL,   -- reading metric, e.g. temperature
    operator         VARCHAR(5)   NOT NULL,   -- >, >=, <, <=, =, !=
    threshold        DOUBLE       NOT NULL,
    duration_minutes INT          NOT NULL DEFAULT 0,   -- 0 = alarm on the first bad reading
    severity         VARCHAR(20)  NOT NULL,   -- CRITICAL, HIGH, MEDIUM, LOW
    enabled          BOOLEAN      NOT NULL DEFAULT TRUE,  -- rules are disabled, never deleted
    PRIMARY KEY (id),
    UNIQUE KEY uk_alarm_rule_name (name),
    KEY idx_alarm_rule_metric (metric)
);

-- ---------------------------------------------------------------------------
-- Alarms: one row per problem, from when it is raised until it clears.
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS alarm (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    rule_id      BIGINT       NOT NULL,
    asset_id     BIGINT       NOT NULL,
    severity     VARCHAR(20)  NOT NULL,   -- copied from the rule when raised
    status       VARCHAR(20)  NOT NULL,   -- ACTIVE or CLEARED
    message      VARCHAR(255) NOT NULL,
    raised_time  BIGINT       NOT NULL,   -- reading time that raised it, UTC millis
    cleared_time BIGINT       NULL,       -- reading time that cleared it, UTC millis
    -- Safety net for "no duplicate alarms": 1 while ACTIVE, NULL once CLEARED.
    -- MySQL never treats NULLs as duplicates, so the unique key below allows only
    -- ONE active alarm per rule + asset, but any number of cleared ones (history).
    active_flag  TINYINT GENERATED ALWAYS AS (IF(status = 'ACTIVE', 1, NULL)) STORED,
    PRIMARY KEY (id),
    UNIQUE KEY uk_alarm_one_active (rule_id, asset_id, active_flag),
    KEY idx_alarm_status (status),
    CONSTRAINT fk_alarm_rule  FOREIGN KEY (rule_id)  REFERENCES alarm_rule (id),
    CONSTRAINT fk_alarm_asset FOREIGN KEY (asset_id) REFERENCES asset (id)
);

-- ---------------------------------------------------------------------------
-- Users: everyone who acts on a work order. A technician is a user with a skill.
-- The System user does what nobody clicked (auto-created work orders, alarm notes).
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS users (
    id    BIGINT       NOT NULL AUTO_INCREMENT,
    name  VARCHAR(100) NOT NULL,
    role  VARCHAR(20)  NOT NULL,   -- SYSTEM, ADMIN, TECHNICIAN
    skill VARCHAR(50)  NULL,       -- technicians only, e.g. HVAC
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_name (name)
);

-- ---------------------------------------------------------------------------
-- Work orders: created automatically when an alarm is raised.
-- Lifecycle: OPEN -> ASSIGNED -> IN_PROGRESS -> CLOSED (forward only).
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS work_order (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    title         VARCHAR(200)  NOT NULL,
    description   VARCHAR(500)  NOT NULL,
    asset_id      BIGINT        NOT NULL,   -- location comes from the asset
    priority      VARCHAR(20)   NOT NULL,   -- copied from the rule severity
    status        VARCHAR(20)   NOT NULL,
    alarm_id      BIGINT        NULL,       -- UNIQUE: one alarm creates at most one work order
    assigned_to   BIGINT        NULL,       -- technician (user)
    created_by    BIGINT        NOT NULL,
    created_time  BIGINT        NOT NULL,   -- UTC millis
    closed_by     BIGINT        NULL,
    closed_time   BIGINT        NULL,       -- UTC millis
    closing_notes VARCHAR(1000) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_work_order_alarm (alarm_id),
    KEY idx_work_order_status (status),
    CONSTRAINT fk_work_order_asset       FOREIGN KEY (asset_id)    REFERENCES asset (id),
    CONSTRAINT fk_work_order_alarm       FOREIGN KEY (alarm_id)    REFERENCES alarm (id),
    CONSTRAINT fk_work_order_assigned_to FOREIGN KEY (assigned_to) REFERENCES users (id),
    CONSTRAINT fk_work_order_created_by  FOREIGN KEY (created_by)  REFERENCES users (id),
    CONSTRAINT fk_work_order_closed_by   FOREIGN KEY (closed_by)   REFERENCES users (id)
);

-- Every change to a work order: what happened, who did it, when.
CREATE TABLE IF NOT EXISTS work_order_history (
    id             BIGINT       NOT NULL AUTO_INCREMENT,
    work_order_id  BIGINT       NOT NULL,
    action         VARCHAR(20)  NOT NULL,   -- CREATED, ASSIGNED, STARTED, CLOSED, NOTE
    from_status    VARCHAR(20)  NULL,       -- NULL when the status did not change
    to_status      VARCHAR(20)  NULL,
    details        VARCHAR(1000) NULL,
    performed_by   BIGINT       NOT NULL,
    performed_time BIGINT       NOT NULL,   -- UTC millis
    PRIMARY KEY (id),
    KEY idx_work_order_history_order (work_order_id, performed_time),
    CONSTRAINT fk_wo_history_order FOREIGN KEY (work_order_id) REFERENCES work_order (id),
    CONSTRAINT fk_wo_history_user  FOREIGN KEY (performed_by)  REFERENCES users (id)
);
