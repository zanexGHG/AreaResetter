package dev.zanex.arearesetter.util;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

/**
 * Draws outlines for one viewer: {@link Player#spawnParticle} keeps them private
 * to that player, and only the part within {@link #VIEW_RADIUS} is drawn, so an
 * area is never rendered whole.
 */
public final class ParticleUtil {
    private static final float DOT_SIZE = 0.9f;

    /** How far from the viewer an outline is still drawn, in blocks. */
    private static final double VIEW_RADIUS = 20.0;
    private static final double VIEW_RADIUS_SQUARED = VIEW_RADIUS * VIEW_RADIUS;

    // Fixed rather than a fraction of edge length, which would leave a large area with dots metres apart.
    private static final double BOX_SPACING = 0.4;
    private static final double GRADIENT_SPACING = 1.0;

    private ParticleUtil() {
    }

    public static void drawDot(Player player, Location loc, Color color) {
        if(inRange(player, loc)) {
            spawn(player, loc.getWorld(), loc.getX(), loc.getY(), loc.getZ(), color);
        }
    }

    public static void drawBox(Player player, Location min, Location max, Color color) {
        forEachEdge(min, max, (x1, y1, z1, x2, y2, z2) ->
                line(player, x1, y1, z1, x2, y2, z2, BOX_SPACING, color, color));
    }

    public static void drawBoxGradient(Player player, Location min, Location max, Color from, Color to) {
        forEachEdge(min, max, (x1, y1, z1, x2, y2, z2) ->
                line(player, x1, y1, z1, x2, y2, z2, GRADIENT_SPACING, from, to));
    }

    private static void forEachEdge(Location min, Location max, Edge edge) {
        double x1 = min.getX(), y1 = min.getY(), z1 = min.getZ();
        double x2 = max.getX() + 1, y2 = max.getY() + 1, z2 = max.getZ() + 1;

        edge.draw(x1, y1, z1, x2, y1, z1); edge.draw(x1, y2, z1, x2, y2, z1);
        edge.draw(x1, y1, z2, x2, y1, z2); edge.draw(x1, y2, z2, x2, y2, z2);

        edge.draw(x1, y1, z1, x1, y2, z1); edge.draw(x2, y1, z1, x2, y2, z1);
        edge.draw(x1, y1, z2, x1, y2, z2); edge.draw(x2, y1, z2, x2, y2, z2);

        edge.draw(x1, y1, z1, x1, y1, z2); edge.draw(x2, y1, z1, x2, y1, z2);
        edge.draw(x1, y2, z1, x1, y2, z2); edge.draw(x2, y2, z1, x2, y2, z2);
    }

    /** Solves for the visible span directly, so cost tracks the radius and not the area size. */
    private static void line(Player player, double x1, double y1, double z1,
                             double x2, double y2, double z2,
                             double spacing, Color from, Color to) {
        Location viewer = player.getLocation();
        World world = viewer.getWorld();

        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if(length == 0) {
            return;
        }

        // Unit direction, so distances along the edge are in blocks.
        double ux = dx / length, uy = dy / length, uz = dz / length;

        double wx = x1 - viewer.getX(), wy = y1 - viewer.getY(), wz = z1 - viewer.getZ();
        double halfChord = wx * ux + wy * uy + wz * uz;
        double offset = wx * wx + wy * wy + wz * wz - VIEW_RADIUS_SQUARED;

        // Where the edge crosses the sphere of visibility.
        double discriminant = halfChord * halfChord - offset;
        if(discriminant < 0) {
            return;
        }

        double root = Math.sqrt(discriminant);
        double start = Math.max(0, -halfChord - root);
        double end = Math.min(length, -halfChord + root);
        if(start > end) {
            return;
        }

        // Snapped to the spacing grid so dots hold still as the viewer moves.
        for(double along = Math.ceil(start / spacing) * spacing; along <= end; along += spacing) {
            Color color = from == to ? from : lerp(from, to, along / length);
            spawn(player, world, x1 + ux * along, y1 + uy * along, z1 + uz * along, color);
        }
    }

    private static void spawn(Player player, World world, double x, double y, double z, Color color) {
        if(Compat.DUST == null) {
            return;
        }

        player.spawnParticle(Compat.DUST, new Location(world, x, y, z), 1, 0, 0, 0, 0,
                new Particle.DustOptions(color, DOT_SIZE));
    }

    private static boolean inRange(Player player, Location loc) {
        Location viewer = player.getLocation();
        World world = loc.getWorld();

        // getWorld() is null once a world is unloaded, and distanceSquared throws on that.
        return world != null && world == viewer.getWorld()
                && loc.distanceSquared(viewer) <= VIEW_RADIUS_SQUARED;
    }

    private static Color lerp(Color from, Color to, double t) {
        return Color.fromRGB(
                (int) (from.getRed() + (to.getRed() - from.getRed()) * t),
                (int) (from.getGreen() + (to.getGreen() - from.getGreen()) * t),
                (int) (from.getBlue() + (to.getBlue() - from.getBlue()) * t)
        );
    }

    private interface Edge {
        void draw(double x1, double y1, double z1, double x2, double y2, double z2);
    }
}
