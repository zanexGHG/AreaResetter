package dev.zanex.arearesetter.util;

import net.kyori.adventure.platform.bukkit.BukkitAudiences;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * The bundled Adventure is relocated, so components cannot be handed to
 * {@code CommandSender#sendMessage} and go through {@link BukkitAudiences}.
 */
@SuppressWarnings("deprecation")
public final class Chat {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final LegacyComponentSerializer LEGACY = Compat.HEX_COLORS
            ? LegacyComponentSerializer.builder().hexColors().useUnusualXRepeatedCharacterHexFormat().build()
            : LegacyComponentSerializer.legacySection();

    private static BukkitAudiences audiences;

    private Chat() {
    }

    public static void init(Plugin plugin) {
        audiences = BukkitAudiences.create(plugin);
    }

    public static void close() {
        if(audiences != null) {
            audiences.close();
            audiences = null;
        }
    }

    public static void send(CommandSender sender, Component message) {
        audiences.sender(sender).sendMessage(message);
    }

    public static void send(CommandSender sender, String miniMessage) {
        send(sender, MM.deserialize(miniMessage));
    }

    public static void broadcast(Component message) {
        audiences.all().sendMessage(message);
    }

    public static void actionBar(Player player, String miniMessage) {
        audiences.player(player).sendActionBar(MM.deserialize(miniMessage));
    }

    public static Component render(String miniMessage) {
        return MM.deserialize(miniMessage);
    }

    /** Item names and lore still take legacy strings on every version. */
    public static String legacy(Component component) {
        return LEGACY.serialize(component);
    }
}
