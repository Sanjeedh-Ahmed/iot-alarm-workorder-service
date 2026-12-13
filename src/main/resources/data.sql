-- Seed data from the assignment: Marina Tower, its rooms and the 5 devices.
-- Runs after schema.sql on every startup, so it must be safe to re-run:
-- fixed ids + "ON DUPLICATE KEY UPDATE id = id" skips rows that already exist.
-- (Not INSERT IGNORE: that would also silently hide real errors such as a bad foreign key.)

INSERT INTO building (id, name) VALUES
    (1, 'Marina Tower')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO floor (id, building_id, name) VALUES
    (1, 1, 'Floor 1'),
    (2, 1, 'Floor 2')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO room (id, floor_id, building_id, name) VALUES
    (1, 1, 1, 'Meeting Room A'),
    (2, 1, 1, 'Pantry'),
    (3, 2, 1, 'Office 201'),
    (4, 2, 1, 'Server Room')
ON DUPLICATE KEY UPDATE id = id;

INSERT INTO asset_type (id, code, name, device_id_prefix, ingest_type) VALUES
    (1, 'TEMPERATURE', 'Temperature sensor', 'TMP-',  'temperature'),
    (2, 'LEAK',        'Water leak sensor',  'LEAK-', 'leak'),
    (3, 'FCU',         'FCU controller',     'FCU-',  'fcu')
ON DUPLICATE KEY UPDATE id = id;

-- All five devices are mapped to rooms, so floor and building are filled too.
INSERT INTO asset (id, device_id, asset_type_id, name, building_id, floor_id, room_id) VALUES
    (1, 'TMP-101',  1, 'Temperature sensor', 1, 1, 1),  -- Floor 1 / Meeting Room A
    (2, 'TMP-102',  1, 'Temperature sensor', 1, 2, 3),  -- Floor 2 / Office 201
    (3, 'LEAK-201', 2, 'Water leak sensor',  1, 1, 2),  -- Floor 1 / Pantry
    (4, 'FCU-301',  3, 'FCU controller',     1, 2, 3),  -- Floor 2 / Office 201
    (5, 'FCU-302',  3, 'FCU controller',     1, 2, 4)   -- Floor 2 / Server Room
ON DUPLICATE KEY UPDATE id = id;

-- The starting alarm rules from the assignment. New rules are added through POST /rules.
-- Fixed ids + "id = id": a restart never overwrites a rule that was changed through the API.
-- "Low battery" is two rows: % for temperature sensors, volts for leak sensors.
INSERT INTO alarm_rule (id, name, metric, operator, threshold, duration_minutes, severity) VALUES
    (1, 'High temperature',    'temperature',     '>',  28,  5, 'MEDIUM'),
    (2, 'Water leak',          'leak',            '=',  1,   0, 'CRITICAL'),
    (3, 'FCU fault',           'fault_code',      '!=', 0,   0, 'HIGH'),
    (4, 'Low battery',         'battery',         '<',  20,  0, 'LOW'),
    (5, 'Low battery voltage', 'battery_voltage', '<',  3.0, 0, 'LOW')
ON DUPLICATE KEY UPDATE id = id;

-- Users. id 1 (System) is used for automatic actions. Ahmed and Ravi are the technicians from the assignment.
INSERT INTO users (id, name, role, skill) VALUES
    (1, 'System',         'SYSTEM',     NULL),
    (2, 'Facility Admin', 'ADMIN',      NULL),
    (3, 'Ahmed',          'TECHNICIAN', 'HVAC'),
    (4, 'Ravi',           'TECHNICIAN', 'Plumbing')
ON DUPLICATE KEY UPDATE id = id;
