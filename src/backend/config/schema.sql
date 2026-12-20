-- BolognaWiFiMap SQLite / Cloudflare D1 Schema
-- Translated from legacy/src/backend/config/BolognaWiFiMap.sql with SQLite types,
-- uniqueness constraints (for idempotent syncs), and indexes (to minimize D1 row reads).

CREATE TABLE IF NOT EXISTS areas (
    zone_id          TEXT NOT NULL PRIMARY KEY,
    zone_name        TEXT NOT NULL,
    geo_point_2d_lat REAL NOT NULL,
    geo_point_2d_lon REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS coordinates (
    coordinate_id INTEGER PRIMARY KEY AUTOINCREMENT,
    latitude      REAL    NOT NULL,
    longitude     REAL    NOT NULL,
    "order"       INTEGER NOT NULL,
    zone_id       TEXT    NOT NULL,
    UNIQUE (zone_id, "order"),
    FOREIGN KEY (zone_id) REFERENCES areas (zone_id) ON DELETE CASCADE
);

-- Note: UNIQUE (zone_id, "order") already creates the covering B-tree index for (zone_id, "order").

CREATE TABLE IF NOT EXISTS crowding_attendance (
    -- Daily values for all 24 hours
    -- DST not accounted for at DB level: stored in UTC/standard time, adjusted in UI if needed
    crowding_attendance_id INTEGER PRIMARY KEY AUTOINCREMENT,
    date                   TEXT    NOT NULL, -- YYYY-MM-DD
    day                    TEXT    NOT NULL,
    avg_crowding_00        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_01        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_02        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_03        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_04        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_05        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_06        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_07        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_08        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_09        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_10        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_11        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_12        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_13        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_14        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_15        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_16        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_17        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_18        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_19        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_20        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_21        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_22        INTEGER NOT NULL DEFAULT 0,
    avg_crowding_23        INTEGER NOT NULL DEFAULT 0,
    avg_attendance_00      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_01      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_02      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_03      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_04      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_05      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_06      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_07      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_08      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_09      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_10      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_11      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_12      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_13      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_14      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_15      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_16      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_17      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_18      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_19      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_20      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_21      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_22      INTEGER NOT NULL DEFAULT 0,
    avg_attendance_23      INTEGER NOT NULL DEFAULT 0,
    zone_id                TEXT    NOT NULL,
    UNIQUE (date, zone_id),
    FOREIGN KEY (zone_id) REFERENCES areas (zone_id)
);

-- Note: UNIQUE (date, zone_id) has `date` as its leading column, so `WHERE date = ?`
-- already uses it via index search without a redundant second index (saving 33% D1 row writes).

CREATE TABLE IF NOT EXISTS movements (
    -- Daily values for all 24 hours
    movement_id      INTEGER PRIMARY KEY AUTOINCREMENT,
    date             TEXT    NOT NULL, -- YYYY-MM-DD
    day              TEXT    NOT NULL,
    percentile_50_00 INTEGER NOT NULL DEFAULT 0,
    percentile_50_01 INTEGER NOT NULL DEFAULT 0,
    percentile_50_02 INTEGER NOT NULL DEFAULT 0,
    percentile_50_03 INTEGER NOT NULL DEFAULT 0,
    percentile_50_04 INTEGER NOT NULL DEFAULT 0,
    percentile_50_05 INTEGER NOT NULL DEFAULT 0,
    percentile_50_06 INTEGER NOT NULL DEFAULT 0,
    percentile_50_07 INTEGER NOT NULL DEFAULT 0,
    percentile_50_08 INTEGER NOT NULL DEFAULT 0,
    percentile_50_09 INTEGER NOT NULL DEFAULT 0,
    percentile_50_10 INTEGER NOT NULL DEFAULT 0,
    percentile_50_11 INTEGER NOT NULL DEFAULT 0,
    percentile_50_12 INTEGER NOT NULL DEFAULT 0,
    percentile_50_13 INTEGER NOT NULL DEFAULT 0,
    percentile_50_14 INTEGER NOT NULL DEFAULT 0,
    percentile_50_15 INTEGER NOT NULL DEFAULT 0,
    percentile_50_16 INTEGER NOT NULL DEFAULT 0,
    percentile_50_17 INTEGER NOT NULL DEFAULT 0,
    percentile_50_18 INTEGER NOT NULL DEFAULT 0,
    percentile_50_19 INTEGER NOT NULL DEFAULT 0,
    percentile_50_20 INTEGER NOT NULL DEFAULT 0,
    percentile_50_21 INTEGER NOT NULL DEFAULT 0,
    percentile_50_22 INTEGER NOT NULL DEFAULT 0,
    percentile_50_23 INTEGER NOT NULL DEFAULT 0,
    tot_pass_00      INTEGER NOT NULL DEFAULT 0,
    tot_pass_01      INTEGER NOT NULL DEFAULT 0,
    tot_pass_02      INTEGER NOT NULL DEFAULT 0,
    tot_pass_03      INTEGER NOT NULL DEFAULT 0,
    tot_pass_04      INTEGER NOT NULL DEFAULT 0,
    tot_pass_05      INTEGER NOT NULL DEFAULT 0,
    tot_pass_06      INTEGER NOT NULL DEFAULT 0,
    tot_pass_07      INTEGER NOT NULL DEFAULT 0,
    tot_pass_08      INTEGER NOT NULL DEFAULT 0,
    tot_pass_09      INTEGER NOT NULL DEFAULT 0,
    tot_pass_10      INTEGER NOT NULL DEFAULT 0,
    tot_pass_11      INTEGER NOT NULL DEFAULT 0,
    tot_pass_12      INTEGER NOT NULL DEFAULT 0,
    tot_pass_13      INTEGER NOT NULL DEFAULT 0,
    tot_pass_14      INTEGER NOT NULL DEFAULT 0,
    tot_pass_15      INTEGER NOT NULL DEFAULT 0,
    tot_pass_16      INTEGER NOT NULL DEFAULT 0,
    tot_pass_17      INTEGER NOT NULL DEFAULT 0,
    tot_pass_18      INTEGER NOT NULL DEFAULT 0,
    tot_pass_19      INTEGER NOT NULL DEFAULT 0,
    tot_pass_20      INTEGER NOT NULL DEFAULT 0,
    tot_pass_21      INTEGER NOT NULL DEFAULT 0,
    tot_pass_22      INTEGER NOT NULL DEFAULT 0,
    tot_pass_23      INTEGER NOT NULL DEFAULT 0,
    zone_id_to       TEXT    NOT NULL,
    zone_id_from     TEXT    NOT NULL,
    UNIQUE (date, zone_id_from, zone_id_to),
    FOREIGN KEY (zone_id_to) REFERENCES areas (zone_id),
    FOREIGN KEY (zone_id_from) REFERENCES areas (zone_id)
);

-- Note: UNIQUE (date, zone_id_from, zone_id_to) has `date` as its leading column, so `WHERE date = ?`
-- already uses it via index search without a redundant second index (saving 33% D1 row writes).
