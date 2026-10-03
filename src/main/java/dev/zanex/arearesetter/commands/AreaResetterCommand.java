package dev.zanex.arearesetter.commands;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.area.AreaManager;
import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.scheduler.ResetScheduler;
import dev.zanex.arearesetter.selection.SelectionManager;
import dev.zanex.arearesetter.storage.StorageFactory;
import dev.zanex.arearesetter.tracking.BlockTracker;
import dev.zanex.arearesetter.util.Chat;
import dev.zanex.arearesetter.util.ParticleUtil;
import dev.zanex.arearesetter.util.SchedulerBridge;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginDescriptionFile;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;

public final class AreaResetterCommand implements CommandExecutor, TabCompleter {
    private static final List<String> SUBCOMMANDS = Arrays.asList(
            "wand", "create", "delete", "reset", "list", "set", "info", "edit", "save", "debug", "highlight");

    private static final List<String> AREA_ARG_SUBCOMMANDS = Arrays.asList(
            "reset", "delete", "info", "set", "highlight", "edit", "save");

    private static final List<String> SET_KEYS = Arrays.asList(
            "auto-reset", "schedule", "max-changes", "cache-area", "tracking");

    private static final String GRAD = "<gradient:#a8b4e0:#e0a4d8>";
    private static final String GRAD_R = "<gradient:#e0a4d8:#a8b4e0>";

    private static final Color PARTICLE_FROM = Color.fromRGB(0xa8, 0xb4, 0xe0);
    private static final Color PARTICLE_TO = Color.fromRGB(0xe0, 0xa4, 0xd8);

    private static final long OVERLAY_PERIOD_TICKS = 20L;
    private static final long HIGHLIGHT_PERIOD_TICKS = 5L;
    private static final long BYTES_PER_MB = 1024L * 1024L;

    private final AreaManager areaManager;
    private final SelectionManager selectionManager;
    private final BlockTracker blockTracker;
    private final ResetScheduler resetScheduler;

    private final Map<UUID, Object> debugTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Object> highlightTasks = new ConcurrentHashMap<>();

    public AreaResetterCommand(AreaManager areaManager, SelectionManager selectionManager,
                               BlockTracker blockTracker, ResetScheduler resetScheduler) {
        this.areaManager = areaManager;
        this.selectionManager = selectionManager;
        this.blockTracker = blockTracker;
        this.resetScheduler = resetScheduler;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if(args.length == 0) {
            sendOverview(sender);
            return true;
        }

        String sub = args[0].toLowerCase();

        // Bare /ar info is the plugin banner; /ar info <name> is the area detail view.
        if(sub.equals("info") && args.length == 1) {
            sendPluginInfo(sender);
            return true;
        }

        if(!SUBCOMMANDS.contains(sub)) {
            sendHelp(sender);
            return true;
        }

        // /ar save shares the edit permission because it only commits an edit session.
        String permission = "arearesetter." + (sub.equals("save") ? "edit" : sub);
        if(!sender.hasPermission(permission)) {
            Chat.send(sender, Messages.get("command.no-permission"));
            return true;
        }

        switch(sub) {
            case "wand":      handleWand(sender); break;
            case "create":    handleCreate(sender, args); break;
            case "delete":    handleDelete(sender, args); break;
            case "reset":     handleReset(sender, args); break;
            case "list":      handleList(sender); break;
            case "set":       handleSet(sender, args); break;
            case "info":      handleInfo(sender, args); break;
            case "edit":      handleEdit(sender, args); break;
            case "save":      handleSave(sender, args); break;
            case "debug":     handleDebug(sender); break;
            case "highlight": handleHighlight(sender, args); break;
            default:          sendHelp(sender); break;
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        if(args.length <= 1) {
            return startingWith(SUBCOMMANDS, args.length == 0 ? "" : args[0]);
        }

        String sub = args[0].toLowerCase();

        if(args.length == 2 && AREA_ARG_SUBCOMMANDS.contains(sub)) {
            return startingWith(areaManager.getAreaNames(), args[1]);
        }

        if(sub.equals("set")) {
            if(args.length == 3) {
                return startingWith(SET_KEYS, args[2]);
            }
            if(args.length == 4) {
                return startingWith(valueSuggestions(args[2].toLowerCase()), args[3]);
            }
        }

        return Collections.emptyList();
    }

    private static List<String> valueSuggestions(String key) {
        switch(key) {
            case "auto-reset":
            case "cache-area":
            case "tracking":
                return Arrays.asList("true", "false");
            case "schedule":
                return Arrays.asList("0", "30", "60", "300", "600", "3600");
            case "max-changes":
                return Arrays.asList("-1", "100", "500", "1000", "5000");
            default:
                return Collections.emptyList();
        }
    }

    private static List<String> startingWith(Collection<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        List<String> matches = new ArrayList<>();

        for(String option : options) {
            if(option.startsWith(lower)) {
                matches.add(option);
            }
        }

        return matches;
    }

    private void handleWand(CommandSender sender) {
        Player player = asPlayer(sender);
        if(player == null) {
            return;
        }

        player.getInventory().addItem(selectionManager.createWand());
        Chat.send(player, Messages.get("wand.received"));
    }

    private void handleCreate(CommandSender sender, String[] args) {
        Player player = asPlayer(sender);
        if(player == null) {
            return;
        }

        if(args.length < 2) {
            Chat.send(player, "<yellow>! <gray>Usage: <aqua>/ar create <yellow><name>");
            return;
        }

        String name = args[1];
        if(areaManager.exists(name)) {
            Chat.send(player, Messages.get("area.already-exists"));
            return;
        }

        SelectionManager.Selection selection = requireSelection(player);
        if(selection == null) {
            return;
        }

        areaManager.addArea(new Area(name, selection.getPos1(), selection.getPos2()));
        selectionManager.clearSelection(player.getUniqueId());

        Chat.send(player, Messages.get("area.created", Placeholder.unparsed("name", name)));
    }

    private void handleDelete(CommandSender sender, String[] args) {
        Area area = requireArea(sender, args, "delete");
        if(area == null) {
            return;
        }

        String name = area.getName();
        resetScheduler.unscheduleArea(name);
        areaManager.removeArea(name);
        blockTracker.clearChanges(name);

        Chat.send(sender, Messages.get("area.deleted", Placeholder.unparsed("name", name)));
    }

    private void handleReset(CommandSender sender, String[] args) {
        long start = System.currentTimeMillis();

        if(args.length < 2) {
            Chat.send(sender, Messages.get("reset.starting-all"));

            int count = 0;
            for(Area area : areaManager.getAllAreas()) {
                blockTracker.resetArea(area);
                count++;
            }

            Chat.send(sender, Messages.get("reset.done-all",
                    Placeholder.unparsed("count", String.valueOf(count)),
                    Placeholder.unparsed("ms", String.valueOf(System.currentTimeMillis() - start))));
            return;
        }

        Area area = requireArea(sender, args, "reset");
        if(area == null) {
            return;
        }

        String name = area.getName();
        Chat.send(sender, Messages.get("reset.starting-one", Placeholder.unparsed("name", name)));

        blockTracker.resetArea(area).thenAccept(blocks ->
                Chat.send(sender, Messages.get("reset.done-one",
                        Placeholder.unparsed("count", String.valueOf(blocks)),
                        Placeholder.unparsed("name", name),
                        Placeholder.unparsed("ms", String.valueOf(System.currentTimeMillis() - start)))));
    }

    private void handleSet(CommandSender sender, String[] args) {
        if(args.length < 4) {
            Chat.send(sender, "<yellow>! <gray>Usage: <aqua>/ar set <yellow><name> <key> <value>");
            return;
        }

        Area area = requireArea(sender, args, "set");
        if(area == null) {
            return;
        }

        String key = args[2].toLowerCase();
        String value = args[3].toLowerCase();

        switch(key) {
            case "auto-reset":
                area.setAutoResetEnabled(Boolean.parseBoolean(value));
                resetScheduler.scheduleArea(area);
                break;
            case "schedule":
                area.setScheduleSeconds(value.equals("off") || value.equals("0") ? null : parseIntOrNull(value));
                resetScheduler.scheduleArea(area);
                break;
            case "max-changes":
                area.setMaxChanges(value.equals("-1") ? null : parseIntOrNull(value));
                break;
            case "cache-area":
                area.setCacheEntireArea(Boolean.parseBoolean(value));
                break;
            case "tracking":
                area.setTrackingEnabled(Boolean.parseBoolean(value));
                break;
            default:
                Chat.send(sender, "<red>! <gray>Unknown key. Valid: <white>" + String.join(", ", SET_KEYS));
                return;
        }

        areaManager.save();
        Chat.send(sender, Messages.get("area.set-done",
                Placeholder.unparsed("key", key),
                Placeholder.unparsed("value", value),
                Placeholder.unparsed("name", area.getName())));
    }

    private void handleInfo(CommandSender sender, String[] args) {
        Area area = requireArea(sender, args, "info");
        if(area != null) {
            sendAreaInfo(sender, area);
        }
    }

    private void handleList(CommandSender sender) {
        Collection<String> names = areaManager.getAreaNames();
        if(names.isEmpty()) {
            Chat.send(sender, Messages.get("list.empty"));
            return;
        }

        Chat.send(sender, Messages.get("list.header"));

        for(String name : names) {
            Area area = areaManager.getArea(name);
            Chat.send(sender, Messages.get("list.entry",
                    Placeholder.unparsed("name", name),
                    Placeholder.unparsed("x1", String.valueOf(area.getMinX())),
                    Placeholder.unparsed("y1", String.valueOf(area.getMinY())),
                    Placeholder.unparsed("z1", String.valueOf(area.getMinZ())),
                    Placeholder.unparsed("x2", String.valueOf(area.getMaxX())),
                    Placeholder.unparsed("y2", String.valueOf(area.getMaxY())),
                    Placeholder.unparsed("z2", String.valueOf(area.getMaxZ()))));
        }
    }

    private void handleEdit(CommandSender sender, String[] args) {
        Player player = asPlayer(sender);
        if(player == null) {
            return;
        }

        Area area = requireArea(player, args, "edit");
        if(area == null) {
            return;
        }

        World world = requireWorld(player, area);
        if(world == null) {
            return;
        }

        selectionManager.setPos1(player.getUniqueId(),
                new Location(world, area.getMinX(), area.getMinY(), area.getMinZ()));
        selectionManager.setPos2(player.getUniqueId(),
                new Location(world, area.getMaxX(), area.getMaxY(), area.getMaxZ()));
        selectionManager.startParticles(player);

        player.getInventory().addItem(selectionManager.createWand());

        Chat.send(player, "<#a8b4e0>! <gray>Editing <white>" + area.getName()
                + "<gray>. Reselect bounds then run <white>/ar save " + area.getName());
    }

    private void handleSave(CommandSender sender, String[] args) {
        Player player = asPlayer(sender);
        if(player == null) {
            return;
        }

        Area old = requireArea(player, args, "save");
        if(old == null) {
            return;
        }

        SelectionManager.Selection selection = requireSelection(player);
        if(selection == null) {
            return;
        }

        Area updated = new Area(old.getName(), selection.getPos1(), selection.getPos2());
        updated.setAutoResetEnabled(old.isAutoResetEnabled());
        updated.setScheduleSeconds(old.getScheduleSeconds());
        updated.setMaxChanges(old.getMaxChanges());
        updated.setCacheEntireArea(old.getCacheEntireArea());
        updated.setTrackingEnabled(old.isTrackingEnabled());

        resetScheduler.unscheduleArea(old.getName());
        areaManager.replaceArea(updated);
        blockTracker.clearChanges(old.getName());
        resetScheduler.scheduleArea(updated);

        selectionManager.clearSelection(player.getUniqueId());

        Chat.send(player, "<green>> <gray>Area <white>" + old.getName() + "<gray> bounds updated.");
        sendAreaInfo(player, updated);
    }

    private void handleDebug(CommandSender sender) {
        Player player = sender instanceof Player ? (Player) sender : null;

        if(player != null && debugTasks.containsKey(player.getUniqueId())) {
            SchedulerBridge.cancel(debugTasks.remove(player.getUniqueId()));
            Chat.send(player, "<red>! <gray>Debug overlay stopped.");
            return;
        }

        sendDebugReport(sender);

        if(player == null) {
            return;
        }

        UUID uuid = player.getUniqueId();
        Object task = SchedulerBridge.runEntityRepeating(Main.getInstance(), player,
                () -> Chat.actionBar(player, overlayText()), OVERLAY_PERIOD_TICKS, OVERLAY_PERIOD_TICKS);

        debugTasks.put(uuid, task);
        Chat.send(player, "<#a8b4e0>! <gray>Debug overlay started. Run <white>/ar debug <gray>again to stop.");
    }

    private void handleHighlight(CommandSender sender, String[] args) {
        Player player = asPlayer(sender);
        if(player == null) {
            return;
        }

        UUID uuid = player.getUniqueId();
        if(highlightTasks.containsKey(uuid)) {
            SchedulerBridge.cancel(highlightTasks.remove(uuid));
            Chat.send(player, "<red>! <gray>Highlight stopped.");
            return;
        }

        Area area = requireArea(player, args, "highlight");
        if(area == null) {
            return;
        }

        World world = requireWorld(player, area);
        if(world == null) {
            return;
        }

        Location min = new Location(world, area.getMinX(), area.getMinY(), area.getMinZ());
        Location max = new Location(world, area.getMaxX(), area.getMaxY(), area.getMaxZ());

        Object task = SchedulerBridge.runEntityRepeating(Main.getInstance(), player,
                () -> ParticleUtil.drawBoxGradient(player, min, max, PARTICLE_FROM, PARTICLE_TO),
                HIGHLIGHT_PERIOD_TICKS, HIGHLIGHT_PERIOD_TICKS);

        highlightTasks.put(uuid, task);
        Chat.send(player, "<#a8b4e0>! <gray>Highlighting <white>" + area.getName() + "<gray>. Run again to stop.");
    }

    private String overlayText() {
        int changes = 0;
        for(String name : areaManager.getAreaNames()) {
            changes += blockTracker.getChangeCount(name);
        }

        Runtime runtime = Runtime.getRuntime();
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MB;
        long maxMb = runtime.maxMemory() / BYTES_PER_MB;

        return GRAD + "◆</gradient>"
                + "  " + gradientHex(0.0) + usedMb + " <gray>/ <white>" + maxMb + "<gray>MB"
                + "  " + gradientHex(0.25) + "◆"
                + "  " + gradientHex(0.5) + changes + "<gray> changes"
                + "  " + gradientHex(0.75) + "◆"
                + "  " + gradientHex(1.0) + areaManager.getAreaNames().size() + "<gray> areas"
                + "  " + GRAD_R + "◆</gradient>";
    }

    private void sendDebugReport(CommandSender sender) {
        ExecutorService executor = blockTracker.getExecutor();
        String workers = "<white>?";
        if(executor instanceof ThreadPoolExecutor) {
            ThreadPoolExecutor pool = (ThreadPoolExecutor) executor;
            workers = "<white>" + pool.getCorePoolSize() + " <gray>pool <white>"
                    + pool.getCompletedTaskCount() + " <gray>completed";
        }

        Runtime runtime = Runtime.getRuntime();
        long usedMb = (runtime.totalMemory() - runtime.freeMemory()) / BYTES_PER_MB;
        long maxMb = runtime.maxMemory() / BYTES_PER_MB;

        Chat.send(sender, GRAD + "<b>Debug</b></gradient>");
        Chat.send(sender, "  <gray>Workers " + workers);
        Chat.send(sender, "  <gray>Heap <white>" + usedMb + "MB <gray>/ <white>" + maxMb + "MB");
        Chat.send(sender, "  <gray>Storage <white>" + StorageFactory.areasType()
                + " <gray>areas <white>" + StorageFactory.changesType() + " <gray>changes");
        Chat.send(sender, "  <gray>Scheduler "
                + (resetScheduler.isGlobalRunning() ? "<green>running" : "<red>stopped")
                + " <gray>per-area <white>" + resetScheduler.perAreaTaskCount());

        Collection<String> names = areaManager.getAreaNames();
        if(names.isEmpty()) {
            return;
        }

        Chat.send(sender, "  " + GRAD + "<b>Areas</b></gradient> <gray>(" + names.size() + ")");

        for(String name : names) {
            Area area = areaManager.getArea(name);
            Chat.send(sender, "  <dark_gray>◈ <white>" + name
                    + " <gray>changes <white>" + blockTracker.getChangeCount(name)
                    + " <gray>reset <white>" + area.isAutoResetEnabled()
                    + " <gray>sched <white>" + scheduleLabel(area)
                    + " <gray>track <white>" + area.isTrackingEnabled());
        }
    }

    private void sendOverview(CommandSender sender) {
        sendPluginInfo(sender);

        if(!sender.hasPermission("arearesetter.list")) {
            return;
        }

        Collection<String> names = areaManager.getAreaNames();
        if(names.isEmpty()) {
            Chat.send(sender, "  <gray>No areas yet. Use <white>/ar create <name> <gray>to get started.");
        } else {
            for(String name : names) {
                sendAreaInfo(sender, areaManager.getArea(name));
            }
        }

        sendHelp(sender);
    }

    private void sendAreaInfo(CommandSender sender, Area area) {
        String world = area.getWorld() != null ? area.getWorld().getName() : "unknown";
        String maxChanges = area.getMaxChanges() != null ? String.valueOf(area.getMaxChanges()) : "global";
        String cache = area.getCacheEntireArea() != null ? String.valueOf(area.getCacheEntireArea()) : "global";

        Chat.send(sender, GRAD + "<b>" + area.getName() + "</b></gradient>");
        Chat.send(sender, "  <gray>World <white>" + world);
        Chat.send(sender, "  <gray>Min <white>" + area.getMinX() + " " + area.getMinY() + " " + area.getMinZ());
        Chat.send(sender, "  <gray>Max <white>" + area.getMaxX() + " " + area.getMaxY() + " " + area.getMaxZ());
        Chat.send(sender, "  <gray>Changes <white>" + blockTracker.getChangeCount(area.getName()));
        Chat.send(sender, "  <gray>Auto-reset " + state(area.isAutoResetEnabled())
                + " <gray>every <white>" + scheduleLabel(area));
        Chat.send(sender, "  <gray>Tracking " + state(area.isTrackingEnabled())
                + " <gray>max <white>" + maxChanges + " <gray>cache <white>" + cache);
    }

    @SuppressWarnings("deprecation")
    private static void sendPluginInfo(CommandSender sender) {
        PluginDescriptionFile description = Main.getInstance().getDescription();

        Chat.send(sender, GRAD + "<b>AreaResetter</b></gradient> <gray>v" + description.getVersion());

        if(description.getDescription() != null && !description.getDescription().isEmpty()) {
            Chat.send(sender, "  <gray>" + description.getDescription());
        }

        Chat.send(sender, "  <gray>by <white>" + String.join(" & ", description.getAuthors()));
    }

    private static void sendHelp(CommandSender sender) {
        Chat.send(sender, GRAD + "<b>Commands</b></gradient>");
        Chat.send(sender, "  <aqua>/ar wand <gray>selection wand");
        Chat.send(sender, "  <aqua>/ar create <yellow><name> <gray>create area from selection");
        Chat.send(sender, "  <aqua>/ar delete <yellow><name> <gray>delete area");
        Chat.send(sender, "  <aqua>/ar reset <gold>[name] <gray>reset area or all");
        Chat.send(sender, "  <aqua>/ar list <gray>list all areas");
        Chat.send(sender, "  <aqua>/ar info <yellow><name> <gray>area details");
        Chat.send(sender, "  <aqua>/ar edit <yellow><name> <gray>re-select area bounds");
        Chat.send(sender, "  <aqua>/ar save <yellow><name> <gray>apply new bounds");
        Chat.send(sender, "  <aqua>/ar set <yellow><name> <key> <value> <gray>per-area settings");
        Chat.send(sender, "    <gray>keys: <aqua>" + String.join(" <gray>/ <aqua>", SET_KEYS));
        Chat.send(sender, "  <aqua>/ar debug <gray>stats + live action bar overlay");
        Chat.send(sender, "  <aqua>/ar highlight <yellow><name> <gray>toggle area outline particles");
    }

    private @Nullable Player asPlayer(CommandSender sender) {
        if(sender instanceof Player) {
            return (Player) sender;
        }

        Chat.send(sender, Messages.get("command.players-only"));
        return null;
    }

    private @Nullable Area requireArea(CommandSender sender, String[] args, String usage) {
        if(args.length < 2) {
            Chat.send(sender, "<yellow>! <gray>Usage: <aqua>/ar " + usage + " <yellow><name>");
            return null;
        }

        Area area = areaManager.getArea(args[1]);
        if(area == null) {
            Chat.send(sender, Messages.get("area.not-found"));
        }

        return area;
    }

    private @Nullable SelectionManager.Selection requireSelection(Player player) {
        if(!selectionManager.hasCompleteSelection(player.getUniqueId())) {
            Chat.send(player, Messages.get("area.no-selection"));
            return null;
        }

        return selectionManager.getSelection(player.getUniqueId());
    }

    private static @Nullable World requireWorld(CommandSender sender, Area area) {
        World world = area.getWorld();
        if(world == null) {
            Chat.send(sender, "<red>! <gray>Area world is not loaded.");
        }

        return world;
    }

    private static String scheduleLabel(Area area) {
        return area.getScheduleSeconds() != null ? area.getScheduleSeconds() + "s" : "global";
    }

    private static String state(boolean enabled) {
        return enabled ? "<green>enabled" : "<red>disabled";
    }

    private static String gradientHex(double t) {
        int r = (int) (0xa8 + (0xe0 - 0xa8) * t);
        int g = (int) (0xb4 + (0xa4 - 0xb4) * t);
        int b = (int) (0xe0 + (0xd8 - 0xe0) * t);
        return String.format("<#%02x%02x%02x>", r, g, b);
    }

    private static @Nullable Integer parseIntOrNull(String value) {
        try {
            return Integer.parseInt(value);
        } catch(NumberFormatException e) {
            return null;
        }
    }
}
