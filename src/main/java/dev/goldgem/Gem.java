package dev.goldgem;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.ChatFormatting;

public final class Gem {
    private static ItemStack tagged(ItemStack stack, String key, String name) {
        CompoundTag tag = new CompoundTag();
        tag.putBoolean(key, true);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(name).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        return stack;
    }
    public static ItemStack create() { return tagged(new ItemStack(Items.GOLD_INGOT), "gold_gem", "GOLD GEM"); }
    public static ItemStack compass() { return tagged(new ItemStack(Items.COMPASS), "gold_compass", "Compass of the Marked"); }

    private static boolean has(ItemStack s, String key) {
        CustomData data = s.get(DataComponents.CUSTOM_DATA);
        return data != null && data.copyTag().getBooleanOr(key, false);
    }
    public static boolean isGem(ItemStack s) { return !s.isEmpty() && has(s, "gold_gem"); }
    public static boolean isCompass(ItemStack s) { return !s.isEmpty() && has(s, "gold_compass"); }

    /** The one rule: nothing works unless the Gem is in the offhand. */
    public static boolean active(ServerPlayer p) {
        return p != null && p.isAlive() && !p.isRemoved() && !p.isSpectator() && isGem(p.getOffhandItem());
    }
}
