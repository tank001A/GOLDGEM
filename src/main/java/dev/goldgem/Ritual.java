package dev.goldgem;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Gold Gem + dragon egg + enchanted mace in a crafting table. */
public final class Ritual {
    static final Map<UUID, BlockPos> TABLES = new HashMap<>();

    static void tick(ServerPlayer p) {
        Data.Holder data = Data.of(p.getUUID());
        if (data.pendingShard && !Shards.ASCENDING.contains(p.getUUID())) grant(p, data); // also recovers after a logout
        if (!(p.containerMenu instanceof CraftingMenu menu)) return;
        int gem = 0, egg = 0, mace = 0, used = 0;
        for (int i = 1; i <= 9; i++) {
            ItemStack s = menu.getSlot(i).getItem();
            if (s.isEmpty()) continue;
            used++;
            if (Gem.isGem(s) && !Gem.isShard(s)) gem = i;
            else if (s.is(Items.DRAGON_EGG)) egg = i;
            else if (s.is(Items.MACE) && s.isEnchanted()) mace = i;
        }
        if (used != 3 || gem == 0 || egg == 0 || mace == 0 || data.pendingShard) return;
        data.pendingShard = true; // saved first, so the Shard is owed even if the server stops
        Data.save();
        menu.getSlot(gem).getItem().shrink(1);
        menu.getSlot(egg).getItem().shrink(1);
        menu.getSlot(mace).getItem().shrink(1);
        BlockPos table = TABLES.get(p.getUUID());
        Vec3 centre = table != null && table.closerToCenterThan(p.position(), 10)
                ? new Vec3(table.getX() + 0.5, table.getY() + 1.05, table.getZ() + 0.5) : p.position().add(0, 0.1, 0);
        p.closeContainer();
        Shards.ascend(p, centre);
        Fx.quiet = false;
    }
    private static void grant(ServerPlayer p, Data.Holder data) {
        if (!p.isAlive() || p.isSpectator()) return;
        ItemStack shard = Gem.createShard();
        if (p.getOffhandItem().isEmpty()) p.setItemSlot(EquipmentSlot.OFFHAND, shard);
        else if (!p.getInventory().add(shard)) return; // full inventory: try again next tick
        data.pendingShard = false;
        Data.save();
        Fx.bar(p, "The Gem has become the SHARD OF LIGHT");
        Fx.sound(p.level(), p.position(), "ui.toast.challenge_complete", 2, 0.8f);
    }
}
