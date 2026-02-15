package dev.zanex.arearesetter.config;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;

public final class Messages {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static YamlConfiguration config;
    private static TagResolver prefixResolver;

    public static void load(Plugin plugin) {
        config = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "messages.yml"));

        String rawPrefix = config.getString("prefix", "<gradient:#a8b4e0:#e0a4d8>AR</gradient>");
        prefixResolver = Placeholder.component("prefix", MM.deserialize(rawPrefix));
    }

    public static Component get(String key, TagResolver... resolvers) {
        String raw = config.getString(key, "<red>! <gray>Missing key: <white>" + key);
        TagResolver[] all = new TagResolver[resolvers.length + 1];
        all[0] = prefixResolver;

        System.arraycopy(resolvers, 0, all, 1, resolvers.length);
        return MM.deserialize(raw, all);
    }

    public static Component get(String key) {
        return MM.deserialize(
                config.getString(key, "<red>! <gray>Missing key: <white>" + key),
                prefixResolver);
    }
}
