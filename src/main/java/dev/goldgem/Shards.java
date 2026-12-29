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

    // ================= REGALIA: six wings and a hexagram halo =================
    public static final class Regalia {
        private final Model left = wing(-1), right = wing(1), halo = new Model();
        private Regalia(ServerLevel l, Vec3 at) {
            halo.ring(0.62, 12, 0.05, out(), GOLD, 235)
                    .star(v(0, 0, 0), 0.6, 6, 2, 0.04, out(), Math.PI / 2, WHITE, 210);
            left.spawn(l, at, none(), one(0.05));
            right.spawn(l, at, none(), one(0.05));
            halo.spawn(l, at, none(), one(0.05));
        }
        private static Model wing(int s) {
            Model m = new Model();
            for (int i = 0; i < 6; i++) {
                double a = Math.toRadians(62 - i * 22), len = 2.5 - i * 0.26;
                Vector3f root = v(s * 0.05 * i, -i * 0.09, 0);
                Vector3f tip = v(s * Math.cos(a) * len, Math.sin(a) * len, -0.22 * len).add(root);
                m.line(root, tip, 0.21 - i * 0.015, out(), i % 2 == 0 ? GOLD : WHITE, 200);
            }
            return m;
        }
        void update(ServerPlayer p, int time) {
            if (time % 2 != 0) return;
            Vec3 at = p.position();
            left.move(at);
            right.move(at);
            halo.move(at);
            if (time % 4 != 0) return;
            Quaternionf body = yaw(-Math.toRadians(p.getYRot()));
            boolean flying = p.getAbilities().flying;
            double flap = Math.sin(time * (flying ? 0.16 : 0.07)) * (flying ? 0.45 : 0.18);
            for (int s = -1; s <= 1; s += 2) {
                Vector3f root = body.transform(v(s * 0.22, 1.35, -0.35));
                (s < 0 ? left : right).pose(new Vec3(root.x, root.y, root.z), new Quaternionf(body).rotateY((float) (s * flap)),
                        one(flying ? 1.5 : 1), 1, 4);
            }
            Vector3f head = body.transform(v(0, 2.05, -0.3));
            halo.pose(new Vec3(head.x, head.y, head.z), new Quaternionf(body).rotateZ(time * 0.03f), one(1), 1, 4);
        }
        boolean lost(ServerPlayer p) { return left.level != p.level(); }
        void kill() {
            left.kill();
            right.kill();
            halo.kill();
        }
    }
    static Regalia regalia(ServerPlayer p) { return new Regalia(p.level(), p.position()); }

    // ================= MARK: the All-Seeing Eye =================
    static void eye(ServerPlayer p, ServerPlayer victim) {
        ServerLevel level = victim.level();
        Model eye = new Model();
        for (int i = 0; i < 10; i++) {
            double a = -6 + i * 1.2, b = a + 1.2;
            double ya = 2.9 * (1 - a * a / 36), yb = 2.9 * (1 - b * b / 36);
            eye.line(v(a, ya, 0), v(b, yb, 0), 0.32, out(), GOLD, 240);
            eye.line(v(a, -ya, 0), v(b, -yb, 0), 0.32, out(), GOLD, 240);
        }
        eye.ring(2, 14, 0.2, out(), WHITE, 230).ring(1.25, 10, 0.3, out(), AMBER, 230)
                .panel(v(0, 0, 0.05), v(0.28, 0, 0), v(0, 1.3, 0), WHITE, 255);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            eye.line(v(Math.cos(a) * 6.8, Math.sin(a) * 4, 0), v(Math.cos(a) * 9, Math.sin(a) * 5.6, 0), 0.14, out(), PALE, 150);
        }
        Model seal = new Model().ring(3, 20, 0.14, up(), GOLD, 220).star(v(0, 0, 0), 3, 7, 3, 0.08, up(), 0, WHITE, 180);
        Model chains = new Model();
        for (int s = -1; s <= 1; s += 2) {
            for (int i = 0; i < 8; i += 2) { // broken links of light
                chains.line(v(s * 5 * (1 - i / 8.0), 9 - i, 0), v(s * 5 * (1 - (i + 1.4) / 8.0), 9 - (i + 1.4), 0), 0.16, out(), PALE, 210);
            }
        }
        double turn = facing(p.position().subtract(victim.position()));
        Vec3 sky = victim.position().add(0, 10, 0);
        eye.spawn(level, sky, yaw(turn), v(1, 0.02, 1));
        seal.spawn(level, victim.position().add(0, 0.1, 0), none(), one(0.05));
        Fx.later(3, () -> {
            eye.pose(Vec3.ZERO, yaw(turn), one(1), 1, 20);
            seal.pose(Vec3.ZERO, yaw(2), one(1), 1, 30);
        });
        Fx.later(30, () -> chains.spawn(level, victim.position(), yaw(turn), one(1)));
        Fx.later(50, () -> eye.pose(Vec3.ZERO, yaw(turn), v(1, 0.04, 1), 1, 3));
        Fx.later(55, () -> eye.pose(Vec3.ZERO, yaw(turn), one(1.15), 1, 3));
        Fx.later(80, () -> {
            eye.pose(Vec3.ZERO, yaw(turn), v(1.6, 0.01, 1), 0.1, 10);
            seal.pose(Vec3.ZERO, yaw(5), one(0.05), 0.1, 10);
            chains.kill();
        });
        eye.life(92);
        seal.life(92);
    }

    // ================= MISFORTUNE: the Astral Dial and its tarot =================
    static void dial(ServerPlayer p) {
        ServerLevel level = p.level();
        Model face = new Model().ring(16, 32, 0.35, up(), GOLD, 230).ring(12, 24, 0.14, up(), WHITE, 190)
                .star(v(0, 0, 0), 11, 8, 3, 0.1, up(), 0, PALE, 140);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            face.line(v(Math.cos(a) * 12.4, 0, Math.sin(a) * 12.4), v(Math.cos(a) * 15.4, 0, Math.sin(a) * 15.4), 0.5, up(), AMBER, 210);
        }
        Model hand = new Model().line(v(0, 0.05, -2), v(0, 0.05, 14), 0.6, up(), WHITE, 240)
                .line(v(-2, 0.05, 0), v(8, 0.05, 0), 0.4, up(), GOLD, 240);
        List<Model> cards = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            Model card = new Model().panel(v(0, 0, 0), v(1, 0, 0), v(0, 1.7, 0), PALE, 80)
                    .line(v(-1, -1.7, 0.02), v(1, -1.7, 0.02), 0.14, out(), GOLD, 255)
                    .line(v(-1, 1.7, 0.02), v(1, 1.7, 0.02), 0.14, out(), GOLD, 255)
                    .line(v(-1, -1.7, 0.02), v(-1, 1.7, 0.02), 0.14, out(), GOLD, 255)
                    .line(v(1, -1.7, 0.02), v(1, 1.7, 0.02), 0.14, out(), GOLD, 255)
                    .panel(v(0, (i % 3 - 1) * 0.5, 0.04), v(0.35, 0.35, 0), v(-0.35, 0.35, 0), i % 2 == 0 ? WHITE : AMBER, 240);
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
        Model m = new Model();
        for (int k = 0; k < 2; k++) {
            double r = 3 - k * 0.7;
            for (int i = 0; i < 9; i++) {
                double a = -1.9 + i * 0.42, b = a + 0.42;
                double width = 0.08 + Math.sin((i + 0.5) / 9 * Math.PI) * (k == 0 ? 0.75 : 0.3);
                m.line(v(Math.cos(a) * r, Math.sin(a) * r, 0), v(Math.cos(b) * r, Math.sin(b) * r, 0), width, out(),
                        k == 0 ? GOLD : WHITE, k == 0 ? 190 : 255);
            }
        }
        burst(m, level, at, yaw(facing(travel)).rotateZ(hit * 2.2f - 1), 1.3, 12);
    }
    static void heavenfall(ServerLevel level, Vec3 ground) {
        Model sword = new Model().panel(v(0, 10, 0), v(1.2, 0, 0), v(0, 8, 0), PALE, 190)
                .panel(v(0, 10, 0), v(0, 0, 0.35), v(0, 8, 0), WHITE, 220)
                .line(v(-1.2, 2, 0.02), v(0, 0, 0.02), 0.3, out(), GOLD, 255)
                .line(v(1.2, 2, 0.02), v(0, 0, 0.02), 0.3, out(), GOLD, 255)
                .line(v(-1.2, 2, 0.02), v(-1.2, 18, 0.02), 0.25, out(), GOLD, 255)
                .line(v(1.2, 2, 0.02), v(1.2, 18, 0.02), 0.25, out(), GOLD, 255)
                .line(v(0, 1, 0.04), v(0, 17, 0.04), 0.3, out(), WHITE, 255)
                .line(v(-4.5, 18.4, 0), v(4.5, 18.4, 0), 1, out(), AMBER, 255)
                .line(v(0, 18.5, 0), v(0, 22.5, 0), 0.7, out(), GOLD, 255)
                .star(v(0, 23.4, 0), 0.9, 4, 1, 0.3, out(), 0, WHITE, 255);
        sword.spawn(level, ground.add(0, 35, 0), none(), one(1));
        Fx.later(2, () -> sword.pose(new Vec3(0, -37, 0), yaw(0.8), one(1), 1, 5));
        Fx.later(7, () -> {
            Fx.sound(level, ground, "entity.generic.explode", 6, 0.5f);
            for (int k = 0; k < 3; k++) {
                Model wave = new Model().ring(1, 24, 0.07, up(), k == 1 ? WHITE : GOLD, 230);
                double size = 12 + k * 7;
                wave.spawn(level, ground.add(0, 0.3 + k * 0.6, 0), none(), one(0.1));
                Fx.later(2 + k * 2, () -> wave.pose(Vec3.ZERO, yaw(1), one(size), 0.05, 16));
                wave.life(26);
            }
        });
        Fx.later(32, () -> sword.pose(new Vec3(0, -37, 0), yaw(2.5), v(0.05, 1.6, 0.05), 0.05, 10));
        sword.life(44);
    }

    // ================= JACOB'S LADDER: the Cathedral =================
    static void cathedral(ServerPlayer p, ServerLevel level, Vec3 base) {
        Model nave = new Model().tube(4.5, 60, 8, PALE, 45).tube(1.6, 60, 6, WHITE, 70);
        for (int s = -1; s <= 1; s += 2) nave.line(v(s * 3, 0, 0), v(s * 3, 40, 0), 0.35, out(), GOLD, 255);
        for (int i = 1; i < 20; i++) nave.line(v(-3, i * 2, 0), v(3, i * 2, 0), 0.22, out(), WHITE, 240);
        List<Model> halos = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            halos.add(new Model().ring(6 + i * 2, 18, 0.3, up(), i % 2 == 0 ? GOLD : WHITE, 220)
                    .star(v(0, 0, 0), 6 + i * 2, 6, 2, 0.1, up(), 0, PALE, 130));
        }
        Model floor = new Model().ring(50, 48, 0.9, up(), GOLD, 220).ring(30, 32, 0.4, up(), WHITE, 160)
                .star(v(0, 0, 0), 30, 7, 3, 0.3, up(), 0, AMBER, 120);
        nave.spawn(level, base, none(), v(1, 0.01, 1));
        floor.spawn(level, base.add(0, 0.2, 0), none(), one(0.02));
        for (int i = 0; i < 4; i++) halos.get(i).spawn(level, base.add(0, 8 + i * 10, 0), none(), one(0.02));
        Fx.task(age -> {
            if (age >= 135 || !Gem.active(p) || p.level() != level) {
                nave.kill();
                floor.kill();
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
        Model m = new Model().ring(0.95, 6, 0.09, out(), GOLD, 240).ring(0.55, 6, 0.04, out(), WHITE, 200)
                .star(v(0, 0, 0), 0.95, 6, 3, 0.025, out(), 0, PALE, 150);
        for (int i = 0; i < 3; i++) {
            double a = i * Math.PI / 3;
            m.panel(v(0, 0, 0), v(Math.cos(a) * 0.41, Math.sin(a) * 0.41, 0), v(-Math.sin(a) * 0.71, Math.cos(a) * 0.71, 0), PALE, 30);
        }
        Quaternionf q = new Quaternionf().rotationTo(out(), v(normal.x, normal.y, normal.z).normalize());
        m.spawn(level, at, q, one(0.1));
        Fx.later(2, () -> m.pose(Vec3.ZERO, q, one(1.5), 1, 4));
        Fx.later(7, () -> m.pose(Vec3.ZERO, new Quaternionf(q).rotateZ(0.5f), one(0.9), 0.7, 6));
        return m;
    }

    // ================= CERTAIN STATE: the eight-point flare =================
    static void flare(ServerLevel level, Vec3 at, Vec3 look) {
        Model m = new Model().star(v(0, 0, 0), 0.6, 4, 1, 0.12, out(), 0, GOLD, 255);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4, len = i % 2 == 0 ? 4 : 2;
            m.line(v(0, 0, 0), v(Math.cos(a) * len, Math.sin(a) * len, 0), i % 2 == 0 ? 0.22 : 0.12, out(), i % 2 == 0 ? WHITE : GOLD, 240);
        }
        burst(m, level, at, yaw(facing(look.scale(-1))), 1.4, 12);
    }

    // ================= SAVIOUR: the reliquary cage =================
    static void reliquary(ServerLevel level, Vec3 at) {
        Model cage = new Model().icosahedron(2.4, 0.11, GOLD, 240);
        Model core = new Model().icosahedron(1.1, 0.08, WHITE, 255);
        cage.spawn(level, at, none(), one(0.05));
        core.spawn(level, at, none(), one(0.05));
        Fx.later(2, () -> {
            cage.pose(Vec3.ZERO, yaw(1), one(2), 1, 8);
            core.pose(Vec3.ZERO, yaw(-1), one(1.6), 1, 8);
        });
        Fx.later(12, () -> {
            cage.pose(Vec3.ZERO, yaw(3).rotateX(1.5f), one(0.3), 1, 24);
            core.pose(Vec3.ZERO, yaw(-4).rotateZ(2), one(0.05), 1, 24);
        });
        Fx.later(40, () -> {
            cage.pose(Vec3.ZERO, yaw(5), one(3.5), 0.05, 12);
            core.pose(Vec3.ZERO, yaw(-6), one(5), 0.05, 12);
        });
        cage.life(54);
        core.life(54);
    }

    // ================= TELEPORT: nested gates =================
    static void gate(ServerLevel level, Vec3 at) {
        for (int i = 0; i < 3; i++) {
            Model m = new Model().star(v(0, 0, 0), 2.6 - i * 0.6, 4, 1, 0.14, up(), i * 0.5, i == 1 ? WHITE : GOLD, 240);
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
                .panel(v(0, 0, 0), v(0.18, 0.18, 0), v(-0.18, 0.18, 0), WHITE, 255);
        return m.spawn(level, at, none(), one(1));
    }
    static void maw(ServerLevel level, Vec3 at) {
        for (int k = -1; k <= 1; k += 2) {
            int s = k; // lambdas need a fixed copy
            Model jaw = new Model().ring(2, 16, 0.2, up(), GOLD, 250);
            for (int i = 0; i < 10; i++) {
                double a = i * Math.PI / 5;
                jaw.line(v(Math.cos(a) * 2, 0, Math.sin(a) * 2), v(Math.cos(a) * 1.3, -s * 1.4, Math.sin(a) * 1.3), 0.28,
                        v(Math.cos(a), 0, Math.sin(a)), WHITE, 230);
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
        Model seal = new Model().ring(9, 36, 0.3, up(), GOLD, 240).ring(6, 24, 0.14, up(), WHITE, 210)
                .star(v(0, 0, 0), 9, 9, 4, 0.1, up(), 0, PALE, 190).star(v(0, 0, 0), 6, 6, 2, 0.16, up(), 0, AMBER, 200);
        List<Model> beam = List.of(new Model().tube(0.6, 250, 6, WHITE, 255), new Model().tube(1.6, 250, 8, GOLD, 120),
                new Model().tube(3.4, 250, 10, AMBER, 50));
        List<Model> halos = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            halos.add(new Model().ring(5 + i, 20, 0.35, up(), i % 2 == 0 ? GOLD : WHITE, 220)
                    .star(v(0, 0, 0), 5 + i, 4 + i, 2, 0.12, up(), 0, PALE, 140));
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
                for (Model m : beam) m.spawn(level, c, none(), v(0.02, 1, 0.02));
                Fx.flash(level, c);
                Fx.star(level, c.add(0, 2, 0), 7, 100);
                Fx.shatter(level, c, 40, 9, "gold_block");
                Fx.sound(level, c, "entity.warden.sonic_boom", 8, 0.5f);
                Fx.sound(level, c, "item.trident.thunder", 8, 0.5f);
                Fx.light(level, c.add(0, 1, 0), 110);
            }
            if (age == 92) for (Model m : beam) m.pose(Vec3.ZERO, none(), one(1), 1, 8);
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
                for (Model m : beam) m.pose(Vec3.ZERO, yaw(9), v(0.01, 1, 0.01), 0.1, 12);
                for (Model m : halos) m.pose(Vec3.ZERO, yaw(9), one(3), 0.05, 12);
                seal.pose(Vec3.ZERO, yaw(9), one(2.5), 0.05, 12);
            }
            if (age < 204) return true;
            beam.forEach(Model::kill);
            halos.forEach(Model::kill);
            seal.kill();
            ASCENDING.remove(p.getUUID());
            return false;
        });
    }
}
