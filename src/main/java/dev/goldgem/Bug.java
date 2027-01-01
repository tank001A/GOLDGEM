package dev.goldgem;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/** The Bug Gem. Unlike the Gold Gem it works from anywhere in the inventory. */
public final class Bug {
    private static final Identifier HEARTS = Identifier.fromNamespaceAndPath("goldgem", "bug_hearts");
    private static final ResourceKey<DamageType> SWARM = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath("goldgem", "swarm"));
    private static final long LILY_MS = 90_000, ORCHID_MS = 120_000;
    private static final Set<String> SWARM_KIN = Set.of("spider", "cave_spider", "bee");
    private static final Set<String> UNDEAD = Set.of("zombie", "husk", "drowned", "zombie_villager", "zombified_piglin",
            "zoglin", "skeleton", "stray", "bogged", "parched", "wither_skeleton", "wither", "phantom", "zombie_horse",
            "skeleton_horse", "zombie_nautilus", "camel_husk");
    private static final Map<UUID, UUID> FOES = new HashMap<>();
    private static final Map<UUID, Long> ORCHID_CHOICE = new HashMap<>();
    private static final Set<UUID> FILL = new HashSet<>();
    private static final Random RANDOM = new Random();

    // ---------- the palette ----------
    private static ParticleOptions dust(int rgb, float size) { return new DustParticleOptions(rgb, size); }
    private static final ParticleOptions[] COLOURS = {
            dust(0x0A0A0A, 1.4f), dust(0x6E6E6E, 1.1f), dust(0x1F5C20, 1.3f), dust(0xD01010, 1.1f), dust(0x6B0000, 1.4f),
            dust(0x0B2A0C, 1.6f), dust(0x8CE04A, 1.0f), dust(0x8B5A2B, 1.2f), dust(0x3E2610, 1.5f) };

    private static ParticleOptions any() { return COLOURS[RANDOM.nextInt(COLOURS.length)]; }
    private static String path(Entity e) { return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath(); }

    // ---------- items ----------
    private static ItemStack make(String key, String model, String name, ChatFormatting colour) {
        ItemStack s = new ItemStack(Items.PAPER); // paper cannot spawn or be planted
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(key, true);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        s.set(DataComponents.ITEM_MODEL, Identifier.fromNamespaceAndPath("minecraft", model));
        s.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(colour, ChatFormatting.BOLD));
        s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return s;
    }
    static ItemStack gem() {
        ItemStack s = make("bug_gem", "spider_spawn_egg", "BUG GEM", ChatFormatting.DARK_GREEN);
        s.set(DataComponents.MAX_STACK_SIZE, 1);
        return s;
    }
    private static ItemStack flower(String key, String model, String name, ChatFormatting colour, float cooldown) {
        ItemStack s = make(key, model, name, colour);
        s.set(DataComponents.FOOD, new FoodProperties(1, 0.1f, true));
        s.set(DataComponents.CONSUMABLE, Consumables.DEFAULT_FOOD);
        s.set(DataComponents.USE_COOLDOWN, new UseCooldown(cooldown, Optional.of(Identifier.fromNamespaceAndPath("goldgem", key))));
        s.setCount(64);
        return s;
    }
    private static boolean has(ItemStack s, String key) {
        CustomData data = s.get(DataComponents.CUSTOM_DATA);
        return !s.isEmpty() && data != null && data.copyTag().getBooleanOr(key, false);
    }
    private static boolean find(ServerPlayer p, String key) {
        if (has(p.containerMenu.getCarried(), key)) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (has(p.getInventory().getItem(i), key)) return true;
        }
        return false;
    }
    static boolean holder(ServerPlayer p) { return !p.isSpectator() && find(p, "bug_gem"); }

    static void give(ServerPlayer p) {
        p.getInventory().add(gem());
        FILL.add(p.getUUID()); // only the command fills the hearts, so dropping the Gem cannot be used to heal
    }

    // ---------- every tick ----------
    static void tick(ServerPlayer p, int time) {
        boolean holding = find(p, "bug_gem"); // spectating must not cost hearts or flowers
        hearts(p, holding);
        if (!holding) {
            strip(p);
            return;
        }
        if (FILL.remove(p.getUUID())) p.setHealth(p.getMaxHealth());
        if (!find(p, "bug_lily")) p.getInventory().add(flower("bug_lily", "lily_of_the_valley", "Lily of the Valley", ChatFormatting.GREEN, 90));
        if (!find(p, "bug_orchid")) p.getInventory().add(flower("bug_orchid", "blue_orchid", "Blue Orchid", ChatFormatting.RED, 120));
        MobEffectInstance speed = p.getEffect(MobEffects.SPEED);
        if (speed == null || (speed.getAmplifier() == 0 && speed.getDuration() < 220)) {
            p.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 0, true, false, true));
        }
        if (time % 5 == 0) {
            for (Mob mob : p.level().getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(24))) {
                if (mob.getTarget() == p && SWARM_KIN.contains(path(mob))) mob.setTarget(null);
            }
        }
        if (time % 2 == 0) halo(p, time);
    }
    private static void halo(ServerPlayer p, int time) {
        Vec3 top = p.position().add(0, p.getBbHeight() + 0.45, 0);
        for (int i = 0; i < 3; i++) {
            double a = time * 0.12 + i * 2.094;
            Fx.p(p.level(), COLOURS[(time / 6 + i * 3) % COLOURS.length], top.add(Math.cos(a) * 0.38, 0, Math.sin(a) * 0.38), 1, 0.01, 0);
        }
    }
    private static void hearts(ServerPlayer p, boolean holding) {
        AttributeInstance max = p.getAttribute(Attributes.MAX_HEALTH);
        if (max == null || (max.getModifier(HEARTS) != null) == holding) return;
        if (holding) max.addPermanentModifier(new AttributeModifier(HEARTS, 100, AttributeModifier.Operation.ADD_VALUE)); // 60 hearts
        else max.removeModifier(HEARTS);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }
    /** The flowers belong to the Gem and vanish without it. */
    static void strip(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            ItemStack s = p.getInventory().getItem(i);
            if (has(s, "bug_lily") || has(s, "bug_orchid")) p.getInventory().setItem(i, ItemStack.EMPTY);
        }
    }

    // ---------- weaknesses and protections ----------
    private static ItemStack weapon(DamageSource source) {
        boolean melee = source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK);
        return melee && source.getDirectEntity() instanceof LivingEntity attacker ? attacker.getMainHandItem() : ItemStack.EMPTY;
    }
    private static boolean swatter(ItemStack s) {
        return s.is(Items.STONE_SWORD) && s.isEnchanted() && s.getHoverName().getString().equalsIgnoreCase("Fly Swatter");
    }
    private static boolean pesticide(ItemStack s) {
        if (!s.is(ItemTags.SWORDS)) return false;
        for (Holder<Enchantment> e : s.getEnchantments().keySet()) {
            if (e.is(Enchantments.BANE_OF_ARTHROPODS) || e.is(Enchantments.SMITE)) return true;
        }
        return false;
    }
    public static float scale(LivingEntity victim, DamageSource source, float amount) {
        if (!(victim instanceof ServerPlayer p) || !holder(p)) return amount;
        if (source.is(DamageTypes.LIGHTNING_BOLT)) return amount * 800;
        if (source.is(DamageTypes.LAVA)) return amount * 100;
        if (source.is(DamageTypeTags.IS_FREEZING)) return amount * 5;
        if (source.is(DamageTypeTags.IS_FIRE)) return amount * 2;
        ItemStack held = weapon(source);
        if (swatter(held)) return amount * 15;
        return pesticide(held) ? amount * 7 : amount;
    }
    /** Spiders, bees and the undead cannot hurt the holder. */
    static boolean immune(LivingEntity victim, DamageSource source) {
        if (!(victim instanceof ServerPlayer p) || source.getEntity() == null || !holder(p)) return false;
        String type = path(source.getEntity());
        return SWARM_KIN.contains(type) || UNDEAD.contains(type);
    }
    static void remember(LivingEntity victim, DamageSource source) {
        if (victim instanceof ServerPlayer a && source.getEntity() instanceof ServerPlayer b && a != b) {
            FOES.put(a.getUUID(), b.getUUID());
            FOES.put(b.getUUID(), a.getUUID());
        }
    }

    // ---------- the death save ----------
    /** Called on fatal damage. Unlimited, except that the Fly Swatter only lets it happen four times. */
    static boolean save(ServerPlayer p, DamageSource source) {
        if (p.isSpectator() || !find(p, "bug_gem")) return false;
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) return false;
        Data.Holder data = Data.of(p.getUUID());
        if (swatter(weapon(source))) {
            if (data.swatterSaves >= 4) return false;
            data.swatterSaves++;
            Data.save();
        }
        p.setHealth(p.getMaxHealth());
        p.clearFire();
        p.removeEffect(MobEffects.WITHER);
        p.removeEffect(MobEffects.POISON);
        Fx.quiet = false;
        ServerLevel level = p.level();
        Vec3 centre = p.position().add(0, 1, 0);
        burst(level, centre);
        scuttlers(level, p.position(), 100, 60);
        Fx.sound(level, centre, "entity.spider.death", 2, 0.5f);
        Fx.sound(level, centre, "block.beehive.exit", 3, 0.6f);
        Passives.phaseOut(p);
        Fx.later(40, () -> {
            if (p.isRemoved()) return;
            Passives.restore(p);
            Vec3 back = p.position().add(0, 1, 0);
            burst(p.level(), back);
            Fx.sound(p.level(), back, "entity.spider.ambient", 2, 0.5f);
        });
        return true;
    }
    private static void burst(ServerLevel level, Vec3 c) {
        for (ParticleOptions colour : COLOURS) Fx.p(level, colour, c, 45, 0.9, 0.2);
        for (int i = 0; i < 14; i++) { // torn silk flung outward
            double y = 1 - 2 * (i + 0.5) / 14, r = Math.sqrt(1 - y * y), a = i * 2.39996;
            Fx.line(level, COLOURS[i % 2 == 0 ? 1 : 0], c, c.add(Math.cos(a) * r * 3, y * 3, Math.sin(a) * r * 3), 0.2);
        }
    }

    // ---------- harmless scuttlers ----------
    private static UUID summon(ServerLevel level, String type, Vec3 at, String extra) {
        UUID id = UUID.randomUUID();
        long a = id.getMostSignificantBits(), b = id.getLeastSignificantBits();
        Fx.in(level, "summon minecraft:" + type + " " + Fx.f(at.x) + " " + Fx.f(at.y) + " " + Fx.f(at.z) + " {UUID:[I;"
                + (int) (a >> 32) + "," + (int) a + "," + (int) (b >> 32) + "," + (int) b + "],NoAI:1b,PersistenceRequired:1b,"
                + "DeathLootTable:\"minecraft:empty\",Tags:[\"gg_bug\"]," + extra + "}");
        return id;
    }
    private static void move(ServerLevel level, UUID id, Vec3 to, Vec3 heading) {
        double yaw = Math.toDegrees(Math.atan2(-heading.x, heading.z));
        Fx.in(level, "tp " + id + " " + Fx.f(to.x) + " " + Fx.f(to.y) + " " + Fx.f(to.z) + " " + Fx.f(yaw) + " 0");
    }
    private static boolean solid(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
    /** Keeps a walker on the ground, climbing or dropping a few blocks as needed. */
    private static Vec3 ground(ServerLevel level, Vec3 at) {
        for (int i = 0; i < 3 && solid(level, at); i++) at = new Vec3(at.x, Math.floor(at.y) + 1, at.z);
        for (int i = 0; i < 3 && !solid(level, at.add(0, -0.1, 0)); i++) at = new Vec3(at.x, Math.ceil(at.y) - 1, at.z);
        return at;
    }
    private static void scuttlers(ServerLevel level, Vec3 origin, int spiders, int bees) {
        int total = spiders + bees;
        List<UUID> ids = new ArrayList<>();
        List<Vec3> at = new ArrayList<>(), heading = new ArrayList<>();
        Fx.task(age -> {
            // pour out over a few ticks, mixing spiders and bees, so the server does not stall
            for (int n = 0; n < total / 5 + 1 && ids.size() < total; n++) {
                int i = ids.size();
                boolean bee = (i * bees) % total >= total - bees;
                Vec3 start = origin.add(RANDOM.nextGaussian() * 0.6, bee ? 0.6 + RANDOM.nextDouble() * 1.8 : 0.05, RANDOM.nextGaussian() * 0.6);
                UUID id = summon(level, bee ? "bee" : "cave_spider", start,
                        "Invulnerable:1b,Silent:1b,attributes:[{id:\"minecraft:scale\",base:" + Fx.f(0.16 + RANDOM.nextDouble() * 0.12) + "}]");
                Fx.command("team join gg_swarm " + id); // no pushing, so no cramming damage to players
                ids.add(id);
                at.add(start);
                double a = RANDOM.nextDouble() * Math.PI * 2;
                heading.add(new Vec3(Math.cos(a), 0, Math.sin(a)));
                if (!bee) continue;
                Fx.p(level, any(), start, 2, 0.1, 0);
            }
            if (age < 80) {
                for (int i = age % 2; i < ids.size(); i += 2) { // half each tick
                    Entity e = level.getEntity(ids.get(i));
                    boolean flies = e != null && path(e).equals("bee");
                    Vec3 d = heading.get(i).add(RANDOM.nextGaussian() * 0.6, 0, RANDOM.nextGaussian() * 0.6).normalize();
                    Vec3 next = at.get(i).add(d.scale(0.6));
                    next = flies ? next.add(0, RANDOM.nextGaussian() * 0.3, 0) : ground(level, next);
                    if (solid(level, next)) { d = d.scale(-1); next = at.get(i); }
                    heading.set(i, d);
                    at.set(i, next);
                    move(level, ids.get(i), next, d);
                }
                return true;
            }
            for (int i = 0; i < ids.size(); i++) {
                Fx.p(level, any(), at.get(i).add(0, 0.15, 0), 6, 0.12, 0);
                Fx.command("team leave " + ids.get(i));
                Entity e = level.getEntity(ids.get(i));
                if (e != null) e.discard();
            }
            return false;
        });
    }

    // ---------- Lily of the Swarm ----------
    private static ServerPlayer foe(ServerPlayer p) {
        UUID id = FOES.get(p.getUUID());
        ServerPlayer v = id == null ? null : Fx.server.getPlayerList().getPlayer(id);
        return v != null && v.isAlive() && !v.isSpectator() && !v.isCreative() && v.level() == p.level() && v.distanceTo(p) <= 100 ? v : null;
    }
    /** Checked before eating starts, so a flower is never wasted. */
    static boolean refuses(ServerPlayer p, ItemStack s) {
        boolean lily = has(s, "bug_lily"), orchid = has(s, "bug_orchid");
        if (!lily && !orchid) return false;
        if (!holder(p)) return true;
        Data.Holder data = Data.of(p.getUUID());
        if (!Powers.ready(p, lily ? data.lilyAt : data.orchidAt, lily ? LILY_MS : ORCHID_MS, lily ? "The Lily" : "The Orchid")) return true;
        if (lily && foe(p) == null) {
            Fx.bar(p, "No prey: hit a player, or be hit, within 100 blocks");
            return true;
        }
        return false;
    }
    public static void eaten(ServerPlayer p, ItemStack s) {
        Data.Holder data = Data.of(p.getUUID());
        Fx.quiet = false;
        if (has(s, "bug_lily")) {
            ServerPlayer victim = foe(p);
            if (victim == null) return;
            data.lilyAt = System.currentTimeMillis();
            Data.save();
            besiege(p, victim);
        } else if (has(s, "bug_orchid")) {
            data.orchidAt = System.currentTimeMillis();
            Data.save();
            ORCHID_CHOICE.put(p.getUUID(), System.currentTimeMillis() + 60_000);
            menu(p);
        }
    }
    private static void besiege(ServerPlayer p, ServerPlayer victim) {
        double height = victim.getY() - p.getY();
        boolean both = RANDOM.nextDouble() < 0.10, high = height >= 10;
        if (both || high) hunter(p, victim, true);
        if (both || !high) hunter(p, victim, false);
        Fx.bar(p, "The swarm hunts " + victim.getScoreboardName());
    }
    private static void hunter(ServerPlayer p, ServerPlayer victim, boolean bee) {
        ServerLevel level = p.level();
        double a = RANDOM.nextDouble() * Math.PI * 2;
        Vec3 spawn = victim.position().add(Math.cos(a) * 5, bee ? 2 : 0, Math.sin(a) * 5);
        if (!bee) spawn = ground(level, spawn);
        double size = bee ? 2.3 / 0.6 : 2.3 / 0.9; // both stand about 2.3 blocks tall
        UUID id = summon(level, bee ? "bee" : "spider", spawn,
                "attributes:[{id:\"minecraft:max_health\",base:60},{id:\"minecraft:scale\",base:" + Fx.f(size) + "}],Health:60f");
        web(level, spawn);
        Fx.sound(level, spawn, bee ? "entity.bee.loop_aggressive" : "entity.spider.ambient", 3, 0.5f);
        Vec3[] at = { spawn };
        Fx.task(age -> {
            Entity e = level.getEntity(id);
            boolean gone = age > 5 && (e == null || !e.isAlive());
            boolean over = age >= 300 || !victim.isAlive() || victim.isSpectator() || victim.level() != level
                    || p.isRemoved() || victim.distanceTo(p) > 100;
            if (gone || over) {
                for (ParticleOptions colour : COLOURS) Fx.p(level, colour, at[0].add(0, 1, 0), 18, 0.8, 0.05);
                if (!gone) Fx.command("kill " + id);
                return false;
            }
            Vec3 to = victim.position().add(0, bee ? 0.4 : 0, 0).subtract(at[0]);
            if (age % 2 == 0) {
                Vec3 next = at[0];
                if (to.length() > 2) next = at[0].add(to.normalize().scale(bee ? 0.8 : 0.65));
                if (!bee && to.length() > 2) next = ground(level, next);
                at[0] = next;
                move(level, id, next, to);
                Fx.p(level, any(), next.add(0, bee ? 1.2 : 0.4, 0), 3, 0.7, 0);
            }
            if (age % 20 == 10 && to.length() < 3) bite(p, victim, e, level, bee);
            return true;
        });
    }
    private static void bite(ServerPlayer p, ServerPlayer victim, Entity attacker, ServerLevel level, boolean bee) {
        if (attacker == null) return;
        if (bee) {
            for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
                ItemStack armor = victim.getItemBySlot(slot);
                if (armor.isEmpty() || !armor.isDamageableItem()) continue;
                int worn = armor.getDamageValue() + Math.max(1, armor.getMaxDamage() / 20);
                if (worn >= armor.getMaxDamage()) armor.shrink(1);
                else armor.setDamageValue(worn);
            }
        }
        DamageSource source = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(SWARM), attacker, p);
        victim.hurtServer(level, source, bee ? 1f : 2.6f); // 0.5 and 1.3 hearts, straight through armour
        Fx.p(level, COLOURS[3], victim.position().add(0, 1, 0), 14, 0.3, 0);
        Fx.sound(level, victim.position(), bee ? "entity.bee.sting" : "entity.spider.hurt", 1.5f, 0.7f);
    }
    /** An orb web drawn on the ground where a hunter emerges. */
    private static void web(ServerLevel level, Vec3 c) {
        Vec3 up = new Vec3(0, 1, 0);
        for (int i = 1; i <= 4; i++) Fx.ring(level, COLOURS[i % 2], c.add(0, 0.1, 0), up, i * 0.7, i * 16, 0);
        for (int i = 0; i < 10; i++) Fx.line(level, COLOURS[1], c.add(0, 0.1, 0), Fx.orbit(c.add(0, 0.1, 0), up, 2.8, i * 0.628), 0.2);
        for (ParticleOptions colour : COLOURS) Fx.p(level, colour, c.add(0, 1, 0), 20, 0.6, 0.1);
    }

    // ---------- Orchid of the Hive ----------
    private static void menu(ServerPlayer p) {
        StringBuilder actions = new StringBuilder();
        for (ServerPlayer o : Fx.server.getPlayerList().getPlayers()) {
            if (o == p || o.isSpectator()) continue;
            if (!actions.isEmpty()) actions.append(',');
            actions.append("{label:{text:\"").append(o.getScoreboardName()).append("\",color:\"green\"},action:{type:\"run_command\",command:\"goldgem swarm ")
                    .append(o.getScoreboardName()).append("\"}}");
        }
        if (actions.isEmpty()) { Fx.bar(p, "There is nobody to fly to"); return; }
        Fx.command("dialog show " + p.getScoreboardName()
                + " {type:\"minecraft:multi_action\",title:{text:\"Where does the hive fly?\",color:\"dark_green\",bold:true},actions:[" + actions + "]}");
    }
    static void fly(ServerPlayer p, String name) {
        Long until = ORCHID_CHOICE.get(p.getUUID());
        ServerPlayer v = Fx.server.getPlayerList().getPlayerByName(name);
        if (until == null || System.currentTimeMillis() > until || v == null || v == p || !holder(p)) {
            Fx.bar(p, "The hive cannot go there");
            return;
        }
        ORCHID_CHOICE.remove(p.getUUID());
        Fx.quiet = false;
        cloud(p.level(), p.position());
        Passives.phaseOut(p);
        Fx.later(24, () -> {
            if (p.isRemoved()) return;
            Passives.restore(p);
            if (v.isRemoved()) return;
            Vec3 to = v.position();
            Fx.in(v.level(), "tp " + p.getScoreboardName() + " " + Fx.f(to.x) + " " + Fx.f(to.y) + " " + Fx.f(to.z));
            cloud(v.level(), to);
        });
    }
    private static void cloud(ServerLevel level, Vec3 feet) {
        Fx.sound(level, feet, "block.beehive.exit", 3, 0.7f);
        scuttlers(level, feet, 45, 55);
        Fx.task(age -> {
            for (int i = 0; i < 36; i++) {
                double a = age * 0.45 + i * 0.7, h = (i % 12) * 0.2, r = 0.4 + Math.sin(i + age * 0.3) * 0.5 + age * 0.03;
                Fx.p(level, COLOURS[i % COLOURS.length], feet.add(Math.cos(a) * r, h, Math.sin(a) * r), 2, 0.08, 0);
            }
            return age < 24;
        });
    }
}
