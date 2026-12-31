package dev.goldgem;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Powers {
    private static final ResourceKey<DamageType> RADIANCE = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath("goldgem", "radiance"));
    private static final Identifier REACH_BLOCK = Identifier.fromNamespaceAndPath("goldgem", "reach_block");
    private static final Identifier REACH_ENTITY = Identifier.fromNamespaceAndPath("goldgem", "reach_entity");
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final Random RANDOM = new Random();
    private static final long MARK_COOLDOWN = 240_000; // 10 Minecraft days
    private static final Map<UUID, Long> MISFORTUNE = new HashMap<>();
    private static final Set<UUID> SNEAKING = new HashSet<>();
    private static final Set<UUID> CASTING = new HashSet<>();

    private static DamageSource radiance(ServerLevel l, ServerPlayer by) {
        return new DamageSource(l.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(RADIANCE), by);
    }
    private static void push(ServerLevel l, LivingEntity e, Vec3 velocity) {
        e.setDeltaMovement(velocity);
        ClientboundSetEntityMotionPacket packet = new ClientboundSetEntityMotionPacket(e);
        for (ServerPlayer viewer : l.players()) viewer.connection.send(packet);
    }
    static boolean ready(ServerPlayer p, long last, long cooldown, String name) {
        long left = last + cooldown - System.currentTimeMillis();
        if (left <= 0) return true;
        Fx.bar(p, name + " recharges in " + (left / 60000) + "m " + (left / 1000 % 60) + "s");
        return false;
    }
    private static void reach(ServerPlayer p, Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, Identifier id, double extra) {
        AttributeInstance a = p.getAttribute(attr);
        if (a == null || (a.getModifier(id) != null) == (extra > 0)) return;
        if (extra > 0) a.addTransientModifier(new AttributeModifier(id, extra, AttributeModifier.Operation.ADD_VALUE));
        else a.removeModifier(id);
    }
    static boolean wantsRayler(ServerPlayer p) {
        return Gem.active(p) && !Gem.shard(p) && p.isShiftKeyDown() && p.getMainHandItem().isEmpty();
    }

    static void tick(ServerPlayer p, int time) {
        Fx.voice(p);
        boolean active = Gem.active(p);
        // Vanilla clients send nothing for an empty-handed click on air, so long reach is how we catch it.
        boolean fists = wantsRayler(p);
        boolean apple = active && p.getMainHandItem().is(Items.GOLDEN_APPLE);
        reach(p, Attributes.BLOCK_INTERACTION_RANGE, REACH_BLOCK, fists ? 59.5 : 0);
        reach(p, Attributes.ENTITY_INTERACTION_RANGE, REACH_ENTITY, fists || apple ? 45 : 0);

        boolean pressed = p.isShiftKeyDown() && !SNEAKING.contains(p.getUUID());
        if (p.isShiftKeyDown()) SNEAKING.add(p.getUUID()); else SNEAKING.remove(p.getUUID());
        if (active && pressed && p.getMainHandItem().is(Items.GOLDEN_CARROT)) ladder(p);
        // Totality: raise an empty fist to the sky and sneak
        if (pressed && Gem.shard(p) && p.getMainHandItem().isEmpty() && p.getXRot() < -60) Totality.cast(p);

        if (time % 10 == 0) compass(p, active);
        if (active) misfortune(p, time); else MISFORTUNE.remove(p.getUUID());
    }

    // ================= MARK OF THE BEAST =================
    /** Returns true if the chat message was a mark and must stay secret. */
    static boolean mark(ServerPlayer p, String message) {
        if (!Gem.active(p) || !message.endsWith("*")) return false;
        ServerPlayer victim = Fx.server.getPlayerList().getPlayerByName(message.substring(0, message.length() - 1).trim());
        if (victim == null || victim == p) return false;
        ServerLevel level = victim.level();
        Fx.voice(p);
        long now = Fx.server.overworld().getGameTime();
        Data.Holder data = Data.of(p.getUUID());
        Data.Mark old = data.marks.get(victim.getUUID().toString());
        if (old != null && !Gem.shard(p) && now - old.markedAt < MARK_COOLDOWN) {
            Fx.bar(p, "That soul can be marked again in " + ((MARK_COOLDOWN - (now - old.markedAt)) / 24000 + 1) + " days");
            return true;
        }
        Data.Mark mark = new Data.Mark();
        mark.name = victim.getScoreboardName();
        mark.markedAt = now;
        mark.glowUntil = now + 6000;
        mark.oldTeam = victim.getTeam() == null ? null : victim.getTeam().getName();
        if (old != null && "gg_mark".equals(mark.oldTeam)) mark.oldTeam = old.oldTeam;
        data.marks.put(victim.getUUID().toString(), mark);
        Data.save();
        if (Gem.shard(p)) Shards.eye(p, victim);
        if (Gem.shard(p)) Motifs.omen(p, victim);
        theEye(p, victim);
        return true;
    }
    /** A colossal golden eye opens in the sky and stares at the marked. */
    private static void theEye(ServerPlayer p, ServerPlayer victim) {
        ServerLevel level = victim.level();
        Fx.sound(level, victim.position(), "entity.elder_guardian.curse", 2, 0.5f);
        Fx.sound(level, victim.position(), "block.bell.resonate", 3, 0.5f);
        victim.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
        Fx.task(age -> {
            if (!Gem.active(p) || victim.isRemoved() || victim.level() != level) return false;
            if (age % 2 != 0) return age < 80;
            Vec3 c = victim.position().add(0, 9, 0);
            Vec3 toward = p.position().subtract(victim.position()).multiply(1, 0, 1);
            Vec3 side = (toward.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : toward.normalize()).cross(UP);
            double open = Math.min(1, age / 30.0) * (age > 50 && age < 56 ? 0.1 : 1);
            for (int i = 0; i <= 40; i++) {
                double x = -6 + i * 0.3, y = 2.8 * open * (1 - x * x / 36);
                Fx.p(level, Fx.BIG_GOLD, c.add(side.scale(x)).add(0, y, 0), 1, 0, 0);
                Fx.p(level, Fx.BIG_GOLD, c.add(side.scale(x)).add(0, -y, 0), 1, 0, 0);
            }
            Vec3 normal = side.cross(UP);
            Fx.ring(level, Fx.WHITE, c, normal, 1.8 * open, 30, age * 0.1);
            Fx.ring(level, Fx.GOLD, c, normal, 1.1 * open, 20, -age * 0.15);
            Fx.line(level, Fx.WHITE, c.add(0, 1.5 * open, 0), c.add(0, -1.5 * open, 0), 0.2);
            if (age > 34 && age % 6 == 0) Fx.line(level, Fx.FADE, c, victim.position().add(0, 1, 0), 0.5);
            return age < 80;
        });
    }
    static void maintainMarks() {
        long now = Fx.server.overworld().getGameTime();
        Data.all().forEach((holderId, data) -> {
            boolean awake = Passives.isAwake(UUID.fromString(holderId));
            data.marks.forEach((id, mark) -> {
                ServerPlayer v = Fx.server.getPlayerList().getPlayer(UUID.fromString(id));
                if (v == null) return;
                boolean glow = awake && now < mark.glowUntil;
                ServerPlayer marker = Fx.server.getPlayerList().getPlayer(UUID.fromString(holderId));
                Fx.quiet = marker != null && Gem.shard(marker);
                if (glow) {
                    if (!mark.glowing) Fx.command("team join gg_mark " + mark.name);
                    v.addEffect(new MobEffectInstance(MobEffects.GLOWING, 30, 0, false, false));
                    Fx.ring(v.level(), Fx.GOLD, v.position().add(0, 2.4, 0), UP, 0.5, 7, now * 0.1);
                } else if (mark.glowing) {
                    v.removeEffect(MobEffects.GLOWING);
                    Fx.command(mark.oldTeam == null ? "team leave " + mark.name : "team join " + mark.oldTeam + " " + mark.name);
                }
                mark.glowing = glow;
            });
        });
    }
    private static void compass(ServerPlayer p, boolean active) {
        boolean found = Gem.isCompass(p.containerMenu.getCarried());
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (!Gem.isCompass(p.getInventory().getItem(i))) continue;
            if (!active) p.getInventory().setItem(i, ItemStack.EMPTY);
            found = true;
        }
        if (active && !found && !Data.of(p.getUUID()).marks.isEmpty()) p.getInventory().add(Gem.compass());
    }
    static void stripCompass(ServerPlayer p) { compass(p, false); }

    static void openCompass(ServerPlayer p) {
        if (!Gem.active(p)) { Fx.bar(p, "The compass sleeps without the Gem"); return; }
        StringBuilder actions = new StringBuilder();
        for (Data.Mark m : Data.of(p.getUUID()).marks.values()) {
            if (!actions.isEmpty()) actions.append(',');
            actions.append("{label:{text:\"").append(m.name).append("\",color:\"gold\"},action:{type:\"run_command\",command:\"goldgem tp ")
                    .append(m.name).append("\"}}");
        }
        if (actions.isEmpty()) return;
        Fx.command("dialog show " + p.getScoreboardName()
                + " {type:\"minecraft:multi_action\",title:{text:\"The Marked\",color:\"gold\",bold:true},actions:[" + actions + "]}");
    }
    static void teleport(ServerPlayer p, String name) {
        if (!Gem.active(p)) return;
        boolean marked = Data.of(p.getUUID()).marks.values().stream().anyMatch(m -> m.name.equalsIgnoreCase(name));
        ServerPlayer v = Fx.server.getPlayerList().getPlayerByName(name);
        if (!marked || v == null) { Fx.bar(p, "That soul is beyond reach"); return; }
        Fx.voice(p);
        fold(p.level(), p.position().add(0, 1, 0));
        if (Gem.shard(p)) { Shards.gate(p.level(), p.position().add(0, 1, 0)); Shards.gate(v.level(), v.position().add(0, 1, 0)); }
        Vec3 to = v.position();
        Fx.in(v.level(), "tp " + p.getScoreboardName() + " " + Fx.f(to.x) + " " + Fx.f(to.y) + " " + Fx.f(to.z));
        fold(v.level(), to.add(0, 1, 0));
    }
    /** Space folding shut: a doorway of rings collapsing into a star. */
    private static void fold(ServerLevel level, Vec3 c) {
        Fx.sound(level, c, "entity.enderman.teleport", 1.5f, 0.5f);
        Fx.sound(level, c, "block.beacon.power_select", 1.5f, 1.8f);
        Fx.task(age -> {
            for (int i = -2; i <= 2; i++) {
                Fx.ring(level, i % 2 == 0 ? Fx.GOLD : Fx.WHITE, c.add(0, i * 0.5 * (1 - age / 12.0), 0), UP,
                        2.4 * (1 - age / 12.0), 26, age * 0.4 * i);
            }
            if (age < 11) return true;
            Fx.star(level, c, 1.5, 30);
            return false;
        });
    }

    // ================= RANDOM MISFORTUNE =================
    private static List<ServerPlayer> nearby(ServerPlayer p) {
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer o : p.level().players()) {
            if (o != p && o.isAlive() && !o.isSpectator() && !o.isCreative() && o.distanceTo(p) <= 20) out.add(o);
        }
        return out;
    }
    private static void misfortune(ServerPlayer p, int time) {
        long next = MISFORTUNE.computeIfAbsent(p.getUUID(), k -> (long) time + 600 + RANDOM.nextInt(1200));
        if (time < next) return;
        if (nearby(p).isEmpty()) { MISFORTUNE.put(p.getUUID(), (long) time + 100); return; }
        MISFORTUNE.put(p.getUUID(), (long) time + 600 + RANDOM.nextInt(1200));
        if (Gem.shard(p)) Shards.dial(p);
        if (Gem.shard(p)) Motifs.clockwork(p);
        wheel(p);
    }
    /** A giant roulette wheel of fate spins beneath everyone's feet, slows, and breaks. */
    private static void wheel(ServerPlayer p) {
        ServerLevel level = p.level();
        List<String> pegs = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            pegs.add(Fx.block(level, p.position(), i % 2 == 0 ? "gold_block" : "quartz_block", new Vec3(0.5, 1.8, 0.5),
                    Fx.spin(0, 0, 0), false, 82));
        }
        Vec3 origin = p.position();
        Fx.sound(level, origin, "block.respawn_anchor.charge", 2, 0.6f);
        Fx.task(age -> {
            if (!Gem.active(p) || p.level() != level) return false;
            double t = age / 80.0, angle = 14 * (1 - Math.pow(1 - t, 3));
            Vec3 c = p.position().add(0, 0.15, 0);
            if (age % 2 == 0) {
                Fx.sigil(level, c, Math.min(9, age * 0.4), angle);
                Fx.ring(level, Fx.BIG_GOLD, c, UP, 20 * Math.min(1, age / 30.0), 90, angle * 0.2);
                for (int i = 0; i < 8; i++) {
                    double a = angle + i * Math.PI / 4;
                    Vec3 at = c.add(Math.cos(a) * 9, 1.5 + Math.sin(age * 0.2 + i), Math.sin(a) * 9);
                    Fx.morph(pegs.get(i), at.subtract(origin), new Vec3(0.5, 1.8, 0.5), Fx.spin(0.4, -a, 0.4), false, 2);
                    Fx.line(level, Fx.GOLD, c, at, 0.9);
                }
            }
            if (age % (2 + age / 10) == 0) Fx.sound(level, c, "block.amethyst_block.hit", 2, 0.8f + (float) t);
            if (age < 80) return true;
            strikeFate(p);
            return false;
        });
    }
    private static void strikeFate(ServerPlayer p) {
        ServerLevel level = p.level();
        List<ServerPlayer> victims = nearby(p);
        Fx.sound(level, p.position(), "block.glass.break", 3, 0.5f);
        Fx.sound(level, p.position(), "item.trident.thunder", 2, 0.7f);
        if (victims.isEmpty()) return;
        int count = Math.max(1, 8 / victims.size());
        List<Holder<MobEffect>> pool = new ArrayList<>(List.of(MobEffects.SLOWNESS, MobEffects.WEAKNESS, MobEffects.NAUSEA,
                MobEffects.BLINDNESS, MobEffects.HUNGER, MobEffects.MINING_FATIGUE, MobEffects.WITHER, MobEffects.DARKNESS));
        for (ServerPlayer v : victims) {
            Vec3 c = v.position().add(0, 1, 0);
            Fx.star(level, c, 2.2, 48);
            Fx.shatter(level, c, 14, 3, "gold_block");
            Fx.light(level, c, 12);
            if (Gem.shard(p)) Motifs.verdict(p, level, c, p.getLookAngle());
            v.hurtServer(level, radiance(level, p), 0.5f + RANDOM.nextFloat() * 9.5f);
            Collections.shuffle(pool);
            for (int i = 0; i < count; i++) v.addEffect(new MobEffectInstance(pool.get(i), 400, 0));
        }
    }

    // ================= RAYLER =================
    static void rayler(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        if (CASTING.contains(p.getUUID()) || !ready(p, data.raylerAt, 3 * 60 * 60_000L, "Rayler")) return;
        Fx.voice(p);
        data.raylerAt = System.currentTimeMillis();
        Data.save();
        CASTING.add(p.getUUID());
        ServerLevel level = p.level();
        Vec3 dir = p.getLookAngle().normalize(); // locked for the whole attack
        Vec3 origin = p.getEyePosition().add(dir.scale(2.5)).add(0, -0.3, 0);
        List<String> parts = new ArrayList<>();
        Fx.sound(level, origin, "entity.warden.sonic_charge", 4, 0.5f);
        Fx.sound(level, origin, "block.end_portal.spawn", 3, 1.4f);
        for (ServerPlayer o : level.players()) {
            if (o != p && o.distanceTo(p) < 120) o.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 100, 0, false, false));
        }
        Fx.task(age -> {
            if (!Gem.active(p) || p.level() != level) return stopBeam(p, parts);
            if (age >= 60) return false;
            double k = age / 60.0;
            Vec3 hands = origin.add(dir.scale(-0.8));
            for (int i = 0; i < 14; i++) { // two hands of light drawing the world inward
                Vec3 v = new Vec3(RANDOM.nextGaussian(), RANDOM.nextGaussian(), RANDOM.nextGaussian()).normalize().scale(9 * (1 - k) + 1);
                Vec3 s = hands.add(v);
                level.sendParticles(ParticleTypes.END_ROD, true, true, s.x, s.y, s.z, 0, -v.x, -v.y, -v.z, 0.09);
            }
            Vec3[] b = Fx.basis(dir);
            for (int side = -1; side <= 1; side += 2) {
                Fx.p(level, Fx.BIG_GOLD, hands.add(b[0].scale(side * 1.6 * (1 - k))), 5, 0.12, 0);
            }
            for (int i = 0; i < 3; i++) {
                double phase = (k * 3 + i / 3.0) % 1;
                Fx.ring(level, i == 1 ? Fx.WHITE : Fx.GOLD, hands.add(dir.scale(i)), dir, 7 * (1 - phase), 36, age * 0.2);
            }
            if (age % 10 == 0) {
                Fx.sound(level, origin, "entity.warden.heartbeat", 3, 0.5f + (float) k);
                Vec3 at = p.position().add(RANDOM.nextGaussian() * 6, 0, RANDOM.nextGaussian() * 6);
                String shard = Fx.block(level, at, "gold_block", new Vec3(0.8, 0.8, 0.8), Fx.spin(0, 0, 0), false, 50);
                Fx.later(2, () -> Fx.morph(shard, new Vec3(0, 8, 0), new Vec3(0.1, 0.1, 0.1), Fx.spin(3, 4, 2), false, 40));
                Fx.light(level, hands, 12);
            }
            if (age == 59) fire(p, level, origin, dir, parts);
            return true;
        });
    }
    private static boolean stopBeam(ServerPlayer p, List<String> parts) {
        for (String tag : parts) Fx.command("kill @e[tag=" + tag + "]");
        CASTING.remove(p.getUUID());
        return false;
    }
    private static void fire(ServerPlayer p, ServerLevel level, Vec3 origin, Vec3 dir, List<String> parts) {
        String[] blocks = { "sea_lantern", "white_stained_glass", "yellow_stained_glass" };
        double[] widths = { 2.5, 6, 11 };
        for (int i = 0; i < 3; i++) {
            parts.add(Fx.block(level, origin, blocks[i], new Vec3(widths[i], widths[i], 0.1), Fx.facing(dir, i), true, 310));
        }
        Fx.flash(level, origin);
        Fx.star(level, origin, 6, 90);
        Fx.sound(level, origin, "entity.warden.sonic_boom", 6, 0.5f);
        Fx.sound(level, origin, "entity.ender_dragon.growl", 5, 0.5f);
        Vec3[] b = Fx.basis(dir);
        Fx.task(age -> {
            if (!Gem.active(p) || p.level() != level) return stopBeam(p, parts);
            double front = Math.min(110, age * 0.5);
            if (age < 220) carve(level, origin, b, dir, front);
            if (age % 5 == 0) {
                double length = Math.min(110, (age + 5) * 0.5);
                double throb = 1 + Math.sin(age * 0.6) * 0.15;
                for (int i = 0; i < 3; i++) {
                    Fx.morph(parts.get(i), Vec3.ZERO, new Vec3(widths[i] * throb, widths[i] * throb, length),
                            Fx.facing(dir, i + age * 0.09 * (i % 2 == 0 ? 1 : -1)), true, 5);
                }
            }
            for (double d = age % 3; d < front; d += 3) { // triple helix
                for (int i = 0; i < 3; i++) {
                    Fx.p(level, i == 0 ? Fx.WHITE : Fx.BIG_GOLD, Fx.orbit(origin.add(dir.scale(d)), dir, 8, d * 0.25 - age * 0.3 + i * 2.094), 1, 0, 0);
                }
            }
            if (front > 1) { // shockwave halos racing down the beam
                for (int i = 0; i < 3; i++) {
                    double d = (age * 2.5 + i * front / 3) % front;
                    double r = Math.min(40, 3 + d);
                    Fx.ring(level, i == 1 ? Fx.WHITE : Fx.BIG_GOLD, origin.add(dir.scale(d)), dir, r, 70, age * 0.05);
                }
                Fx.star(level, origin.add(dir.scale(front)), age % 10 == 0 ? 8 : 2, 24);
            }
            if (age % 8 == 0) {
                Fx.sound(level, origin, "entity.warden.sonic_boom", 3, 0.6f);
                Fx.sound(level, origin.add(dir.scale(front)), "entity.generic.explode", 5, 0.6f);
                for (int d = 0; d < front; d += 12) Fx.light(level, origin.add(dir.scale(d)), 10);
            }
            AABB area = new AABB(origin, origin.add(dir.scale(front))).inflate(40);
            for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, x -> x != p && x.isAlive())) {
                Vec3 rel = e.getBoundingBox().getCenter().subtract(origin);
                double d = rel.dot(dir);
                if (d < 0 || d > front || rel.subtract(dir.scale(d)).length() > Math.min(40, 3 + d)) continue;
                e.hurtServer(level, radiance(level, p), 6); // 3 hearts every tick
            }
            if (age < 300) return true;
            Fx.sound(level, origin, "block.beacon.deactivate", 4, 0.5f);
            return stopBeam(p, parts);
        });
    }
    private static boolean breakable(BlockState s) {
        return !s.isAir() && !s.is(Blocks.BEDROCK) && !s.is(Blocks.BARRIER) && !s.is(Blocks.NETHER_PORTAL)
                && !s.is(Blocks.END_PORTAL) && !s.is(Blocks.END_PORTAL_FRAME) && !s.is(Blocks.END_GATEWAY)
                && !s.is(Blocks.LIGHT);
    }
    private static void destroy(ServerLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos) || !level.isLoaded(pos) || !breakable(level.getBlockState(pos))) return;
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16 | 32); // no drops, no update cascade
    }
    /** One half-block slice of the beam per tick keeps the server alive. */
    private static void carve(ServerLevel level, Vec3 origin, Vec3[] b, Vec3 dir, double d) {
        if (d < 3) return;
        double r = Math.min(40, 3 + d);
        Vec3 c = origin.add(dir.scale(d));
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (double u = -r; u <= r; u += 0.7) {
            for (double v = -r; v <= r; v += 0.7) {
                if (u * u + v * v > r * r) continue;
                pos.set(c.x + b[0].x * u + b[1].x * v, c.y + b[0].y * u + b[1].y * v, c.z + b[0].z * u + b[1].z * v);
                destroy(level, pos);
            }
        }
    }

    // ================= GILDED BLITZ =================
    /** Returns true if this click was consumed by the Blitz. */
    static boolean blitz(ServerPlayer p, LivingEntity target) {
        if (!Gem.active(p) || !p.getMainHandItem().is(Items.GOLDEN_APPLE) || !p.hasLineOfSight(target)) return false;
        Data.Holder data = Data.of(p.getUUID());
        if (CASTING.contains(p.getUUID()) || !ready(p, data.blitzAt, 5 * 60_000L, "Gilded Blitz")) return false;
        Fx.voice(p);
        data.blitzAt = System.currentTimeMillis();
        Data.save();
        CASTING.add(p.getUUID());
        ServerLevel level = p.level();
        Vec3 flat = target.position().subtract(p.position()).multiply(1, 0, 1);
        Vec3 side = (flat.lengthSqr() < 0.1 ? new Vec3(1, 0, 0) : flat.normalize()).cross(UP);
        Fx.task(age -> {
            if (!Gem.active(p) || !target.isAlive() || p.level() != level || target.level() != level) {
                CASTING.remove(p.getUUID());
                return false;
            }
            p.resetFallDistance();
            if (age % 12 != 0) return true;
            int hit = age / 12;
            Vec3 from = p.position();
            Vec3 t = target.position();
            Vec3 to = t.add(side.scale(hit == 0 ? 2.2 : hit == 1 ? -2.2 : 0)).add(0, hit == 2 ? 2.5 : 0.2, 0);
            statue(level, from);
            if (Gem.shard(p)) Motifs.echo(p, level, from);
            Fx.in(level, "tp " + p.getScoreboardName() + " " + Fx.f(to.x) + " " + Fx.f(to.y) + " " + Fx.f(to.z)
                    + " facing " + Fx.f(t.x) + " " + Fx.f(t.y + 1) + " " + Fx.f(t.z));
            Vec3 c = t.add(0, 1, 0);
            Fx.line(level, Fx.BIG_GOLD, from.add(0, 1, 0), to.add(0, 1, 0), 0.3);
            Fx.line(level, Fx.WHITE, from.add(0, 1.3, 0), to.add(0, 1.3, 0), 0.2);
            Fx.star(level, c, 2 + hit, 40 + hit * 20);
            if (Gem.shard(p)) Shards.slash(level, c, to.subtract(from), hit);
            if (Gem.shard(p)) Motifs.cut(p, level, c, to.subtract(from), hit);
            Fx.ring(level, Fx.WHITE, c, to.subtract(from).normalize(), 2.5, 56, 0);
            Fx.light(level, c, 14);
            Fx.sound(level, c, "item.trident.thunder", 2, 1.2f + hit * 0.3f);
            Fx.sound(level, c, "block.anvil.land", 1, 0.6f);
            if (hit == 2) wear(target, 0.34f); // before the damage, so a fatal blow drops worn armour
            target.hurtServer(level, radiance(level, p), hit == 2 ? 24 : 6); // 36 in total
            if (hit < 2) {
                push(level, target, new Vec3(0, 0.95, 0));
                return true;
            }
            push(level, target, new Vec3(0, -1.5, 0));
            if (Gem.shard(p)) {
                Shards.heavenfall(level, t);
                Motifs.execution(p, level, t);
                Gild.dome(p, level, t, 9, 14, 3, 38);
                Gild.scrolls(p, level, t, 7, 6, 2.4, 40);
            }
            judgement(level, c);
            p.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 100, 0, false, false));
            CASTING.remove(p.getUUID());
            return false;
        });
        return true;
    }
    /** A golden afterimage left standing where the bearer was. */
    private static void statue(ServerLevel level, Vec3 at) {
        double[][] body = { { 0, 0.35, 0.45, 0.7, 0.25 }, { 0, 1.05, 0.6, 0.7, 0.3 }, { 0, 1.65, 0.45, 0.45, 0.45 } };
        for (double[] part : body) {
            Vec3 pos = at.add(0, part[1], 0);
            String tag = Fx.block(level, pos, "gold_block", new Vec3(part[2], part[3], part[4]), Fx.spin(0, 0, 0), false, 30);
            Fx.later(14, () -> Fx.morph(tag, new Vec3(RANDOM.nextGaussian(), 1.5, RANDOM.nextGaussian()),
                    new Vec3(0.02, 0.02, 0.02), Fx.spin(3, 3, 3), false, 14));
        }
    }
    /** The sky implodes, then a shallow round crater. */
    private static void judgement(ServerLevel level, Vec3 c) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockPos ground = BlockPos.containing(c);
        for (int i = 0; i < 12 && level.getBlockState(ground).isAir(); i++) ground = ground.below();
        Vec3 g = Vec3.atCenterOf(ground);
        for (int x = -7; x <= 7; x++) for (int y = -4; y <= 4; y++) for (int z = -7; z <= 7; z++) {
            if (x * x / 49.0 + y * y / 16.0 + z * z / 49.0 > 1) continue;
            pos.set(ground.getX() + x, ground.getY() + y, ground.getZ() + z);
            destroy(level, pos);
        }
        Fx.shatter(level, g, 40, 8, "gold_block");
        Fx.flash(level, g);
        Fx.sound(level, g, "entity.generic.explode", 4, 0.6f);
        Fx.sound(level, g, "block.bell.resonate", 4, 0.5f);
        Fx.line(level, Fx.BIG_GOLD, g, g.add(0, 40, 0), 0.5);
        Fx.task(age -> {
            Fx.ring(level, Fx.BIG_GOLD, g.add(0, 0.5, 0), UP, 1 + age * 1.1, 80, 0);
            Fx.ring(level, Fx.WHITE, g.add(0, 1.5, 0), UP, 1 + age * 0.8, 60, age);
            return age < 14;
        });
    }

    // ================= JACOB'S LADDER =================
    private static void ladder(ServerPlayer p) {
        ServerLevel level = p.level();
        Vec3 eye = p.getEyePosition(), end = eye.add(p.getLookAngle().scale(50));
        ServerPlayer found = null;
        for (ServerPlayer o : level.players()) {
            if (o != p && o.isAlive() && !o.isSpectator() && p.hasLineOfSight(o)
                    && o.getBoundingBox().inflate(0.4).clip(eye, end).isPresent()
                    && (found == null || o.distanceTo(p) < found.distanceTo(p))) found = o;
        }
        Data.Holder data = Data.of(p.getUUID());
        if (found == null || !ready(p, data.ladderAt, 5 * 60_000L, "Jacob's Ladder")) return;
        data.ladderAt = System.currentTimeMillis();
        Data.save();
        ServerPlayer target = found;
        Vec3 base = target.position();
        if (Gem.shard(p)) Shards.cathedral(p, level, base);
        if (Gem.shard(p)) Motifs.nave(p, level, base);
        if (Gem.shard(p)) Gild.dome(p, level, base, 12, 16, 4, 125);
        if (Gem.shard(p)) Gild.scrolls(p, level, base, 9, 6, 3, 122);
        target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 120, 1));
        Vec3 thin = new Vec3(5, 0.01, 5), tall = new Vec3(5, 80, 5);
        String outer = Fx.block(level, base, "white_stained_glass", thin, Fx.spin(0, 0, 0), false, 130);
        String inner = Fx.block(level, base, "yellow_stained_glass", new Vec3(2.5, 0.01, 2.5), Fx.spin(0, 0.78, 0), false, 130);
        List<String> rungs = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            rungs.add(Fx.block(level, base, i % 2 == 0 ? "gold_block" : "quartz_block", new Vec3(4, 0.15, 0.4),
                    Fx.spin(0, i * 0.35, 0), false, 130));
        }
        Fx.later(2, () -> {
            Fx.morph(outer, new Vec3(0, 40, 0), tall, Fx.spin(0, 0, 0), false, 20);
            Fx.morph(inner, new Vec3(0, 40, 0), new Vec3(2.5, 80, 2.5), Fx.spin(0, 0.78, 0), false, 14);
        });
        Fx.sound(level, base, "block.end_portal.spawn", 4, 1.6f);
        Fx.sound(level, base, "block.beacon.activate", 4, 0.5f);
        Fx.task(age -> {
            if (!Gem.active(p) || p.level() != level) {
                for (String tag : rungs) Fx.command("kill @e[tag=" + tag + "]");
                Fx.command("kill @e[tag=" + outer + "]");
                Fx.command("kill @e[tag=" + inner + "]");
                target.removeEffect(MobEffects.LEVITATION);
                return false;
            }
            if (age % 4 == 0) { // the ladder climbs forever
                for (int i = 0; i < rungs.size(); i++) {
                    double h = (i * 1.6 + age * 0.3) % 32;
                    Fx.morph(rungs.get(i), new Vec3(0, h, 0), new Vec3(4, 0.15, 0.4), Fx.spin(0, i * 0.35 + age * 0.04, 0), false, 4);
                }
                for (int i = 0; i < 3; i++) {
                    Fx.ring(level, Fx.BIG_GOLD, base.add(0, 30 - (age * 0.5 + i * 10) % 30, 0), UP, 5 + i, 60, age * 0.1);
                }
                Fx.ring(level, Fx.WHITE, base.add(0, 0.3, 0), UP, (age * 2.0) % 50, 140, 0);
                Fx.sigil(level, base.add(0, 0.2, 0), 7, -age * 0.05);
            }
            if (age % 10 == 0) {
                Fx.sound(level, base, "block.amethyst_block.resonate", 4, 0.5f + age / 80f);
                Fx.light(level, target.position().add(0, 2, 0), 10);
            }
            if (age < 120) return true;
            drain(p, level, base);
            return false;
        });
    }
    private static void drain(ServerPlayer p, ServerLevel level, Vec3 base) {
        Fx.sound(level, base, "block.glass.break", 4, 0.5f);
        Fx.sound(level, base, "entity.warden.sonic_boom", 4, 1.6f);
        Fx.shatter(level, base.add(0, 8, 0), 40, 10, "white_stained_glass");
        for (ServerPlayer o : level.players()) {
            if (o == p || o.position().distanceTo(base) > 50) continue;
            wear(o, 0.5f);
            Fx.line(level, Fx.FADE, o.position().add(0, 1, 0), base.add(0, 20, 0), 0.6); // light siphoned away
            Fx.star(level, o.position().add(0, 1, 0), 1.2, 28);
        }
    }

    /** Removes a fraction of each worn piece's maximum durability. */
    private static void wear(LivingEntity e, float fraction) {
        for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
            ItemStack armor = e.getItemBySlot(slot);
            if (armor.isEmpty() || !armor.isDamageableItem()) continue;
            int damage = armor.getDamageValue() + (int) (armor.getMaxDamage() * fraction);
            if (damage >= armor.getMaxDamage()) armor.shrink(1);
            else armor.setDamageValue(damage);
        }
    }

    static void reset(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        data.raylerAt = data.blitzAt = data.ladderAt = 0;
        data.saves = 0;
        data.totalityAt = 0;
        for (Data.Mark m : data.marks.values()) m.markedAt = -MARK_COOLDOWN;
        Data.save();
    }
}
