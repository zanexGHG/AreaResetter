package dev.zanex.arearesetter.listeners;

import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.selection.SelectionManager;
import dev.zanex.arearesetter.util.Chat;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class WandListener implements Listener {
    private final SelectionManager selectionManager;

    public WandListener(SelectionManager selectionManager) {
        this.selectionManager = selectionManager;
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if(event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) {
            return;
        }

        if(!selectionManager.isWand(event.getItem())) {
            return;
        }

        Player player = event.getPlayer();
        if(!player.hasPermission("arearesetter.wand")) {
            return;
        }

        Location loc = event.getClickedBlock().getLocation();
        if(event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selectionManager.setPos1(player.getUniqueId(), loc);
            sendPositionSet(player, "wand.pos1-set", loc);
        } else if(event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            selectionManager.setPos2(player.getUniqueId(), loc);
            sendPositionSet(player, "wand.pos2-set", loc);
        } else {
            return;
        }

        selectionManager.startParticles(player);
        event.setCancelled(true);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        selectionManager.stopParticles(event.getPlayer().getUniqueId());
    }

    private static void sendPositionSet(Player player, String key, Location loc) {
        Chat.send(player, Messages.get(key,
                Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                Placeholder.unparsed("z", String.valueOf(loc.getBlockZ()))));
    }
}
