package dev.goldgem;

import static dev.goldgem.Geo.*;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** The Shard of Light's cinematics. Each power has its own shape language. */
public final class Shards {
    private static Vector3f up() { return v(0, 1, 0); }
    private static Vector3f out() { return v(0, 0, 1); }
    private static Quaternionf none() { return new Quaternionf(); }
    private static double facing(Vec3 dir) { return Math.atan2(dir.x, dir.z); }

    /** Spawn small, burst open, then fade away. */
    private static Model burst(Model m, ServerLevel l, Vec3 at, Quaternionf q, double size, int life) {
        m.spawn(l, at, q, one(0.05));
        Fx.later(2, () -> m.pose(Vec3.ZERO, q, one(size), 1, life / 2));
        Fx.later(2 + life / 2, () -> m.pose(Vec3.ZERO, new Quaternionf(q).rotateZ(0.6f), one(size * 1.25), 0.05, life / 2));
        return m.life(life + 3);
    }

    // ================= REGALIA: eclipse halo, three ranks of feathers, orbiting wreckage =================
    public static final class Regalia {
        private final Model left = wing(-1), right = wing(1), halo = new Model(), gear = new Model(), wreck = new Model(), floor = new Model();
        private Regalia(ServerLevel l, Vec3 at) {
            halo.picture("molten_eye", 1.5, 1.2, false);
            gear.picture("gear", 2.3, 2.3, false);
            floor.picture("thorns", 2.6, 2.6, true);
            Random r = new Random();
            String[] kinds = { "shard_black", "shard", "shard_silver", "shard_black", "shard_dark" };
            for (int i = 0; i < 24; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 2.5 + r.nextDouble() * 5, size = 0.12 + r.nextDouble() * 0.4;
                wreck.sprite(kinds[i % 5], v(Math.cos(a) * d, r.nextDouble() * 4 - 0.5, Math.sin(a) * d),
                        v(size, size * r.nextGaussian() * 0.5, 0), v(0, size * 1.5, size * r.nextGaussian() * 0.5));
            }
            for (Model m : parts()) m.spawn(l, at, none(), one(0.05));
        }
        private List<Model> parts() { return List.of(left, right, halo, gear, wreck, floor); }
        private static Model wing(int s) {
            Model m = new Model();
            stroke(m, s, 3.6, 2.7, 1.15, 0.34);
            stroke(m, s, 4.4, 0.7, 0.95, 0.28);
            stroke(m, s, 3.0, -0.9, 0.65, 0.22);
            return m;
        }
        /** Sweeps out from the shoulder and rolls up into a spiral. */
        private static void stroke(Model m, int s, double reach, double height, double roll, double width) {
            Vector3f mid = v(s * reach * 0.3, height * 1.15, -0.4), end = v(s * reach, height, -0.9);
            Vector3f last = v(0, 0, 0);
            for (int i = 1; i <= 7; i++) {
                float k = i / 7f, u = 1 - k;
                Vector3f next = new Vector3f(mid).mul(2 * u * k).add(new Vector3f(end).mul(k * k));
                m.line(last, next, width * (1 - k * 0.3), out(), GOLD, 255);
                last = next;
            }
            Vector3f centre = new Vector3f(end).add(0, (float) -roll, 0);
            for (int i = 1; i <= 9; i++) {
                double k = i / 9.0, angle = Math.PI / 2 - k * Math.PI * 2.3, r = roll * (1 - k * 0.75);
                Vector3f next = v(s * Math.cos(angle) * r, Math.sin(angle) * r, 0).add(centre);
                m.line(last, next, width * (0.7 - k * 0.45), out(), GOLD, 255);
                last = next;
            }
        }
        void update(ServerPlayer p, int time) {
            if (time % 3 != 0) return;
            Vec3 at = p.position();
            for (Model m : parts()) m.move(at);
            if (time % 6 != 0) return;
            Quaternionf body = yaw(-Math.toRadians(p.getYRot()));
            boolean flying = p.getAbilities().flying;
            double flap = Math.sin(time * (flying ? 0.16 : 0.07)) * (flying ? 0.45 : 0.18);
            for (int s = -1; s <= 1; s += 2) {
                Vector3f root = body.transform(v(s * 0.25, 1.35, -0.2));
                (s < 0 ? left : right).pose(new Vec3(root.x, root.y, root.z), new Quaternionf(body).rotateY((float) (s * flap)),
                        one(flying ? 1.35 : 1), 1, 6);
            }
            Vector3f head = body.transform(v(0, 2.3, -0.7));
            halo.pose(new Vec3(head.x, head.y, head.z), new Quaternionf(body).rotateZ(time * 0.015f), one(1), 1, 6);
            gear.pose(new Vec3(head.x, head.y, head.z - 0.01), new Quaternionf(body).rotateZ(-time * 0.025f), one(1), 1, 6);
            wreck.pose(new Vec3(0, Math.sin(time * 0.04) * 0.3, 0), yaw(time * 0.012), one(1), 1, 6);
            floor.pose(new Vec3(0, 0.08, 0), yaw(-time * 0.02), one(1), 1, 6);
        }
        boolean lost(ServerPlayer p) { return left.level != p.level(); }
        void kill() { parts().forEach(Model::kill); }
    }
    static Regalia regalia(ServerPlayer p) { return new Regalia(p.level(), p.position()); }

    // ================= MARK: the All-Seeing Eye =================
    static void eye(ServerPlayer p, ServerPlayer victim) {
        ServerLevel level = victim.level();
        Model eye = new Model().picture("eye", 11, 5.5, false);
        Model iris = new Model().picture("seal", 2.2, 2.2, false);
        Model rays = new Model();
        for (int i = 0; i < 18; i++) {
            double a = i * Math.PI / 9, far = 15 + (i % 3) * 3;
            rays.line(v(Math.cos(a) * 11, Math.sin(a) * 6, -0.2), v(Math.cos(a) * far, Math.sin(a) * far * 0.55, -0.2),
                    0.3, out(), i % 3 == 0 ? GOLD : i % 3 == 1 ? BLACK : SILVER, 200);
        }
        Model seal = new Model().picture("seal", 4, 4, true);
        Model chains = new Model();
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 9; i++) {
                double t = i / 9.0, u = (i + 1) / 9.0;
                chains.line(v(s * (8 * (1 - t) + Math.sin(t * 9) * 0.5), 11 * (1 - t) + 1, 0),
                        v(s * (8 * (1 - u) + Math.sin(u * 9) * 0.5), 11 * (1 - u) + 1, 0), 0.28, out(), i % 2 == 0 ? BLACK : SILVER, 220);
            }
        }
        double turn = facing(p.position().subtract(victim.position()));
        Vec3 sky = victim.position().add(0, 12, 0);
        Vec3 front = sky.add(Math.sin(turn) * 0.3, 0, Math.cos(turn) * 0.3);
        Fx.screen(victim, "charge", 30);
        Fx.later(30, () -> {
            Fx.shock(level, victim.position(), 24);
            chains.spawn(level, victim.position(), yaw(turn), one(1));
        });
        eye.spawn(level, sky, yaw(turn), v(1, 0.02, 1));
        rays.spawn(level, sky, yaw(turn), one(0.05));
        seal.spawn(level, victim.position().add(0, 0.12, 0), none(), one(0.05));
        Fx.later(3, () -> {
            eye.pose(Vec3.ZERO, yaw(turn), one(1), 1, 26);
            seal.pose(Vec3.ZERO, yaw(2), one(1), 1, 30);
        });
        Fx.later(28, () -> iris.spawn(level, front, yaw(turn), one(0.05)));
        Fx.later(31, () -> {
            iris.pose(Vec3.ZERO, yaw(turn).rotateZ(2), one(1), 1, 10);
            rays.pose(Vec3.ZERO, yaw(turn).rotateZ(0.2f), one(1), 1, 8);
        });
        Fx.later(45, () -> {
            iris.pose(Vec3.ZERO, yaw(turn).rotateZ(5), one(1.1), 1, 30);
            rays.pose(Vec3.ZERO, yaw(turn).rotateZ(0.7f), one(1.15), 1, 30);
        });
        Fx.later(78, () -> {
            eye.pose(Vec3.ZERO, yaw(turn), v(1.5, 0.01, 1), 1, 6);
            iris.pose(Vec3.ZERO, yaw(turn).rotateZ(9), one(0.02), 0.02, 8);
            rays.pose(Vec3.ZERO, yaw(turn).rotateZ(1.2f), one(1.8), 0.02, 10);
            seal.pose(Vec3.ZERO, yaw(5), one(0.05), 0.02, 10);
            chains.kill();
        });
        eye.life(86);
        iris.life(88);
        rays.life(90);
        seal.life(90);
    }

    // ================= MISFORTUNE: the Astral Dial and its tarot =================
    static void dial(ServerPlayer p) {
        ServerLevel level = p.level();
        Model face = new Model().picture("seal", 17, 17, true);
        Fx.around(level, p.position(), 24, "aura", 80);
        Fx.later(80, () -> Fx.shock(level, p.position(), 24));
        Model hand = new Model().line(v(0, 0.05, -2), v(0, 0.05, 14), 0.6, up(), WHITE, 240)
                .line(v(-2, 0.05, 0), v(8, 0.05, 0), 0.4, up(), GOLD, 240);
        List<Model> cards = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Model card = new Model().picture(i % 2 == 0 ? "card" : "card_dark", 1.5, 2.25, false);
            cards.add(card);
        }
        Vec3 start = p.position().add(0, 0.15, 0);
        face.spawn(level, start, none(), one(0.05));
        hand.spawn(level, start, none(), one(0.05));
        for (Model c : cards) c.spawn(level, start, none(), one(0.05));
        Fx.task(age -> {
            if (!Gem.active(p) || p.level() != level || age >= 80) {
                face.kill();
                hand.kill();
                if (age >= 80) {
                    for (int i = 0; i < cards.size(); i++) {
                        Model c = cards.get(i);
                        double a = i * Math.PI / 4;
                        c.pose(new Vec3(Math.cos(a) * 20, 9, Math.sin(a) * 20), yaw(a * 3), one(0.1), 0.1, 10);
                        c.life(12);
                    }
                } else cards.forEach(Model::kill);
                return false;
            }
            Vec3 at = p.position().add(0, 0.15, 0);
            if (age % 2 == 0) {
                face.move(at);
                hand.move(at);
                for (Model c : cards) c.move(at);
            }
            if (age == 2) face.pose(Vec3.ZERO, none(), one(1), 1, 20);
            double spin = 16 * (1 - Math.pow(1 - age / 80.0, 3));
            if (age % 4 == 2) {
                hand.pose(Vec3.ZERO, yaw(spin), one(1), 1, 4);
                for (int i = 0; i < cards.size(); i++) {
                    double a = spin * 0.4 + i * Math.PI / 4;
                    cards.get(i).pose(new Vec3(Math.sin(a) * 9, 3 + Math.sin(age * 0.15 + i), Math.cos(a) * 9),
                            yaw(a + Math.PI), one(1), 1, 4);
                }
            }
            return true;
        });
    }

    // ================= BLITZ: crescent cuts and the sword from heaven =================
    static void slash(ServerLevel level, Vec3 at, Vec3 travel, int hit) {
        Model m = new Model().picture("crescent", 6, 6, false);
        burst(m, level, at, yaw(facing(travel)).rotateZ(hit * 2.2f - 1), 1, 12);
        Model cross = new Model().picture("crescent", 4, 4, false);
        burst(cross, level, at, yaw(facing(travel) + 1.2).rotateZ(1.9f - hit * 2f), 1, 10);
        Fx.shock(level, at, 16);
    }
    static void heavenfall(ServerLevel level, Vec3 ground) {
        Model sword = new Model().sprite("blade", v(0, 14, 0), v(5, 0, 0), v(0, 15, 0))
                .sprite("blade", v(0, 14, 0), v(0, 0, 5), v(0, 15, 0));
        Model halo = new Model().picture("eclipse", 9, 9, true);
        Model crack = new Model().picture("seal", 9, 9, true);
        sword.spawn(level, ground.add(0, 45, 0), none(), one(1));
        halo.spawn(level, ground.add(0, 34, 0), none(), one(0.05));
        Fx.later(2, () -> halo.pose(Vec3.ZERO, yaw(2), one(1), 1, 8));
        Fx.later(8, () -> sword.pose(new Vec3(0, -46, 0), yaw(0.8), one(1), 1, 4));
        Fx.later(12, () -> {
            Fx.sound(level, ground, "entity.generic.explode", 6, 0.5f);
            Fx.shock(level, ground, 40);
            crack.spawn(level, ground.add(0, 0.25, 0), none(), one(0.1));
            for (int k = 0; k < 3; k++) {
                Model wave = new Model().ring(1, 24, 0.05, up(), k == 1 ? WHITE : GOLD, 230);
                double size = 13 + k * 8;
                wave.spawn(level, ground.add(0, 0.4 + k * 0.8, 0), none(), one(0.1));
                Fx.later(2 + k * 2, () -> wave.pose(Vec3.ZERO, yaw(1), one(size), 0.05, 16));
                wave.life(26);
            }
        });
        Fx.later(15, () -> crack.pose(Vec3.ZERO, yaw(1), one(1.3), 1, 8));
        Fx.later(40, () -> {
            sword.pose(new Vec3(0, -46, 0), yaw(3), v(0.03, 1.8, 0.03), 0.05, 12);
            halo.pose(Vec3.ZERO, yaw(6), one(2), 0.02, 12);
            crack.pose(Vec3.ZERO, yaw(3), one(0.1), 0.02, 12);
        });
        sword.life(54);
        halo.life(54);
        crack.life(54);
    }

    // ================= JACOB'S LADDER: the Cathedral =================
    static void cathedral(ServerPlayer p, ServerLevel level, Vec3 base) {
        Model nave = new Model().tube(4.5, 60, 8, PALE, 45).tube(1.6, 60, 6, WHITE, 70);
        for (int s = -1; s <= 1; s += 2) nave.line(v(s * 3, 0, 0), v(s * 3, 40, 0), 0.35, out(), GOLD, 255);
        for (int i = 1; i < 20; i++) nave.line(v(-3, i * 2, 0), v(3, i * 2, 0), 0.22, out(), WHITE, 240);
        List<Model> halos = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            halos.add(new Model().picture("seal", 7 + i * 2, 7 + i * 2, true));
        }
        Model floor = new Model().picture("seal", 30, 30, true).ring(50, 40, 0.5, up(), GOLD, 220);
        Model crown = new Model().picture("eclipse", 16, 16, true);
        crown.spawn(level, base.add(0, 52, 0), none(), one(0.05));
        Fx.around(level, base, 50, "aura", 125);
        Fx.later(2, () -> Fx.shock(level, base, 60));
        Fx.later(14, () -> crown.pose(Vec3.ZERO, yaw(1), one(1), 1, 20));
        Fx.later(40, () -> crown.pose(Vec3.ZERO, yaw(4), one(1.1), 1, 80));
        crown.life(135);
        nave.spawn(level, base, none(), v(1, 0.01, 1));
        floor.spawn(level, base.add(0, 0.2, 0), none(), one(0.02));
        for (int i = 0; i < 4; i++) halos.get(i).spawn(level, base.add(0, 8 + i * 10, 0), none(), one(0.02));
        Fx.task(age -> {
            if (age >= 135 || !Gem.active(p) || p.level() != level) {
                nave.kill();
                floor.kill();
                crown.kill();
                halos.forEach(Model::kill);
                return false;
            }
            if (age == 2) {
                nave.pose(Vec3.ZERO, none(), one(1), 1, 16);
                floor.pose(Vec3.ZERO, yaw(1), one(1), 1, 30);
            }
            if (age % 10 == 3) {
                for (int i = 0; i < 4; i++) halos.get(i).pose(Vec3.ZERO, yaw(age * 0.05 * (i % 2 == 0 ? 1 : -1)), one(1), 1, 10);
            }
            if (age % 10 == 7 && age > 30) nave.pose(Vec3.ZERO, yaw(age * 0.02), one(1), 1, 10);
            if (age == 120) {
                nave.pose(Vec3.ZERO, yaw(4), v(0.02, 1.5, 0.02), 0.1, 14);
                floor.pose(Vec3.ZERO, yaw(3), one(1.2), 0.05, 14);
                for (Model h : halos) h.pose(Vec3.ZERO, yaw(5), one(2.5), 0.05, 14);
            }
            return true;
        });
    }

    // ================= PROPHECY: hexagonal wards =================
    static Model ward(ServerLevel level, Vec3 at, Vec3 normal) {
        Model m = new Model().picture("ward", 1.1, 1.1, false);
        Quaternionf q = new Quaternionf().rotationTo(out(), v(normal.x, normal.y, normal.z).normalize());
        m.spawn(level, at, q, one(0.1));
        Fx.later(2, () -> m.pose(Vec3.ZERO, q, one(1.5), 1, 4));
        Fx.later(7, () -> m.pose(Vec3.ZERO, new Quaternionf(q).rotateZ(0.5f), one(0.9), 1, 6));
        return m;
    }

    // ================= CERTAIN STATE: the eight-point flare =================
    static void flare(ServerLevel level, Vec3 at, Vec3 look, double size) {
        Model m = new Model().picture("flare", 4, 4, false);
        burst(m, level, at, yaw(facing(look.scale(-1))), size, 14);
        Model tilt = new Model().picture("flare", 2.5, 2.5, false);
        burst(tilt, level, at, yaw(facing(look.scale(-1))).rotateZ(0.4f), size, 10);
    }
    static void flare(ServerLevel level, Vec3 at, org.joml.Vector3f look, double size) {
        flare(level, at, new Vec3(look.x, look.y, look.z), size);
    }

    // ================= SAVIOUR: the reliquary cage =================
    static void reliquary(ServerLevel level, Vec3 at) {
        Model cage = new Model().icosahedron(2.4, 0.11, GOLD, 240);
        Model core = new Model().icosahedron(1.1, 0.08, WHITE, 255);
        Model sun = new Model().picture("eclipse", 5, 5, false);
        Fx.shock(level, at, 32);
        cage.spawn(level, at, none(), one(0.05));
        core.spawn(level, at, none(), one(0.05));
        sun.spawn(level, at, none(), one(0.05));
        Fx.later(2, () -> {
            cage.pose(Vec3.ZERO, yaw(1), one(2), 1, 8);
            core.pose(Vec3.ZERO, yaw(-1), one(1.6), 1, 8);
            sun.pose(Vec3.ZERO, yaw(0.5).rotateZ(1), one(1.6), 1, 8);
        });
        Fx.later(12, () -> {
            cage.pose(Vec3.ZERO, yaw(3).rotateX(1.5f), one(0.3), 1, 24);
            core.pose(Vec3.ZERO, yaw(-4).rotateZ(2), one(0.05), 1, 24);
            sun.pose(Vec3.ZERO, yaw(2).rotateZ(5), one(0.1), 1, 24);
        });
        Fx.later(40, () -> {
            Fx.shock(level, at, 32);
            cage.pose(Vec3.ZERO, yaw(5), one(3.5), 0.05, 12);
            core.pose(Vec3.ZERO, yaw(-6), one(5), 0.05, 12);
            sun.pose(Vec3.ZERO, yaw(2).rotateZ(7), one(2.5), 0.05, 12);
        });
        cage.life(54);
        core.life(54);
        sun.life(54);
    }

    // ================= TELEPORT: nested gates =================
    static void gate(ServerLevel level, Vec3 at) {
        for (int i = 0; i < 3; i++) {
            Model m = new Model().picture("seal", 2.8 - i * 0.6, 2.8 - i * 0.6, true);
            double spin = i % 2 == 0 ? 3 : -3;
            m.spawn(level, at.add(0, i - 1, 0), none(), one(1.4));
            Fx.later(2, () -> m.pose(Vec3.ZERO, yaw(spin), one(0.05), 1, 14));
            m.life(18);
        }
    }

    // ================= SMALLER MOMENTS =================
    static void crown(ServerLevel level, Vec3 at) {
        Model m = new Model().ring(0.7, 10, 0.1, up(), GOLD, 250);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            m.line(v(Math.cos(a) * 0.7, 0, Math.sin(a) * 0.7), v(Math.cos(a) * 0.85, 0.6, Math.sin(a) * 0.85), 0.12,
                    v(Math.cos(a), 0, Math.sin(a)), WHITE, 230);
        }
        m.spawn(level, at, none(), one(0.1));
        Fx.later(2, () -> m.pose(new Vec3(0, 0.8, 0), yaw(2), one(1.2), 1, 10));
        Fx.later(14, () -> m.pose(new Vec3(0, 1.8, 0), yaw(4), one(0.05), 0.1, 10));
        m.life(26);
    }
    static void bleed(ServerLevel level, Vec3 at) {
        Model m = new Model();
        for (int i = 0; i < 9; i++) {
            double a = i * 0.7;
            m.panel(v(Math.cos(a) * 0.8, (i % 3) * 0.3, Math.sin(a) * 0.8), v(0.09, 0.14, 0), v(-0.09, 0.14, 0), i % 3 == 0 ? WHITE : AMBER, 240);
        }
        m.spawn(level, at, none(), one(1));
        Fx.later(2, () -> m.pose(new Vec3(0, -1.4, 0), yaw(2), v(2, 0.6, 2), 0.1, 18));
        m.life(22);
    }
    static Model soul(ServerLevel level, Vec3 at) {
        Model m = new Model().icosahedron(0.6, 0.07, GOLD, 250)
                .picture("flare", 0.9, 0.9, false);
        return m.spawn(level, at, none(), one(1));
    }
    static void maw(ServerLevel level, Vec3 at) {
        for (int k = -1; k <= 1; k += 2) {
            int s = k; // lambdas need a fixed copy
            Model jaw = new Model().ring(2, 16, 0.2, up(), GOLD, 250);
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5;
                jaw.line(v(Math.cos(a) * 2, 0, Math.sin(a) * 2), v(Math.cos(a) * 1.3, -s * 1.4, Math.sin(a) * 1.3), 0.28,
                        v(Math.cos(a), 0, Math.sin(a)), BLACK, 230);
            }
            jaw.spawn(level, at.add(0, s * 4, 0), none(), one(1));
            Fx.later(3, () -> jaw.pose(new Vec3(0, -s * 2.9, 0), yaw(s), one(1), 1, 14));
            Fx.later(22, () -> jaw.pose(new Vec3(0, -s * 2.9, 0), yaw(s * 3), one(0.05), 0.1, 6));
            jaw.life(30);
        }
    }

    // ================= ASCENSION =================
    static final Set<UUID> ASCENDING = new HashSet<>();

    /** A floating vanilla item that spirals into the centre of the ritual. */
    private static void relic(ServerLevel level, Vec3 centre, String item, double phase) {
        UUID id = UUID.randomUUID();
        long a = id.getMostSignificantBits(), b = id.getLeastSignificantBits();
        Fx.in(level, "summon minecraft:item_display " + Fx.f(centre.x) + " " + Fx.f(centre.y) + " " + Fx.f(centre.z) + " {UUID:[I;"
                + (int) (a >> 32) + "," + (int) a + "," + (int) (b >> 32) + "," + (int) b + "],Tags:[\"gg_fx\"],item:{id:\"minecraft:"
                + item + "\",count:1},brightness:{sky:15,block:15},billboard:\"vertical\",teleport_duration:4}");
        Fx.task(age -> {
            if (age >= 90) { Fx.command("kill " + id); return false; }
            if (age % 3 == 0) {
                double r = 4 * (1 - age / 90.0), angle = phase + age * age * 0.0025;
                Vec3 to = centre.add(Math.cos(angle) * r, 1 + age * 0.04, Math.sin(angle) * r);
                Fx.in(level, "tp " + id + " " + Fx.f(to.x) + " " + Fx.f(to.y) + " " + Fx.f(to.z));
            }
            return true;
        });
    }
    static void ascend(ServerPlayer p, Vec3 c) {
        ServerLevel level = p.level();
        ASCENDING.add(p.getUUID());
        Fx.quiet = true;
        Motifs.rite(level, c);
        Model seal = new Model().picture("seal", 12, 12, true);
        Model zenith = new Model().picture("eclipse", 30, 30, true);
        Fx.around(level, c, 64, "charge", 88);
        List<Model> beam = List.of(new Model().tube(0.6, 250, 6, WHITE, 255), new Model().tube(1.6, 250, 8, GOLD, 120),
                new Model().tube(3.4, 250, 10, AMBER, 50), new Model().tube(5.5, 250, 12, BLACK, 90));
        List<Model> halos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            halos.add(new Model().picture("seal", 6 + i, 6 + i, true));
        }
        seal.spawn(level, c, none(), one(0.02));
        relic(level, c, "dragon_egg", 0);
        relic(level, c, "mace", 2.094);
        relic(level, c, "gold_ingot", 4.188);
        Fx.sound(level, c, "block.end_portal.spawn", 6, 0.6f);
        Fx.sound(level, c, "block.respawn_anchor.charge", 6, 0.5f);
        Fx.task(age -> {
            if (age == 2) seal.pose(Vec3.ZERO, yaw(2), one(1), 1, 50);
            if (age > 52 && age % 10 == 0 && age < 190) seal.pose(Vec3.ZERO, yaw(age * 0.025), one(1), 1, 10);
            if (age < 90 && age % 12 == 0) Fx.sound(level, c, "entity.warden.heartbeat", 6, 0.5f + age / 90f);
            if (age == 90) {
                zenith.spawn(level, c.add(0, 70, 0), none(), one(0.05));
                Fx.shock(level, c, 96);
                Fx.around(level, c, 64, "aura", 95);
                for (Model m : beam) m.spawn(level, c, none(), v(0.02, 1, 0.02));
                Fx.flash(level, c);
                Fx.star(level, c.add(0, 2, 0), 7, 100);
                Fx.shatter(level, c, 40, 9, "gold_block");
                Fx.sound(level, c, "entity.warden.sonic_boom", 8, 0.5f);
                Fx.sound(level, c, "item.trident.thunder", 8, 0.5f);
                Fx.light(level, c.add(0, 1, 0), 110);
            }
            if (age == 92) {
                Gild.dome(null, level, c, 24, 22, 4, 106);
                Gild.scrolls(null, level, c, 17, 10, 5, 104);
                Gild.eyes(null, level, c, 22, 8, 5, 104);
            }
            if (age == 92) for (Model m : beam) m.pose(Vec3.ZERO, none(), one(1), 1, 8);
            if (age == 94) zenith.pose(Vec3.ZERO, yaw(2), one(1), 1, 60);
            if (age > 100 && age < 190 && age % 8 == 0) {
                for (int i = 0; i < beam.size(); i++) {
                    double throb = 1 + Math.sin(age * 0.4 + i) * 0.18;
                    beam.get(i).pose(Vec3.ZERO, yaw(age * 0.04 * (i % 2 == 0 ? 1 : -1)), v(throb, 1, throb), 1, 8);
                }
            }
            int halo = (age - 96) / 10;
            if (age >= 96 && (age - 96) % 10 == 0 && halo < 6) {
                halos.get(halo).spawn(level, c.add(0, 5 + halo * 9, 0), none(), one(0.05));
                Fx.sound(level, c, "block.bell.resonate", 6, 0.5f + halo * 0.2f);
            }
            if (age > 100 && age % 10 == 9 && age < 190) {
                for (int i = 0; i < 6; i++) halos.get(i).pose(Vec3.ZERO, yaw(age * 0.05 * (i % 2 == 0 ? 1 : -1)), one(1), 1, 10);
            }
            if (age == 170) { // the sky answers
                Model sphere = new Model().icosahedron(1, 0.025, WHITE, 230);
                sphere.spawn(level, c.add(0, 3, 0), none(), one(0.5));
                Fx.later(2, () -> sphere.pose(Vec3.ZERO, yaw(2).rotateX(1), one(30), 0.05, 26));
                sphere.life(30);
                Fx.sound(level, c, "entity.ender_dragon.growl", 8, 0.6f);
            }
            if (age == 190) {
                Fx.shock(level, c, 96);
                zenith.pose(Vec3.ZERO, yaw(7), one(2), 0.02, 12);
                for (Model m : beam) m.pose(Vec3.ZERO, yaw(9), v(0.01, 1, 0.01), 0.1, 12);
                for (Model m : halos) m.pose(Vec3.ZERO, yaw(9), one(3), 0.05, 12);
                seal.pose(Vec3.ZERO, yaw(9), one(2.5), 0.05, 12);
            }
            if (age < 204) return true;
            beam.forEach(Model::kill);
            halos.forEach(Model::kill);
            seal.kill();
            zenith.kill();
            ASCENDING.remove(p.getUUID());
            return false;
        });
    }
}
