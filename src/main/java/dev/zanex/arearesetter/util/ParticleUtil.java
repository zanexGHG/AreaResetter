package dev.zanex.arearesetter.util;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Player;

public final class ParticleUtil {
    private static final float DOT_SIZE = 0.9f;

    private ParticleUtil() {
    }

    public static void drawDot(Player p, Location loc, Color color) {
        try {
            p.spawnParticle(Particle.DUST, loc, 1, 0, 0, 0, 0,
                    new Particle.DustOptions(color, DOT_SIZE));
        } catch(Exception ignored) {}
    }

    public static void drawBox(Player p, Location min, Location max, Color color) {
        double x1 = min.getX(), y1 = min.getY(), z1 = min.getZ();
        double x2 = max.getX() + 1, y2 = max.getY() + 1, z2 = max.getZ() + 1;

        line(p, x1,y1,z1, x2,y1,z1, color); line(p, x1,y2,z1, x2,y2,z1, color);
        line(p, x1,y1,z2, x2,y1,z2, color); line(p, x1,y2,z2, x2,y2,z2, color);

        line(p, x1,y1,z1, x1,y2,z1, color); line(p, x2,y1,z1, x2,y2,z1, color);
        line(p, x1,y1,z2, x1,y2,z2, color); line(p, x2,y1,z2, x2,y2,z2, color);

        line(p, x1,y1,z1, x1,y1,z2, color); line(p, x2,y1,z1, x2,y1,z2, color);
        line(p, x1,y2,z1, x1,y2,z2, color); line(p, x2,y2,z1, x2,y2,z2, color);
    }

    public static void drawBoxThin(Player p, Location min, Location max, Color color) {
        double x1 = min.getX(), y1 = min.getY(), z1 = min.getZ();
        double x2 = max.getX() + 1, y2 = max.getY() + 1, z2 = max.getZ() + 1;

        lineThin(p, x1,y1,z1, x2,y1,z1, color); lineThin(p, x1,y2,z1, x2,y2,z1, color);
        lineThin(p, x1,y1,z2, x2,y1,z2, color); lineThin(p, x1,y2,z2, x2,y2,z2, color);

        lineThin(p, x1,y1,z1, x1,y2,z1, color); lineThin(p, x2,y1,z1, x2,y2,z1, color);
        lineThin(p, x1,y1,z2, x1,y2,z2, color); lineThin(p, x2,y1,z2, x2,y2,z2, color);

        lineThin(p, x1,y1,z1, x1,y1,z2, color); lineThin(p, x2,y1,z1, x2,y1,z2, color);
        lineThin(p, x1,y2,z1, x1,y2,z2, color); lineThin(p, x2,y2,z1, x2,y2,z2, color);
    }

    public static void drawBoxGradient(Player p, Location min, Location max, Color c1, Color c2) {
        double x1 = min.getX(), y1 = min.getY(), z1 = min.getZ();
        double x2 = max.getX() + 1, y2 = max.getY() + 1, z2 = max.getZ() + 1;

        lineThinGrad(p, x1,y1,z1, x2,y1,z1, c1,c2); lineThinGrad(p, x1,y2,z1, x2,y2,z1, c1,c2);
        lineThinGrad(p, x1,y1,z2, x2,y1,z2, c1,c2); lineThinGrad(p, x1,y2,z2, x2,y2,z2, c1,c2);

        lineThinGrad(p, x1,y1,z1, x1,y2,z1, c1,c2); lineThinGrad(p, x2,y1,z1, x2,y2,z1, c1,c2);
        lineThinGrad(p, x1,y1,z2, x1,y2,z2, c1,c2); lineThinGrad(p, x2,y1,z2, x2,y2,z2, c1,c2);

        lineThinGrad(p, x1,y1,z1, x1,y1,z2, c1,c2); lineThinGrad(p, x2,y1,z1, x2,y1,z2, c1,c2);
        lineThinGrad(p, x1,y2,z1, x1,y2,z2, c1,c2); lineThinGrad(p, x2,y2,z1, x2,y2,z2, c1,c2);
    }

    private static void lineThinGrad(Player p, double x1, double y1, double z1,
                                     double x2, double y2, double z2, Color c1, Color c2) {
        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double len = Math.sqrt(dx*dx + dy*dy + dz*dz);
        if(len == 0) {
            return;
        }
        double step = Math.max(1.0, len / 24.0);
        for(double t = 0; t <= len; t += step) {
            double r = t / len;
            drawDot(p, new Location(p.getWorld(), x1+dx*r, y1+dy*r, z1+dz*r), lerpColor(c1, c2, r));
        }
    }

    private static Color lerpColor(Color a, Color b, double t) {
        return Color.fromRGB(
                (int)(a.getRed()   + (b.getRed()   - a.getRed())   * t),
                (int)(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int)(a.getBlue()  + (b.getBlue()  - a.getBlue())  * t)
        );
    }

    private static void lineThin(Player p, double x1, double y1, double z1, double x2, double y2, double z2, Color color) {
        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double len = Math.sqrt(dx*dx + dy*dy + dz*dz);
        if(len == 0) {
            return;
        }
        double step = Math.max(1.0, len / 24.0);
        for(double t = 0; t <= len; t += step) {
            double r = t / len;
            drawDot(p, new Location(p.getWorld(), x1+dx*r, y1+dy*r, z1+dz*r), color);
        }
    }

    private static void line(Player p, double x1, double y1, double z1, double x2, double y2, double z2, Color color) {
        double dx = x2 - x1, dy = y2 - y1, dz = z2 - z1;
        double len = Math.sqrt(dx*dx + dy*dy + dz*dz);
        if(len == 0) {
            return;
        }
        double step = Math.max(0.4, len / 64.0);
        for(double t = 0; t <= len; t += step) {
            double r = t / len;
            drawDot(p, new Location(p.getWorld(), x1+dx*r, y1+dy*r, z1+dz*r), color);
        }
    }
}
