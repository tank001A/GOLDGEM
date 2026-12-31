package dev.goldgem;

import static dev.goldgem.Geo.*;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The golden tapestry: seamless molten material wrapped around the world, with curling strokes and eyes. */
public final class Gild {
    /** A dome of flowing gold that erupts from the ground, turns slowly, then melts outward. */
    static void dome(ServerPlayer owner, ServerLevel level, Vec3 centre, double radius, int sides, int rows, int life) {
        Model shell = new Model();
        double rise = Math.toRadians(78) / rows;
        for (int row = 0; row < rows; row++) {
            double mid = (row + 0.5) * rise;
            for (int i = 0; i < sides; i++) {
                double a = (i + 0.5 * (row % 2)) * Math.PI * 2 / sides;
                double half = radius * Math.cos(row * rise) * Math.tan(Math.PI / sides) * 1.04;
                Vector3f at = v(Math.sin(a) * Math.cos(mid) * radius, Math.sin(mid) * radius, Math.cos(a) * Math.cos(mid) * radius);
                Vector3f across = v(Math.cos(a) * half, 0, -Math.sin(a) * half);
                Vector3f up = v(-Math.sin(a) * Math.sin(mid), Math.cos(mid), -Math.cos(a) * Math.sin(mid)).mul((float) (radius * rise * 0.53));
                shell.sprite("molten", at, across, up);
            }
        }
        shell.spawn(level, centre, yaw(0), v(0.25, 0.02, 0.25));
        Fx.task(age -> {
            if (age >= life || (owner != null && !Gem.active(owner))) {
                shell.kill();
                return false;
            }
            if (age == 2) shell.pose(Vec3.ZERO, yaw(0.15), one(1), 1, 10);
            else if (age == life - 10) shell.pose(Vec3.ZERO, yaw(0.015 * age), v(1.5, 0.03, 1.5), 0.02, 10);
            else if (age > 12 && age < life - 16 && age % 10 == 0) shell.pose(Vec3.ZERO, yaw(0.15 + 0.012 * age), one(1), 1, 10);
            return true;
        });
    }

    /** A thick ornamental spiral stroke lying in the plane spanned by across and up. */
    static void curl(Model m, Vector3f centre, Vector3f across, Vector3f up, double size, double width, double direction) {
        Vector3f normal = new Vector3f(across).cross(up).normalize();
        Vector3f last = null;
        for (int i = 0; i <= 14; i++) {
            double s = i / 14.0, angle = -1.9 + direction * s * Math.PI * 2.7, r = size * (1 - s * 0.82);
            Vector3f next = new Vector3f(across).mul((float) (Math.cos(angle) * r * direction))
                    .add(new Vector3f(up).mul((float) (Math.sin(angle) * r))).add(centre);
            if (last != null) m.line(last, next, width * (1 - s * 0.65), normal, GOLD, 255);
            last = next;
        }
    }

    /** Great curls of molten gold standing in a circle, each facing inward. */
    static void scrolls(ServerPlayer owner, ServerLevel level, Vec3 centre, double radius, int count, double size, int life) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Model m = new Model();
            curl(m, v(0, 0, 0), v(Math.cos(a), 0, -Math.sin(a)), v(0, 1, 0), size, size * 0.3, i % 2 == 0 ? 1 : -1);
            Vec3 at = centre.add(Math.sin(a) * radius, size * (0.9 + (i % 3) * 0.6), Math.cos(a) * radius);
            Motifs.hold(owner, m, level, at, yaw(0), true, 1, life - i % 4, 0, new Vec3(0, size * 0.5, 0));
        }
    }

    /** Giant concentric eyes opening in the gold. */
    static void eyes(ServerPlayer owner, ServerLevel level, Vec3 centre, double radius, int count, double size, int life) {
        for (int i = 0; i < count; i++) {
            double a = (i + 0.3) * Math.PI * 2 / count;
            Vec3 at = centre.add(Math.sin(a) * radius, radius * (0.25 + 0.3 * (i % 3)), Math.cos(a) * radius);
            double s = size * (1 - 0.25 * (i % 2));
            Motifs.hold(owner, new Model().picture("molten_eye", s, s * 0.75, false), level, at, yaw(a), false, 1, life - i % 5, 0.5, Vec3.ZERO);
        }
    }
}
