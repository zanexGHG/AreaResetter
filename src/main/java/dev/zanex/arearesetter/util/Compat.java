package dev.zanex.arearesetter.util;

import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.enchantments.Enchantment;

/** API that Bukkit renamed between 1.13 and today, resolved once at class-load. */
public final class Compat {
    /** {@code REDSTONE} up to 1.20.4, {@code DUST} from 1.20.5 on. */
    public static final Particle DUST = particle("DUST", "REDSTONE");

    /** Field renamed in 1.20.5; the registry key never changed. */
    public static final Enchantment UNBREAKING = Enchantment.getByKey(NamespacedKey.minecraft("unbreaking"));

    /** Clients only understand {@code §x} hex sequences from 1.16 on. */
    public static final boolean HEX_COLORS = hasBungeeHexColors();

    private Compat() {
    }

    private static Particle particle(String... names) {
        for(String name : names) {
            try {
                return (Particle) Particle.class.getField(name).get(null);
            } catch(ReflectiveOperationException ignored) {
            }
        }
        return null;
    }

    private static boolean hasBungeeHexColors() {
        try {
            Class.forName("net.md_5.bungee.api.ChatColor").getMethod("of", String.class);
            return true;
        } catch(ReflectiveOperationException e) {
            return false;
        }
    }
}
