package dev.zanex.arearesetter.selection;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.util.Chat;
import dev.zanex.arearesetter.util.Compat;
import dev.zanex.arearesetter.util.ParticleUtil;
import dev.zanex.arearesetter.util.SchedulerBridge;
import dev.zanex.arearesetter.util.WandTag;
import lombok.Getter;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.Arrays;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SelectionManager {
    private static final long PARTICLE_PERIOD_TICKS = 2L;

    private final ConcurrentHashMap<UUID, Selection> selections = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, Object> particleTasks = new ConcurrentHashMap<>();

    public ItemStack createWand() {
        ItemStack wand = new ItemStack(Material.STICK);

        ItemMeta meta = wand.getItemMeta();
        meta.setDisplayName(Chat.legacy(Messages.get("wand.item-name")));
        meta.setLore(Arrays.asList(
                Chat.legacy(Messages.get("wand.lore-pos1")),
                Chat.legacy(Messages.get("wand.lore-pos2"))));

        if(Compat.UNBREAKING != null) {
            meta.addEnchant(Compat.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }

        WandTag.apply(meta);

        wand.setItemMeta(meta);
        return wand;
    }

    public boolean isWand(ItemStack item) {
        if(item == null || !item.hasItemMeta()) {
            return false;
        }

        return WandTag.isTagged(item.getItemMeta());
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
        Selection selection = selections.get(uuid);
        return selection != null && selection.isComplete();
    }

    public void clearSelection(UUID uuid) {
        selections.remove(uuid);
        stopParticles(uuid);
    }

    public void startParticles(Player player) {
        stopParticles(player.getUniqueId());

        Object task = SchedulerBridge.runEntityRepeating(Main.getInstance(), player,
                () -> drawSelection(player), PARTICLE_PERIOD_TICKS, PARTICLE_PERIOD_TICKS);

        particleTasks.put(player.getUniqueId(), task);
    }

    public void stopParticles(UUID uuid) {
        SchedulerBridge.cancel(particleTasks.remove(uuid));
    }

    public void stopAllParticles() {
        particleTasks.values().forEach(SchedulerBridge::cancel);
        particleTasks.clear();
    }

    private void drawSelection(Player player) {
        Selection selection = selections.get(player.getUniqueId());
        if(selection == null) {
            return;
        }

        if(selection.getPos1() != null) {
            ParticleUtil.drawDot(player, selection.getPos1().clone().add(0.5, 0.5, 0.5), Color.RED);
        }
        if(selection.getPos2() != null) {
            ParticleUtil.drawDot(player, selection.getPos2().clone().add(0.5, 0.5, 0.5), Color.LIME);
        }

        if(!selection.isComplete()) {
            return;
        }

        Location a = selection.getPos1();
        Location b = selection.getPos2();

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
