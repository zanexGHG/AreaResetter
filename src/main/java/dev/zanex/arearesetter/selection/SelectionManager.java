package dev.zanex.arearesetter.selection;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.util.ParticleUtil;
import dev.zanex.arearesetter.util.SchedulerBridge;
import lombok.Getter;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SelectionManager {
    private final NamespacedKey wandKey;

    private final ConcurrentHashMap<UUID, Selection> selections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Object> particleTasks = new ConcurrentHashMap<>();

    public SelectionManager() {
        this.wandKey = new NamespacedKey(Main.getInstance(), "area_wand");
    }

    public boolean isWand(ItemStack item) {
        if(item == null || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(wandKey, PersistentDataType.BYTE);
    }

    public void markAsWand(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(wandKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
    }

    public void setPos1(UUID uuid, Location location) {
        selections.compute(uuid, (id, existing) ->
                new Selection(location, existing == null ? null : existing.getPos2()));
    }

    public void setPos2(UUID uuid, Location location) {
        selections.compute(uuid, (id, existing) ->
                new Selection(existing == null ? null : existing.getPos1(), location));
    }

    public Selection getSelection(UUID uuid) {
        return selections.get(uuid);
    }

    public boolean hasCompleteSelection(UUID uuid) {
        Selection s = selections.get(uuid);
        return s != null && s.isComplete();
    }

    public void clearSelection(UUID uuid) {
        selections.remove(uuid);
        stopParticles(uuid);
    }

    public void startParticles(Player player) {
        stopParticles(player.getUniqueId());

        Object task = SchedulerBridge.runEntityRepeating(Main.getInstance(), player, () -> {
            Selection sel = selections.get(player.getUniqueId());
            if(sel == null) {
                return;
            }

            if(sel.getPos1() != null) {
                ParticleUtil.drawDot(player, sel.getPos1().clone().add(0.5, 0.5, 0.5), Color.RED);
            }
            if(sel.getPos2() != null) {
                ParticleUtil.drawDot(player, sel.getPos2().clone().add(0.5, 0.5, 0.5), Color.LIME);
            }

            if(sel.isComplete()) {
                Location a = sel.getPos1(), b = sel.getPos2();
                Location min = new Location(a.getWorld(),
                        Math.min(a.getBlockX(), b.getBlockX()),
                        Math.min(a.getBlockY(), b.getBlockY()),
                        Math.min(a.getBlockZ(), b.getBlockZ()));
                Location max = new Location(a.getWorld(),
                        Math.max(a.getBlockX(), b.getBlockX()),
                        Math.max(a.getBlockY(), b.getBlockY()),
                        Math.max(a.getBlockZ(), b.getBlockZ()));
                ParticleUtil.drawBox(player, min, max, Color.WHITE);
            }
        }, 2L, 2L);

        particleTasks.put(player.getUniqueId(), task);
    }

    public void stopParticles(UUID uuid) {
        Object task = particleTasks.remove(uuid);
        SchedulerBridge.cancel(task);
    }

    public void stopAllParticles() {
        particleTasks.values().forEach(SchedulerBridge::cancel);
        particleTasks.clear();
    }

    @Getter
    public static final class Selection {
        private final Location pos1;
        private final Location pos2;

        public Selection(Location pos1, Location pos2) {
            this.pos1 = pos1;
            this.pos2 = pos2;
        }

        public boolean isComplete() {
            return pos1 != null && pos2 != null;
        }
    }
}
