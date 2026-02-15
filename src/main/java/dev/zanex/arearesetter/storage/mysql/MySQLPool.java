package dev.zanex.arearesetter.storage.mysql;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import dev.zanex.arearesetter.Main;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.stream.Collectors;

/** Shared HikariCP connection pool used by MySQL storage backends. */
public final class MySQLPool {
    private final HikariDataSource ds;

    /** Reads credentials from {@code mysql.yml}. */
    public MySQLPool() {
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(
                new File(Main.getInstance().getDataFolder(), "mysql.yml"));

        HikariConfig hcfg = new HikariConfig();
        hcfg.setJdbcUrl("jdbc:mysql://"
                + cfg.getString("host", "localhost") + ":"
                + cfg.getInt("port", 3306) + "/"
                + cfg.getString("database", "arearesetter")
                + "?useSSL=false&autoReconnect=true&characterEncoding=UTF-8");
        hcfg.setUsername(cfg.getString("username", "root"));
        hcfg.setPassword(cfg.getString("password", ""));
        hcfg.setMaximumPoolSize(cfg.getInt("pool.maximum-pool-size", 10));
        hcfg.setMinimumIdle(cfg.getInt("pool.minimum-idle", 2));
        hcfg.setConnectionTimeout(cfg.getLong("pool.connection-timeout", 30000));
        hcfg.setIdleTimeout(cfg.getLong("pool.idle-timeout", 600000));
        hcfg.setMaxLifetime(cfg.getLong("pool.max-lifetime", 1800000));
        hcfg.setPoolName("AreaResetter-MySQL");
        this.ds = new HikariDataSource(hcfg);
        initSchema();
    }

    /** Direct constructor — bypasses {@code mysql.yml} (useful for testing or advanced setups). */
    public MySQLPool(String jdbcUrl, String username, String password) {
        HikariConfig hcfg = new HikariConfig();
        hcfg.setJdbcUrl(jdbcUrl);
        hcfg.setUsername(username);
        hcfg.setPassword(password);
        hcfg.setMaximumPoolSize(5);
        hcfg.setMinimumIdle(1);
        hcfg.setConnectionTimeout(5000);
        hcfg.setPoolName("AreaResetter-MySQL-Test");
        this.ds = new HikariDataSource(hcfg);
        initSchema();
    }

    private void initSchema() {
        try(InputStream is = MySQLPool.class.getResourceAsStream("/SCHEMA.sql")) {
            if(is == null) {
                Main.getInstance().getLogger().warning("SCHEMA.sql not found in plugin resources.");
                return;
            }
            String raw = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            String stripped = Arrays.stream(raw.split("\n"))
                    .filter(line -> !line.trim().startsWith("--"))
                    .collect(Collectors.joining("\n"));

            try(Connection con = getConnection(); Statement st = con.createStatement()) {
                for(String stmt : stripped.split(";")) {
                    String trimmed = stmt.trim();
                    if(trimmed.isEmpty()) {
                        continue;
                    }
                    String upper = trimmed.toUpperCase();
                    if(upper.startsWith("CREATE DATABASE") || upper.startsWith("USE ")) {
                        continue;
                    }
                    st.execute(trimmed);
                }
            }
        } catch(IOException | SQLException e) {
            Main.getInstance().getLogger().severe("Failed to init MySQL schema: " + e.getMessage());
        }
    }

    public Connection getConnection() throws SQLException {
        return ds.getConnection();
    }

    public boolean isClosed() {
        return ds == null || ds.isClosed();
    }

    public void close() {
        if(!isClosed()) {
            ds.close();
        }
    }
}
