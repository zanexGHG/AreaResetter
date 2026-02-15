package dev.zanex.arearesetter.listeners;

import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.selection.SelectionManager;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Location;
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
        if(event.getHand() != EquipmentSlot.HAND) {
            return;
        }

        if(!selectionManager.isWand(event.getItem())) {
            return;
        }

        if(!event.getPlayer().hasPermission("arearesetter.wand")) {
            return;
        }

        if(event.getClickedBlock() == null) {
            return;
        }

        Location loc = event.getClickedBlock().getLocation();

        if(event.getAction() == Action.LEFT_CLICK_BLOCK) {
            selectionManager.setPos1(event.getPlayer().getUniqueId(), loc);
            event.getPlayer().sendMessage(Messages.get("wand.pos1-set",
                    Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                    Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                    Placeholder.unparsed("z", String.valueOf(loc.getBlockZ()))));
            selectionManager.startParticles(event.getPlayer());
            event.setCancelled(true);
        } else if(event.getAction() == Action.RIGHT_CLICK_BLOCK) {
            selectionManager.setPos2(event.getPlayer().getUniqueId(), loc);
            event.getPlayer().sendMessage(Messages.get("wand.pos2-set",
                    Placeholder.unparsed("x", String.valueOf(loc.getBlockX())),
                    Placeholder.unparsed("y", String.valueOf(loc.getBlockY())),
                    Placeholder.unparsed("z", String.valueOf(loc.getBlockZ()))));
            selectionManager.startParticles(event.getPlayer());
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        selectionManager.stopParticles(event.getPlayer().getUniqueId());
    }
}
