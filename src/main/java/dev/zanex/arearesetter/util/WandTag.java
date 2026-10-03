package dev.zanex.arearesetter.util;

import dev.zanex.arearesetter.Main;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/**
 * Tags the selection wand. PersistentDataContainer only exists from 1.14, hence
 * the reflection; older servers fall back to a lore marker, which survives there
 * because 1.13 stores lore as raw strings rather than components. Both markers
 * are accepted so wands from an earlier build keep working.
 */
public final class WandTag {
    private static final String LORE_TAG = "§a§r§e§a";

    private static final Method GET_CONTAINER;
    private static final Method CONTAINER_SET;
    private static final Method CONTAINER_HAS;
    private static final Object BYTE_TYPE;
    private static final boolean SUPPORTED;

    private static NamespacedKey key;

    static {
        Method getContainer = null;
        Method set = null;
        Method has = null;
        Object byteType = null;

        try {
            Class<?> dataType = Class.forName("org.bukkit.persistence.PersistentDataType");
            Class<?> container = Class.forName("org.bukkit.persistence.PersistentDataContainer");

            getContainer = ItemMeta.class.getMethod("getPersistentDataContainer");
            set = container.getMethod("set", NamespacedKey.class, dataType, Object.class);
            has = container.getMethod("has", NamespacedKey.class, dataType);
            byteType = dataType.getField("BYTE").get(null);
        } catch(ReflectiveOperationException ignored) {
        }

        SUPPORTED = getContainer != null && set != null && has != null && byteType != null;

        GET_CONTAINER = SUPPORTED ? getContainer : null;
        CONTAINER_SET = SUPPORTED ? set : null;
        CONTAINER_HAS = SUPPORTED ? has : null;
        BYTE_TYPE = SUPPORTED ? byteType : null;
    }

    private WandTag() {
    }

    public static void apply(ItemMeta meta) {
        if(SUPPORTED) {
            invoke(CONTAINER_SET, container(meta), key(), BYTE_TYPE, (byte) 1);
            return;
        }

        List<String> lore = meta.getLore() == null ? new ArrayList<>() : new ArrayList<>(meta.getLore());
        lore.add(LORE_TAG);
        meta.setLore(lore);
    }

    public static boolean isTagged(ItemMeta meta) {
        if(SUPPORTED && Boolean.TRUE.equals(invoke(CONTAINER_HAS, container(meta), key(), BYTE_TYPE))) {
            return true;
        }

        List<String> lore = meta.getLore();
        return lore != null && lore.contains(LORE_TAG);
    }

    private static NamespacedKey key() {
        if(key == null) {
            key = new NamespacedKey(Main.getInstance(), "wand");
        }
        return key;
    }

    private static Object container(ItemMeta meta) {
        return invoke(GET_CONTAINER, meta);
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch(ReflectiveOperationException e) {
            throw new IllegalStateException("Wand tag call failed: " + method.getName(), e);
        }
    }
}
