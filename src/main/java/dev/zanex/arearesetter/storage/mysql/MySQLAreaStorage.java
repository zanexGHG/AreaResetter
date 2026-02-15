package dev.zanex.arearesetter.storage.mysql;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.storage.AreaStorageBackend;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.*;
import java.util.concurrent.*;

/** MySQL storage backend for area configuration. */
public final class MySQLAreaStorage implements AreaStorageBackend {
    private final MySQLPool pool;
    private final Executor executor;

    public MySQLAreaStorage(MySQLPool pool, Executor executor) {
        this.pool = pool;
        this.executor = executor;
    }

    @Override
    public CompletableFuture<List<Area>> loadAreas() {
        return CompletableFuture.supplyAsync(() -> {
            List<Area> areas = new ArrayList<>();
            try(Connection con = pool.getConnection();
                PreparedStatement ps = con.prepareStatement("SELECT * FROM areas");
                ResultSet rs = ps.executeQuery()) {
                while(rs.next()) {
                    try {
                        areas.add(Area.fromMysql(rs));
                    } catch(Exception e) {
                        Main.getInstance().getLogger().warning("Failed to parse area from MySQL: " + e.getMessage());
                    }
                }
            } catch(SQLException e) {
                Main.getInstance().getLogger().warning("Failed to load areas from MySQL: " + e.getMessage());
            }
            return areas;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> saveAreas(Collection<Area> areas) {
        return CompletableFuture.runAsync(() -> {
            String sql = """
                INSERT INTO areas
                    (name, world_uuid, min_x, min_y, min_z, max_x, max_y, max_z,
                     auto_reset_enabled, schedule_seconds, max_changes, cache_entire_area, tracking_enabled)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)
                ON DUPLICATE KEY UPDATE
                    world_uuid=VALUES(world_uuid),
                    min_x=VALUES(min_x), min_y=VALUES(min_y), min_z=VALUES(min_z),
                    max_x=VALUES(max_x), max_y=VALUES(max_y), max_z=VALUES(max_z),
                    auto_reset_enabled=VALUES(auto_reset_enabled),
                    schedule_seconds=VALUES(schedule_seconds),
                    max_changes=VALUES(max_changes),
                    cache_entire_area=VALUES(cache_entire_area),
                    tracking_enabled=VALUES(tracking_enabled)""";
            try(Connection con = pool.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                con.setAutoCommit(false);
                for(Area a : areas) {
                    ps.setString(1, a.getName());
                    ps.setString(2, a.getWorldUuid().toString());
                    ps.setInt(3, a.getMinX()); ps.setInt(4, a.getMinY()); ps.setInt(5, a.getMinZ());
                    ps.setInt(6, a.getMaxX()); ps.setInt(7, a.getMaxY()); ps.setInt(8, a.getMaxZ());
                    ps.setInt(9, a.isAutoResetEnabled() ? 1 : 0);
                    if(a.getScheduleSeconds() != null) {
                        ps.setInt(10, a.getScheduleSeconds());
                    } else {
                        ps.setNull(10, Types.INTEGER);
                    }
                    if(a.getMaxChanges() != null) {
                        ps.setInt(11, a.getMaxChanges());
                    } else {
                        ps.setNull(11, Types.INTEGER);
                    }
                    if(a.getCacheEntireArea() != null) {
                        ps.setInt(12, a.getCacheEntireArea() ? 1 : 0);
                    } else {
                        ps.setNull(12, Types.INTEGER);
                    }
                    ps.setInt(13, a.isTrackingEnabled() ? 1 : 0);
                    ps.addBatch();
                }
                ps.executeBatch();
                con.commit();
            } catch(SQLException e) {
                Main.getInstance().getLogger().warning("Failed to save areas to MySQL: " + e.getMessage());
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteArea(String name) {
        return CompletableFuture.runAsync(() -> {
            try(Connection con = pool.getConnection();
                PreparedStatement ps = con.prepareStatement("DELETE FROM areas WHERE name = ?")) {
                ps.setString(1, name.toLowerCase());
                ps.executeUpdate();
            } catch(SQLException e) {
                Main.getInstance().getLogger().warning(
                        "Failed to delete area '" + name + "' from MySQL: " + e.getMessage());
            }
        }, executor);
    }

    @Override
    public void close() {
        // pool lifecycle managed by StorageFactory
    }
}
