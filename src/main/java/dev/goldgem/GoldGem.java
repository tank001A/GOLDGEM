package dev.goldgem;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class GoldGem implements ModInitializer {
    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Fx.server = server;
            Data.load(server);
            Fx.command("kill @e[tag=gg_fx]");
            Fx.command("kill @e[tag=gg_bug]");
            Fx.command("team add gg_mark");
            Fx.command("team add gg_swarm");
            Fx.command("team modify gg_swarm collisionRule never");
            Fx.command("team modify gg_mark color gold");
            Fx.command("team add gg_shard");
            Fx.command("team modify gg_shard nametagVisibility never");
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            server.getPlayerList().getPlayers().forEach(Passives::restore);
            Fx.shutdown();
            Fx.command("kill @e[tag=gg_bug]");
            Totality.clear();
            Data.save();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            int time = server.getTickCount();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (Passives.isPhasing(p)) continue; // outside reality: nothing changes
                Bug.tick(p, time);
                Passives.tick(p, time);
                Powers.tick(p, time);
                Ritual.tick(p);
                Fx.quiet = false;
            }
            if (time % 5 == 0) Powers.maintainMarks();
            Fx.quiet = false;
            Fx.tick();
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            Passives.restore(handler.getPlayer());
            Fx.clearScreens(handler.getPlayer());
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> Passives.forget(handler.getPlayer()));

        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) ->
                !Passives.blocksProjectile(entity, source) && !Passives.shielded(entity, source)
                && !Bug.immune(entity, source)
                && !(source.getEntity() != null && Totality.frozen(source.getEntity().getUUID())));
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (entity instanceof ServerPlayer p) {
                if (Bug.save(p, source)) return false;
                if (Passives.saviour(p, source)) return false;
                Passives.restore(p); // never respawn stuck as a spectator
                Powers.stripCompass(p);
                Bug.strip(p);
            }
            return true;
        });
        ServerLivingEntityEvents.AFTER_DEATH.register(Passives::onDeath);
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            Bug.remember(entity, source);
            if (!blocked) Passives.onHit(entity, source);
        });

        ServerMessageEvents.ALLOW_CHAT_MESSAGE.register((message, sender, params) -> !Powers.mark(sender, message.signedContent()));

        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (Totality.frozen(player.getUUID())) return InteractionResult.FAIL;
            if (player instanceof ServerPlayer p && Bug.refuses(p, p.getItemInHand(hand))) return InteractionResult.FAIL;
            if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND && Gem.isCompass(p.getMainHandItem())) {
                Powers.openCompass(p);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (Totality.frozen(player.getUUID())) return InteractionResult.FAIL;
            if (!(player instanceof ServerPlayer p) || hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
            if (level.getBlockState(hit.getBlockPos()).is(Blocks.CRAFTING_TABLE)) Ritual.TABLES.put(p.getUUID(), hit.getBlockPos());
            if (Powers.wantsRayler(p)) { Powers.rayler(p); return InteractionResult.SUCCESS; }
            if (Gem.isCompass(p.getMainHandItem())) { Powers.openCompass(p); return InteractionResult.SUCCESS; }
            return InteractionResult.PASS;
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (Totality.frozen(player.getUUID())) return InteractionResult.FAIL;
            if (player instanceof ServerPlayer p && hand == InteractionHand.MAIN_HAND && Powers.wantsRayler(p)) {
                Powers.rayler(p);
                return InteractionResult.SUCCESS;
            }
            return InteractionResult.PASS;
        });
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (Totality.frozen(player.getUUID())) return InteractionResult.FAIL;
            if (!(player instanceof ServerPlayer p)) return InteractionResult.PASS;
            if (entity instanceof LivingEntity target && Powers.blitz(p, target)) return InteractionResult.SUCCESS;
            // the extended reach is only for powers, never for ordinary punches
            boolean boosted = Gem.active(p) && entity.distanceTo(p) > 5;
            return boosted ? InteractionResult.FAIL : InteractionResult.PASS;
        });
        AttackBlockCallback.EVENT.register((player, level, hand, pos, face) ->
                Totality.frozen(player.getUUID()) ? InteractionResult.FAIL :
                player instanceof ServerPlayer p && Gem.active(p) && p.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > 7
                        ? InteractionResult.FAIL : InteractionResult.PASS);

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(Commands.literal("goldgem")
                .then(Commands.literal("give").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            EntityArgument.getPlayer(ctx, "player").getInventory().add(Gem.create());
                            return 1;
                        })))
                .then(Commands.literal("shard").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            EntityArgument.getPlayer(ctx, "player").getInventory().add(Gem.createShard());
                            return 1;
                        })))
                .then(Commands.literal("bug").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            Bug.give(EntityArgument.getPlayer(ctx, "player"));
                            return 1;
                        })))
                .then(Commands.literal("swarm").then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
                    Bug.fly(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "name"));
                    return 1;
                })))
                .then(Commands.literal("reset").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                            Powers.reset(EntityArgument.getPlayer(ctx, "player"));
                            return 1;
                        })))
                .then(Commands.literal("tp").then(Commands.argument("name", StringArgumentType.word()).executes(ctx -> {
                    Powers.teleport(ctx.getSource().getPlayerOrException(), StringArgumentType.getString(ctx, "name"));
                    return 1;
                })))));
    }
}
