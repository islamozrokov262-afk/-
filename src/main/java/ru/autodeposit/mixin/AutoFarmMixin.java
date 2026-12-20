package ru.autodeposit.mixin;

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

    @Shadow(remap = false) private Vec3d walkTarget;

    @Inject(method = "onTick", at = @At("HEAD"), cancellable = true, remap = false)
    private void autodeposit$onTick(TickEvent event, CallbackInfo ci) {
        // ВСЕГДА уменьшаем кулдаун, даже когда isActive() == false
        AutoDepositManager.INSTANCE.tickCooldown();

        if (AutoDepositManager.INSTANCE.isActive()) {
            this.walkTarget = AutoDepositManager.INSTANCE.tick();
            ci.cancel();
        }
    }
}
