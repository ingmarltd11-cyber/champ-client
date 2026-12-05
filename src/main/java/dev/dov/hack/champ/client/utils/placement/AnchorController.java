package dev.dov.hack.champ.client.utils.placement;

import dev.dov.hack.champ.client.MinecraftAccess;
import dev.dov.hack.champ.client.event.interaction.ItemUseEvent;
import dev.dov.hack.champ.client.keyboard.KeybindingCache;
import dev.dov.hack.champ.client.render.bridge.MinecraftRenderState;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.FloatRangeSetting;
import dev.dov.hack.champ.client.settings.HotbarSlotsSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.settings.ItemListSetting;
import dev.dov.hack.champ.client.settings.Setting;
import dev.dov.hack.champ.client.utils.MathRng;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.packet.s2c.play.BlockUpdateS2CPacket;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;

public class AnchorController implements MinecraftAccess {
    private static final int PLACEMENT_CONFIRMATION_TICKS = 20;
    private static final int MAX_ANCHOR_CHARGES = 4;
    private static final int EXPLOSION_EFFECT_WINDOW_TICKS = 20;
    private static final int DETONATION_RETRY_TICKS = 20;
    private static final List<Item> DEFAULT_WHITELIST = List.of(
            Items.RESPAWN_ANCHOR, Items.GLOWSTONE, Items.WOODEN_SWORD, Items.STONE_SWORD, Items.IRON_SWORD, Items.GOLDEN_SWORD, Items.DIAMOND_SWORD, Items.NETHERITE_SWORD);

    private final Predicate<Object> visibleWhen;
    public final BooleanSetting autoCharge;
    public final IntSetting chargeChance;
    public final FloatRangeSetting charges;
    public final FloatRangeSetting glowstoneDelay;
    public final IntSetting glowstoneChance;
    public final BooleanSetting autoExplode;
    public final IntSetting explodeSlot;
    public final FloatRangeSetting explodeDelay;
    public final IntSetting explodeChance;
    public final BooleanSetting safeAnchor;
    public final FloatRangeSetting safeBlockDelay;
    public final ItemListSetting itemWhitelist;
    public final HotbarSlotsSetting hotbarWhitelist;
    public final FloatRangeSetting switchDelay;
    public final IntSetting switchChance;

    private int switchTicks;
    private int glowstoneTicks;
    private int explodeTicks;
    private int safetyTicks;
    private boolean triggerHeld;
    private boolean interacting;
    private boolean restoreUseKey;
    private int selectedAutomationSlot;
    private BlockPos pendingSafetyAnchor;
    private BlockPos safetyAnchor;
    private boolean safetyBlockPlaced;
    private BlockPos recentExplodedAnchor;
    private int recentDetonationTick;
    private BlockPos chargeTarget;
    private int targetCharges;
    private volatile BlockPos pendingPlacement;
    private volatile BlockPos rejectedPlacement;
    private int placementTick;
    private Vec3d lastExplosionPosition;
    private int lastExplosionTick;

    public AnchorController(Predicate<Object> visibleWhen, BooleanSetting safeAnchor, FloatRangeSetting safeBlockDelay) {
        autoCharge = new BooleanSetting("Auto Charge", true);
        chargeChance = new IntSetting("Charge Chance", 100, 0, 100, "%");
        charges = new FloatRangeSetting("Classic Charges", 1.0F, 1.0F, 1.0F, 4.0F, 1.0F, " charges");
        glowstoneDelay = new FloatRangeSetting("Glowstone Delay", 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        glowstoneChance = new IntSetting("Glowstone Chance", 100, 0, 100, "%");
        autoExplode = new BooleanSetting("Auto Explode", true);
        explodeSlot = new IntSetting("Classic Explode Slot", 1, 1, 9);
        explodeDelay = new FloatRangeSetting("Classic Explode Delay", 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        explodeChance = new IntSetting("Explode Chance", 100, 0, 100, "%");
        this.safeAnchor = safeAnchor;
        this.safeBlockDelay = safeBlockDelay;
        itemWhitelist = new ItemListSetting("Item Whitelist");
        hotbarWhitelist = new HotbarSlotsSetting("Hotbar Whitelist");
        switchDelay = new FloatRangeSetting("Switch Delay", 0.0F, 1.0F, 0.0F, 20.0F, 1.0F, " ticks");
        switchChance = new IntSetting("Switch Chance", 100, 0, 100, "%");
        selectedAutomationSlot = -1;
        this.visibleWhen = visibleWhen;
        for (Item item : DEFAULT_WHITELIST) {
            itemWhitelist.setEntrySelected(item, true);
        }
        autoCharge.setVisibilityPredicate(this.visibleWhen);
        chargeChance.setVisibilityPredicate(this::showChargeChance);
        charges.setVisibilityPredicate(this::showCharges);
        glowstoneDelay.setVisibilityPredicate(this::showGlowstoneDelay);
        glowstoneChance.setVisibilityPredicate(this::showGlowstoneChance);
        autoExplode.setVisibilityPredicate(this.visibleWhen);
        explodeSlot.setVisibilityPredicate(this.visibleWhen);
        explodeDelay.setVisibilityPredicate(this::showExplodeDelay);
        explodeChance.setVisibilityPredicate(this::showExplodeChance);
        switchDelay.setVisibilityPredicate(this.visibleWhen);
        switchChance.setVisibilityPredicate(this.visibleWhen);
        itemWhitelist.setVisibilityPredicate(this.visibleWhen);
        hotbarWhitelist.setVisibilityPredicate(this.visibleWhen);
    }

    public List<Setting> getSettings() {
        return List.of(autoCharge, chargeChance, charges, glowstoneDelay, glowstoneChance, autoExplode, explodeSlot, explodeDelay, explodeChance, switchDelay, switchChance, itemWhitelist, hotbarWhitelist);
    }

    public void reset() {
        triggerHeld = false;
        recentExplodedAnchor = null;
        switchTicks = 0;
        glowstoneTicks = 0;
        explodeTicks = 0;
        safetyTicks = 0;
        interacting = false;
        selectedAutomationSlot = -1;
        chargeTarget = null;
        pendingPlacement = null;
        rejectedPlacement = null;
        lastExplosionPosition = null;
        resetSafety();
    }

    
    public boolean onItemUse(ItemUseEvent.Pre event) {
        if (event.getPlayer() != CLIENT.player || event.getHand() != Hand.MAIN_HAND) {
            return false;
        }
        if (interacting || !isAllowedHeldItem()) {
            return false;
        }
        BlockHitResult hit = event.getBlockHit();
        if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }
        if (safetyAnchor != null && !hasUnchargedSafetyAnchor()) {
            resetSafety();
        }
        if (hasUnchargedSafetyAnchor() && !PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            event.cancel();
            return true;
        }
        if (event.getStack().isOf(Items.RESPAWN_ANCHOR)
                && !PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            resetDelays();
            pendingPlacement = placementPosition(hit).toImmutable();
            rejectedPlacement = null;
            placementTick = CLIENT.player.age;
            pendingSafetyAnchor = safeAnchor.getValue() ? placementPosition(hit) : null;
            safetyAnchor = null;
            safetyBlockPlaced = false;
            return false;
        }
        if (!PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            return false;
        }
        boolean needsCharge = needsMoreCharges(hit.getBlockPos());
        if (needsCharge && !autoCharge.getValue()) {
            return false;
        }
        if (!needsCharge && !autoExplode.getValue()) {
            return false;
        }
        event.cancel();
        return true;
    }

    public void onItemUseComplete(ItemUseEvent.Post event) {
        if (event.getPlayer() != CLIENT.player || event.getHand() != Hand.MAIN_HAND || pendingSafetyAnchor == null) {
            return;
        }
        safetyAnchor = pendingSafetyAnchor;
        if (!safeAnchor.getValue() || !PlacementWorldQueries.isUnchargedRespawnAnchor(safetyAnchor)) {
            safetyAnchor = null;
        }
        pendingSafetyAnchor = null;
    }

    public void onBlockUpdate(BlockUpdateS2CPacket packet) {
        BlockPos position = packet.getPos();
        if (!position.equals(pendingPlacement) && !position.equals(rejectedPlacement)) {
            return;
        }
        boolean anchorPresent = packet.getState().isOf(Blocks.RESPAWN_ANCHOR);
        CLIENT.execute(() -> applyBlockUpdate(position, anchorPresent));
    }

    public void onExplosion(Vec3d position) {
        CLIENT.execute(() -> rememberExplosion(position));
    }

    private boolean shouldDelayCharging(BlockPos position) {
        if (CLIENT.player.age - placementTick > PLACEMENT_CONFIRMATION_TICKS) {
            pendingPlacement = null;
            rejectedPlacement = null;
            return false;
        }
        if (position.equals(rejectedPlacement)) {
            return true;
        }
        return position.equals(pendingPlacement)
                && (isNearRecentExplosion(position) || wouldIntersectMovingEntity(position));
    }

    private boolean isNearRecentExplosion(BlockPos position) {
        return lastExplosionPosition != null
                && CLIENT.player.age - lastExplosionTick <= EXPLOSION_EFFECT_WINDOW_TICKS
                && lastExplosionPosition.squaredDistanceTo(Vec3d.ofCenter(position)) <= 36.0;
    }

    static boolean wouldIntersectMovingEntity(BlockPos position) {
        Box placement = new Box(position);
        for (Entity entity : CLIENT.world.getOtherEntities(CLIENT.player, placement.expand(3.0))) {
            if (!entity.isAlive() || entity.isSpectator()) {
                continue;
            }
            Vec3d displacement = entity.getEntityPos().subtract(entity.lastX, entity.lastY, entity.lastZ);
            if (entity.getBoundingBox().expand(1.0 + displacement.length() * 5.0).intersects(placement)) {
                return true;
            }
        }
        return false;
    }

    private void resetDelays() {
        switchTicks = 0;
        glowstoneTicks = 0;
        explodeTicks = 0;
        safetyTicks = 0;
    }

    public void onInputPre(boolean pressed, boolean customKey) {
        if (!pressed || CLIENT.player == null || CLIENT.world == null || MinecraftRenderState.getScreen() != null) {
            if (triggerHeld) reset();
            return;
        }
        boolean justPressed = !triggerHeld;
        triggerHeld = true;
        if (recentExplodedAnchor != null && !PlacementWorldQueries.isBlock(recentExplodedAnchor, Blocks.RESPAWN_ANCHOR)) {
            recentExplodedAnchor = null;
        }
        if (!isAllowedHeldItem()) return;
        if (customKey && justPressed && CLIENT.player.getMainHandStack().isOf(Items.RESPAWN_ANCHOR)
                && CLIENT.crosshairTarget instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && !PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            BlockPos placed = placementPosition(hit);
            if (PlacementWorldQueries.interactMainHand(hit, true).isAccepted()) {
                pendingPlacement = placed;
                placementTick = CLIENT.player.age;
                if (safeAnchor.getValue()) safetyAnchor = placed;
            }
            return;
        }
        switchTicks++;
        glowstoneTicks++;
        explodeTicks++;
        if (!(CLIENT.crosshairTarget instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        if (!PlacementWorldQueries.isBlock(hit.getBlockPos(), Blocks.RESPAWN_ANCHOR)) {
            if (isHoldingSelectedGlowstone()) {
                suppressUseKey();
            }
            return;
        }
        if (hit.getBlockPos().equals(recentExplodedAnchor) && CLIENT.player.age - recentDetonationTick <= DETONATION_RETRY_TICKS) {
            suppressUseKey();
            return;
        }
        suppressUseKey();
        if (!ensureSafety(hit.getBlockPos())) return;
        if (needsMoreCharges(hit.getBlockPos())) {
            chargeAnchor(hit);
        } else {
            explodeAnchor(hit);
        }
    }

    private void chargeAnchor(BlockHitResult hit) {
        if (!passesChance(chargeChance.getValue())) {
            return;
        }
        if (switchTicks < sampleDelay(switchDelay)) {
            return;
        }
        if (!CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            if (!passesChance(switchChance.getValue())) {
                return;
            }
            switchTicks = 0;
            InventoryItems.selectItemFromHotbar(Items.GLOWSTONE);
            selectedAutomationSlot = CLIENT.player.getInventory().getSelectedSlot();
        }
        if (!autoCharge.getValue() || !CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE)) {
            return;
        }
        if (glowstoneTicks < sampleDelay(glowstoneDelay) || shouldDelayCharging(hit.getBlockPos())) {
            return;
        }
        if (!passesChance(glowstoneChance.getValue())) {
            return;
        }
        glowstoneTicks = 0;
        explodeTicks = 0;
        switchTicks = 0;
        interact(hit);
    }

    private void explodeAnchor(BlockHitResult hit) {
        int slot = explodeSlot.getValue() - 1;
        if (CLIENT.player.getInventory().getSelectedSlot() != slot) {
            if (switchTicks < sampleDelay(switchDelay) || !passesChance(switchChance.getValue())) {
                return;
            }
            switchTicks = 0;
            InventoryItems.selectHotbarSlot(slot);
            selectedAutomationSlot = slot;
        }
        if (CLIENT.player.getInventory().getSelectedSlot() != slot || !autoExplode.getValue()) {
            return;
        }
        if (explodeTicks < sampleDelay(explodeDelay) || !passesChance(explodeChance.getValue())) {
            return;
        }
        explodeTicks = 0;
        interact(hit);
        recentExplodedAnchor = hit.getBlockPos();
        recentDetonationTick = CLIENT.player.age;
    }

    public void onInputPost() {
        if (!restoreUseKey) {
            return;
        }
        restoreUseKey = false;
        if (MinecraftRenderState.getScreen() == null && KeybindingCache.isPressed(CLIENT.options.useKey)) {
            CLIENT.options.useKey.setPressed(true);
        }
    }

    private void suppressUseKey() {
        restoreUseKey = true;
        CLIENT.options.useKey.setPressed(false);
    }

    private void interact(BlockHitResult hit) {
        interacting = true;
        suppressUseKey();
        PlacementWorldQueries.interactMainHand(hit, true);
        interacting = false;
    }

    public boolean ensureSafety(BlockPos position) {
        if (!safeAnchor.getValue()) return true;
        if (!position.equals(safetyAnchor)) {
            safetyAnchor = position.toImmutable();
            safetyTicks = 0;
            safetyBlockPlaced = false;
        }
        if (safetyBlockPlaced) return true;
        if (safetyTicks++ >= sampleDelay(safeBlockDelay)) secureAnchor();
        return false;
    }

    private void secureAnchor() {
        Vec3d delta = CLIENT.player.getEntityPos().subtract(Vec3d.ofCenter(safetyAnchor));
        int dx = (int) Math.signum(delta.x), dz = (int) Math.signum(delta.z);
        BlockPos shield = Math.abs(delta.x) >= Math.abs(delta.z)
                ? safetyAnchor.add(dx, 0, 0) : safetyAnchor.add(0, 0, dz);
        if (shield.equals(safetyAnchor)) return;
        if (CLIENT.world.getBlockState(shield).isFullCube(CLIENT.world, shield)) {
            safetyBlockPlaced = true;
            return;
        }
        if (!BlockPlacement.isReplaceable(shield) || BlockPlacement.hasBlockingEntity(new Box(shield))) return;
        PlacementTarget placement = BlockPlacement.find(shield, true, false, false, safetyAnchor);
        if (placement != null && !placement.hitResult().getBlockPos().equals(safetyAnchor)
                && CLIENT.player.canInteractWithBlockAt(placement.hitResult().getBlockPos(), 0.0)) {
            placeSafetyBlock(placement.hitResult());
            safetyBlockPlaced = CLIENT.world.getBlockState(shield).isFullCube(CLIENT.world, shield);
        }
    }

    private void placeSafetyBlock(BlockHitResult hit) {
        int slot = InventoryItems.findStackInHotbar(AnchorController::isSafetyBlock);
        if (slot == -1) {
            return;
        }
        InventoryItems.selectHotbarSlot(slot);
        selectedAutomationSlot = slot;
        if (!isSafetyBlock(CLIENT.player.getMainHandStack())) {
            return;
        }
        interacting = true;
        suppressUseKey();
        ActionResult result = PlacementWorldQueries.interactMainHand(hit, true);
        interacting = false;
        safetyBlockPlaced = result.isAccepted();
    }

    public boolean isInteracting() {
        return interacting;
    }

    private boolean hasUnchargedSafetyAnchor() {
        return safetyAnchor != null && PlacementWorldQueries.isUnchargedRespawnAnchor(safetyAnchor);
    }

    private void resetSafety() {
        pendingSafetyAnchor = null;
        safetyAnchor = null;
        safetyBlockPlaced = false;
        safetyTicks = 0;
    }

    static BlockPos placementPosition(BlockHitResult hit) {
        return new ItemPlacementContext(CLIENT.player, Hand.MAIN_HAND, CLIENT.player.getMainHandStack(), hit).getBlockPos();
    }

    private boolean needsMoreCharges(BlockPos position) {
        int currentCharges = CLIENT.world.getBlockState(position).get(RespawnAnchorBlock.CHARGES);
        if (currentCharges == 0) {
            chargeTarget = null;
            return true;
        }
        if (!autoCharge.getValue()) {
            return false;
        }
        if (!position.equals(chargeTarget)) {
            chargeTarget = position.toImmutable();
            int minimum = Math.round(charges.getLower());
            int maximum = Math.round(charges.getUpper());
            targetCharges = Math.clamp((long) MathRng.randomInt(minimum, maximum + 1), 1, MAX_ANCHOR_CHARGES);
        }
        return currentCharges < targetCharges;
    }

    private boolean isHoldingSelectedGlowstone() {
        return selectedAutomationSlot != -1
                && CLIENT.player.getInventory().getSelectedSlot() == selectedAutomationSlot
                && CLIENT.player.getMainHandStack().isOf(Items.GLOWSTONE);
    }

    private boolean isAllowedHeldItem() {
        if (selectedAutomationSlot != -1 && CLIENT.player.getInventory().getSelectedSlot() == selectedAutomationSlot) {
            return true;
        }
        return itemWhitelist.acceptsHeldItem() && hotbarWhitelist.permitsCurrentSlot();
    }

    private static int sampleDelay(FloatRangeSetting setting) {
        return Math.max(0, Math.round(setting.sampleGaussian()));
    }

    private static boolean passesChance(int percent) {
        return percent >= 100 || MathRng.randomInt(1, 100) <= percent;
    }

    static boolean isSafetyBlock(ItemStack stack) {
        return stack.getItem() instanceof net.minecraft.item.BlockItem item && !stack.isOf(Items.RESPAWN_ANCHOR)
                && item.getBlock().getDefaultState().isFullCube(net.minecraft.world.EmptyBlockView.INSTANCE, BlockPos.ORIGIN);
    }

    private void rememberExplosion(Vec3d position) {
        if (CLIENT.player == null) {
            return;
        }
        lastExplosionPosition = position;
        lastExplosionTick = CLIENT.player.age;
    }

    private void applyBlockUpdate(BlockPos position, boolean anchorPresent) {
        if (!position.equals(pendingPlacement) && !position.equals(rejectedPlacement)) {
            return;
        }
        pendingPlacement = null;
        rejectedPlacement = anchorPresent ? null : position;
    }

    private boolean showExplodeChance(Object context) { return visibleWhen.test(context) && autoExplode.getValue(); }
    private boolean showExplodeDelay(Object context) { return visibleWhen.test(context) && autoExplode.getValue(); }
    private boolean showGlowstoneChance(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
    private boolean showGlowstoneDelay(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
    private boolean showCharges(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
    private boolean showChargeChance(Object context) { return visibleWhen.test(context) && autoCharge.getValue(); }
}
