-- AreaResetter MySQL Schema
-- Run this before setting storage.areas.type: mysql.
-- The plugin also creates the table automatically on startup if it does not exist.
--
-- Block-change tracking has no MySQL backend; it always uses local files
-- (storage.changes.type: binary, json or yml).

CREATE DATABASE IF NOT EXISTS arearesetter
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE arearesetter;

-- ---------------------------------------------------------------------------
-- areas
-- Used when: storage.areas.type: mysql
-- Stores area definitions, positions, and all per-area configuration.
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS areas (
    name               VARCHAR(64)  NOT NULL PRIMARY KEY  COMMENT 'Area name (lower-case)',
    world_uuid         VARCHAR(36)  NOT NULL              COMMENT 'World UUID',
    min_x              INT          NOT NULL,
    min_y              INT          NOT NULL,
    min_z              INT          NOT NULL,
    max_x              INT          NOT NULL,
    max_y              INT          NOT NULL,
    max_z              INT          NOT NULL,
    auto_reset_enabled TINYINT      NOT NULL DEFAULT 1    COMMENT '1 = participates in auto-reset, 0 = never auto-reset',
    schedule_seconds   INT          DEFAULT NULL          COMMENT 'Per-area reset interval in seconds; NULL = use global scheduler',
    max_changes        INT          DEFAULT NULL          COMMENT 'Change cap override; NULL = use global setting',
    cache_entire_area  TINYINT      DEFAULT NULL          COMMENT '1/0 override for snapshot mode; NULL = use global setting',
    tracking_enabled   TINYINT      NOT NULL DEFAULT 1    COMMENT '1 = track block changes, 0 = freeze tracking'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
