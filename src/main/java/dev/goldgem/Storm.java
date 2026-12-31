package dev.goldgem;

import static dev.goldgem.Geo.*;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Unbinding: held breath, a crack, ribbons of liquid light, and a broken sun. */
public final class Storm {
    private record Event(List<Model> parts, boolean[] cancelled) {}
    private static final Map<UUID, Event> ACTIVE = new HashMap<>();

    static void cancel(UUID owner) {
        Event old = ACTIVE.remove(owner);
        if (old == null) return;
        old.cancelled[0] = true;
        old.parts.forEach(Model::kill);
    }

    private static Vector3f bezier(Vector3f a, Vector3f b, Vector3f c, float t) {
        float u = 1 - t;
        return new Vector3f(a).mul(u * u).add(new Vector3f(b).mul(2 * u * t)).add(new Vector3f(c).mul(t * t));
    }

    static void unleash(UUID owner, ServerLevel level, Vec3 origin, double scale, int life) {
        cancel(owner);
        Random r = new Random();
        ServerPlayer caster = Fx.server.getPlayerList().getPlayer(owner);
        double yaw = caster == null ? 0 : -Math.toRadians(caster.getYRot());

        Model motes = new Model();
        for (int i = 0; i < 46; i++) {
            Vector3f d = v(r.nextGaussian(), Math.abs(r.nextGaussian()), r.nextGaussian()).normalize();
            Vector3f from = new Vector3f(d).mul(9 + r.nextFloat() * 7);
            motes.line(from, new Vector3f(from).mul(0.72f), 0.07, v(-d.z, 0, d.x + 0.001), i % 3 == 0 ? BLACK : i % 3 == 1 ? GOLD : SILVER, 255);
        }

        int segments = 15;
        List<Model> steps = new ArrayList<>();
        for (int i = 0; i < segments; i++) steps.add(new Model());
        List<Vec3> impacts = new ArrayList<>();
        for (int k = 0; k < 11; k++) {
            double a = k * Math.PI * 2 / 11 + r.nextGaussian() * 0.2, reach = 9 + r.nextDouble() * 19;
            double twist = a + (r.nextBoolean() ? 1 : -1) * (0.5 + r.nextDouble() * 0.9);
            Vector3f start = v(0, 1.4, 0);
            Vector3f high = v(Math.cos(twist) * reach * 0.45, 13 + r.nextDouble() * 22, Math.sin(twist) * reach * 0.45);
            Vector3f end = v(Math.cos(a) * reach, 0.1, Math.sin(a) * reach);
            impacts.add(origin.add(end.x * scale, end.y * scale, end.z * scale));
            Vector3f last = start;
            for (int i = 0; i < segments; i++) {
                float t = (i + 1f) / segments;
                Vector3f next = bezier(start, high, end, t).add(v(r.nextGaussian() * 0.25, r.nextGaussian() * 0.25, r.nextGaussian() * 0.25));
                Vector3f flat = v(-(next.z - last.z), 0, next.x - last.x + 0.001).normalize();
                Vector3f upright = new Vector3f(next).sub(last).cross(flat);
                double width = 0.75 - 0.6 * t;
                steps.get(i).line(last, next, width, flat, new int[] { GOLD, BLACK, SILVER, WHITE, DARK }[k % 5], 255)
                        .line(last, next, width, upright, new int[] { DARK, GOLD, BLACK, GOLD, BLACK }[k % 5], 255); // crossed, so it has volume
                last = next;
            }
        }

        Model sun = new Model().picture("eclipse", 10, 10, false);
        Model heart = new Model().picture("mandala", 14, 14, false);
        Model floor = new Model().picture("molten_eye", 14, 14, true);
        Model slabs = new Model(), far = new Model();
        for (int i = 0; i < 46; i++) {
            boolean distant = i >= 30;
            double a = r.nextDouble() * Math.PI * 2, d = distant ? 20 + r.nextDouble() * 20 : 4 + r.nextDouble() * 12;
            double size = distant ? 1.2 + r.nextDouble() * 2 : 0.15 + r.nextDouble() * 0.7;
            Vector3f at = v(Math.cos(a) * d, 0.5 + r.nextDouble() * d * 0.7, Math.sin(a) * d);
            Vector3f x = v(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().mul((float) size);
            Vector3f y = v(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).cross(x).normalize().mul((float) (size * 1.4));
            if (distant) far.sprite("monolith", v(at.x, at.y, at.z), v(size, 0, 0).rotateY((float) -a + 1.57f), v(0, size * 3, 0));
            else slabs.sprite(new String[] { "shard", "shard_black", "shard_silver", "shard_black" }[i % 4], at, x, y);
        }

        List<Model> all = new ArrayList<>(steps);
        all.addAll(List.of(motes, sun, heart, floor, slabs, far));
        boolean[] cancelled = { false };
        ACTIVE.put(owner, new Event(all, cancelled));

        Quaternionf facing = yaw(yaw).rotateZ(0.35f);
        Vector3f behind = yaw(yaw).transform(v(0, 10, -9));
        Vec3 sunAt = origin.add(behind.x * scale, behind.y * scale, behind.z * scale);

        Fx.task(age -> {
            if (cancelled[0]) return false;
            if (age == 0) { // the held breath
                motes.spawn(level, origin.add(0, 1.4, 0), yaw(0), one(scale));
                Fx.around(level, origin, 48, "charge", 24);
                Fx.sound(level, origin, "block.beacon.deactivate", 4, 0.5f);
                Fx.sound(level, origin, "entity.warden.heartbeat", 5, 0.5f);
            }
            if (age == 3) motes.pose(Vec3.ZERO, yaw(1.6), one(0.04), 1, 18);
            if (age == 14) Fx.sound(level, origin, "entity.warden.heartbeat", 5, 0.8f);
            if (age == 22) { // the crack
                motes.kill();
                Fx.shock(level, origin, 64);
                Shards.flare(level, origin.add(0, 1.4, 0), yaw(yaw).transform(new org.joml.Vector3f(0, 0, 1)), 3);
                floor.spawn(level, origin.add(0, 0.12, 0), yaw(0), one(0.05));
                Fx.sound(level, origin, "block.glass.break", 6, 0.5f);
                Gild.dome(caster, level, origin, 15 * scale, 18, 4, Math.max(40, life - 45));
                Gild.scrolls(caster, level, origin, 11 * scale, 8, 3 * scale, Math.max(40, life - 45));
                Gild.eyes(caster, level, origin, 13 * scale, 6, 3 * scale, Math.max(40, life - 45));
                Fx.sound(level, origin, "entity.warden.sonic_boom", 5, 0.6f);
                Fx.light(level, origin.add(0, 2, 0), 60);
            }
            if (age == 25) floor.pose(Vec3.ZERO, yaw(2), one(scale), 1, 14);
            if (age >= 23 && age < 23 + segments) { // the eruption
                steps.get(age - 23).spawn(level, origin, yaw(0), one(scale));
                if (age % 3 == 0) Fx.sound(level, origin, "block.amethyst_block.resonate", 5, 0.5f + (age - 23) * 0.09f);
            }
            if (age == 23 + segments) {
                for (Vec3 at : impacts) {
                    Fx.p(level, Fx.BIG_GOLD, at, 12, 0.9, 0);
                    Fx.p(level, net.minecraft.core.particles.ParticleTypes.END_ROD, at, 14, 0.2, 0.25);
                }
                Fx.sound(level, origin, "entity.generic.explode", 5, 0.5f);
                sun.spawn(level, sunAt, facing, one(0.05));
                heart.spawn(level, sunAt.add(behind.x * 0.04, 0, behind.z * 0.04), facing, one(0.05));
                slabs.spawn(level, origin, yaw(0), one(scale));
                far.spawn(level, origin, yaw(0), one(scale));
                Fx.around(level, origin, 48, "aura", Math.max(20, life - 38));
            }
            if (age == 25 + segments) {
                sun.pose(Vec3.ZERO, facing, one(scale), 1, 12);
                heart.pose(Vec3.ZERO, new Quaternionf(facing).rotateZ(1), one(scale), 1, 16);
            }
            if (age > 50 && age < life && age % 10 == 0) {
                double t = age / 100.0;
                sun.pose(Vec3.ZERO, new Quaternionf(facing).rotateZ((float) (t * 0.5)), one(scale * (1 + Math.sin(age * 0.2) * 0.04)), 1, 10);
                heart.pose(Vec3.ZERO, new Quaternionf(facing).rotateZ((float) (-t * 1.6)), one(scale), 1, 10);
                slabs.pose(new Vec3(0, (t - 0.5) * 2, 0), yaw((t - 0.5) * 1.3), one(scale), 1, 10);
                far.pose(new Vec3(0, t - 0.5, 0), yaw(-(t - 0.5) * 0.4), one(scale), 1, 10);
            }
            if (age < life) {
                if (age > 36) {
                    Vec3 at = origin.add(r.nextGaussian() * 8 * scale, r.nextDouble() * 10 * scale, r.nextGaussian() * 8 * scale);
                    Fx.p(level, Fx.FADE, at, 3, 1.5, 0);
                }
                return true;
            }
            int t = age - life; // ribbons burn away from the root outward
            if (t == 0) {
                sun.pose(Vec3.ZERO, new Quaternionf(facing).rotateZ(2), one(scale * 0.05), 0.02, 16);
                heart.pose(Vec3.ZERO, new Quaternionf(facing).rotateZ(-3), one(scale * 0.05), 0.02, 16);
                floor.pose(Vec3.ZERO, yaw(4), one(scale * 1.8), 0.02, 16);
                slabs.pose(new Vec3(0, 5, 0), yaw(1.5), one(scale * 1.4), 0.02, 18);
                far.pose(new Vec3(0, 3, 0), yaw(-0.5), one(scale * 1.2), 0.02, 18);
            }
            if (t < segments) steps.get(t).pose(new Vec3(0, 1, 0), yaw(0.05), one(scale), 0.01, 8);
            if (t >= 9 && t - 9 < segments) steps.get(t - 9).kill();
            if (t < segments + 14) return true;
            all.forEach(Model::kill);
            ACTIVE.remove(owner);
            return false;
        });
    }
}
