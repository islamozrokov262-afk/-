package ru.autodeposit;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;

public class AutoDepositMod implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("autodeposit")
                    .then(ClientCommandManager.literal("setchest").executes(ctx -> {
                        AutoDepositManager.INSTANCE.setChestFromLook();
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("toggle").executes(ctx -> {
                        AutoDepositManager.INSTANCE.toggleEnabled();
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("reset").executes(ctx -> {
                        AutoDepositManager.INSTANCE.reset();
                        return 1;
                    }))
                    .then(ClientCommandManager.literal("radius")
                            .then(ClientCommandManager.argument("r", com.mojang.brigadier.arguments.IntegerArgumentType.integer(2, 16))
                                    .executes(ctx -> {
                                        int r = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "r");
                                        AutoDepositManager.INSTANCE.setRadius(r);
                                        return 1;
                                    })))
                    .then(ClientCommandManager.literal("fav")
                            .then(ClientCommandManager.argument("slot", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 35))
                                    .executes(ctx -> {
                                        int s = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "slot");
                                        AutoDepositManager.INSTANCE.toggleFav(s);
                                        return 1;
                                    }))));
        });
    }
}
