package dev.zanex.arearesetter.area;

import com.google.gson.JsonObject;
import lombok.Getter;
import lombok.Setter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;
import java.util.UUID;

@Getter
public final class Area {
    private final String name;
    private final UUID worldUuid;

    private final int minX, minY, minZ;
    private final int maxX, maxY, maxZ;

    @Setter
    private boolean autoResetEnabled = true;

    @Nullable
    private Integer scheduleSeconds;
    @Nullable
    private Integer maxChanges;
    @Nullable
    private Boolean cacheEntireArea;

    @Setter
    private boolean trackingEnabled = true;

    public Area(String name, Location pos1, Location pos2) {
        this.name = name;
        this.worldUuid = Objects.requireNonNull(pos1.getWorld()).getUID();

        this.minX = Math.min(pos1.getBlockX(), pos2.getBlockX());
        this.minY = Math.min(pos1.getBlockY(), pos2.getBlockY());
        this.minZ = Math.min(pos1.getBlockZ(), pos2.getBlockZ());

        this.maxX = Math.max(pos1.getBlockX(), pos2.getBlockX());
        this.maxY = Math.max(pos1.getBlockY(), pos2.getBlockY());
        this.maxZ = Math.max(pos1.getBlockZ(), pos2.getBlockZ());
    }

    private Area(String name, UUID worldUuid, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.name = name;
        this.worldUuid = worldUuid;
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.maxX = maxX;
        this.maxY = maxY;
        this.maxZ = maxZ;
    }

    public void setScheduleSeconds(@Nullable Integer val) {
        this.scheduleSeconds = val;
    }

    public void setMaxChanges(@Nullable Integer val) {
        this.maxChanges = val;
    }

    public void setCacheEntireArea(@Nullable Boolean val) {
        this.cacheEntireArea = val;
    }

    public World getWorld() {
        return Bukkit.getWorld(worldUuid);
    }

    public boolean contains(Location location) {
        return contains(location.getWorld(), location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    /** Coordinate overload, so hot event paths need not build a {@link Location}. */
    public boolean contains(World world, int x, int y, int z) {
        return world != null && worldUuid.equals(world.getUID())
                && x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
    }

    public long volume() {
        return (long)(maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    public JsonObject toJson() {
        JsonObject j = new JsonObject();
        j.addProperty("name", name);
        j.addProperty("world", worldUuid.toString());
        j.addProperty("minX", minX);
        j.addProperty("minY", minY);
        j.addProperty("minZ", minZ);
        j.addProperty("maxX", maxX);
        j.addProperty("maxY", maxY);
        j.addProperty("maxZ", maxZ);

        JsonObject ar = new JsonObject();
        ar.addProperty("enabled", autoResetEnabled);

        int total = scheduleSeconds != null ? scheduleSeconds : 0;
        ar.addProperty("hours", total / 3600);
        ar.addProperty("minutes", (total % 3600) / 60);
        ar.addProperty("seconds", total % 60);
        j.add("autoReset", ar);

        j.addProperty("maxChanges", maxChanges != null ? maxChanges : -1);

        if(cacheEntireArea != null) {
            j.addProperty("cacheEntireArea", cacheEntireArea);
        }

        j.addProperty("trackingEnabled", trackingEnabled);

        return j;
    }

    public static Area fromJson(JsonObject j) {
        Area a = new Area(
                j.get("name").getAsString(),
                UUID.fromString(j.get("world").getAsString()),
                j.get("minX").getAsInt(), j.get("minY").getAsInt(), j.get("minZ").getAsInt(),
                j.get("maxX").getAsInt(), j.get("maxY").getAsInt(), j.get("maxZ").getAsInt()
        );

        if(j.has("autoReset")) {
            JsonObject ar = j.getAsJsonObject("autoReset");
            a.autoResetEnabled = !ar.has("enabled") || ar.get("enabled").getAsBoolean();

            int h = ar.has("hours")   ? ar.get("hours").getAsInt()   : 0;
            int m = ar.has("minutes") ? ar.get("minutes").getAsInt() : 0;
            int s = ar.has("seconds") ? ar.get("seconds").getAsInt() : 0;

            int total = h * 3600 + m * 60 + s;
            if(total > 0) {
                a.scheduleSeconds = total;
            }
        } else if(j.has("scheduleSeconds")) {
            a.scheduleSeconds = j.get("scheduleSeconds").getAsInt();
        }

        if(j.has("maxChanges")) {
            int mc = j.get("maxChanges").getAsInt();
            if(mc != -1) {
                a.maxChanges = mc;
            }
        }

        if(j.has("cacheEntireArea")) {
            a.cacheEntireArea = j.get("cacheEntireArea").getAsBoolean();
        }

        if(j.has("trackingEnabled")) {
            a.trackingEnabled = j.get("trackingEnabled").getAsBoolean();
        }

        return a;
    }

    public static Area fromYaml(String name, ConfigurationSection sec) {
        Area a = new Area(
                name,
                UUID.fromString(sec.getString("world", "00000000-0000-0000-0000-000000000000")),
                sec.getInt("min-x"), sec.getInt("min-y"), sec.getInt("min-z"),
                sec.getInt("max-x"), sec.getInt("max-y"), sec.getInt("max-z")
        );
        a.autoResetEnabled = sec.getBoolean("auto-reset.enabled", true);
        int h = sec.getInt("auto-reset.hours", 0);
        int m = sec.getInt("auto-reset.minutes", 0);
        int s = sec.getInt("auto-reset.seconds", 0);

        int total = h * 3600 + m * 60 + s;
        if(total > 0) {
            a.scheduleSeconds = total;
        }

        int mc = sec.getInt("max-changes", -1);
        if(mc != -1) {
            a.maxChanges = mc;
        }

        if(sec.contains("cache-entire-area")) {
            a.cacheEntireArea = sec.getBoolean("cache-entire-area");
        }

        a.trackingEnabled = sec.getBoolean("tracking-enabled", true);
        return a;
    }

    public static Area fromMysql(ResultSet rs) throws SQLException {
        Area a = new Area(
                rs.getString("name"),
                UUID.fromString(rs.getString("world_uuid")),
                rs.getInt("min_x"), rs.getInt("min_y"), rs.getInt("min_z"),
                rs.getInt("max_x"), rs.getInt("max_y"), rs.getInt("max_z")
        );
        a.autoResetEnabled = rs.getInt("auto_reset_enabled") == 1;

        int sched = rs.getInt("schedule_seconds");
        if(!rs.wasNull()) {
            a.scheduleSeconds = sched;
        }

        int maxCh = rs.getInt("max_changes");
        if(!rs.wasNull()) {
            a.maxChanges = maxCh;
        }

        int cache = rs.getInt("cache_entire_area");
        if(!rs.wasNull()) {
            a.cacheEntireArea = cache == 1;
        }

        a.trackingEnabled = rs.getInt("tracking_enabled") == 1;
        return a;
    }
}
