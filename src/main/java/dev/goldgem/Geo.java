package dev.goldgem;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Custom geometry for vanilla clients: every face is an item display showing one of the Gem pack's
 * glowing, double-sided, full-bright quads.
 */
public final class Geo {
    static final int GOLD = 0xFFC61A, AMBER = 0x966408, PALE = 0xB2BED0, WHITE = 0xFFFFFF, BLACK = 0x060408;
    static final int DARK = AMBER, SILVER = PALE;

    static Vector3f v(double x, double y, double z) { return new Vector3f((float) x, (float) y, (float) z); }
    static Quaternionf yaw(double radians) { return new Quaternionf().rotationY((float) radians); }
    static Vector3f one(double s) { return v(s, s, s); }

    private record Quad(Vector3f c, Vector3f x, Vector3f y, String tex, boolean ribbon) {} // x and y are half edges

    private static String colour(int rgb) {
        return rgb == WHITE ? "white" : rgb == SILVER ? "silver" : rgb == DARK ? "dark" : rgb == BLACK ? "black" : "gold";
    }

    public static final class Model {
        private final List<Quad> quads = new ArrayList<>();
        private final List<String> ids = new ArrayList<>();
        ServerLevel level;
        boolean dead;

        Model quad(Vector3f c, Vector3f x, Vector3f y, int rgb, int alpha) {
            boolean small = Math.max(x.length(), y.length()) < 1.6f;
            String tone = colour(rgb);
            String shard = tone.equals("gold") || tone.equals("white") ? "shard" : "shard_" + tone;
            quads.add(new Quad(c, x, y, small ? shard : "veil_" + tone, false));
            return this;
        }
        /** Every pack quad is already visible from both sides. */
        Model panel(Vector3f c, Vector3f x, Vector3f y, int rgb, int alpha) {
            return quad(c, x, y, rgb, alpha);
        }
        /** One of the painted textures. */
        Model sprite(String name, Vector3f c, Vector3f halfX, Vector3f halfY) {
            quads.add(new Quad(c, halfX, halfY, name, false));
            return this;
        }
        /** A painted texture centred on the origin, upright (facing +Z) or lying flat. */
        Model picture(String name, double halfWidth, double halfHeight, boolean flat) {
            return sprite(name, v(0, 0, 0), v(halfWidth, 0, 0), flat ? v(0, 0, -halfHeight) : v(0, halfHeight, 0));
        }
        /** A flowing ribbon of light from a to b, lying in the plane with the given normal. */
        Model line(Vector3f a, Vector3f b, double width, Vector3f normal, int rgb, int alpha) {
            Vector3f half = new Vector3f(b).sub(a).mul(0.56f);
            Vector3f side = new Vector3f(normal).cross(half);
            if (side.lengthSquared() < 1e-6f) side = v(1, 0, 0).cross(half);
            side.normalize((float) width * 1.7f); // the texture's glow is soft, so the quad is generous
            quads.add(new Quad(new Vector3f(a).add(b).mul(0.5f), half, side, "ribbon_" + colour(rgb), true));
            return this;
        }
        private static Vector3f on(Vector3f normal, double radius, double angle) {
            Vector3f u = Math.abs(normal.y) > 0.9f ? v(1, 0, 0) : v(0, 1, 0).cross(normal).normalize();
            Vector3f w = new Vector3f(normal).cross(u).normalize();
            return u.mul((float) (Math.cos(angle) * radius)).add(w.mul((float) (Math.sin(angle) * radius)));
        }
        /** Star polygon: vertex i joins vertex i + skip. skip 1 gives a plain ring. */
        Model star(Vector3f centre, double radius, int points, int skip, double width, Vector3f normal, double phase, int rgb, int alpha) {
            for (int i = 0; i < points; i++) {
                line(on(normal, radius, phase + i * Math.PI * 2 / points).add(centre),
                        on(normal, radius, phase + (i + skip) * Math.PI * 2 / points).add(centre), width, normal, rgb, alpha);
            }
            return this;
        }
        Model ring(double radius, int points, double width, Vector3f normal, int rgb, int alpha) {
            return star(v(0, 0, 0), radius, points, 1, width, normal, 0, rgb, alpha);
        }
        /** Open prism around the Y axis. */
        Model tube(double radius, double height, int sides, int rgb, int alpha) {
            double half = radius * Math.tan(Math.PI / sides);
            for (int i = 0; i < sides; i++) {
                double a = i * Math.PI * 2 / sides;
                panel(v(Math.sin(a) * radius, height / 2, Math.cos(a) * radius), v(Math.cos(a) * half, 0, -Math.sin(a) * half),
                        v(0, height / 2, 0), rgb, alpha);
            }
            return this;
        }
        /** Wireframe icosahedron. */
        Model icosahedron(double radius, double width, int rgb, int alpha) {
            double p = 1.618034;
            List<Vector3f> pts = new ArrayList<>();
            for (int a = -1; a <= 1; a += 2) {
                for (int b = -1; b <= 1; b += 2) {
                    pts.add(v(0, a, b * p));
                    pts.add(v(a, b * p, 0));
                    pts.add(v(b * p, 0, a));
                }
            }
            float k = (float) (radius / Math.sqrt(1 + p * p));
            for (int i = 0; i < pts.size(); i++) {
                for (int j = i + 1; j < pts.size(); j++) {
                    if (Math.abs(pts.get(i).distance(pts.get(j)) - 2) > 0.01) continue;
                    Vector3f a = new Vector3f(pts.get(i)).mul(k), b = new Vector3f(pts.get(j)).mul(k);
                    line(a, b, width, new Vector3f(a).add(b).normalize(), rgb, alpha);
                }
            }
            return this;
        }

        private static String nbt(Quad q, Vec3 offset, Quaternionf rot, Vector3f s, double fade) {
            Vector3f c = rot.transform(new Vector3f(q.c).mul(s)).add((float) offset.x, (float) offset.y, (float) offset.z);
            Vector3f x = rot.transform(new Vector3f(q.x).mul(s)), y = rot.transform(new Vector3f(q.y).mul(s));
            // item displays cannot turn transparent, so ribbons thin out and pictures shrink
            float thin = (float) Math.max(0.01, Math.min(1, fade));
            float w = Math.max(0.002f, x.length() * 2 * (q.ribbon ? 1 : 0.3f + 0.7f * thin));
            float h = Math.max(0.002f, y.length() * 2 * (q.ribbon ? thin : 0.3f + 0.7f * thin));
            Vector3f ex = x.lengthSquared() < 1e-10f ? v(1, 0, 0) : x.normalize();
            Vector3f ey = y.sub(new Vector3f(ex).mul(ex.dot(y)));
            ey = ey.lengthSquared() < 1e-10f ? v(0, 0, 1).cross(ex).normalize() : ey.normalize();
            Vector3f ez = new Vector3f(ex).cross(ey);
            Quaternionf r = new Quaternionf().setFromNormalized(new Matrix3f(ex, ey, ez));
            return "transformation:{translation:[" + Fx.f(c.x) + "f," + Fx.f(c.y) + "f," + Fx.f(c.z) + "f],left_rotation:["
                    + Fx.f(r.x) + "f," + Fx.f(r.y) + "f," + Fx.f(r.z) + "f," + Fx.f(r.w) + "f],scale:[" + Fx.f(w) + "f,"
                    + Fx.f(h) + "f,1f],right_rotation:[0f,0f,0f,1f]}";
        }
        Model spawn(ServerLevel l, Vec3 at, Quaternionf rot, Vector3f scale) {
            level = l;
            for (Quad q : quads) {
                UUID id = UUID.randomUUID();
                long a = id.getMostSignificantBits(), b = id.getLeastSignificantBits();
                ids.add(id.toString());
                Fx.in(l, "summon minecraft:item_display " + Fx.f(at.x) + " " + Fx.f(at.y) + " " + Fx.f(at.z) + " {UUID:[I;"
                        + (int) (a >> 32) + "," + (int) a + "," + (int) (b >> 32) + "," + (int) b + "],Tags:[\"gg_fx\"],"
                        + "item:{id:\"minecraft:paper\",count:1,components:{\"minecraft:item_model\":\"goldgem:" + q.tex + "\"}},"
                        + "brightness:{sky:15,block:15},view_range:8f,width:200f,height:200f,teleport_duration:3,"
                        + nbt(q, Vec3.ZERO, rot, scale, 1) + "}");
            }
            return this;
        }
        /** Animate the whole model. The client interpolates over the given ticks. */
        void pose(Vec3 offset, Quaternionf rot, Vector3f scale, double fade, int ticks) {
            if (dead) return;
            for (int i = 0; i < ids.size(); i++) {
                Quad q = quads.get(i);
                Fx.command("data merge entity " + ids.get(i) + " {start_interpolation:0,interpolation_duration:" + ticks
                        + "," + nbt(q, offset, rot, scale, fade) + "}");
            }
        }
        void move(Vec3 at) {
            if (dead) return;
            for (String id : ids) Fx.in(level, "tp " + id + " " + Fx.f(at.x) + " " + Fx.f(at.y) + " " + Fx.f(at.z));
        }
        void kill() {
            if (dead) return;
            dead = true;
            for (String id : ids) Fx.command("kill " + id);
        }
        Model life(int ticks) {
            Fx.later(ticks, this::kill);
            return this;
        }
    }
}
