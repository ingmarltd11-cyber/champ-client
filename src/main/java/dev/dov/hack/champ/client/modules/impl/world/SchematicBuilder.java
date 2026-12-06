package dev.dov.hack.champ.client.modules.impl.world;

import dev.dov.hack.champ.client.event.Subscribe;
import dev.dov.hack.champ.client.event.lifecycle.ClientTickEvent;
import dev.dov.hack.champ.client.modules.Module;
import dev.dov.hack.champ.client.modules.ModuleCategory;
import dev.dov.hack.champ.client.modules.ModuleInfo;
import dev.dov.hack.champ.client.settings.BooleanSetting;
import dev.dov.hack.champ.client.settings.IntSetting;
import dev.dov.hack.champ.client.utils.items.InventoryItems;
import dev.dov.hack.champ.client.utils.placement.BlockPlacement;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.block.Blocks;
import net.minecraft.block.BlockState;
import net.minecraft.item.*;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.*;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.state.property.Properties;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.state.property.Property;
import net.minecraft.entity.player.PlayerInventory;

public final class SchematicBuilder extends Module {
    private final IntSetting delay = new IntSetting("Tick Delay", 3, 1, 40, " ticks");
    private final BooleanSetting fluids = new BooleanSetting("Place Water & Lava", false);
    private final BooleanSetting tnt = new BooleanSetting("Place TNT", false);
    private final BooleanSetting states = new BooleanSetting("Repeaters & Comparators", true);
    private final BooleanSetting levers = new BooleanSetting("Flip Levers On", false);
    private final BooleanSetting switchBack = new BooleanSetting("Switch Back", true);
    private final BooleanSetting walk = new BooleanSetting("Walk With Baritone", false);
    private final BooleanSetting feedback = new BooleanSetting("Chat Feedback", true);
    private final BooleanSetting restock = new BooleanSetting("Use Inventory Materials", true);
    private final BooleanSetting machineLast = new BooleanSetting("Pistons & Observers Last", true);
    private final BooleanSetting keepTotem = new BooleanSetting("Keep Totem In Offhand", false);

    private Method schematicWorld, placementManager;
    private World session;
    private Object lastPlacement, pathProcess;
    private BlockPos destination;
    private int ticks, regionIndex, pathAge;
    private long index;
    private String status = "";

    public SchematicBuilder() {
        super(new ModuleInfo("Auto Schematic Builder", "Build the selected Litematica placement from available hotbar materials.", ModuleCategory.WORLD));
    }

    private void report(String message) {
        if (!message.equals(status) && feedback.getValue() && client.player != null)
            client.player.sendMessage(Text.literal("[Champ] " + message), false);
        status = message;
    }

    @Override public void onEnable() {
        super.onEnable();
        try {
            schematicWorld = Class.forName("fi.dy.masa.litematica.world.SchematicWorldHandler").getMethod("getSchematicWorld");
            placementManager = Class.forName("fi.dy.masa.litematica.data.DataManager").getMethod("getSchematicPlacementManager");
        } catch (ReflectiveOperationException | LinkageError error) {
            report("Auto Schematic Builder requires a compatible Litematica installation.");
            setEnabled(false);
        }
    }

    private record Region(BlockPos min, BlockPos max) {
        boolean contains(BlockPos p) {
            return p.getX() >= min.getX() && p.getX() <= max.getX()
                    && p.getY() >= min.getY() && p.getY() <= max.getY()
                    && p.getZ() >= min.getZ() && p.getZ() <= max.getZ();
        }
        long width() { return 1L + max.getX()-min.getX(); }
        long depth() { return 1L + max.getZ()-min.getZ(); }
        long size() { return width()*depth()*(1L+max.getY()-min.getY()); }
        BlockPos at(long n) {
            return min.add((int)(n%width()), (int)(n/(width()*depth())), (int)(n/width()%depth()));
        }
    }

    private List<Region> regions(Object placement) throws ReflectiveOperationException {
        Class<?> required = Class.forName("fi.dy.masa.litematica.schematic.placement.SubRegionPlacement$RequiredEnabled");
        Object enabled = required.getField("PLACEMENT_ENABLED").get(null);
        Map<?,?> boxes = (Map<?,?>)placement.getClass().getMethod("getSubRegionBoxes",required).invoke(placement,enabled);
        List<Region> result = new ArrayList<>();
        for (Object box : boxes.values()) {
            var a = (BlockPos)box.getClass().getMethod("getPos1").invoke(box);
            var b = (BlockPos)box.getClass().getMethod("getPos2").invoke(box);
            if (a != null && b != null) result.add(new Region(
                    new BlockPos(Math.min(a.getX(),b.getX()),Math.min(a.getY(),b.getY()),Math.min(a.getZ(),b.getZ())),
                    new BlockPos(Math.max(a.getX(),b.getX()),Math.max(a.getY(),b.getY()),Math.max(a.getZ(),b.getZ()))));
        }
        return result;
    }

    @Subscribe private void tick(ClientTickEvent event) {
        if (session != client.world) {
            stopWalking();
            session = client.world;
            lastPlacement = null;
        }
        if (isOutsideWorld() || client.interactionManager == null || client.currentScreen != null || client.player.isUsingItem()) return;
        if (++ticks < delay.getValue()) return;
        ticks = 0;
        try {
            var manager = placementManager.invoke(null);
            var placement = manager.getClass().getMethod("getSelectedSchematicPlacement").invoke(manager);
            if (placement != lastPlacement) {
                stopWalking();
                index = regionIndex = 0;
                lastPlacement = placement;
            }
            if (!(schematicWorld.invoke(null) instanceof BlockView blueprint) || placement == null
                    || !Boolean.TRUE.equals(placement.getClass().getMethod("isEnabled").invoke(placement))) {
                stopWalking();
                report("Select an enabled Litematica placement to build.");
                return;
            }
            var boxes = regions(placement);
            if (boxes.isEmpty()) { stopWalking(); return; }
            var eye = client.player.getEyePos();
            double reach = client.player.getBlockInteractionRange();
            int r = (int)Math.ceil(reach);
            var center = client.player.getBlockPos();
            if (keepTotem.getValue() && equipTotem()) return;
            if (buildNearby(boxes, blueprint, center, eye, reach, r, false)
                    || machineLast.getValue() && buildNearby(boxes, blueprint, center, eye, reach, r, true)) {
                stopWalking();
                report("Building the selected placement.");
                return;
            }
            if (walk.getValue()) seekWork(boxes,blueprint);
            else stopWalking();
        } catch (ReflectiveOperationException | LinkageError error) {
            report("The installed Litematica version could not supply the selected placement.");
            setEnabled(false);
        }
    }

    private boolean buildNearby(List<Region> boxes, BlockView blueprint, BlockPos center, Vec3d eye,
                                double reach, int radius, boolean machinePass) {
        for (int y = -radius; y <= radius; y++) {
            for (var pos : BlockPos.iterate(center.add(-radius,y,-radius), center.add(radius,y,radius))) {
                if (eye.squaredDistanceTo(Vec3d.ofCenter(pos)) > reach * reach) continue;
                if (boxes.stream().noneMatch(box -> box.contains(pos))) continue;
                BlockState wanted = blueprint.getBlockState(pos);
                boolean machine = wanted.isOf(Blocks.PISTON) || wanted.isOf(Blocks.STICKY_PISTON) || wanted.isOf(Blocks.OBSERVER);
                if (machineLast.getValue() && machine != machinePass) continue;
                if (build(pos.toImmutable(), wanted)) return true;
            }
        }
        return false;
    }

    private boolean equipTotem() {
        if (client.player.getOffHandStack().isOf(Items.TOTEM_OF_UNDYING)
                || client.player.currentScreenHandler != client.player.playerScreenHandler) return false;
        PlayerInventory inventory = client.player.getInventory();
        for (int i=0; i<36; i++) {
            if (inventory.getStack(i).isOf(Items.TOTEM_OF_UNDYING)) {
                client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId,
                        i < 9 ? i+36 : i, 40, SlotActionType.SWAP, client.player);
                return true;
            }
        }
        return false;
    }

    private boolean fetchMaterial(Item item) {
        if (!restock.getValue() || client.player.currentScreenHandler != client.player.playerScreenHandler) return false;
        PlayerInventory inventory = client.player.getInventory();
        int destination = inventory.getSelectedSlot();
        for (int i=0; i<9; i++) if (inventory.getStack(i).isEmpty()) { destination=i; break; }
        for (int i=9; i<36; i++) {
            if (inventory.getStack(i).isOf(item)) {
                client.interactionManager.clickSlot(client.player.playerScreenHandler.syncId,
                        i, destination, SlotActionType.SWAP, client.player);
                return true;
            }
        }
        return false;
    }

    private boolean orientationMatches(BlockItem block, ItemPlacementContext context, BlockState wanted) {
        BlockState prediction = block.getBlock().getPlacementState(context);
        if (prediction == null || prediction.getBlock() != wanted.getBlock()) return false;
        for (Property<?> property : List.<Property<?>>of(Properties.FACING, Properties.HORIZONTAL_FACING,
                Properties.AXIS, Properties.BLOCK_HALF, Properties.SLAB_TYPE, Properties.HOPPER_FACING)) {
            if (wanted.contains(property) && !java.util.Objects.equals(wanted.get(property), prediction.get(property))) return false;
        }
        return true;
    }

    private boolean faceForPlacement(BlockItem block, ItemStack stack, BlockHitResult hit, BlockState wanted) {
        float oldYaw = client.player.getYaw(), oldPitch = client.player.getPitch();
        boolean found = false;
        try {
            for (int pitch : new int[]{0, 80, -80}) {
                for (int yaw = 0; yaw < 360; yaw += 90) {
                    client.player.setYaw(yaw);
                    client.player.setPitch(pitch);
                    if (orientationMatches(block, new ItemPlacementContext(client.player, Hand.MAIN_HAND, stack, hit), wanted)) {
                        found = true;
                        return true;
                    }
                }
            }
        } finally {
            if (!found) {
                client.player.setYaw(oldYaw);
                client.player.setPitch(oldPitch);
            }
        }
        return false;
    }

    private Item material(BlockState state) {
        if (state.isAir() || state.isOf(Blocks.TNT) && !tnt.getValue()) return Items.AIR;
        if (state.isOf(Blocks.WATER)) return fluids.getValue() && state.getFluidState().isStill() ? Items.WATER_BUCKET : Items.AIR;
        if (state.isOf(Blocks.LAVA)) return fluids.getValue() && state.getFluidState().isStill() ? Items.LAVA_BUCKET : Items.AIR;
        return state.getBlock().asItem();
    }

    private boolean build(BlockPos pos, BlockState wanted) {
        if (wanted.isAir()) return false;
        BlockState actual = client.world.getBlockState(pos);
        if (actual.getBlock() == wanted.getBlock()) {
            boolean adjust = states.getValue() && (wanted.isOf(Blocks.REPEATER) && !actual.get(Properties.DELAY).equals(wanted.get(Properties.DELAY))
                    || wanted.isOf(Blocks.COMPARATOR) && actual.get(Properties.COMPARATOR_MODE) != wanted.get(Properties.COMPARATOR_MODE));
            adjust |= levers.getValue() && wanted.isOf(Blocks.LEVER) && !actual.get(Properties.POWERED);
            if (!adjust) return false;
            var hit = new BlockHitResult(Vec3d.ofCenter(pos).add(0,.5,0),Direction.UP,pos,false);
            return BlockPlacement.canSeeHit(client.player.getEyePos(),hit) && BlockPlacement.interactMainHand(hit,true).isAccepted();
        }
        if (!actual.isReplaceable()) return false;
        Item item = material(wanted);
        if (item == Items.AIR) return false;
        int slot = InventoryItems.findStackInHotbar(stack -> stack.isOf(item));
        var support = BlockPlacement.find(pos,true);
        if (support == null) return false;
        if (slot < 0) return fetchMaterial(item);
        var hit = support.hitResult();
        var inventory = client.player.getInventory();
        var stack = inventory.getStack(slot);
        if (item instanceof BlockItem block) {
            var context = new ItemPlacementContext(client.player,Hand.MAIN_HAND,stack,hit);
            if (!context.getBlockPos().equals(pos)) return false;
            if (!orientationMatches(block, context, wanted)) return faceForPlacement(block, stack, hit, wanted);
            if (!BlockPlacement.canPlaceStack(stack,hit)) return false;
        }
        int previous = inventory.getSelectedSlot();
        InventoryItems.selectHotbarSlot(slot);
        try {
            if (item instanceof BucketItem) {
                if (!(client.crosshairTarget instanceof BlockHitResult cursor) || !cursor.getBlockPos().equals(hit.getBlockPos())
                        || cursor.getSide() != hit.getSide()) {
                    Vec3d delta = hit.getPos().subtract(client.player.getEyePos());
                    client.player.setYaw((float)Math.toDegrees(Math.atan2(-delta.x, delta.z)));
                    client.player.setPitch((float)-Math.toDegrees(Math.atan2(delta.y, delta.horizontalLength())));
                    return true;
                }
                return client.interactionManager.interactItem(client.player,Hand.MAIN_HAND).isAccepted();
            }
            return BlockPlacement.interactMainHand(hit,true).isAccepted();
        } finally {
            if (switchBack.getValue()) InventoryItems.selectHotbarSlot(previous);
        }
    }

    private void seekWork(List<Region> regions, BlockView blueprint) {
        if (destination != null && client.player.getBlockPos().getSquaredDistance(destination) > 16 && (pathAge += delay.getValue()) < 160) {
            if (client.world.getBlockState(destination).isReplaceable()) return;
        }
        stopWalking();
        for (int i=0; i<512; i++) {
            regionIndex %= regions.size();
            Region box = regions.get(regionIndex);
            if (index >= box.size()) { index=0; regionIndex++; continue; }
            var pos = box.at(index++);
            if (client.player.getBlockPos().getSquaredDistance(pos) <= 16 || !client.world.isChunkLoaded(pos)) continue;
            var item = material(blueprint.getBlockState(pos));
            if (item == Items.AIR || !client.world.getBlockState(pos).isReplaceable() || !InventoryItems.containsItemInHotbar(it -> it==item)) continue;
            try {
                var api = Class.forName("baritone.api.BaritoneAPI");
                var provider = api.getMethod("getProvider").invoke(null);
                var baritone = Class.forName("baritone.api.IBaritoneProvider").getMethod("getPrimaryBaritone").invoke(provider);
                var process = Class.forName("baritone.api.IBaritone").getMethod("getCustomGoalProcess").invoke(baritone);
                var goal = Class.forName("baritone.api.pathing.goals.GoalNear").getConstructor(BlockPos.class,int.class).newInstance(pos,2);
                Class.forName("baritone.api.process.ICustomGoalProcess").getMethod("setGoalAndPath",Class.forName("baritone.api.pathing.goals.Goal")).invoke(process,goal);
                pathProcess=process;
                destination=pos;
                report("Walking to the next part of the placement.");
            } catch (ReflectiveOperationException | LinkageError error) {
                report("Install compatible Baritone to walk between build positions.");
            }
            return;
        }
    }

    private void stopWalking() {
        if (pathProcess != null) {
            try {
                Class.forName("baritone.api.process.IBaritoneProcess").getMethod("onLostControl").invoke(pathProcess);
            } catch (ReflectiveOperationException ignored) {}
        }
        pathProcess=null;
        destination=null;
        pathAge=0;
    }
    @Override public void onDisable() {
        stopWalking();
        lastPlacement=null;
        session=null;
        ticks=regionIndex=0;
        index=0;
        status="";
        super.onDisable();
    }
}
