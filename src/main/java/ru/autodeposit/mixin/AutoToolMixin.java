package ru.autodeposit.mixin;

import aethereal.event.TickEvent;
import aethereal.module.misc.AutoFarm;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.AxeItem;
import net.minecraft.item.HoeItem;
import net.minecraft.item.ItemStack;
import net.minecraft.item.SwordItem;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(AutoFarm.class)
public abstract class AutoToolMixin {

    @Shadow(remap = false) private List<BlockPos> cachedMature;
    @Shadow(remap = false) private List<BlockPos> cachedPlantable;

    private int autodeposit$savedSlot = -1;
    private int autodeposit$lastToolSlot = -1;

    @Inject(method = "onTick", at = @At("HEAD"), remap = false)
    private void autodeposit$autoTool(TickEvent event, CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;

        boolean hasMelon = false;
        boolean hasVeggies = false;

        for (BlockPos pos : this.cachedMature) {
            Block b = mc.world.getBlockState(pos).getBlock();
            if (b == Blocks.MELON || b == Blocks.PUMPKIN) {
                hasMelon = true;
            } else if (b == Blocks.WHEAT || b == Blocks.CARROTS
                    || b == Blocks.POTATOES || b == Blocks.BEETROOTS
                    || b == Blocks.NETHER_WART) {
                hasVeggies = true;
            }
        }

        int targetSlot = -1;
        if (hasMelon) {
            targetSlot = this.autodeposit$findTool(mc.player, AxeItem.class);
        } else if (hasVeggies) {
            targetSlot = this.autodeposit$findTool(mc.player, HoeItem.class);
        }

        if (targetSlot != -1) {
            int current = mc.player.getInventory().selectedSlot;
            if (current != targetSlot) {
                if (this.autodeposit$savedSlot == -1) this.autodeposit$savedSlot = current;
                mc.player.getInventory().selectedSlot = targetSlot;
                this.autodeposit$lastToolSlot = targetSlot;
            }
        } else if (this.autodeposit$savedSlot != -1
                && this.cachedMature.isEmpty()
                && this.cachedPlantable.isEmpty()) {
            if (mc.player.getInventory().selectedSlot == this.autodeposit$lastToolSlot) {
                mc.player.getInventory().selectedSlot = this.autodeposit$savedSlot;
            }
            this.autodeposit$savedSlot = -1;
            this.autodeposit$lastToolSlot = -1;
        }
    }

    private int autodeposit$findTool(ClientPlayerEntity player, Class<?> toolClass) {
        int bestSlot = -1;
        int bestFortune = -1;

        for (int i = 0; i < 9; i++) {
            ItemStack stack = player.getInventory().getStack(i);
            if (toolClass.isInstance(stack.getItem())) {
                int fortune = autodeposit$getFortuneLevel(stack);
                if (fortune > bestFortune) {
                    bestFortune = fortune;
                    bestSlot = i;
                }
            }
        }
        return bestSlot;
    }

    private int autodeposit$getFortuneLevel(ItemStack stack) {
        RegistryEntry<Enchantment> fortuneEntry = Registries.ENCHANTMENT
                .getEntry(Enchantments.FORTUNE)
                .orElse(null);
        if (fortuneEntry == null) return 0;
        return EnchantmentHelper.getLevel(fortuneEntry, stack);
    }
}
