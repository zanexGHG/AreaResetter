-- AreaResetter MySQL Schema
-- Run this before setting storage.areas.type: mysql and/or storage.changes.type: mysql
-- The plugin also creates these tables automatically on startup if they don't exist.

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

-- ---------------------------------------------------------------------------
-- area_block_changes
-- Used when: storage.changes.type: mysql
-- Temporary block-change tracking data used to restore areas on reset.
-- Data is cleared per-area after a reset (unless cache-entire-area is on).
-- ---------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS area_block_changes (
    area_name  VARCHAR(64)  NOT NULL  COMMENT 'Area name (lower-case)',
    pos_key    BIGINT       NOT NULL  COMMENT 'Packed (x, y, z) position key',
    x          INT          NOT NULL,
    y          INT          NOT NULL,
    z          INT          NOT NULL,
    block_data VARCHAR(512) NOT NULL  COMMENT 'Bukkit BlockData string (e.g. minecraft:stone)',
    PRIMARY KEY (area_name, pos_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
