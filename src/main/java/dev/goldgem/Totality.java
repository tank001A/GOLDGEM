package dev.goldgem;

import static dev.goldgem.Geo.*;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Shard of Light only: a black sun rises and everything beneath it stops. */
public final class Totality {
    private static final double RADIUS = 20;
    private static final int DURATION = 100; // 5 seconds
    private static final Set<UUID> FROZEN = new HashSet<>();

    static boolean frozen(UUID id) { return FROZEN.contains(id); }
    static void clear() { FROZEN.clear(); }

    static void cast(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        Fx.voice(p);
        if (!Powers.ready(p, data.totalityAt, 5 * 60_000L, "Totality")) return;
        ServerLevel level = p.level();
        Vec3 centre = p.position();
        Map<LivingEntity, Vec3> held = new HashMap<>();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(RADIUS))) {
            if (e == p || !e.isAlive() || e.distanceTo(p) > RADIUS || FROZEN.contains(e.getUUID())) continue;
            if (BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath().equals("armor_stand")) continue;
            if (e instanceof ServerPlayer o && (o.isCreative() || o.isSpectator())) continue;
            held.put(e, e.position());
        }
        if (held.isEmpty()) {
            Fx.bar(p, "There is nothing beneath the sun to still");
            return;
        }
        data.totalityAt = System.currentTimeMillis();
        Data.save();
        held.keySet().forEach(e -> FROZEN.add(e.getUUID()));
        Fx.bar(p, "TOTALITY");

        // the black sun climbs, haloed by clockwork that does not move
        Motifs.hold(p, new Model().picture("eclipse", 16, 16, true), level, centre.add(0, 4, 0), yaw(0), true,
                1, DURATION + 12, 0, new Vec3(0, 20, 0));
        Motifs.hold(p, new Model().picture("mandala", RADIUS, RADIUS, true), level, centre.add(0, 0.2, 0), yaw(0), true,
                1, DURATION + 10, 0, Vec3.ZERO);
        Motifs.hold(p, new Model().picture("gear", 19, 19, true), level, centre.add(0, 23.6, 0), yaw(0.2), true,
                1, DURATION + 10, 0, Vec3.ZERO);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            Motifs.hold(p, new Model().picture("monolith", 1.6, 5, false), level,
                    centre.add(Math.sin(a) * RADIUS, -5, Math.cos(a) * RADIUS), yaw(a), false, 1, DURATION + 8, 0, new Vec3(0, 10, 0));
        }
        held.forEach((e, at) -> { // each captive is crowned in thorns and chained to the sky
            Motifs.hold(p, new Model().picture("thorns", 1.2, 1.2, true), level, at.add(0, e.getBbHeight() + 0.3, 0), yaw(0),
                    true, 1, DURATION, 0, Vec3.ZERO);
            Model chain = new Model().line(v(0, e.getBbHeight(), 0), v((float) (centre.x - at.x), 24, (float) (centre.z - at.z)),
                    0.12, v(0, 0, 1), SILVER, 255);
            Motifs.hold(p, chain, level, at, yaw(0), true, 1, DURATION, 0, Vec3.ZERO);
        });
        Gild.dome(p, level, centre, RADIUS + 1.5, 22, 4, DURATION + 8);
        Gild.eyes(p, level, centre, RADIUS, 7, 4, DURATION);
        Fx.around(level, centre, 48, "aura", DURATION);
        Fx.sound(level, centre, "block.bell.use", 6, 0.5f);
        Fx.sound(level, centre, "block.end_portal.spawn", 5, 0.5f);
        Fx.light(level, centre.add(0, 3, 0), DURATION);

        Fx.task(age -> {
            boolean over = age >= DURATION || !Gem.shard(p) || p.level() != level;
            held.forEach((e, at) -> {
                if (over || !e.isAlive() || e.isRemoved() || e.level() != level
                        || (e instanceof ServerPlayer o && (o.isSpectator() || o.isCreative()))) {
                    FROZEN.remove(e.getUUID());
                    return;
                }
                if (!FROZEN.contains(e.getUUID())) return;
                e.setDeltaMovement(Vec3.ZERO);
                e.resetFallDistance();
                if (e.position().distanceToSqr(at) > 0.001) e.teleportTo(at.x, at.y, at.z);
            });
            if (age % 20 == 10 && !over) Fx.sound(level, centre, "entity.warden.heartbeat", 6, 0.5f);
            if (!over) return true;
            Fx.shock(level, centre, 48);
            Fx.sound(level, centre, "block.glass.break", 6, 0.5f);
            Fx.sound(level, centre, "item.trident.thunder", 5, 0.6f);
            return false;
        });
    }
}
