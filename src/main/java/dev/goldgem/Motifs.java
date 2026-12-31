package dev.goldgem;

import static dev.goldgem.Geo.*;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;

/** The Shard's eclipse language: black suns, silver clockwork, obsidian monoliths, thorns and feathers. */
public final class Motifs {
    private static final Vec3 STILL = Vec3.ZERO;

    private static Model art(String name, double halfW, double halfH, boolean flat) {
        return new Model().picture(name, halfW, halfH, flat);
    }
    private static Quaternionf turn(Quaternionf base, boolean flat, double angle) {
        Quaternionf q = new Quaternionf(base);
        return flat ? q.rotateY((float) angle) : q.rotateZ((float) angle);
    }
    private static double facing(Vec3 d) { return Math.atan2(d.x, d.z); }

    /**
     * Grows a model in (drifting by the given offset), turns it, then folds it away.
     * spin is radians per second. A null owner means it outlives the Gem leaving the offhand.
     */
    static void hold(ServerPlayer owner, Model m, ServerLevel l, Vec3 at, Quaternionf base, boolean flat,
                     double size, int life, double spin, Vec3 drift) {
        m.spawn(l, at, base, one(size * 0.05));
        Fx.task(age -> {
            if (age >= life || (owner != null && !Gem.active(owner))) {
                m.kill();
                return false;
            }
            if (age == 2) m.pose(drift, turn(base, flat, spin * 0.5), one(size), 1, 10);
            else if (age == life - 9) m.pose(drift, turn(base, flat, spin * life / 20), one(size * 0.05), 0.02, 9);
            else if (spin != 0 && age > 12 && age < life - 14 && age % 8 == 0) {
                m.pose(drift, turn(base, flat, spin * age / 20), one(size), 1, 8);
            }
            return true;
        });
    }

    private static void monoliths(ServerPlayer owner, ServerLevel l, Vec3 c, int count, double radius, double half, int life) {
        for (int i = 0; i < count; i++) {
            double a = i * Math.PI * 2 / count;
            Vec3 at = c.add(Math.sin(a) * radius, -half, Math.cos(a) * radius);
            hold(owner, art("monolith", half / 3, half, false), l, at, yaw(a), false, 1, life - i % 3 * 3, 0, new Vec3(0, half * 2, 0));
        }
    }
    private static void gears(ServerPlayer owner, ServerLevel l, Vec3 c, double radius, int life) {
        for (int i = 0; i < 3; i++) {
            Quaternionf tilt = yaw(i * 2.1).rotateX(0.35f + i * 0.4f);
            double r = radius * (1 - i * 0.2);
            hold(owner, art("gear", r, r, true), l, c.add(0, i * 0.4, 0), tilt, true, 1, life, i % 2 == 0 ? 0.9 : -1.3, STILL);
        }
    }

    static void rite(ServerLevel l, Vec3 c) {
        hold(null, art("mandala", 20, 20, true), l, c.add(0, 0.2, 0), yaw(0), true, 1, 200, 0.35, STILL);
        monoliths(null, l, c, 8, 15, 6, 200);
        gears(null, l, c.add(0, 9, 0), 13, 198);
        hold(null, art("eclipse", 26, 26, true), l, c.add(0, 48, 0), yaw(0), true, 1, 200, 0.2, STILL);
    }

    static void omen(ServerPlayer p, ServerPlayer victim) {
        ServerLevel l = victim.level();
        double a = facing(p.position().subtract(victim.position()));
        Vec3 behind = victim.position().add(-Math.sin(a) * 1.5, 12, -Math.cos(a) * 1.5);
        hold(p, art("molten_eye", 14, 10, false), l, behind, yaw(a), false, 1, 90, 0.5, STILL);
        Gild.scrolls(p, l, victim.position(), 8, 6, 2.5, 86);
        hold(p, art("thorns", 1.2, 1.2, true), l, victim.position().add(0, 2.5, 0), yaw(0), true, 1, 90, 2.5, STILL);
        hold(p, art("thorns", 6, 6, true), l, victim.position().add(0, 0.2, 0), yaw(0), true, 1, 90, -0.8, STILL);
    }

    static void clockwork(ServerPlayer p) {
        ServerLevel l = p.level();
        Vec3 c = p.position();
        hold(p, art("gear", 11, 11, true), l, c.add(0, 0.25, 0), yaw(0), true, 1, 84, 1.2, STILL);
        for (int i = 0; i < 4; i++) {
            double a = i * Math.PI / 2 + 0.8;
            hold(p, art("gear", 3.5, 3.5, true), l, c.add(Math.sin(a) * 13, 0.3, Math.cos(a) * 13), yaw(0), true, 1, 84, -3.5, STILL);
        }
        hold(p, art("molten", 14, 14, true), l, c.add(0, 0.12, 0), yaw(0), true, 1, 84, 0.3, STILL);
        hold(p, art("molten_eye", 9, 9, true), l, c.add(0, 13, 0), yaw(0), true, 1, 84, -0.6, STILL);
        Gild.scrolls(p, l, c, 14, 8, 3, 82);
    }

    static void echo(ServerPlayer p, ServerLevel l, Vec3 from) {
        hold(p, art("blade_dark", 0.6, 1.8, false), l, from.add(0, 1.6, 0), yaw(Math.random() * 6), false, 1, 24, 0, new Vec3(0, 1.2, 0));
        hold(p, art("thorns", 1.6, 1.6, true), l, from.add(0, 0.2, 0), yaw(0), true, 1, 24, 4, STILL);
    }

    static void cut(ServerPlayer p, ServerLevel l, Vec3 c, Vec3 travel, int hit) {
        Quaternionf q = yaw(facing(travel)).rotateZ(hit * 2.2f + 2.1f);
        hold(p, art("crescent_dark", 7, 7, false), l, c, q, false, 1, 20, 1.5, STILL);
    }

    static void execution(ServerPlayer p, ServerLevel l, Vec3 ground) {
        hold(p, art("crack", 16, 16, true), l, ground.add(0, 0.18, 0), yaw(Math.random() * 6), true, 1, 60, 0, STILL);
        for (int s = -1; s <= 1; s += 2) {
            Model blade = new Model().picture("blade_dark", 3, 9, false);
            hold(p, blade, l, ground.add(s * 7, 24, 0), yaw(s * 0.6).rotateZ(s * 0.35f), false, 1, 52, 0, new Vec3(-s * 2.5, -16, 0));
        }
        hold(p, art("eclipse", 14, 14, true), l, ground.add(0, 36, 0), yaw(0), true, 1, 56, 1, STILL);
        Fx.later(10, () -> Fx.around(l, ground, 40, "aura", 24));
    }

    static void nave(ServerPlayer p, ServerLevel l, Vec3 base) {
        Model shroud = new Model().tube(5, 45, 8, GOLD, 255);
        hold(p, shroud, l, base, yaw(0), true, 1, 132, 0.5, STILL);
        for (int i = 0; i < 4; i++) {
            double r = 5 + i * 2.5;
            hold(p, art("gear", r, r, true), l, base.add(0, 4 + i * 8, 0), yaw(0), true, 1, 130, i % 2 == 0 ? 1 : -1.4, STILL);
        }
        monoliths(p, l, base, 10, 17, 5, 132);
        Random random = new Random();
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            Vec3 at = base.add(Math.sin(a) * 4, random.nextDouble() * 6, Math.cos(a) * 4);
            String feather = i % 3 == 0 ? "feather_black" : i % 3 == 1 ? "feather_silver" : "feather_gold";
            hold(p, art(feather, 0.3, 1.1, false), l, at, yaw(a).rotateZ(2.6f), false, 1, 120, 0.7, new Vec3(0, 18, 0));
        }
    }

    static void verdict(ServerPlayer p, ServerLevel l, Vec3 c, Vec3 look) {
        for (int s = -1; s <= 1; s += 2) {
            hold(p, art("blade_dark", 0.9, 3.2, false), l, c, yaw(facing(look)).rotateZ(s * 0.75f), false, 1, 22, 0, STILL);
        }
        hold(p, art("thorns", 2.6, 2.6, false), l, c, yaw(facing(look)), false, 1, 20, 5, STILL);
    }

    /** Saviour Syndrome: obsidian closes around the space left behind. No owner, as they have left reality. */
    static void coffin(ServerPlayer p, ServerLevel l, Vec3 feet) {
        for (int i = 0; i < 6; i++) {
            double a = i * Math.PI / 3;
            Vec3 at = feet.add(Math.sin(a) * 5, 2.4, Math.cos(a) * 5);
            hold(null, art("monolith", 0.9, 2.7, false), l, at, yaw(a), false, 1, 46, 0, new Vec3(-Math.sin(a) * 3.7, 0, -Math.cos(a) * 3.7));
        }
        hold(null, art("mandala", 6, 6, true), l, feet.add(0, 0.2, 0), yaw(0), true, 1, 50, 2, STILL);
        for (int i = 0; i < 10; i++) {
            double a = i * Math.PI / 5;
            hold(null, art(i % 2 == 0 ? "feather_black" : "feather_silver", 0.28, 1, false), l, feet.add(0, 1.2, 0), yaw(a).rotateZ(1.3f),
                    false, 1, 30, 1.5, new Vec3(Math.sin(a) * 6, 1 + i % 3, Math.cos(a) * 6));
        }
    }

    static void coin(ServerPlayer p, ServerLevel l) {
        hold(p, art("gear", 0.8, 0.8, true), l, p.position().add(0, 2.3, 0), yaw(0), true, 1, 28, 6, new Vec3(0, 1.4, 0));
    }
    static void devour(ServerPlayer p, ServerLevel l, Vec3 c) {
        for (int i = 0; i < 3; i++) {
            hold(p, art("thorns", 4 - i, 4 - i, true), l, c.add(0, i - 1, 0), yaw(0), true, 1, 34, i % 2 == 0 ? 4 : -4, STILL);
        }
    }
    static void stain(ServerPlayer p, ServerLevel l, Vec3 feet) {
        hold(p, art("crack", 2.5, 2.5, true), l, feet.add(0, 0.15, 0), yaw(Math.random() * 6), true, 1, 40, 0, STILL);
    }
    static void implode(ServerPlayer p, ServerLevel l, Vec3 at) {
        hold(p, art("thorns", 0.9, 0.9, false), l, at, yaw(facing(at.subtract(p.position()))), false, 1, 16, 7, STILL);
    }
    /** The Unbinding's orrery of silver clockwork. */
    static void orrery(ServerPlayer p, ServerLevel l, Vec3 c, int life) {
        gears(p, l, c.add(0, 9, 0), 15, life);
    }
}
