package dev.zanex.arearesetter.commands;

import dev.zanex.arearesetter.Main;
import dev.zanex.arearesetter.area.Area;
import dev.zanex.arearesetter.area.AreaManager;
import dev.zanex.arearesetter.config.Messages;
import dev.zanex.arearesetter.scheduler.ResetScheduler;
import dev.zanex.arearesetter.selection.SelectionManager;
import dev.zanex.arearesetter.storage.StorageFactory;
import dev.zanex.arearesetter.tracking.BlockTracker;
import dev.zanex.arearesetter.util.ParticleUtil;
import dev.zanex.arearesetter.util.SchedulerBridge;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.jspecify.annotations.NonNull;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.stream.Stream;

public final class AreaResetterCommand implements CommandExecutor, TabCompleter {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final List<String> SET_KEYS = List.of("auto-reset", "schedule", "max-changes", "cache-area", "tracking");

    private static final String GRAD = "<gradient:#a8b4e0:#e0a4d8>";
    private static final String GRAD_R = "<gradient:#e0a4d8:#a8b4e0>";

    private static final Color PARTICLE_C1 = Color.fromRGB(0xa8, 0xb4, 0xe0);
    private static final Color PARTICLE_C2 = Color.fromRGB(0xe0, 0xa4, 0xd8);

    private final AreaManager areaManager;
    private final SelectionManager selectionManager;
    private final BlockTracker blockTracker;
    private final ResetScheduler resetScheduler;

    private final Map<UUID, Object> debugTasks = new ConcurrentHashMap<>();
    private final Map<UUID, List<Object>> highlightTasks = new ConcurrentHashMap<>();
    private final Map<UUID, String> editingSessions = new ConcurrentHashMap<>();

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

        if(args[0].equalsIgnoreCase("info") && args.length == 1) {
            sendPluginInfo(sender);
            return true;
        }

        switch(args[0].toLowerCase()) {
            case "wand" -> { if(checkPerm(sender, "arearesetter.wand")) handleWand(sender); }
            case "create" -> { if(checkPerm(sender, "arearesetter.create")) handleCreate(sender, args); }
            case "delete" -> { if(checkPerm(sender, "arearesetter.delete")) handleDelete(sender, args); }
            case "reset" -> { if(checkPerm(sender, "arearesetter.reset")) handleReset(sender, args); }
            case "list" -> { if(checkPerm(sender, "arearesetter.list")) handleList(sender); }
            case "set" -> { if(checkPerm(sender, "arearesetter.set")) handleSet(sender, args); }
            case "info" -> { if(checkPerm(sender, "arearesetter.info")) handleInfo(sender, args); }
            case "edit" -> { if(checkPerm(sender, "arearesetter.edit")) handleEdit(sender, args); }
            case "save" -> { if(checkPerm(sender, "arearesetter.edit")) handleSave(sender, args); }
            case "debug" -> { if(checkPerm(sender, "arearesetter.debug")) handleDebug(sender); }
            case "highlight" -> { if(checkPerm(sender, "arearesetter.highlight")) handleHighlight(sender, args); }
            default -> sendHelp(sender);
        }

        return true;
    }

    @Override
    public @NonNull List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String @NonNull [] args) {
        if(args.length <= 1) {
            return Stream.of("wand","create","delete","reset","list","set","info","edit","save","debug","highlight")
                    .filter(s -> args.length == 0 || s.startsWith(args[0].toLowerCase()))
                    .toList();
        }

        if(args.length == 2) {
            return switch(args[0].toLowerCase()) {
                case "reset","delete","info","set","highlight","edit","save" ->
                        areaManager.getAreaNames().stream()
                                .filter(s -> s.startsWith(args[1].toLowerCase()))
                                .toList();
                default -> List.of();
            };
        }

        if(args.length == 3 && args[0].equalsIgnoreCase("set")) {
            return SET_KEYS.stream()
                    .filter(k -> k.startsWith(args[2].toLowerCase()))
                    .toList();
        }

        if(args.length == 4 && args[0].equalsIgnoreCase("set")) {
            return switch(args[2].toLowerCase()) {
                case "auto-reset","cache-area","tracking" -> List.of("true","false");
                case "schedule" -> List.of("0","30","60","300","600","3600");
                case "max-changes" -> List.of("-1","100","500","1000","5000");
                default -> List.of();
            };
        }

        return List.of();
    }

    private void handleWand(CommandSender sender) {
        if(!(sender instanceof Player player)) {
            sender.sendMessage(Messages.get("command.players-only"));
            return;
        }

        ItemStack wand = new ItemStack(Material.STICK);
        wand.editMeta(meta -> {
            meta.displayName(Messages.get("wand.item-name"));
            meta.lore(List.of(Messages.get("wand.lore-pos1"), Messages.get("wand.lore-pos2")));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        });

        selectionManager.markAsWand(wand);
        player.getInventory().addItem(wand);
        player.sendMessage(Messages.get("wand.received"));
    }

    private void handleCreate(CommandSender sender, String[] args) {
        if(!(sender instanceof Player player)) {
            sender.sendMessage(Messages.get("command.players-only"));
            return;
        }

        if(args.length < 2) {
            player.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar create <yellow><name>"));
            return;
        }

        String name = args[1];
        if(areaManager.exists(name)) {
            player.sendMessage(Messages.get("area.already-exists"));
            return;
        }

        if(!selectionManager.hasCompleteSelection(player.getUniqueId())) {
            player.sendMessage(Messages.get("area.no-selection"));
            return;
        }

        SelectionManager.Selection sel = selectionManager.getSelection(player.getUniqueId());
        areaManager.addArea(new Area(name, sel.getPos1(), sel.getPos2()));
        selectionManager.clearSelection(player.getUniqueId());

        player.sendMessage(Messages.get("area.created", Placeholder.unparsed("name", name)));
    }

    private void handleDelete(CommandSender sender, String[] args) {
        if(args.length < 2) {
            sender.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar delete <yellow><name>"));
            return;
        }

        String name = args[1];
        if(!areaManager.exists(name)) {
            sender.sendMessage(Messages.get("area.not-found"));
            return;
        }

        resetScheduler.unscheduleArea(name);
        areaManager.removeArea(name);
        blockTracker.clearChanges(name);
        sender.sendMessage(Messages.get("area.deleted", Placeholder.unparsed("name", name)));
    }

    private void handleReset(CommandSender sender, String[] args) {
        if(args.length < 2) {
            sender.sendMessage(Messages.get("reset.starting-all"));

            long start = System.currentTimeMillis();
            int count = 0;
            for(Area area : areaManager.getAllAreas()) {
                blockTracker.resetArea(area);
                count++;
            }

            sender.sendMessage(Messages.get("reset.done-all",
                    Placeholder.unparsed("count", String.valueOf(count)),
                    Placeholder.unparsed("ms", String.valueOf(System.currentTimeMillis() - start))));
            return;
        }

        String name = args[1];
        Area area = areaManager.getArea(name);
        if(area == null) {
            sender.sendMessage(Messages.get("area.not-found"));
            return;
        }

        sender.sendMessage(Messages.get("reset.starting-one", Placeholder.unparsed("name", name)));

        long start = System.currentTimeMillis();
        blockTracker.resetArea(area).thenAccept(blockCount ->
                sender.sendMessage(Messages.get("reset.done-one",
                        Placeholder.unparsed("count", String.valueOf(blockCount)),
                        Placeholder.unparsed("name", name),
                        Placeholder.unparsed("ms", String.valueOf(System.currentTimeMillis() - start)))));
    }

    private void handleSet(CommandSender sender, String[] args) {
        if(args.length < 4) {
            sender.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar set <yellow><name> <key> <value>"));
            return;
        }

        String name = args[1];
        Area area = areaManager.getArea(name);
        if(area == null) {
            sender.sendMessage(Messages.get("area.not-found"));
            return;
        }

        String key = args[2].toLowerCase();
        String value = args[3].toLowerCase();
        switch(key) {
            case "auto-reset" -> {
                area.setAutoResetEnabled(Boolean.parseBoolean(value));
                resetScheduler.scheduleArea(area);
            }
            case "schedule" -> {
                Integer v = value.equals("off") || value.equals("0") ? null : parseIntSafe(value);
                area.setScheduleSeconds(v);
                resetScheduler.scheduleArea(area);
            }
            case "max-changes" -> area.setMaxChanges(value.equals("-1") ? null : parseIntSafe(value));
            case "cache-area" -> area.setCacheEntireArea(Boolean.parseBoolean(value));
            case "tracking" -> area.setTrackingEnabled(Boolean.parseBoolean(value));
            default -> {
                sender.sendMessage(MM.deserialize("<red>! <gray>Unknown key. Valid: <white>" + String.join(", ", SET_KEYS)));
                return;
            }
        }

        areaManager.save();
        sender.sendMessage(Messages.get("area.set-done",
                Placeholder.unparsed("key", key),
                Placeholder.unparsed("value", value),
                Placeholder.unparsed("name", name)));
    }

    private void handleInfo(CommandSender sender, String[] args) {
        if(args.length < 2) {
            sender.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar info <yellow><name>"));
            return;
        }

        String name = args[1];
        Area area = areaManager.getArea(name);
        if(area == null) {
            sender.sendMessage(Messages.get("area.not-found"));
            return;
        }

        sendAreaInfo(sender, area);
    }

    private void handleList(CommandSender sender) {
        Collection<String> names = areaManager.getAreaNames();
        if(names.isEmpty()) {
            sender.sendMessage(Messages.get("list.empty"));
            return;
        }

        sender.sendMessage(Messages.get("list.header"));

        for(String name : names) {
            Area area = areaManager.getArea(name);
            sender.sendMessage(Messages.get("list.entry",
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
        if(!(sender instanceof Player player)) {
            sender.sendMessage(Messages.get("command.players-only"));
            return;
        }

        if(args.length < 2) {
            player.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar edit <yellow><name>"));
            return;
        }

        String name = args[1].toLowerCase();
        Area area = areaManager.getArea(name);
        if(area == null) {
            player.sendMessage(Messages.get("area.not-found"));
            return;
        }

        World world = area.getWorld();
        if(world == null) {
            player.sendMessage(MM.deserialize("<red>! <gray>Area world is not loaded."));
            return;
        }

        selectionManager.setPos1(player.getUniqueId(), new Location(world, area.getMinX(), area.getMinY(), area.getMinZ()));
        selectionManager.setPos2(player.getUniqueId(), new Location(world, area.getMaxX(), area.getMaxY(), area.getMaxZ()));
        selectionManager.startParticles(player);

        ItemStack wand = new ItemStack(Material.STICK);
        wand.editMeta(meta -> {
            meta.displayName(Messages.get("wand.item-name"));
            meta.lore(List.of(Messages.get("wand.lore-pos1"), Messages.get("wand.lore-pos2")));
            meta.addEnchant(Enchantment.UNBREAKING, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        });

        selectionManager.markAsWand(wand);
        player.getInventory().addItem(wand);

        editingSessions.put(player.getUniqueId(), name);
        player.sendMessage(MM.deserialize("<#a8b4e0>! <gray>Editing <white>" + area.getName() + "<gray>. Reselect bounds then run <white>/ar save " + area.getName()));
    }

    private void handleSave(CommandSender sender, String[] args) {
        if(!(sender instanceof Player player)) {
            sender.sendMessage(Messages.get("command.players-only"));
            return;
        }

        if(args.length < 2) {
            player.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar save <yellow><name>"));
            return;
        }

        String name = args[1].toLowerCase();
        Area old = areaManager.getArea(name);
        if(old == null) {
            player.sendMessage(Messages.get("area.not-found"));
            return;
        }

        if(!selectionManager.hasCompleteSelection(player.getUniqueId())) {
            player.sendMessage(Messages.get("area.no-selection"));
            return;
        }

        SelectionManager.Selection sel = selectionManager.getSelection(player.getUniqueId());
        Area updated = new Area(old.getName(), sel.getPos1(), sel.getPos2());
        updated.setAutoResetEnabled(old.isAutoResetEnabled());
        updated.setScheduleSeconds(old.getScheduleSeconds());
        updated.setMaxChanges(old.getMaxChanges());
        updated.setCacheEntireArea(old.getCacheEntireArea());
        updated.setTrackingEnabled(old.isTrackingEnabled());

        resetScheduler.unscheduleArea(name);
        areaManager.replaceArea(updated);
        blockTracker.clearChanges(name);
        resetScheduler.scheduleArea(updated);

        selectionManager.clearSelection(player.getUniqueId());
        editingSessions.remove(player.getUniqueId());

        player.sendMessage(MM.deserialize("<green>> <gray>Area <white>" + old.getName() + "<gray> bounds updated."));
        sendAreaInfo(player, updated);
    }

    private void handleDebug(CommandSender sender) {
        if(!(sender instanceof Player player)) {
            sendDebugChat(sender);
            return;
        }

        UUID uuid = player.getUniqueId();
        if(debugTasks.containsKey(uuid)) {
            SchedulerBridge.cancel(debugTasks.remove(uuid));
            player.sendMessage(MM.deserialize("<red>! <gray>Debug overlay stopped."));
            return;
        }

        sendDebugChat(sender);

        Object task = SchedulerBridge.runEntityRepeating(Main.getInstance(), player, () -> {
            Runtime rt = Runtime.getRuntime();
            long usedMB = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
            long maxMB = rt.maxMemory() / (1024 * 1024);

            int totalChg = areaManager.getAreaNames().stream().mapToInt(n -> blockTracker.getChangeCount(n)).sum();
            int areaCount = areaManager.getAreaNames().size();

            String bar = GRAD + "◆</gradient>"
                    + "  " + gradHex(0.0) + usedMB + " <gray>/ <white>" + maxMB + "<gray>MB"
                    + "  " + gradHex(0.25) + "◆"
                    + "  " + gradHex(0.5) + totalChg + "<gray> changes"
                    + "  " + gradHex(0.75) + "◆"
                    + "  " + gradHex(1.0) + areaCount + "<gray> areas"
                    + "  " + GRAD_R + "◆</gradient>";
            player.sendActionBar(MM.deserialize(bar));
        }, 20L, 20L);

        debugTasks.put(uuid, task);
        player.sendMessage(MM.deserialize("<#a8b4e0>! <gray>Debug overlay started. Run <white>/ar debug <gray>again to stop."));
    }

    private void handleHighlight(CommandSender sender, String[] args) {
        if(!(sender instanceof Player player)) {
            sender.sendMessage(Messages.get("command.players-only"));
            return;
        }

        if(args.length < 2) {
            player.sendMessage(MM.deserialize("<yellow>! <gray>Usage: <aqua>/ar highlight <yellow><name>"));
            return;
        }

        String name = args[1];
        Area area = areaManager.getArea(name);
        if(area == null) {
            player.sendMessage(Messages.get("area.not-found"));
            return;
        }

        UUID uuid = player.getUniqueId();
        if(highlightTasks.containsKey(uuid)) {
            highlightTasks.remove(uuid).forEach(SchedulerBridge::cancel);
            player.sendMessage(MM.deserialize("<red>! <gray>Highlight stopped."));
            return;
        }

        World world = area.getWorld();
        if(world == null) {
            player.sendMessage(MM.deserialize("<red>! <gray>Area world is not loaded."));
            return;
        }

        Location min = new Location(world, area.getMinX(), area.getMinY(), area.getMinZ());
        Location max = new Location(world, area.getMaxX(), area.getMaxY(), area.getMaxZ());
        Object task = SchedulerBridge.runEntityRepeating(Main.getInstance(), player, () -> {
            ParticleUtil.drawBoxGradient(player, min, max, PARTICLE_C1, PARTICLE_C2);
        }, 5L, 5L);

        highlightTasks.put(uuid, List.of(task));
        player.sendMessage(MM.deserialize("<#a8b4e0>! <gray>Highlighting <white>" + name + "<gray>. Run again to stop."));
    }

    private void sendDebugChat(CommandSender sender) {
        ExecutorService exec = blockTracker.getExecutor();
        String workerLine = "<white>?";
        if(exec instanceof ThreadPoolExecutor tp) {
            workerLine = "<white>" + tp.getCorePoolSize() + " <gray>pool <white>" + tp.getCompletedTaskCount() + " <gray>completed";
        }

        Runtime rt = Runtime.getRuntime();
        long usedMB = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long maxMB = rt.maxMemory() / (1024 * 1024);

        sender.sendMessage(MM.deserialize(GRAD + "<b>Debug</b></gradient>"));
        sender.sendMessage(MM.deserialize("  <gray>Workers " + workerLine));
        sender.sendMessage(MM.deserialize("  <gray>Heap <white>" + usedMB + "MB <gray>/ <white>" + maxMB + "MB"));
        sender.sendMessage(MM.deserialize("  <gray>Storage <white>" + StorageFactory.areasType() + " <gray>areas <white>" + StorageFactory.changesType() + " <gray>changes"));
        sender.sendMessage(MM.deserialize("  <gray>Scheduler " + (resetScheduler.isGlobalRunning() ? "<green>running" : "<red>stopped") + " <gray>per-area <white>" + resetScheduler.perAreaTaskCount()));

        Collection<String> names = areaManager.getAreaNames();
        if(!names.isEmpty()) {
            sender.sendMessage(MM.deserialize("  " + GRAD + "<b>Areas</b></gradient> <gray>(" + names.size() + ")"));

            for(String name : names) {
                Area area = areaManager.getArea(name);
                String sched = area.getScheduleSeconds() != null ? area.getScheduleSeconds() + "s" : "global";
                sender.sendMessage(MM.deserialize(
                        "  <dark_gray>◈ <white>" + name
                        + " <gray>changes <white>" + blockTracker.getChangeCount(name)
                        + " <gray>reset <white>" + area.isAutoResetEnabled()
                        + " <gray>sched <white>" + sched
                        + " <gray>track <white>" + area.isTrackingEnabled()));
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static void sendPluginInfo(CommandSender sender) {
        PluginDescriptionFile desc = Main.getInstance().getDescription();
        String ver = desc.getVersion();
        String authors = String.join(" & ", desc.getAuthors());
        String description = Main.getInstance().getPluginMeta().getDescription() == null ? "" : Main.getInstance().getPluginMeta().getDescription();
        sender.sendMessage(MM.deserialize(GRAD + "<b>AreaResetter</b></gradient> <gray>v" + ver));

        if(!description.isEmpty()) {
            sender.sendMessage(MM.deserialize("  <gray>" + description));
        }

        sender.sendMessage(MM.deserialize("  <gray>by <white>" + authors));
    }

    private static boolean checkPerm(CommandSender sender, String permission) {
        if(!sender.hasPermission(permission)) {
            sender.sendMessage(Messages.get("command.no-permission"));
            return false;
        }
        return true;
    }

    private void sendOverview(CommandSender sender) {
        sendPluginInfo(sender);

        if(!sender.hasPermission("arearesetter.list")) {
            return;
        }

        Collection<String> names = areaManager.getAreaNames();
        if(names.isEmpty()) {
            sender.sendMessage(MM.deserialize("  <gray>No areas yet. Use <white>/ar create <name> <gray>to get started."));
        } else {
            for(String name : names) {
                sendAreaInfo(sender, areaManager.getArea(name));
            }
        }

        sendHelp(sender);
    }

    private void sendAreaInfo(CommandSender sender, Area area) {
        String world = area.getWorld() != null ? area.getWorld().getName() : "unknown";
        String sched = area.getScheduleSeconds() != null ? area.getScheduleSeconds() + "s" : "global";
        String maxCh = area.getMaxChanges() != null ? String.valueOf(area.getMaxChanges()) : "global";
        String cache = area.getCacheEntireArea() != null ? String.valueOf(area.getCacheEntireArea()) : "global";
        String resetState = area.isAutoResetEnabled() ? "<green>enabled" : "<red>disabled";
        String trackState = area.isTrackingEnabled() ? "<green>enabled" : "<red>disabled";

        sender.sendMessage(MM.deserialize(GRAD + "<b>" + area.getName() + "</b></gradient>"));
        sender.sendMessage(MM.deserialize("  <gray>World <white>" + world));
        sender.sendMessage(MM.deserialize("  <gray>Min <white>" + area.getMinX() + " " + area.getMinY() + " " + area.getMinZ()));
        sender.sendMessage(MM.deserialize("  <gray>Max <white>" + area.getMaxX() + " " + area.getMaxY() + " " + area.getMaxZ()));
        sender.sendMessage(MM.deserialize("  <gray>Changes <white>" + blockTracker.getChangeCount(area.getName())));
        sender.sendMessage(MM.deserialize("  <gray>Auto-reset " + resetState + " <gray>every <white>" + sched));
        sender.sendMessage(MM.deserialize("  <gray>Tracking " + trackState + " <gray>max <white>" + maxCh + " <gray>cache <white>" + cache));
    }

    private static void sendHelp(CommandSender sender) {
        sender.sendMessage(MM.deserialize(GRAD + "<b>Commands</b></gradient>"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar wand <gray>selection wand"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar create <yellow><name> <gray>create area from selection"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar delete <yellow><name> <gray>delete area"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar reset <gold>[name] <gray>reset area or all"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar list <gray>list all areas"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar info <yellow><name> <gray>area details"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar edit <yellow><name> <gray>re-select area bounds"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar save <yellow><name> <gray>apply new bounds"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar set <yellow><name> <key> <value> <gray>per-area settings"));
        sender.sendMessage(MM.deserialize("    <gray>keys: <aqua>" + String.join(" <gray>/ <aqua>", SET_KEYS)));
        sender.sendMessage(MM.deserialize("  <aqua>/ar debug <gray>stats + live action bar overlay"));
        sender.sendMessage(MM.deserialize("  <aqua>/ar highlight <yellow><name> <gray>toggle area outline particles"));
    }

    private static String gradHex(double t) {
        int r = (int)(0xa8 + (0xe0 - 0xa8) * t);
        int g = (int)(0xb4 + (0xa4 - 0xb4) * t);
        int b = (int)(0xe0 + (0xd8 - 0xe0) * t);
        return String.format("<#%02x%02x%02x>", r, g, b);
    }

    private static @Nullable Integer parseIntSafe(String s) {
        try {
            return Integer.parseInt(s);
        } catch(NumberFormatException e) {
            return null;
        }
    }
}
