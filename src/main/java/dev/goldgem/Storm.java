package dev.goldgem;

import static dev.goldgem.Geo.*;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * The celestial manifestation: one construct in depth. A dim far halo, a layered mechanism, boughs that
 * grow out of it, a turning floor and a few wisps in front of the bearer.
 */
public final class Storm {
    /** One painted layer and how it moves. roll is its resting angle, spin is radians per second. */
    private static final class Layer {
        final Model model;
        final Vector3f at;
        final boolean flat;
        final double roll, spin, sway, orbit;
        final int birth;
        Layer(String name, double x, double y, double z, double half, double roll, double spin, double sway, int birth,
              boolean flat, double orbit) {
            model = new Model().picture(name, half, half, flat);
            at = v(x, y, z);
            this.roll = roll;
            this.spin = spin;
            this.sway = sway;
            this.birth = birth;
            this.flat = flat;
            this.orbit = orbit;
        }
    }
    private record Event(List<Layer> layers, boolean[] cancelled) {}
    private static final Map<UUID, Event> ACTIVE = new HashMap<>();
    private static final double HUB = 6.5;

    static void cancel(UUID owner) {
        Event old = ACTIVE.remove(owner);
        if (old == null) return;
        old.cancelled[0] = true;
        old.layers.forEach(l -> l.model.kill());
    }

    private static List<Layer> compose() {
        List<Layer> out = new ArrayList<>();
        // far: dim and huge
        out.add(new Layer("ring_far", 0, 8, -11, 13.5, 0, 0.08, 0, 10, false, 0));
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI * 2 / 10 + 0.3;
            out.add(new Layer("cloud_far", Math.cos(a) * 14, 8 + Math.sin(a) * 11, -11.4 - (i % 3) * 0.6, 3.6,
                    a - Math.PI / 2, 0, 0.16, 12 + i % 4, false, 0));
        }
        // middle: four nested rings, each turning its own way
        out.add(new Layer("core", 0, HUB, -6.3, 2.3, 0, 1.1, 0, 0, false, 0));
        out.add(new Layer("ring_star", 0, HUB, -6.6, 6, 0, -0.45, 0, 2, false, 0));
        out.add(new Layer("ring_lotus", 0, HUB, -6.9, 6.3, 0, 0.22, 0, 4, false, 0));
        out.add(new Layer("ring_outer", 0, HUB, -7.2, 8, 0, -0.14, 0, 6, false, 0));
        // boughs rooted inside the rings, curving forward as they get lower
        double[][] limbs = { { 18, 6.2, 5.4, -6.8 }, { 52, 4.4, 6.4, -7.6 }, { -24, 4.6, 4.6, -5.4 }, { 78, 2.8, 7.2, -6.0 } };
        for (int i = 0; i < limbs.length; i++) {
            double theta = limbs[i][0], half = limbs[i][1], reach = limbs[i][2], z = limbs[i][3];
            for (int side = -1; side <= 1; side += 2) {
                double angle = Math.toRadians(side > 0 ? theta : 180 - theta);
                double roll = angle - Math.toRadians(side > 0 ? 45 : 135);
                double rootX = Math.cos(angle) * reach, rootY = HUB + Math.sin(angle) * reach;
                double rx = -0.867 * half * side, ry = -0.867 * half;
                out.add(new Layer(side > 0 ? "bough_r" : "bough_l", rootX - (rx * Math.cos(roll) - ry * Math.sin(roll)),
                        rootY - (rx * Math.sin(roll) + ry * Math.cos(roll)), z + side * 0.02, half, roll, 0, 0.05 * side, 7 + i * 2,
                        false, 0));
            }
        }
        // floor mechanism: stacked at different heights and speeds, with medallions riding the rim
        out.add(new Layer("ring_outer", 0, 0.08, 0, 9, 0, 0.18, 0, 4, true, 0));
        out.add(new Layer("ring_lotus", 0, 0.22, 0, 6.6, 0, -0.3, 0, 5, true, 0));
        out.add(new Layer("ring_star", 0, 0.36, 0, 5, 0, 0.55, 0, 6, true, 0));
        out.add(new Layer("core", 0, 0.14, 0, 2.6, 0, -0.9, 0, 3, true, 0));
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            out.add(new Layer("core", Math.sin(a) * 10, 0.5 + (i % 3) * 0.45, Math.cos(a) * 10, 0.6, 0, 2, 0, 10 + i % 3, false, 0.22));
        }
        // foreground: a few sheer wisps crossing low in front of the bearer
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2;
            out.add(new Layer("cloud_veil", Math.sin(a) * 2.8, 0.35 + (i % 2) * 0.6, Math.cos(a) * 2.8, 0.9, 0, 0, 0.2,
                    14, false, -0.5));
        }
        return out;
    }

    private static void place(Layer l, Quaternionf facing, double scale, double seconds, double size, double fade, int ticks) {
        Vector3f local = new Vector3f(l.at);
        if (l.orbit != 0) local.rotateY((float) (l.orbit * seconds));
        Vector3f where = facing.transform(local.mul((float) scale));
        float turn = (float) (l.spin * seconds + Math.sin(seconds * 2 + l.birth) * l.sway);
        Quaternionf q = new Quaternionf(facing);
        if (l.flat) q.rotateY(turn);
        else q.rotateZ((float) l.roll + turn);
        l.model.pose(new Vec3(where.x, where.y, where.z), q, one(size), fade, ticks);
    }

    static void unleash(UUID owner, ServerLevel level, Vec3 origin, double scale, int life) {
        cancel(owner);
        ServerPlayer caster = Fx.server.getPlayerList().getPlayer(owner);
        Quaternionf facing = yaw(caster == null ? 0 : -Math.toRadians(caster.getYRot()));
        List<Layer> layers = compose();
        boolean[] cancelled = { false };
        ACTIVE.put(owner, new Event(layers, cancelled));
        Vector3f h = facing.transform(v(0, HUB, -6.6).mul((float) scale));
        Vec3 hub = origin.add(h.x, h.y, h.z);
        Fx.sound(level, origin, "block.beacon.activate", 4, 0.5f);
        Fx.sound(level, origin, "block.end_portal.spawn", 4, 1.5f);
        Fx.shock(level, origin, 64);
        Fx.task(age -> {
            if (cancelled[0]) return false;
            double seconds = age / 20.0;
            for (Layer l : layers) {
                if (age == l.birth) { // everything unfurls out of the heart of the mechanism
                    l.model.spawn(level, origin, facing, one(0.02));
                    l.model.pose(new Vec3(h.x, h.y, h.z), facing, one(0.02), 1, 0);
                }
                if (age == l.birth + 2) place(l, facing, scale, seconds + 0.7, scale, 1, 14);
                else if (age > l.birth + 16 && age < life && (age + l.birth) % 10 == 0) place(l, facing, scale, seconds + 0.5, scale, 1, 10);
                else if (age == life + l.birth / 2) l.model.pose(new Vec3(h.x, h.y, h.z), new Quaternionf(facing).rotateZ(2),
                        one(0.02), 0.05, 12);
            }
            if (age % 16 == 0 && age < life) {
                Fx.sound(level, hub, "block.amethyst_block.resonate", 4, 0.5f);
                Fx.light(level, origin.add(0, 2, 0), 18);
            }
            if (age < life + 22) return true;
            layers.forEach(l -> l.model.kill());
            ACTIVE.remove(owner);
            return false;
        });
    }
}
