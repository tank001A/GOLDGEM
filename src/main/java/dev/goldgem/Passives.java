package dev.goldgem;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

public final class Passives {
    private static final Identifier HEARTS = Identifier.fromNamespaceAndPath("goldgem", "hearts");
    private static final Random RANDOM = new Random();

    private static final class Frozen { Projectile entity; Vec3 pos; Geo.Model ward; }
    private static final class Aura {
        final Map<UUID, Frozen> frozen = new LinkedHashMap<>();
        int apples;
        int overflow = -1;
        Shards.Regalia regalia;
        boolean shard;
    }
    private static final Map<UUID, Aura> AURAS = new HashMap<>();

    static boolean isAwake(UUID id) { return AURAS.containsKey(id); }

    static void tick(ServerPlayer p, int time) {
        Fx.voice(p);
        boolean active = Gem.active(p);
        Aura aura = AURAS.get(p.getUUID());
        if (!active) {
            if (aura != null) sleep(p, aura);
            unfly(p);
            showName(p);
            hearts(p, 0);
            return;
        }
        if (aura == null) {
            aura = new Aura();
            aura.apples = apples(p); // apples already held are left alone
            AURAS.put(p.getUUID(), aura);
            awaken(p);
        }
        aura.shard = Gem.shard(p);
        hearts(p, Data.of(p.getUUID()).hearts);
        blessing(p, time);
        midas(p, aura);
        infinity(p, aura, time);
        if (Gem.shard(p)) {
            hideName(p);
            if (aura.regalia != null && aura.regalia.lost(p)) shed(aura);
            if (aura.regalia == null) aura.regalia = Shards.regalia(p);
            aura.regalia.update(p, time);
        } else {
            shed(aura);
            showName(p);
            orrery(p, time);
        }
    }

    private static void shed(Aura aura) {
        if (aura.regalia != null) aura.regalia.kill();
        aura.regalia = null;
    }
    private static void hideName(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        if (data.nameHidden) return;
        data.nameHidden = true;
        data.nameTeam = p.getTeam() == null ? null : p.getTeam().getName();
        Data.save();
        Fx.command("team join gg_shard " + p.getScoreboardName());
    }
    private static void showName(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        if (!data.nameHidden) return;
        data.nameHidden = false;
        boolean restore = data.nameTeam != null && !data.nameTeam.startsWith("gg_");
        Fx.command(restore ? "team join " + data.nameTeam + " " + p.getScoreboardName() : "team leave " + p.getScoreboardName());
        Data.save();
    }
    private static void unward(Frozen fr) {
        if (fr.ward != null) fr.ward.kill();
    }

    /** Called when the Gem leaves the offhand. Everything is stripped. */
    static void sleep(ServerPlayer p, Aura aura) {
        ServerLevel level = p.level();
        Fx.quiet = aura.shard;
        AURAS.remove(p.getUUID());
        for (Frozen fr : aura.frozen.values()) { release(fr.entity); unward(fr); }
        aura.frozen.clear();
        shed(aura);
        Storm.cancel(p.getUUID());
        Fx.clearScreens(p);
        unbless(p, MobEffects.STRENGTH);
        unbless(p, MobEffects.SPEED);
        Vec3 c = p.position().add(0, 1, 0);
        Fx.shatter(level, c, 10, 1.6, "gold_block");
        Fx.sound(level, c, "block.beacon.deactivate", 1, 1.3f);
    }
    static void forget(ServerPlayer p) {
        Aura aura = AURAS.get(p.getUUID());
        restore(p);
        if (aura != null) sleep(p, aura);
        unfly(p);
        showName(p);
    }

    // ---------- awakening cinematic ----------
    private static void awaken(ServerPlayer p) {
        ServerLevel level = p.level();
        Vec3 base = p.position();
        if (Gem.shard(p)) { // the Shard has its own awakening
            Storm.unleash(p.getUUID(), level, base, 1, 130);
            return;
        }
        Fx.sound(level, base, "block.beacon.activate", 2, 0.6f);
        Fx.sound(level, base, "block.bell.resonate", 2, 0.5f);
        Fx.sound(level, base, "entity.warden.heartbeat", 2, 0.6f);
        List<String> shards = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            Vec3 at = base.add(Math.cos(a) * 3.5, 0, Math.sin(a) * 3.5);
            shards.add(Fx.block(level, at, i % 2 == 0 ? "gold_block" : "quartz_block",
                    new Vec3(0.18, 0.05, 0.18), Fx.spin(0, a, 0), false, 60));
        }
        Fx.later(2, () -> {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                Fx.morph(shards.get(i), new Vec3(0, 3.5, 0), new Vec3(0.3, 2.4, 0.3), Fx.spin(0.3, a, 0.4), false, 24);
            }
        });
        Fx.later(30, () -> {
            for (int i = 0; i < 12; i++) {
                double a = i * Math.PI / 6;
                Vec3 in = new Vec3(-Math.cos(a) * 3.5, 1.2, -Math.sin(a) * 3.5);
                Fx.morph(shards.get(i), in, new Vec3(0.02, 0.02, 0.02), Fx.spin(3, a, 3), false, 14);
            }
        });
        Fx.task(age -> {
            if (!Gem.active(p)) return false;
            Vec3 c = p.position();
            if (age < 40) {
                Fx.sigil(level, c.add(0, 0.1, 0), 0.5 + age * 0.11, age * 0.09);
                for (int k = 0; k < 3; k++) {
                    Fx.p(level, Fx.FADE, Fx.orbit(c.add(0, age * 0.12, 0), new Vec3(0, 1, 0), 2.6 - age * 0.05,
                            age * 0.4 + k * 2.1), 3, 0.05, 0);
                }
                return true;
            }
            Fx.star(level, c.add(0, 1.2, 0), 3, 60);

            Fx.line(level, Fx.BIG_GOLD, c, c.add(0, 30, 0), 0.6);
            Fx.light(level, c.add(0, 1, 0), 40);
            Fx.sound(level, c, "item.trident.thunder", 1.5f, 1.6f);
            return false;
        });
    }

    /** Idle identity: a three-ring golden astrolabe turning around the bearer. */
    private static void orrery(ServerPlayer p, int time) {
        if (time % 3 != 0) return;
        ServerLevel level = p.level();
        Vec3 c = p.position().add(0, 1.0, 0);
        double t = time * 0.045;
        for (int ring = 0; ring < 3; ring++) {
            double a = t * (ring + 1) * 0.5 + ring * 2.1;
            Vec3 normal = new Vec3(Math.sin(a), 0.55, Math.cos(a)).normalize();
            double radius = 1.25 + ring * 0.22;
            Fx.ring(level, ring == 1 ? Fx.WHITE : Fx.GOLD, c, normal, radius, 7, t * (ring % 2 == 0 ? 3 : -3));
            Fx.p(level, ParticleTypes.END_ROD, Fx.orbit(c, normal, radius, t * 5 + ring), 1, 0, 0);
        }
        Vec3 crown = p.position().add(0, p.getBbHeight() + 0.55, 0);
        Fx.ring(level, Fx.GOLD, crown, new Vec3(0, 1, 0), 0.38, 9, t);
        for (int i = 0; i < 5; i++) {
            Fx.p(level, Fx.WHITE, Fx.orbit(crown.add(0, 0.18, 0), new Vec3(0, 1, 0), 0.38, t + i * 1.2566), 1, 0, 0);
        }
    }

    // ---------- Blessing of Light ----------
    private static void blessing(ServerPlayer p, int time) {
        bless(p, MobEffects.STRENGTH, 1);
        bless(p, MobEffects.SPEED, 0);
        if (p.isCreative()) return;
        if (hasElytra(p)) { unfly(p); return; }
        Data.Holder data = Data.of(p.getUUID());
        if (!p.getAbilities().mayfly) {
            p.getAbilities().mayfly = true;
            p.onUpdateAbilities();
            data.flight = true;
            Data.save();
        }
        if (data.flight && p.getAbilities().flying && time % 2 == 0) { // wings of light
            Vec3 look = Vec3.directionFromRotation(0, p.getYRot());
            Vec3 side = new Vec3(-look.z, 0, look.x);
            Vec3 back = p.position().add(0, 1.3, 0).subtract(look.scale(0.4));
            double flap = Math.sin(time * 0.25) * 0.35;
            for (int s = -1; s <= 1; s += 2) {
                for (int i = 1; i <= 9; i++) {
                    Vec3 bone = back.add(side.scale(s * i * 0.24)).add(0, Math.sin(i / 9.0 * Math.PI) * 0.7 + flap * i / 9, 0);
                    Fx.p(p.level(), Fx.GOLD, bone, 1, 0, 0);
                    if (i % 2 == 1) Fx.line(p.level(), Fx.WHITE, bone, bone.add(0, -0.3 - i * 0.09, 0), 0.2);
                }
            }
        }
    }
    private static void bless(ServerPlayer p, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance now = p.getEffect(effect);
        if (now == null || now.getAmplifier() < amplifier || (now.getAmplifier() == amplifier && now.getDuration() < 220)) {
            p.addEffect(new MobEffectInstance(effect, 300, amplifier, true, false, true));
        }
    }
    private static void unbless(ServerPlayer p, Holder<MobEffect> effect) {
        MobEffectInstance now = p.getEffect(effect);
        if (now != null && now.isAmbient() && now.getDuration() <= 300) p.removeEffect(effect);
    }
    private static boolean hasElytra(ServerPlayer p) {
        if (p.containerMenu.getCarried().is(Items.ELYTRA)) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(Items.ELYTRA)) return true;
        }
        return false;
    }
    private static void unfly(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        if (!data.flight) return;
        data.flight = false;
        Data.save();
        if (p.isCreative() || p.isSpectator()) return;
        p.getAbilities().mayfly = false;
        p.getAbilities().flying = false;
        p.onUpdateAbilities();
    }

    // ---------- Saviour Syndrome ----------
    private static final Set<UUID> PHASING = new HashSet<>();

    /** Untouchable while phased out, and never hurt by falling. */
    static boolean shielded(LivingEntity victim, DamageSource source) {
        return victim instanceof ServerPlayer p && (PHASING.contains(p.getUUID())
                || (Gem.active(p) && source.is(DamageTypeTags.IS_FALL)));
    }
    /** Called on fatal damage. Returns true if the Gem refuses to let go. */
    static boolean saviour(ServerPlayer p, DamageSource source) {
        if (!isGemHeld(p) || source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return false;
        Data.Holder data = Data.of(p.getUUID());
        if (data.saves >= 5) return false;
        Fx.voice(p);
        data.saves++;
        Data.save();
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.removeEffect(MobEffects.WITHER);
        p.removeEffect(MobEffects.POISON);
        PHASING.add(p.getUUID());
        if (Gem.isShard(p.getOffhandItem())) {
            Shards.reliquary(p.level(), p.position().add(0, 1, 0));
            Motifs.coffin(p, p.level(), p.position());
        }
        Aura worn = AURAS.get(p.getUUID());
        if (worn != null) shed(worn);
        phase(p);
        vanish(p, data);
        Fx.bar(p, "The Gem refuses your death. " + (5 - data.saves) + " left.");
        return true;
    }
    static boolean isPhasing(ServerPlayer p) { return PHASING.contains(p.getUUID()); }

    /** Lift a player out of reality without any Gold Gem visuals. restore() brings them back. */
    static void phaseOut(ServerPlayer p) {
        PHASING.add(p.getUUID());
        Aura worn = AURAS.get(p.getUUID());
        if (worn != null) shed(worn);
        vanish(p, Data.of(p.getUUID()));
    }

    /** Spectator mode removes the whole body, armour and items from everyone else's world. */
    private static void vanish(ServerPlayer p, Data.Holder data) {
        data.phaseMode = p.gameMode.getGameModeForPlayer().name();
        data.phaseFlying = p.getAbilities().flying;
        data.phaseX = p.getX();
        data.phaseY = p.getY();
        data.phaseZ = p.getZ();
        Data.save(); // so a crash or logout can never leave someone stuck outside reality
        p.setGameMode(GameType.SPECTATOR);
    }
    /** Puts a phased player back exactly where they were. Safe to call at any time. */
    static void restore(ServerPlayer p) {
        PHASING.remove(p.getUUID());
        Data.Holder data = Data.of(p.getUUID());
        if (data.phaseMode == null) return;
        p.teleportTo(data.phaseX, data.phaseY, data.phaseZ);
        p.setGameMode(GameType.valueOf(data.phaseMode));
        p.resetFallDistance();
        if (data.phaseFlying && (data.flight || p.isCreative())) {
            p.getAbilities().mayfly = true;
            p.getAbilities().flying = true;
            p.onUpdateAbilities();
        }
        data.phaseMode = null;
        Data.save();
    }
    private static boolean isGemHeld(ServerPlayer p) { return !p.isSpectator() && Gem.isGem(p.getOffhandItem()); }

    /** Burst into light, hang outside reality, then knit back together. */
    private static void phase(ServerPlayer p) {
        ServerLevel level = p.level();
        Vec3 start = p.position().add(0, 1, 0);
        Fx.flash(level, start);
        Fx.star(level, start, 4, 80);
        Fx.shatter(level, start, 30, 5, "gold_block");
        Fx.shatter(level, start, 20, 3.5, "quartz_block");
        Fx.p(level, ParticleTypes.END_ROD, start, 120, 0.3, 0.35);
        Fx.sound(level, start, "block.glass.break", 3, 0.5f);
        Fx.sound(level, start, "item.totem.use", 2, 1.4f);
        Fx.sound(level, start, "block.beacon.deactivate", 2, 1.8f);
        Vec3 feet = p.position();
        // the tear in reality left behind
        String rift = Fx.block(level, start, "white_stained_glass", new Vec3(0.9, 3.6, 0.05), Fx.spin(0, 0, 0.25), false, 40);
        Fx.later(20, () -> Fx.morph(rift, Vec3.ZERO, new Vec3(0.02, 6, 0.02), Fx.spin(0, 3.14, 0.25), false, 19));
        Fx.task(age -> {
            if (p.isRemoved() || p.level() != level) { restore(p); return false; }
            Vec3 c = feet.add(0, 1, 0);
            if (age < 40) {
                if (p.position().distanceToSqr(feet) > 0.25) p.teleportTo(feet.x, feet.y, feet.z); // no wandering
                double r = 4 * (1 - age / 40.0);
                for (int k = 0; k < 3; k++) {
                    Fx.ring(level, k == 1 ? Fx.WHITE : Fx.GOLD, c, new Vec3(Math.sin(k * 2.1), 0.6, Math.cos(k * 2.1)).normalize(),
                            r + 0.3, 14, age * 0.3);
                }
                if (age == 20) {
                    for (int i = 0; i < 24; i++) { // fragments flying home
                        double a = i * Math.PI / 12, h = (i % 5) - 2;
                        Vec3 out = new Vec3(Math.cos(a) * 4, h, Math.sin(a) * 4);
                        String shard = Fx.block(level, c.add(out), i % 2 == 0 ? "gold_block" : "quartz_block",
                                new Vec3(0.35, 0.7, 0.12), Fx.spin(a, h, 0), false, 22);
                        Fx.later(2, () -> Fx.morph(shard, out.scale(-1), new Vec3(0.05, 0.05, 0.05), Fx.spin(a + 3, h, 3), false, 18));
                    }
                    Fx.sound(level, c, "block.respawn_anchor.charge", 2, 1.6f);
                }
                return true;
            }
            restore(p);
            Fx.star(level, c, 3, 60);
            Fx.line(level, Fx.BIG_GOLD, feet, feet.add(0, 25, 0), 0.5);
            Fx.ring(level, Fx.WHITE, feet.add(0, 0.2, 0), new Vec3(0, 1, 0), 4, 90, 0);
            Fx.light(level, c, 30);
            Fx.sound(level, c, "block.bell.resonate", 3, 1.2f);
            return false;
        });
    }

    // ---------- Midas Touch ----------
    private static int apples(ServerPlayer p) {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (s.is(Items.APPLE)) n += s.getCount();
        }
        for (int i = 1; i <= 4; i++) {
            ItemStack s = p.inventoryMenu.getSlot(i).getItem();
            if (s.is(Items.APPLE)) n += s.getCount();
        }
        return n;
    }
    private static void midas(ServerPlayer p, Aura aura) {
        if (p.containerMenu.getCarried().is(Items.APPLE)) return; // wait until it is put down
        int now = apples(p);
        int gained = now - aura.apples;
        aura.apples = now;
        if (gained <= 0) return;
        int gold = 0, divine = 0, left = gained;
        for (int i = 35; i >= 0 && left > 0; i--) {
            ItemStack s = p.getInventory().getItem(i);
            if (!s.is(Items.APPLE)) continue;
            int take = Math.min(left, s.getCount());
            s.shrink(take);
            left -= take;
            for (int k = 0; k < take; k++) if (RANDOM.nextDouble() < 0.03) divine++; else gold++;
        }
        aura.apples = apples(p);
        if (gold + divine == 0) return;
        give(p, new ItemStack(Items.GOLDEN_APPLE), gold);
        give(p, new ItemStack(Items.ENCHANTED_GOLDEN_APPLE), divine);
        ServerLevel level = p.level();
        if (Gem.shard(p)) Shards.crown(level, p.position().add(0, 2.2, 0));
        if (Gem.shard(p)) Motifs.coin(p, level);
        Vec3 c = p.position().add(0, 1.1, 0);
        for (int i = 0; i < 30; i++) {
            Fx.p(level, Fx.GOLD, Fx.orbit(c.add(0, i * 0.03 - 0.4, 0), new Vec3(0, 1, 0), 0.7, i * 0.6), 1, 0, 0);
        }
        Fx.sound(level, c, "block.amethyst_block.chime", 1.5f, 1.5f);
        if (divine > 0) {
            Fx.star(level, c.add(0, 1.2, 0), 1.6, 36);
            Fx.sound(level, c, "item.totem.use", 0.7f, 1.6f);
        }
    }
    private static void give(ServerPlayer p, ItemStack template, int count) {
        while (count > 0) {
            ItemStack s = template.copy();
            s.setCount(Math.min(count, s.getMaxStackSize()));
            count -= s.getCount();
            if (!p.getInventory().add(s) && !s.isEmpty()) drop(p, s);
        }
    }
    private static void drop(ServerPlayer p, ItemStack s) {
        ItemEntity item = new ItemEntity(p.level(), p.getX(), p.getY() + 1, p.getZ(), s);
        item.setPickUpDelay(40);
        p.level().addFreshEntity(item);
    }

    // ---------- Prophecy (Infinity) ----------
    private static void infinity(ServerPlayer p, Aura aura, int time) {
        ServerLevel level = p.level();
        Vec3 heart = p.position().add(0, 1, 0);
        for (Projectile e : level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(14))) {
            if (aura.frozen.containsKey(e.getUUID()) || e.getOwner() == p) continue;
            if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("fishing_bobber")) continue;
            Vec3 v = e.getDeltaMovement();
            if (v.lengthSqr() < 0.01) continue; // already stuck in the ground
            Vec3 pos = e.position();
            // closest point of the next two ticks of travel to the holder
            double k = Math.max(0, Math.min(2, heart.subtract(pos).dot(v) / v.lengthSqr()));
            if (pos.add(v.scale(k)).distanceTo(heart) > 3.2) continue;
            Vec3 out = pos.subtract(heart);
            if (out.length() < 2.6) pos = heart.add(out.normalize().scale(2.6));
            Frozen fr = new Frozen();
            fr.entity = e;
            fr.pos = pos;
            aura.frozen.put(e.getUUID(), fr);
            if (Gem.shard(p)) fr.ward = Shards.ward(level, pos, pos.subtract(heart));
            e.setNoGravity(true);
            e.setGlowingTag(true);
            Fx.ring(level, Fx.WHITE, pos, v.normalize(), 0.7, 20, 0);
            Fx.ring(level, Fx.GOLD, pos, v.normalize(), 1.2, 28, 0);
            Fx.sound(level, pos, "block.amethyst_block.resonate", 1.5f, 1.9f);
        }
        Iterator<Frozen> it = aura.frozen.values().iterator();
        while (it.hasNext()) {
            Frozen fr = it.next();
            if (fr.entity.isRemoved() || fr.entity.level() != level) { release(fr.entity); unward(fr); it.remove(); continue; }
            fr.entity.setDeltaMovement(Vec3.ZERO);
            fr.entity.teleportTo(fr.pos.x, fr.pos.y, fr.pos.z);
            ClientboundSetEntityMotionPacket still = new ClientboundSetEntityMotionPacket(fr.entity);
            for (ServerPlayer viewer : level.players()) viewer.connection.send(still);
            if (time % 5 == 0) Fx.ring(level, Fx.GOLD, fr.pos, fr.pos.subtract(heart).normalize(), 0.4, 6, time * 0.2);
        }
        if (aura.frozen.size() > 20 && aura.overflow < 0) {
            aura.overflow = 40;
            Fx.sound(level, heart, "block.respawn_anchor.charge", 2, 1.4f);
        }
        if (aura.overflow > 0) {
            aura.overflow--;
            for (Frozen fr : aura.frozen.values()) Fx.p(level, Fx.FADE, fr.pos, 3, 0.15, 0);
        } else if (aura.overflow == 0) {
            aura.overflow = -1;
            for (Frozen fr : aura.frozen.values()) {
                Fx.star(level, fr.pos, 0.7, 14);
                if (Gem.shard(p)) Motifs.implode(p, level, fr.pos);
                fr.entity.discard();
                unward(fr);
            }
            aura.frozen.clear();
            Fx.sound(level, heart, "entity.firework_rocket.twinkle", 2, 1.2f);
        }
    }
    private static void release(Projectile e) {
        if (e.isRemoved()) return;
        e.setNoGravity(false);
        e.setGlowingTag(false);
        String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        if (type.contains("wind_charge") || type.contains("fireball")) e.discard(); // these never fall
        else e.setDeltaMovement(0, -0.1, 0);
    }
    /** Backstop for point-blank shots. */
    static boolean blocksProjectile(LivingEntity victim, DamageSource source) {
        return victim instanceof ServerPlayer p && Gem.active(p)
                && source.getDirectEntity() instanceof Projectile pr && pr.getOwner() != p;
    }

    // ---------- Hearts ----------
    private static void hearts(ServerPlayer p, int hearts) {
        AttributeInstance max = p.getAttribute(Attributes.MAX_HEALTH);
        if (max == null) return;
        AttributeModifier old = max.getModifier(HEARTS);
        double want = hearts * 2.0;
        if (old == null ? want == 0 : old.amount() == want) return;
        max.removeModifier(HEARTS);
        if (want > 0) max.addTransientModifier(new AttributeModifier(HEARTS, want, AttributeModifier.Operation.ADD_VALUE));
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    static void onDeath(LivingEntity dead, DamageSource source) {
        if (!(dead instanceof ServerPlayer victim)) return;
        Data.Holder mine = Data.of(victim.getUUID());
        mine.hearts = 0; // hearts and streak never survive death
        mine.streak = 0;
        mine.saves = 0; // Saviour Syndrome refills after a true death
        mine.swatterSaves = 0;
        Data.save();
        if (!(source.getEntity() instanceof ServerPlayer killer) || killer == victim || !Gem.active(killer)) return;
        Fx.voice(killer);
        Data.Holder data = Data.of(killer.getUUID());
        data.streak++;
        ServerLevel level = killer.level();
        Vec3 from = victim.position().add(0, 1, 0);
        if (data.streak >= 3) {
            gluttony(killer, data);
        } else if (data.hearts < 10) {
            data.hearts++;
            soulComet(killer, level, from);
        }
        Data.save();
    }
    private static void soulComet(ServerPlayer killer, ServerLevel level, Vec3 from) {
        Fx.star(level, from, 2.2, 40);
        Fx.sound(level, from, "block.bell.use", 2, 0.5f);
        String core = Fx.block(level, from, "gold_block", new Vec3(0.45, 0.45, 0.45), Fx.spin(0.8, 0.8, 0), false, 42);
        Geo.Model soul = Gem.shard(killer) ? Shards.soul(level, from) : null;
        if (soul != null) soul.life(44);
        Fx.task(age -> {
            if (!Gem.active(killer)) return false;
            Vec3 to = killer.position().add(0, 1.2, 0);
            double t = age / 40.0;
            Vec3 at = from.lerp(to, t * t).add(0, Math.sin(t * Math.PI) * 6, 0);
            Fx.morph(core, at.subtract(from), new Vec3(0.45, 0.45, 0.45), Fx.spin(age * 0.4, age * 0.5, 0), false, 2);
            if (soul != null && age % 2 == 0) soul.pose(at.subtract(from), Fx.spin(age * 0.3, age * 0.2, 0), Geo.one(1.4), 1, 2);
            Fx.p(level, Fx.BIG_GOLD, at, 3, 0.15, 0);
            Fx.p(level, ParticleTypes.END_ROD, at, 4, 0.2, 0.03);
            if (age < 40) return true;
            killer.heal(2);
            Fx.star(level, to, 1.8, 32);
            Fx.ring(level, Fx.GOLD, to, new Vec3(0, 1, 0), 2, 50, 0);
            Fx.sound(level, to, "block.beacon.power_select", 2, 1.4f);
            return false;
        });
    }
    private static void gluttony(ServerPlayer p, Data.Holder data) {
        data.hearts = 0;
        data.streak = 0;
        hearts(p, 0);
        ServerLevel level = p.level();
        Vec3 c = p.position().add(0, 1.2, 0);
        Fx.bar(p, "GLUTTONY. The Gem takes back every heart.");
        Fx.sound(level, c, "block.glass.break", 2, 0.5f);
        Fx.sound(level, c, "entity.elder_guardian.curse", 1, 0.7f);
        if (Gem.shard(p)) Shards.maw(level, c);
        if (Gem.shard(p)) Motifs.devour(p, level, c);
        Fx.task(age -> { // a golden maw closing
            double open = Math.max(0, 1 - age / 20.0) * 3;
            Vec3 at = p.position().add(0, 1.2, 0);
            for (int i = 0; i < 16; i++) {
                double a = i * Math.PI / 8;
                Vec3 side = new Vec3(Math.cos(a) * 1.3, 0, Math.sin(a) * 1.3);
                Fx.line(level, Fx.GOLD, at.add(side).add(0, open, 0), at.add(side.scale(0.7)).add(0, open * 0.55, 0), 0.2);
                Fx.line(level, Fx.WHITE, at.add(side).add(0, -open, 0), at.add(side.scale(0.7)).add(0, -open * 0.55, 0), 0.2);
            }
            if (age < 22) return true;
            Fx.shatter(level, at, 24, 3.5, "gold_block");
            Fx.flash(level, at);
            return false;
        });
    }

    // ---------- Ichor and Certain State ----------
    static void onHit(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof ServerPlayer target) || !(source.getDirectEntity() instanceof ServerPlayer p)) return;
        if (p == target || !Gem.active(p) || !melee(source) || RANDOM.nextDouble() >= 0.005) return;
        Fx.voice(p);
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < 36; i++) { // never armour or offhand
            if (utility(target.getInventory().getItem(i))) slots.add(i);
        }
        if (slots.isEmpty()) return;
        ItemStack stack = target.getInventory().removeItemNoUpdate(slots.get(RANDOM.nextInt(slots.size())));
        drop(target, stack);
        ServerLevel level = target.level();
        Vec3 c = target.position().add(0, 1, 0);
        for (int i = 0; i < 60; i++) { // liquid gold bleeding out in a falling spiral
            Fx.p(level, Fx.BIG_GOLD, Fx.orbit(c.add(0, 1 - i * 0.033, 0), new Vec3(0, 1, 0), 0.2 + i * 0.022, i * 0.45), 1, 0, 0);
        }
        Fx.p(level, ParticleTypes.WAX_ON, c, 40, 0.5, 1);
        if (Gem.shard(p)) Shards.bleed(level, c);
        if (Gem.shard(p)) Motifs.stain(p, level, target.position());
        Fx.sound(level, c, "block.bell.resonate", 1.5f, 1.6f);
    }
    private static boolean utility(ItemStack s) {
        return !s.isEmpty() && !Gem.isGem(s) && !Gem.isCompass(s) && (s.getItem() instanceof BlockItem
                || s.is(Items.WIND_CHARGE) || s.is(Items.SPLASH_POTION) || s.is(Items.BREEZE_ROD)
                || s.is(Items.EXPERIENCE_BOTTLE) || s.is(Items.GOLDEN_APPLE) || s.is(Items.ENCHANTED_GOLDEN_APPLE)
                || s.is(Items.GOLDEN_CARROT) || s.is(Items.ENDER_PEARL));
    }
    private static boolean melee(DamageSource s) {
        return s.is(DamageTypes.PLAYER_ATTACK) || s.is(DamageTypes.MACE_SMASH);
    }
    /** 0.1% chance, fixed: nothing changes it. Returns the damage to apply. */
    public static float certainState(LivingEntity victim, DamageSource source, float amount) {
        if (!(victim instanceof ServerPlayer target) || !(source.getDirectEntity() instanceof ServerPlayer p)) return amount;
        if (p == target || !Gem.active(p) || !melee(source) || RANDOM.nextDouble() >= 0.001) return amount;
        ServerLevel level = target.level();
        Fx.voice(p);
        Vec3 c = target.position().add(0, 1, 0);
        Fx.star(level, c, 1.4, 42);
        if (Gem.shard(p)) Shards.flare(level, c, p.getLookAngle(), 1);
        if (Gem.shard(p)) Fx.shock(level, c, 16);
        if (Gem.shard(p)) Motifs.verdict(p, level, c, p.getLookAngle());
        Fx.ring(level, Fx.WHITE, c, p.getLookAngle(), 1.8, 44, 0);
        Fx.light(level, c, 10);
        Fx.sound(level, c, "block.amethyst_block.break", 2, 0.5f);
        Fx.sound(level, c, "item.trident.return", 2, 1.8f);
        return amount * 2;
    }
}
