package ru.autodeposit.mixin;

import aethereal.event.InputEvent;
import aethereal.event.TickEvent;
import aethereal.module.misc.AutoFarm;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.autodeposit.AutoDepositManager;

@Mixin(AutoFarm.class)
public abstract class AutoFarmMixin {

    @Shadow private Vec3d walkTarget;
    @Shadow private net.minecraft.util.math.BlockPos breakingBlockPos;

    @Inject(method = "onTick", at = @At("HEAD"), cancellable = true)
    private void autodeposit$onTick(TickEvent event, CallbackInfo ci) {
        if (AutoDepositManager.INSTANCE.isActive()) {
            Vec3d target = AutoDepositManager.INSTANCE.tick();
            this.walkTarget = target;
            ci.cancel();
        }
    }

    @Inject(method = "onInput", at = @At("HEAD"), cancellable = true)
    private void autodeposit$onInput(InputEvent event, CallbackInfo ci) {
        // Не блокируем — пусть AutoFarm сам двигает игрока к нашему walkTarget
    }
}
