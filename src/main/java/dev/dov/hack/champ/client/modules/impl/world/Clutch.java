package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.modules.ModuleManager;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.ChoiceSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.settings.RegistryListSetting;
import java.util.List;
import net.minecraft.block.Block;
import net.minecraft.registry.Registries;
import net.minecraft.block.FallingBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.c2s.play.PlayerMoveC2SPacket;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;

public final class Clutch extends Module {
    private final IntSetting predictionTicks = new IntSetting("Look Ahead", 5, 1, 12, " ticks");
    private final IntSetting minDrop = new IntSetting("Minimum Drop", 2, 1, 8, " blocks");
    private final IntSetting delay = new IntSetting("Place Delay", 1, 0, 20, " ticks");
    private final BooleanSetting limit = new BooleanSetting("Limit Placements", false);
    private final IntSetting maxBlocks = new IntSetting("Block Limit", 8, 1, 64, v -> limit.getValue());
    private final BooleanSetting voidOnly = new BooleanSetting("Only Over Void", false);
    private final ChoiceSetting filter = new ChoiceSetting("Block Filter", "Off", "Off", "Whitelist", "Blacklist");
    private final RegistryListSetting<Block> blocks = new RegistryListSetting<>("Blocks", () -> Registries.BLOCK, v -> !filter.isSelected("Off"));
    private final BooleanSetting silent = new BooleanSetting("Silent Aim", false);
    private final BooleanSetting autoSlot = new BooleanSetting("Auto Select Blocks", true);
    private final BooleanSetting restore = new BooleanSetting("Restore Slot", true);
    private ClientPlayerEntity lastPlayer;
    private int lastAttempt;
    private int placements;

    public Clutch() {
        super(new ModuleInfo("Clutch", "Catch a predicted fall by placing a block beneath you.", ModuleCategory.WORLD));
    }

    @Override public void onDisable() {
        lastPlayer = null;
        super.onDisable();
    }

    @Subscribe
    private void onTick(ClientTickEvent event) {
        if (isOutsideWorld() || client.currentScreen != null || !client.isWindowFocused()) return;
        var player = client.player;
        if (client.interactionManager == null || player.isSpectator() || !player.isAlive()
            || player.getAbilities().flying || player.isGliding() || player.hasVehicle()
            || player.isTouchingWater() || player.isInLava() || player.isClimbing()
            || player.isUsingItem()) return;
        if (lastPlayer != player) {
            lastPlayer = player;
            lastAttempt = -100;
            placements = 0;
        }
        if (limit.getValue() && placements >= Math.clamp(maxBlocks.getValue(), 1, 64)) return;
        if (player.age - lastAttempt <= Math.clamp(delay.getValue(), 0, 20)) return;
        if (player.isOnGround() || player.getVelocity().y >= 0) return;

        if (ModuleManager.find(Scaffold.class).map(Module::isEnabled).orElse(false)) return;

        var inventory = player.getInventory();
        int original = inventory.getSelectedSlot();
        int slot = original;
        if (!buildingBlock(inventory.getStack(slot))) {
            if (!autoSlot.getValue()) return;
            for (slot = 0; slot < 9 && !buildingBlock(inventory.getStack(slot)); slot++) {}
            if (slot == 9) return;
        }
        var hit = predict(inventory.getStack(slot));
        if (hit == null) return;

        lastAttempt = player.age;
        float oldYaw = player.getYaw();
        float oldPitch = player.getPitch();
        Vec3d delta = hit.getPos().subtract(player.getEyePos());
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength()));
        inventory.setSelectedSlot(slot);
        if (!silent.getValue()) {
            player.setYaw(yaw);
            player.setPitch(pitch);
        }
        look(player, yaw, pitch);
        try {
            var result = client.interactionManager.interactBlock(player, Hand.MAIN_HAND, hit);
            if (result.isAccepted()) {
                player.swingHand(Hand.MAIN_HAND);
                var placed = client.world.getBlockState(hit.getBlockPos().offset(hit.getSide()));
                if (!placed.isReplaceable()) placements++;
            }
        } finally {
            if (silent.getValue()) look(player, oldYaw, oldPitch);
            if (restore.getValue()) inventory.setSelectedSlot(original);
        }
    }

    private static void look(ClientPlayerEntity player, float yaw, float pitch) {
        player.networkHandler.sendPacket(new PlayerMoveC2SPacket.LookAndOnGround(
            yaw, pitch, player.isOnGround(), player.horizontalCollision));
    }

    private boolean buildingBlock(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof BlockItem item
            && (filter.isSelected("Off") || filter.isSelected("Whitelist") == blocks.isEntrySelected(item.getBlock()))
            && !(item.getBlock() instanceof FallingBlock)
            && item.getBlock().getDefaultState().isFullCube(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
    }

    private BlockHitResult predict(ItemStack stack) {
        var player = client.player;
        Box box = player.getBoundingBox();
        Vec3d velocity = player.getVelocity();
        double initialY = box.minY;
        BlockHitResult candidate = null;
        int ticks = Math.clamp(predictionTicks.getValue(), 1, 12);
        double minDrop = Math.clamp(this.minDrop.getValue(), 1, 8);
        for (int tick = 0; tick < ticks; tick++) {
            Vec3d step = Entity.adjustMovementForCollisions(player, velocity, box, client.world, List.of());
            box = box.offset(step);
            boolean landed = velocity.y < 0 && step.y > velocity.y + 1e-6;
            if (landed && player.fallDistance + initialY - box.minY < minDrop) return null;
            if (candidate == null && step.y < 0) {
                int y = MathHelper.floor(box.minY + 0.001) - 1;
                // At high speed, also inspect each layer crossed during this tick.
                int highest = MathHelper.floor(box.minY - step.y + 0.001) - 1;
                for (int layer = highest; layer >= Math.max(y, highest - 8); layer--) {
                    double fraction = step.y < 0 ? Math.clamp((layer + 1 - (box.minY - step.y)) / step.y, 0, 1) : 1;
                    Box footprint = box.offset(step.x * (fraction - 1), 0, step.z * (fraction - 1));
                    candidate = findPlacement(client, stack, footprint, layer, voidOnly.getValue());
                    if (candidate != null) break;
                }
            }
            if (candidate != null && player.fallDistance + initialY - box.minY >= minDrop) return candidate;
            if (landed) break;
            velocity = new Vec3d(step.x * 0.91, ((landed ? 0 : step.y) - player.getFinalGravity()) * 0.98, step.z * 0.91);
        }
        if (candidate != null) {
            double remaining = minDrop - player.fallDistance - initialY + box.minY;
            if (remaining > 0 && Entity.adjustMovementForCollisions(player, new Vec3d(0, -remaining, 0),
                box, client.world, List.of()).y <= -remaining) return candidate;
        }
        return null;
    }

    private static BlockHitResult findPlacement(MinecraftClient client, ItemStack stack, Box box, int y, boolean voidOnly) {
        var player = client.player;
        var world = client.world;
        Vec3d eye = player.getEyePos();
        double best = Math.pow(player.getBlockInteractionRange(), 2);
        BlockHitResult chosen = null;
        for (int x = MathHelper.floor(box.minX + 0.001); x <= MathHelper.floor(box.maxX - 0.001); x++) {
            for (int z = MathHelper.floor(box.minZ + 0.001); z <= MathHelper.floor(box.maxZ - 0.001); z++) {
                BlockPos target = new BlockPos(x, y, z);
                if (!world.isInBuildLimit(target) || !world.getWorldBorder().contains(target)
                    || !world.getBlockState(target).isReplaceable()
                    || player.getBoundingBox().intersects(new Box(target))) continue;
                if (voidOnly) {
                    if (!world.isChunkLoaded(target)) continue;
                    Vec3d start = Vec3d.ofBottomCenter(target);
                    var below = world.raycast(new RaycastContext(start, new Vec3d(start.x, world.getBottomY() - 1, start.z),
                        RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, player));
                    if (below.getType() != HitResult.Type.MISS) continue;
                }
                for (Direction side : Direction.values()) {
                    BlockPos anchor = target.offset(side.getOpposite());
                    if (world.getBlockState(anchor).isAir()) continue;
                    Vec3d inside = Vec3d.ofCenter(anchor).add(Vec3d.of(side.getVector()).multiply(0.499));
                    if (eye.squaredDistanceTo(inside) > best + 0.01) continue;
                    var hit = world.raycast(new RaycastContext(eye, inside, RaycastContext.ShapeType.OUTLINE,
                        RaycastContext.FluidHandling.NONE, player));
                    if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(anchor) || hit.getSide() != side) continue;
                    double distance = eye.squaredDistanceTo(hit.getPos());
                    var context = new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit);
                    if (distance <= best && context.canPlace() && context.getBlockPos().equals(target)) {
                        chosen = hit;
                        best = distance;
                    }
                }
            }
        }
        return chosen;
    }
}
