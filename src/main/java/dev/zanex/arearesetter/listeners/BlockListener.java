package dev.zanex.arearesetter.listeners;

import dev.zanex.arearesetter.tracking.BlockTracker;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.SpongeAbsorbEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.StructureGrowEvent;

import java.util.List;

/**
 * Records the state of every block before something changes it.
 *
 * <p>Every event here fires before the world is touched, so the block still
 * holds its old data — except {@link BlockPlaceEvent}, which fires once the
 * block is already placed and therefore has to read the replaced snapshot.
 */
public final class BlockListener implements Listener {
    private final BlockTracker blockTracker;

    public BlockListener(BlockTracker blockTracker) {
        this.blockTracker = blockTracker;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        track(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        // Beds, doors and tall plants replace more than the block that was clicked.
        if(event instanceof BlockMultiPlaceEvent) {
            for(BlockState replaced : ((BlockMultiPlaceEvent) event).getReplacedBlockStates()) {
                track(replaced.getBlock(), replaced.getBlockData());
            }
            return;
        }

        track(event.getBlock(), event.getBlockReplacedState().getBlockData());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        trackAll(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        trackAll(event.blockList());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBurn(BlockBurnEvent event) {
        track(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockIgnite(BlockIgniteEvent event) {
        track(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFade(BlockFadeEvent event) {
        track(event.getBlock());
    }

    /** Fluid flow, and the dragon egg teleporting. The destination is what gets overwritten. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFromTo(BlockFromToEvent event) {
        track(event.getToBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockGrow(BlockGrowEvent event) {
        track(event.getBlock());
    }

    /** Also delivers {@code EntityBlockFormEvent}, which shares this handler list. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockForm(BlockFormEvent event) {
        track(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockSpread(BlockSpreadEvent event) {
        track(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLeavesDecay(LeavesDecayEvent event) {
        track(event.getBlock());
    }

    /** Endermen, falling sand landing, sheep eating grass, farmland trampled. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        track(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onStructureGrow(StructureGrowEvent event) {
        trackStates(event.getBlocks());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockFertilize(BlockFertilizeEvent event) {
        trackStates(event.getBlocks());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpongeAbsorb(SpongeAbsorbEvent event) {
        trackStates(event.getBlocks());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        trackPiston(event.getBlock(), event.getBlocks(), event.getDirection());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        trackPiston(event.getBlock(), event.getBlocks(), event.getDirection());
    }

    /** A moved block vacates its own position and overwrites the one it slides into. */
    private void trackPiston(Block piston, List<Block> moved, BlockFace direction) {
        track(piston);
        track(piston.getRelative(direction));

        for(Block block : moved) {
            track(block);
            track(block.getRelative(direction));
        }
    }

    private void trackAll(List<Block> blocks) {
        for(Block block : blocks) {
            track(block);
        }
    }

    /** The states carry the replacement, so the old data is read off the world. */
    private void trackStates(List<BlockState> states) {
        for(BlockState state : states) {
            track(state.getBlock());
        }
    }

    private void track(Block block) {
        blockTracker.trackChange(block);
    }

    private void track(Block block, BlockData originalData) {
        blockTracker.trackChange(block.getLocation(), originalData);
    }
}
