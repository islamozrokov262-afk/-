package ru.autodeposit;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.util.math.MathHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class AutoDepositManager {
    public static final AutoDepositManager INSTANCE = new AutoDepositManager();

    public enum State { IDLE, GO_TO_CHEST, OPENING, DEPOSITING, GO_BACK }
    private State state = State.IDLE;

    private boolean enabled = true;
    private BlockPos chestCenter = null;      // центр области поиска (через /autodeposit setchest)
    private int radius = 4;
    private final Set<Integer> favSlots = new HashSet<>();

    private BlockPos startPos = null;
    private List<BlockPos> chests = new ArrayList<>();
    private int chestIndex = 0;

    private int timer = 0;
    private int depositDelay = 0;
    private int idleCooldown = 0;

    public boolean isActive() {
        if (!enabled) return false;
        if (state != State.IDLE) return true;
        if (idleCooldown > 0) return false;
        return isInvFull();
    }

    // Возвращает цель ходьбы (walkTarget) или null
    public Vec3d tick() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return null;

        if (idleCooldown > 0) { idleCooldown--; return null; }

        switch (state) {
            case IDLE:
                if (!isInvFull()) return null;
                if (chestCenter == null) {
                    mc.player.sendMessage(Text.literal("§c[AutoDeposit] Сундук не отмечен: /autodeposit setchest"), true);
                    idleCooldown = 100;
                    return null;
                }
                startPos = mc.player.getBlockPos();
                chests = scan(chestCenter, radius);
                if (chests.isEmpty()) {
                    mc.player.sendMessage(Text.literal("§c[AutoDeposit] Сундуков нет в радиусе " + radius), true);
                    idleCooldown = 100;
                    return null;
                }
                Vec3d center = Vec3d.ofCenter(startPos);
                chests.sort((a, b) -> Double.compare(center.squaredDistanceTo(Vec3d.ofCenter(a)), center.squaredDistanceTo(Vec3d.ofCenter(b))));
                chestIndex = 0;
                timer = 0;
                mc.player.sendMessage(Text.literal("§a[AutoDeposit] Найдено сундуков: " + chests.size()), true);
                state = State.GO_TO_CHEST;
                return Vec3d.ofCenter(chests.get(0));

            case GO_TO_CHEST: {
                if (chests.isEmpty() || chestIndex >= chests.size()) {
                    state = State.GO_BACK;
                    timer = 0;
                    return startPos != null ? Vec3d.ofCenter(startPos) : null;
                }
                BlockPos cpos = chests.get(chestIndex);
                Vec3d target = Vec3d.ofCenter(cpos);
                double distSq = mc.player.getPos().squaredDistanceTo(target);
                timer++;
                if (distSq < 20.0 || timer > 400) {
                    timer = 0;
                    state = State.OPENING;
                    return null; // стоим, сейчас будем открывать
                }
                return target;
            }

            case OPENING: {
                BlockPos cpos = chests.get(chestIndex);
                Vec3d cvec = Vec3d.ofCenter(cpos);
                lookAt(mc, cvec);
                if (mc.currentScreen != null) {
                    depositDelay = 0;
                    state = State.DEPOSITING;
                    return null;
                }
                timer++;
                if (timer == 10) {
                    // клик по сундуку
                    if (mc.crosshairTarget instanceof BlockHitResult bhr
                            && bhr.getBlockPos().equals(cpos)) {
                        mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, bhr);
                        mc.player.swingHand(Hand.MAIN_HAND);
                    }
                }
                if (timer > 30) {
                    mc.player.sendMessage(Text.literal("§e[AutoDeposit] Не смог открыть, иду к следующему"), true);
                    nextChest(mc);
                }
                return null;
            }

            case DEPOSITING: {
                if (!(mc.currentScreen instanceof HandledScreen<?> screen)) {
                    nextChest(mc);
                    return null;
                }
                int chestSize = screen.getScreenHandler().slots.size() - 36;
                if (chestSize <= 0) {
                    mc.player.closeHandledScreen();
                    nextChest(mc);
                    return null;
                }
                // Проверка на полный сундук
                boolean chestFull = true;
                for (int i = 0; i < chestSize; i++) {
                    if (screen.getScreenHandler().slots.get(i).getStack().isEmpty()) {
                        chestFull = false;
                        break;
                    }
                }
                if (chestFull) {
                    mc.player.sendMessage(Text.literal("§e[AutoDeposit] Сундук полон"), true);
                    mc.player.closeHandledScreen();
                    nextChest(mc);
                    return null;
                }
                if (depositDelay > 0) { depositDelay--; return null; }

                int slotToDeposit = -1;
                for (int i = 0; i < 36; i++) {
                    if (favSlots.contains(i)) continue;
                    if (!mc.player.getInventory().getStack(i).isEmpty()) {
                        slotToDeposit = i;
                        break;
                    }
                }
                if (slotToDeposit == -1) {
                    mc.player.closeHandledScreen();
                    state = State.GO_BACK;
                    timer = 0;
                    return startPos != null ? Vec3d.ofCenter(startPos) : null;
                }

                int screenSlot = slotToDeposit < 9
                        ? chestSize + 27 + slotToDeposit
                        : chestSize + (slotToDeposit - 9);

                mc.interactionManager.clickSlot(
                        screen.getScreenHandler().syncId,
                        screenSlot,
                        0,
                        SlotActionType.QUICK_MOVE,
                        mc.player
                );
                depositDelay = 3;
                return null;
            }

            case GO_BACK: {
                timer++;
                if (startPos == null) { state = State.IDLE; return null; }
                Vec3d startVec = Vec3d.ofCenter(startPos);
                if (mc.player.getBlockPos().getSquaredDistance(startPos) < 4 || timer > 300) {
                    state = State.IDLE;
                    startPos = null;
                    chests.clear();
                    idleCooldown = 100;
                    mc.player.sendMessage(Text.literal("§a[AutoDeposit] Вернулся, продолжаю фарм"), true);
                    return null;
                }
                return startVec;
            }
        }
        return null;
    }

    private void nextChest(MinecraftClient mc) {
        chestIndex++;
        if (chestIndex < chests.size()) {
            timer = 0;
            state = State.GO_TO_CHEST;
        } else {
            chestIndex = 0;
            chests.clear();
            state = State.GO_BACK;
            timer = 0;
        }
    }

    private boolean isInvFull() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return false;
        int empty = 0;
        for (int i = 0; i < 36; i++) {
            if (mc.player.getInventory().getStack(i).isEmpty()) empty++;
        }
        if (empty > 3) return false;
        for (int i = 0; i < 36; i++) {
            if (!favSlots.contains(i) && !mc.player.getInventory().getStack(i).isEmpty()) return true;
        }
        return false;
    }

    private List<BlockPos> scan(BlockPos center, int r) {
        MinecraftClient mc = MinecraftClient.getInstance();
        List<BlockPos> list = new ArrayList<>();
        for (int x = -r; x <= r; x++)
            for (int y = -r; y <= r; y++)
                for (int z = -r; z <= r; z++) {
                    BlockPos pos = center.add(x, y, z);
                    Block b = mc.world.getBlockState(pos).getBlock();
                    if (isContainer(b)) list.add(pos);
                }
        return list;
    }

    private boolean isContainer(Block b) {
        return b == Blocks.CHEST || b == Blocks.TRAPPED_CHEST || b == Blocks.BARREL
                || b == Blocks.SHULKER_BOX || b == Blocks.WHITE_SHULKER_BOX
                || b == Blocks.ORANGE_SHULKER_BOX || b == Blocks.MAGENTA_SHULKER_BOX
                || b == Blocks.LIGHT_BLUE_SHULKER_BOX || b == Blocks.YELLOW_SHULKER_BOX
                || b == Blocks.LIME_SHULKER_BOX || b == Blocks.PINK_SHULKER_BOX
                || b == Blocks.GRAY_SHULKER_BOX || b == Blocks.LIGHT_GRAY_SHULKER_BOX
                || b == Blocks.CYAN_SHULKER_BOX || b == Blocks.PURPLE_SHULKER_BOX
                || b == Blocks.BLUE_SHULKER_BOX || b == Blocks.BROWN_SHULKER_BOX
                || b == Blocks.GREEN_SHULKER_BOX || b == Blocks.RED_SHULKER_BOX
                || b == Blocks.BLACK_SHULKER_BOX;
    }

    private void lookAt(MinecraftClient mc, Vec3d target) {
        Vec3d eyes = mc.player.getEyePos();
        double dx = target.x - eyes.x, dy = target.y - eyes.y, dz = target.z - eyes.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, dist));
        mc.player.setYaw(MathHelper.lerp(0.4f, mc.player.getYaw(), yaw));
        mc.player.setPitch(MathHelper.lerp(0.4f, mc.player.getPitch(), pitch));
    }

    // ---------- Команды ----------

    public void setChestFromLook() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.crosshairTarget == null) return;
        if (mc.crosshairTarget.getType() == HitResult.Type.BLOCK) {
            BlockPos pos = ((BlockHitResult) mc.crosshairTarget).getBlockPos();
            chestCenter = pos;
            mc.player.sendMessage(Text.literal("§a[AutoDeposit] Центр: " + pos.toShortString()), true);
        } else {
            mc.player.sendMessage(Text.literal("§c[AutoDeposit] Посмотри на сундук"), true);
        }
    }

    public void toggleEnabled() {
        enabled = !enabled;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null)
            mc.player.sendMessage(Text.literal("§a[AutoDeposit] " + (enabled ? "ВКЛ" : "ВЫКЛ")), true);
    }

    public void reset() {
        state = State.IDLE;
        startPos = null;
        chests.clear();
        chestIndex = 0;
        idleCooldown = 0;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null)
            mc.player.sendMessage(Text.literal("§a[AutoDeposit] Сброшено"), true);
    }

    public void setRadius(int r) {
        radius = r;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player != null)
            mc.player.sendMessage(Text.literal("§a[AutoDeposit] Радиус: " + r), true);
    }

    public void toggleFav(int slot) {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (favSlots.contains(slot)) {
            favSlots.remove(slot);
            if (mc.player != null)
                mc.player.sendMessage(Text.literal("§e[AutoDeposit] Слот " + slot + " убран из избранного"), true);
        } else {
            favSlots.add(slot);
            if (mc.player != null)
                mc.player.sendMessage(Text.literal("§a[AutoDeposit] Слот " + slot + " в избранном"), true);
        }
    }
}
