package dev.zanex.arearesetter.storage.mysql;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.BlockChange;
import dev.zanex.arearesetter.storage.StorageBackend;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;
import java.util.concurrent.*;

/** MySQL storage backend for block-change tracking data. */
public final class MySQLChangesStorage implements StorageBackend {
    private final MySQLPool pool;
    private final Executor executor;

    public MySQLChangesStorage(MySQLPool pool, Executor executor) {
        this.pool = pool;
        this.executor = executor;
    }

    @Override
    public CompletableFuture<Map<String, Map<Long, BlockChange>>> loadAllChanges() {
        return CompletableFuture.supplyAsync(() -> {
            Map<String, Map<Long, BlockChange>> result = new HashMap<>();
            try(Connection con = pool.getConnection();
                PreparedStatement ps = con.prepareStatement(
                        "SELECT area_name, pos_key, x, y, z, block_data FROM area_block_changes");
                ResultSet rs = ps.executeQuery()) {
                 while(rs.next()) {
                    String name = rs.getString("area_name");
                    long key = rs.getLong("pos_key");
                    result.computeIfAbsent(name, k -> new HashMap<>())
                          .put(key, new BlockChange(rs.getInt("x"), rs.getInt("y"),
                                  rs.getInt("z"), rs.getString("block_data")));
                }
            } catch(SQLException e) {
                Main.getInstance().getLogger().warning("Failed to load changes from MySQL: " + e.getMessage());
            }
            return result;
        }, executor);
    }

    @Override
    public CompletableFuture<Void> saveChanges(String areaName, Map<Long, BlockChange> changes) {
        return CompletableFuture.runAsync(() -> {
            String sql = "INSERT INTO area_block_changes (area_name, pos_key, x, y, z, block_data) " +
                         "VALUES (?,?,?,?,?,?) ON DUPLICATE KEY UPDATE block_data = VALUES(block_data)";
            try(Connection con = pool.getConnection(); PreparedStatement ps = con.prepareStatement(sql)) {
                con.setAutoCommit(false);
                for(Map.Entry<Long, BlockChange> entry : changes.entrySet()) {
                    BlockChange c = entry.getValue();
                    ps.setString(1, areaName.toLowerCase());
                    ps.setLong(2, entry.getKey());
                    ps.setInt(3, c.x()); ps.setInt(4, c.y()); ps.setInt(5, c.z());
                    ps.setString(6, c.blockData());
                    ps.addBatch();
                }
                ps.executeBatch();
                con.commit();
            } catch(SQLException e) {
                Main.getInstance().getLogger().warning(
                        "Failed to save changes for '" + areaName + "': " + e.getMessage());
            }
        }, executor);
    }

    @Override
    public CompletableFuture<Void> deleteChanges(String areaName) {
        return CompletableFuture.runAsync(() -> {
            try(Connection con = pool.getConnection();
                PreparedStatement ps = con.prepareStatement(
                        "DELETE FROM area_block_changes WHERE area_name = ?")) {
                ps.setString(1, areaName.toLowerCase());
                ps.executeUpdate();
            } catch(SQLException e) {
                Main.getInstance().getLogger().warning(
                        "Failed to delete changes for '" + areaName + "': " + e.getMessage());
            }
        }, executor);
    }

    @Override
    public void close() {} // pool lifecycle managed by StorageFactory
}
