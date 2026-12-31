package dev.goldgem;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Visual language of the Gem: gold and white sacred geometry. */
public final class Fx {
    public interface Task { boolean run(int age); } // return false to stop

    /** True while running a Shard of Light effect: the Gold Gem's particles and block pieces stay silent. */
    static boolean quiet;
    private static final class Running {
        final Task task;
        final boolean muted = quiet; // follow-up work inherits the voice of whatever started it
        int age;
        Running(Task t) { task = t; }
    }
    private static final List<Running> TASKS = new ArrayList<>();
    private static final List<Running> PENDING = new ArrayList<>();
    private static final Map<BlockPos, ServerLevel> LIGHTS = new HashMap<>();
    private static int displayId;
    static MinecraftServer server;

    public static final ParticleOptions GOLD = new DustParticleOptions(0xFFC61A, 1.6f);
    public static final ParticleOptions BIG_GOLD = new DustParticleOptions(0xFFD54A, 4.0f);
    public static final ParticleOptions WHITE = new DustParticleOptions(0xFFFFFF, 1.2f);
    public static final ParticleOptions FADE = new DustColorTransitionOptions(0xFFFFFF, 0xFFAA00, 2.5f);

    public static void task(Task t) { PENDING.add(new Running(t)); }
    public static void later(int ticks, Runnable r) {
        task(age -> { if (age < ticks) return true; r.run(); return false; });
    }

    static void tick() {
        TASKS.addAll(PENDING);
        PENDING.clear();
        TASKS.removeIf(r -> {
            quiet = r.muted;
            boolean done = !r.task.run(r.age++);
            quiet = false;
            return done;
        });
    }

    static void shutdown() {
        LIGHTS.forEach((p, l) -> { if (l.getBlockState(p).is(Blocks.LIGHT)) l.setBlock(p, Blocks.AIR.defaultBlockState(), 2); });
        LIGHTS.clear();
        TASKS.clear();
        PENDING.clear();
        command("kill @e[tag=gg_fx]");
    }

    // ---------- commands ----------
    public static void command(String cmd) {
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), cmd);
    }
    public static void in(ServerLevel level, String cmd) {
        command("execute in " + level.dimension().identifier() + " run " + cmd);
    }
    public static String f(double d) { return String.format(Locale.ROOT, "%.3f", d); }
    private static String xyz(Vec3 v) { return f(v.x) + " " + f(v.y) + " " + f(v.z); }

    public static void sound(ServerLevel level, Vec3 at, String id, float volume, float pitch) {
        in(level, "playsound minecraft:" + id + " master @a " + xyz(at) + " " + f(volume) + " " + f(pitch));
    }
    public static void bar(ServerPlayer p, String text) {
        command("title " + p.getScoreboardName() + " actionbar {text:\"" + text + "\",color:\"gold\",bold:true}");
    }

    // ---------- screen shaders (from the Gem resource pack) ----------
    private static final String[] SCREENS = { "charge", "aura", "impact", "flash", "wave1", "wave2", "wave3", "wave4" };

    public static void screen(ServerPlayer p, String id, int ticks) {
        String name = p.getScoreboardName();
        command("posteffect add " + name + " goldgem:" + id);
        later(ticks, () -> command("posteffect remove " + name + " goldgem:" + id));
    }
    public static void around(ServerLevel l, Vec3 at, double radius, String id, int ticks) {
        for (ServerPlayer p : l.players()) if (p.position().distanceTo(at) <= radius) screen(p, id, ticks);
    }
    /** White crack, then a ring that bends the view as it travels outward. */
    public static void shock(ServerLevel l, Vec3 at, double radius) {
        around(l, at, radius, "impact", 2);
        later(2, () -> around(l, at, radius, "flash", 1));
        later(3, () -> around(l, at, radius, "wave1", 2));
        later(5, () -> around(l, at, radius, "wave2", 2));
        later(7, () -> around(l, at, radius, "wave3", 2));
        later(9, () -> around(l, at, radius, "wave4", 2));
    }
    public static void clearScreens(ServerPlayer p) {
        for (String id : SCREENS) command("posteffect remove " + p.getScoreboardName() + " goldgem:" + id);
    }

    static void voice(ServerPlayer holder) { quiet = Gem.isShard(holder.getOffhandItem()); }

    // ---------- particles ----------
    public static void p(ServerLevel l, ParticleOptions o, Vec3 at, int count, double spread, double speed) {
        if (quiet) return;
        l.sendParticles(o, true, true, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }
    public static void flash(ServerLevel l, Vec3 at) {
        p(l, ColorParticleOption.create(ParticleTypes.FLASH, 0xFFFFE9A0), at, 1, 0, 0);
    }
    /** Two unit vectors perpendicular to n. */
    public static Vec3[] basis(Vec3 n) {
        Vec3 a = n.cross(Math.abs(n.y) > 0.95 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        return new Vec3[] { a, n.cross(a).normalize() };
    }
    public static Vec3 orbit(Vec3 center, Vec3 normal, double radius, double angle) {
        Vec3[] b = basis(normal);
        return center.add(b[0].scale(Math.cos(angle) * radius)).add(b[1].scale(Math.sin(angle) * radius));
    }
    public static void ring(ServerLevel l, ParticleOptions o, Vec3 c, Vec3 normal, double radius, int points, double phase) {
        for (int i = 0; i < points; i++) p(l, o, orbit(c, normal, radius, phase + Math.PI * 2 * i / points), 1, 0, 0);
    }
    public static void line(ServerLevel l, ParticleOptions o, Vec3 a, Vec3 b, double step) {
        Vec3 d = b.subtract(a);
        int n = (int) Math.max(1, d.length() / step);
        for (int i = 0; i <= n; i++) p(l, o, a.add(d.scale((double) i / n)), 1, 0, 0);
    }
    /** A many-pointed star going supernova. */
    public static void star(ServerLevel l, Vec3 c, double size, int rays) {
        flash(l, c);
        for (int i = 0; i < rays; i++) {
            double y = 1 - 2.0 * (i + 0.5) / rays, r = Math.sqrt(1 - y * y), a = i * 2.39996;
            Vec3 dir = new Vec3(Math.cos(a) * r, y, Math.sin(a) * r);
            double len = size * (i % 3 == 0 ? 1.8 : 1.0);
            line(l, i % 2 == 0 ? GOLD : WHITE, c, c.add(dir.scale(len)), 0.25);
            Vec3 tip = c.add(dir.scale(len));
            if (!quiet) l.sendParticles(ParticleTypes.END_ROD, true, true, tip.x, tip.y, tip.z, 0, dir.x, dir.y, dir.z, 0.25);
        }
    }
    /** Seven-pointed seal drawn flat on a plane. */
    public static void sigil(ServerLevel l, Vec3 c, double radius, double phase) {
        Vec3 up = new Vec3(0, 1, 0);
        ring(l, GOLD, c, up, radius, (int) (radius * 14), phase);
        ring(l, WHITE, c, up, radius * 0.62, (int) (radius * 8), -phase);
        for (int i = 0; i < 7; i++) {
            line(l, FADE, orbit(c, up, radius, phase + i * Math.PI * 2 / 7),
                    orbit(c, up, radius, phase + (i + 3) * Math.PI * 2 / 7), 0.45);
        }
    }

    // ---------- display entities (solid geometry vanilla clients can see) ----------
    private static String nbt(Vec3 t, Quaternionf q, Vec3 s) {
        return "transformation:{translation:[" + f(t.x) + "f," + f(t.y) + "f," + f(t.z) + "f],left_rotation:["
                + f(q.x) + "f," + f(q.y) + "f," + f(q.z) + "f," + f(q.w) + "f],scale:[" + f(s.x) + "f," + f(s.y) + "f,"
                + f(s.z) + "f],right_rotation:[0f,0f,0f,1f]}";
    }
    private static Vec3 centre(Quaternionf q, Vec3 s, boolean beam) {
        Vector3f v = new Vector3f((float) (-s.x / 2), (float) (-s.y / 2), beam ? 0f : (float) (-s.z / 2));
        q.transform(v);
        return new Vec3(v.x, v.y, v.z);
    }
    /** Spawns a glowing block display. If beam is true it grows from its origin along local +Z. */
    public static String block(ServerLevel l, Vec3 at, String block, Vec3 scale, Quaternionf q, boolean beam, int life) {
        String tag = "gg_" + (displayId++) + "_" + System.nanoTime();
        if (quiet) return tag;
        in(l, "summon minecraft:block_display " + xyz(at) + " {Tags:[\"gg_fx\",\"" + tag + "\"],block_state:{id:\"minecraft:"
                + block + "\"},brightness:{sky:15,block:15},view_range:6f,width:240f,height:240f,teleport_duration:2,"
                + nbt(centre(q, scale, beam), q, scale) + "}");
        later(life, () -> command("kill @e[tag=" + tag + "]"));
        return tag;
    }
    /** Smoothly morphs a display. offset moves it relative to where it was spawned. */
    public static void morph(String tag, Vec3 offset, Vec3 scale, Quaternionf q, boolean beam, int ticks) {
        command("data merge entity @e[tag=" + tag + ",limit=1] {start_interpolation:0,interpolation_duration:" + ticks + ","
                + nbt(centre(q, scale, beam).add(offset), q, scale) + "}");
    }
    public static Quaternionf spin(double a, double b, double c) {
        return new Quaternionf().rotationXYZ((float) a, (float) b, (float) c);
    }
    public static Quaternionf facing(Vec3 dir, double roll) {
        return new Quaternionf().rotationTo(new Vector3f(0, 0, 1),
                new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize()).rotateZ((float) roll);
    }
    /** Shards burst outward, tumble, and shrink to nothing. */
    public static void shatter(ServerLevel l, Vec3 at, int pieces, double reach, String block) {
        Random r = new Random();
        for (int i = 0; i < pieces; i++) {
            Vec3 dir = new Vec3(r.nextGaussian(), Math.abs(r.nextGaussian()), r.nextGaussian()).normalize().scale(reach);
            double s = 0.25 + r.nextDouble() * 0.45;
            String tag = block(l, at, block, new Vec3(s, s * 2.5, s * 0.3), spin(r.nextDouble() * 6, r.nextDouble() * 6, 0), false, 32);
            later(2, () -> morph(tag, dir, new Vec3(0.02, 0.02, 0.02), spin(r.nextDouble() * 6, r.nextDouble() * 6, 3), false, 28));
        }
    }
    /** Real dynamic light using temporary invisible light blocks. */
    public static void light(ServerLevel l, Vec3 at, int ticks) {
        BlockPos pos = BlockPos.containing(at);
        if (!l.isLoaded(pos) || !l.getBlockState(pos).isAir()) return;
        l.setBlock(pos, Blocks.LIGHT.defaultBlockState(), 2);
        LIGHTS.put(pos, l);
        later(ticks, () -> {
            if (l.getBlockState(pos).is(Blocks.LIGHT)) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            LIGHTS.remove(pos);
        });
    }
}
