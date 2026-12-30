/**

  Valley Builder by dinosaurwizard

**/

package dinosaurwizard.valleybuilder.modules;

import dinosaurwizard.valleybuilder.utils.BlockPrint;
import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.events.entity.player.SendMovementPacketsEvent;
import meteordevelopment.meteorclient.events.packets.PacketEvent;
import meteordevelopment.meteorclient.events.render.Render3DEvent;
import meteordevelopment.meteorclient.renderer.ShapeMode;
import meteordevelopment.meteorclient.settings.*;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.systems.modules.combat.KillAura;
import meteordevelopment.meteorclient.systems.modules.player.AutoEat;
import meteordevelopment.meteorclient.systems.modules.player.AutoGap;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.Rotations;
import meteordevelopment.meteorclient.utils.player.SlotUtils;
import meteordevelopment.meteorclient.utils.player.SwingMode;
import meteordevelopment.meteorclient.utils.world.TickRate;
import meteordevelopment.meteorclient.utils.render.color.Color;
import meteordevelopment.meteorclient.utils.render.color.SettingColor;
import meteordevelopment.orbit.EventHandler;
import meteordevelopment.orbit.EventPriority;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerInputPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import it.unimi.dsi.fastutil.objects.ObjectOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

public class ValleyBuilder extends Module {
    private final SettingGroup sgGeneral = settings.getDefaultGroup();
    private final SettingGroup sgInventory = settings.createGroup("Inventory");
    private final SettingGroup sgPause = settings.createGroup("Pause");
    private final SettingGroup sgRender = settings.createGroup("Render");

    private final Setting<Integer> placeDelay = sgGeneral.add(new IntSetting.Builder()
        .name("place-delay")
        .description("The tick delay between placing blocks.")
        .defaultValue(1)
        .range(0, 10)
        .build()
    );

    private final Setting<Integer> placeRetryDelay = sgGeneral.add(new IntSetting.Builder()
        .name("place-retry-delay")
        .description("Delay in ticks to retry placing a block if it failed the first time.")
        .defaultValue(20)
        .min(0)
        .sliderMax(100)
        .build()
    );

    public final Setting<Double> placeRange = sgGeneral.add(new DoubleSetting.Builder()
        .name("place-range")
        .description("How far away from the player you can place a block.")
        .defaultValue(4.5)
        .min(0)
        .sliderMax(6)
        .build()
    );

    private final Setting<Integer> blocksPerTick = sgGeneral.add(new IntSetting.Builder()
        .name("blocks-per-tick")
        .description("How many blocks to place in one tick.")
        .defaultValue(1)
        .min(1)
        .sliderMax(20)
        .build()
    );

    public final Setting<Boolean> wallPlace = sgGeneral.add(new BoolSetting.Builder()
        .name("wall-place")
        .description("Allow placement through walls. Turn off to use raytracing.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> airPlace = sgGeneral.add(new BoolSetting.Builder()
        .name("air-place")
        .description("Allow placement in the air.")
        .defaultValue(true)
        .build()
    );

    public final Setting<Boolean> sneakPlace = sgGeneral.add(new BoolSetting.Builder()
        .name("sneak-place")
        .description("Sends sneaking packets when placing blocks.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> rotate = sgGeneral.add(new BoolSetting.Builder()
        .name("rotate")
        .description("Rotates towards the blocks being placed.")
        .defaultValue(true)
        .build()
    );

    private final Setting<List<Block>> placeBlocks = sgGeneral.add(new BlockListSetting.Builder()
        .name("place-blocks")
        .description("Blocks to place.")
        .build()
    );

    private final Setting<List<Block>> ignoreBlocks = sgGeneral.add(new BlockListSetting.Builder()
        .name("ignore-blocks")
        .description("Blocks that will not be placed onto.")
        .build()
    );

    private final Setting<BlockPrint.Pattern> pattern = sgGeneral.add(new EnumSetting.Builder<BlockPrint.Pattern>()
        .name("pattern")
        .description("The block pattern you want to use.")
        .defaultValue(BlockPrint.Pattern.None)
        .build()
    );

    private final Setting<Boolean> forcePattern = sgGeneral.add(new BoolSetting.Builder()
        .name("force-pattern")
        .description("Forces the chosen pattern to use all configured place blocks.")
        .defaultValue(false)
        .visible(() -> !pattern.get().none())
        .build()
    );

    private final Setting<SortAlgorithm> firstAlgorithm = sgGeneral.add(new EnumSetting.Builder<SortAlgorithm>()
        .name("first-sorting-mode")
        .description("The blocks you want to place first.")
        .defaultValue(SortAlgorithm.None)
        .build()
    );

    private final Setting<SortingSecond> secondAlgorithm = sgGeneral.add(new EnumSetting.Builder<SortingSecond>()
        .name("second-sorting-mode")
        .description("Second pass of sorting eg. place first blocks higher and closest to you.")
        .defaultValue(SortingSecond.None)
        .visible(()-> firstAlgorithm.get().applySecondSorting)
        .build()
    );

    // Inventory

    private final Setting<Boolean> autoSwitch = sgInventory.add(new BoolSetting.Builder()
        .name("auto-switch")
        .description("Switches to placeable blocks in your hotbar automatically.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> swapBack = sgInventory.add(new BoolSetting.Builder()
        .name("swap-back")
        .description("Switches to your previous slot after placing blocks.")
        .defaultValue(true)
        .visible(autoSwitch::get)
        .build()
    );

    private final Setting<Boolean> allowInventory = sgInventory.add(new BoolSetting.Builder()
        .name("allow-inventory")
        .description("Allows blocks to be moved into your hotbar from your inventory.")
        .defaultValue(true)
        .visible(autoSwitch::get)
        .build()
    );

    private final Setting<Boolean> stationaryMove = sgInventory.add(new BoolSetting.Builder()
        .name("stationary-move")
        .description("Only allows blocks to be moved from your inventory if you are standing still. Required for certain anti-cheats.")
        .defaultValue(false)
        .visible(() -> autoSwitch.get() && allowInventory.get())
        .build()
    );

    private final Setting<Boolean> hotbarPriority = sgInventory.add(new BoolSetting.Builder()
        .name("hotbar-priority")
        .description("Blocks in your hotbar will have placement priority over blocks inside your inventory.")
        .defaultValue(true)
        .visible(() -> autoSwitch.get() && allowInventory.get())
        .build()
    );

    private final Setting<Integer> slotLockTicks = sgInventory.add(new IntSetting.Builder()
        .name("slot-lock-ticks")
        .description("The time in ticks to lock a slot that was used for swapping items.")
        .defaultValue(0)
        .min(0)
        .sliderMax(20)
        .visible(() -> autoSwitch.get() && allowInventory.get())
        .build()
    );

    private final Setting<Integer> antiOverrideTicks = sgInventory.add(new IntSetting.Builder()
        .name("anti-override-ticks")
        .description("The time in ticks to stop S2C sync packets overriding your inventory slots, for the purpose of stopping misplaces.")
        .defaultValue(8)
        .min(0)
        .sliderMax(20)
        .build()
    );

    // Pause

    private final Setting<Boolean> pauseOnUse = sgPause.add(new BoolSetting.Builder()
        .name("pause-on-use")
        .description("Pauses while using an item.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> pauseOnMine = sgPause.add(new BoolSetting.Builder()
        .name("pause-on-mine")
        .description("Pauses while mining blocks.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> pauseOnKillAura = sgPause.add(new BoolSetting.Builder()
        .name("pause-on-kill-aura")
        .description("Pauses while using kill aura.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> pauseOnLag = sgPause.add(new BoolSetting.Builder()
        .name("pause-on-lag")
        .description("Pauses when the server stops responding.")
        .defaultValue(true)
        .build()
    );

    // Render

    private final Setting<Boolean> swing = sgRender.add(new BoolSetting.Builder()
        .name("swing")
        .description("Render your hand swinging when placing blocks.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Boolean> render = sgRender.add(new BoolSetting.Builder()
        .name("render")
        .description("Renders block placements.")
        .defaultValue(true)
        .build()
    );

    private final Setting<Integer> fadeTime = sgRender.add(new IntSetting.Builder()
        .name("fade-time")
        .description("Time for the rendering to fade, in ticks.")
        .defaultValue(8)
        .min(0)
        .sliderMax(20)
        .visible(render::get)
        .build()
    );

    private final Setting<ShapeMode> shapeMode = sgRender.add(new EnumSetting.Builder<ShapeMode>()
        .name("shape-mode")
        .description("How the shapes are rendered.")
        .defaultValue(ShapeMode.Both)
        .visible(render::get)
        .build()
    );

    private final Setting<SettingColor> sideColor = sgRender.add(new ColorSetting.Builder()
        .name("side-color")
        .description("The side color to render the placement as.")
        .defaultValue(new SettingColor(177, 236, 248, 100))
        .visible(() -> render.get() && shapeMode.get().sides())
        .build()
    );

    private final Setting<SettingColor> lineColor = sgRender.add(new ColorSetting.Builder()
        .name("line-color")
        .description("The line color to render the placement as.")
        .defaultValue(new SettingColor(230, 250, 255))
        .visible(() -> render.get() && shapeMode.get().lines())
        .build()
    );

    private int placeTimer = 0;
    private int cacheTimer = 0;
    private int pendingInventorySlot = -1;
    private int pendingHotbarSlot = -1;
    public final Set<BlockPos> cachedPositions = new ObjectOpenHashSet<>();
    private final List<BlockPrint> blockPrints = new ArrayList<>();
    private final List<PlacedFade> placedFades = new ArrayList<>();
    private final List<ItemStack> mainInventory = new ArrayList<>(SlotUtils.MAIN_END + 1);
    private final List<PrintSlot> printSlots = createPrintSlots();

    private List<PrintSlot> createPrintSlots() {
        List<PrintSlot> slots = new ArrayList<>(SlotUtils.MAIN_END + 1);
        for (int i = 0; i <= SlotUtils.MAIN_END; i++) {
            slots.add(new PrintSlot(i));
        }
        return slots;
    }

    public ValleyBuilder() {
        super(Categories.World, "valley-builder", "Cover the world with specified blocks.");
    }

    @Override
    public void onActivate() {
        reset();
    }

    @Override
    public void onDeactivate() {
        reset();
    }

    private void reset() {
        placeTimer = 0;
        cacheTimer = 0;
        pendingInventorySlot = -1;
        pendingHotbarSlot = -1;
        cachedPositions.clear();
        blockPrints.clear();
        placedFades.clear();
        mainInventory.clear();

        for (PrintSlot slot : printSlots) {
            slot.expire();
        }
    }

    // onSendMovementPacketsPre is used instead of onTick for max synchronization with player rotations
    @EventHandler(priority = EventPriority.HIGH)
    private void onSendMovementPacketsPre(SendMovementPacketsEvent.Pre event) {
        // Tick slot timers
        for (PrintSlot slot : printSlots) {
            slot.lockTimer = Math.min(slotLockTicks.get(), slot.lockTimer + 1);
            slot.syncTimer = Math.min(antiOverrideTicks.get(), slot.syncTimer + 1);
        }

        if (shouldPause()) return;

        // Clear cached positions every so often
        if (!cachedPositions.isEmpty() && cacheTimer++ >= placeRetryDelay.get()) {
            cachedPositions.clear();
            cacheTimer = 0;
        }

        if (pendingInventorySlot != -1 && pendingHotbarSlot != -1) {
            InvUtils.quickSwap().fromId(pendingHotbarSlot).to(pendingInventorySlot);
            pendingInventorySlot = -1;
            pendingHotbarSlot = -1;
        }

        // Delay
        if (placeTimer++ < placeDelay.get()) return;

        // Get available blocks
        List<Block> blocks = getBlocksToUse();
        if (blocks.isEmpty()) return;

        // Find print locations
        int px = mc.player.getBlockX(), py = mc.player.getBlockY(), pz = mc.player.getBlockZ();
        int radius = (int) Math.ceil(placeRange.get());
        int minY = Math.max(mc.level.getMinY(), py - radius);
        int maxY = Math.min(mc.level.getMaxY(), py + radius);

        BlockPos.MutableBlockPos blockPos = new BlockPos.MutableBlockPos();
        for (int x = px - radius; x <= px + radius; x++) {
            for (int z = pz - radius; z <= pz + radius; z++) {
                for (int y = minY; y <= maxY; y++) {
                    int dx = x - px, dy = y - py, dz = z - pz;
                    if (dx * dx + dy * dy + dz * dz > radius * radius) continue;

                    blockPos.set(x, y, z);
                    BlockState existing = mc.level.getBlockState(blockPos);

                    if (!BlockPrint.isValid(blockPos, existing)) continue;

                    // Must have an adjacent block
                    if (!hasBlockToPlaceOn(blockPos)) continue;

                    BlockState required = BlockPrint.getRequiredBlock(blockPos, blocks, pattern.get()).defaultBlockState();

                    if (!BlockPrint.isValid(blockPos, existing, required)) continue;

                    // Don't place in a position we already attempted
                    if (cachedPositions.contains(blockPos)) continue;

                    BlockPos immutable = blockPos.immutable();
                    BlockHitResult hit = getBestPlaceHit(immutable);
                    if (hit == null) continue;

                    BlockPrint blockPrint = new BlockPrint(immutable, required, hit);
                    blockPrints.add(blockPrint);
                }
            }
        }

        if (blockPrints.isEmpty()) return;

        // Sort blocks
        sortBlockPrints();

        // Setup inventory copy
        // We simulate an entire inventory due to desynchronization with rotations
        mainInventory.clear();
        for (int i = 0; i <= SlotUtils.MAIN_END; i++) {
            mainInventory.add(mc.player.getInventory().getItem(i).copy());
        }

        // Place blocks!
        int placedCount = 0;
        for (BlockPrint blockPrint : blockPrints) {
            if (placedCount >= blocksPerTick.get()) break;

            Item item = blockPrint.required.getBlock().asItem();
            int inventorySlot = getItemSlot(item);
            if (inventorySlot == -1) continue;

            int hotbarSlot = inventorySlot;

            // Move items into hotbar if allowed
            if (inventorySlot > SlotUtils.HOTBAR_END) {
                if (!canInventoryMove()) continue;

                hotbarSlot = getSwapSlot();
                if (hotbarSlot == -1) continue;

                printSlots.get(hotbarSlot).reset();
                printSlots.get(inventorySlot).reset();

                // Simulate swap for our simulated inventory
                ItemStack hotbarStack = mainInventory.get(hotbarSlot);
                ItemStack inventoryStack = mainInventory.get(inventorySlot);
                mainInventory.set(hotbarSlot, inventoryStack);
                mainInventory.set(inventorySlot, hotbarStack);

                // If locked on reset, exit out early.
                if (printSlots.get(hotbarSlot).isLocked()) {
                    pendingInventorySlot = inventorySlot;
                    pendingHotbarSlot = hotbarSlot;
                    blockPrints.clear();
                    return;
                }

                // Simulate count decrement for our simulated inventory
                inventoryStack.consume(1, mc.player);
            }

            if (!autoSwitch.get() && mc.player.getInventory().getSelectedSlot() != hotbarSlot) continue;

            printSlots.get(hotbarSlot).syncTimer = 0;

            place(blockPrint, inventorySlot, hotbarSlot);

            cachedPositions.add(blockPrint.blockPos);
            placedCount++;
        }

        blockPrints.clear();
        placeTimer = 0;
    }

    private boolean shouldPause() {
        if (pauseOnUse.get()) {
            if (Modules.get().get(AutoEat.class).eating || Modules.get().get(AutoGap.class).isEating()) return true;

            if (mc.player.isUsingItem()) return true;
        }

        if (pauseOnMine.get() && mc.gameMode.isDestroying()) return true;

        if (pauseOnKillAura.get() && Modules.get().get(KillAura.class).attacking) return true;

        if (pauseOnLag.get() && TickRate.INSTANCE.getTimeSinceLastTick() >= 1.5f) return true;

        return false;
    }


    /// Inventory

    private class PrintSlot {
        public final int slot;
        public int lockTimer;
        public int syncTimer;

        PrintSlot(int slot) {
            this.slot = slot;
        }

        public void reset() {
            lockTimer = 0;
            syncTimer = 0;
        }

        public void expire() {
            lockTimer = slotLockTicks.get();
            syncTimer = antiOverrideTicks.get();
        }

        public boolean isLocked() {
            return lockTimer < slotLockTicks.get();
        }

        public boolean isCancelSync() {
            return syncTimer < antiOverrideTicks.get();
        }
    }

    @EventHandler
    private void onPacketReceive(PacketEvent.Receive event)  {
        // Cancel incoming packets that cause misplaces
        // Misplaces are caused when the server resyncs the player but the player already changed their slots again
        if (event.packet instanceof ClientboundContainerSetSlotPacket packet) {
            AbstractContainerMenu handler = mc.player.containerMenu;
            if (packet.getContainerId() != handler.containerId) return;

            int packetSlot = packet.getSlot();
            if (packetSlot < 0 || packetSlot >= handler.slots.size()) return;

            Slot screenSlot = handler.getSlot(packetSlot);
            if (screenSlot.container != mc.player.getInventory()) return;

            int slot = screenSlot.getContainerSlot();
            if (slot < 0 || slot >= printSlots.size()) return;

            if (printSlots.get(slot).isCancelSync()) {
                event.cancel();
            }
        } else if (event.packet instanceof ClientboundContainerSetContentPacket packet) {
            AbstractContainerMenu handler = mc.player.containerMenu;
            if (packet.containerId() != handler.containerId) return;

            List<ItemStack> contents = packet.items();
            for (PrintSlot printSlot : printSlots) {
                if (!printSlot.isCancelSync()) continue;

                int slot = handler.findSlot(mc.player.getInventory(), printSlot.slot).orElse(-1);
                if (slot >= 0 && slot < contents.size()) {
                    contents.set(slot, mc.player.getInventory().getItem(printSlot.slot).copy());
                }
            }
        }
    }

    // Find the slot of an item we can print with
    private int getItemSlot(Item item) {
        for (int i = 0; i <= SlotUtils.MAIN_END; i++) {
            ItemStack stack = mainInventory.get(i);
            if (item != stack.getItem()) continue;

            // If we are already in the process of moving this item into the hotbar, dont bother with the same type
            if (isSlotLocked(i)) return -1;

            return i;
        }

        return -1;
    }

    // Find a good slot to swap items into
    private int getSwapSlot() {
        // First look for an empty slot in our inventory to use
        for (int i = 0; i < 9; i++) {
            if (isSlotLocked(i)) continue;

            if (mainInventory.get(i).isEmpty()) return i;
        }
        // Otherwise swap with an item thats not valuable
        for (int i = 0; i < 9; ++i) {
            int j = (mc.player.getInventory().getSelectedSlot() + i) % 9;
            if (isSlotLocked(j)) continue;

            if (isSwappable(mainInventory.get(j))) return j;
        }
        return -1;
    }

    // Determine if an item can swap out of the hotbar
    private boolean isSwappable(ItemStack stack) {
        Item item = stack.getItem();
        if (item instanceof BlockItem) return true;

        if (stack.isEnchanted()) return false;

        if (item == Items.EXPERIENCE_BOTTLE || item == Items.TOTEM_OF_UNDYING) return false;

        if (item.components().get(DataComponents.FOOD) != null) {
            return item == Items.ROTTEN_FLESH || item == Items.SPIDER_EYE;
        }
        return true;
    }

    private boolean isSlotLocked(int slot) {
        if (slot < 0 || slot >= printSlots.size()) return false;

        return printSlots.get(slot).isLocked();
    }

    private boolean canInventoryMove() {
        if (!autoSwitch.get() || !allowInventory.get()) return false;

        if (stationaryMove.get() && isPlayerMoving()) return false;

        return true;
    }

    private boolean isPlayerMoving() {
        // Grim requirements
        Input input = mc.player.input.keyPresses;
        return input.forward() || input.backward() || input.left() || input.right() || input.jump() || mc.player.isSprinting() || mc.player.isShiftKeyDown();
    }


    /// Placement

    // Gives the best possible hit result using relevant requirements
    private BlockHitResult getBestPlaceHit(BlockPos blockPos) {
        for (Direction direction : Direction.values()) {
            BlockPos adjacent = blockPos.relative(direction);
            Direction opposite = direction.getOpposite();

            // Check spots on other blocks to place onto
            if (!mc.level.getBlockState(adjacent).canBeReplaced()) {
                Set<Vec3> points = BlockPrint.getShapeFacePoints(adjacent, opposite);
                for (Vec3 point : points) {
                    if (!isPointValid(point, adjacent, opposite)) continue;

                    BlockHitResult placeHit = new BlockHitResult(point, opposite, adjacent, false);
                    return placeHit;
                }
            }

            // If we couldn't find an adjacent block to place onto, check points on our own block position
            // Only for air placement
            if (airPlace.get()) {
                Set<Vec3> points = BlockPrint.getShapeFacePoints(blockPos, direction);
                for (Vec3 point : points) {
                    if (!isPointValid(point, blockPos, direction)) continue;

                    BlockHitResult placeHit = new BlockHitResult(point, direction, blockPos, false);
                    return placeHit;
                }
            }
        }

        // We failed to find any good spot to place the block
        return null;
    }

    // Checks if a block-face is uncovered by our specified blocks
    private boolean hasBlockToPlaceOn(BlockPos blockPos) {
        BlockPos.MutableBlockPos adjacent = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            adjacent.set(blockPos.relative(direction));

            BlockState blockState = mc.level.getBlockState(adjacent);
            if (blockState.canBeReplaced()) continue;

            Block block = blockState.getBlock();

            if (ignoreBlocks.get().contains(block)) continue;

            if (!placeBlocks.get().contains(block)) return true;
        }
        return false;
    }

    private boolean isPointValid(Vec3 point, BlockPos adjacent, Direction direction) {
        // Place point must be within range
        double range = placeRange.get();
        if (mc.player.getEyePosition().distanceToSqr(point) > range * range) return false;

        // Must be visible if applicable
        if (!wallPlace.get() && !isPointVisible(point, adjacent, direction)) return false;

        return true;
    }

    // Determines if a player can see a point on a block's face
    private boolean isPointVisible(Vec3 point, BlockPos blockPos, Direction direction) {
        ClipContext context = new ClipContext(mc.player.getEyePosition(), point, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player);
        BlockHitResult ray = mc.level.clip(context);

        return ray.getType() == HitResult.Type.MISS || (ray.getBlockPos().equals(blockPos) && ray.getDirection() == direction);
    }

    // Custom placement that is far better than meteor's standard
    private void place(BlockPrint blockPrint, int inventorySlot, int hotbarSlot) {
        if (rotate.get()) {
            Vec3 rotatePos = blockPrint.hit.getLocation();
            Rotations.rotate(Rotations.getYaw(rotatePos), Rotations.getPitch(rotatePos), () -> {
                if (isPointValid(rotatePos, blockPrint.hit.getBlockPos(), blockPrint.hit.getDirection())) {
                    interactPlace(blockPrint, inventorySlot, hotbarSlot);
                }
            });
        } else {
            interactPlace(blockPrint, inventorySlot, hotbarSlot);
        }
    }

    private void interactPlace(BlockPrint blockPrint, int inventorySlot, int hotbarSlot) {
        // Send our inputs with sneaking injected
        boolean isSneaking = mc.player.isShiftKeyDown();
        Input old = mc.player.input.keyPresses;
        if (sneakPlace.get() && !isSneaking) {
            Input sneak = new Input(old.forward(), old.backward(), old.left(), old.right(), old.jump(), true, old.sprint());
            mc.player.input.keyPresses = sneak;
            mc.getConnection().send(new ServerboundPlayerInputPacket(sneak));
            mc.player.setShiftKeyDown(true);
        }

        if (autoSwitch.get()) {
            if (inventorySlot > SlotUtils.HOTBAR_END) {
                InvUtils.quickSwap().fromId(hotbarSlot).to(inventorySlot);
            }

            InvUtils.swap(hotbarSlot, swapBack.get());
        }

        if (mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, blockPrint.hit).consumesAction()) {
            SwingMode.of(swing.get()).interactSwing(InteractionHand.MAIN_HAND);
        }

        if (autoSwitch.get() && swapBack.get()) InvUtils.swapBack();

        // Go back to our old inputs
        if (sneakPlace.get() && !isSneaking) {
            mc.player.input.keyPresses = old;
            mc.getConnection().send(new ServerboundPlayerInputPacket(old));
            mc.player.setShiftKeyDown(isSneaking);
        }

        if (render.get()) {
            placedFades.add(new PlacedFade((float) fadeTime.get(), blockPrint.blockPos));
        }
    }

    // Find available blocks
    private List<Block> getBlocksToUse() {
        List<Block> blocks = new ArrayList<>();

        // If forcing the pattern, use configured place blocks even if we dont have them in our hotbar
        if (forcePattern.get() && !pattern.get().none()) {
            return placeBlocks.get();
        }

        // Otherwise just use whatever blocks are available
        int end = allowInventory.get() ? SlotUtils.MAIN_END : SlotUtils.HOTBAR_END;
        for (Block block : placeBlocks.get() ) {
            for (int i = 0; i <= end; i++) {
                ItemStack stack = mc.player.getInventory().getItem(i);
                if (block != Block.byItem(stack.getItem())) continue;

                blocks.add(block);
                break;
            }
        }

        return blocks;
    }

    /// Rendering

    private static class PlacedFade {
        public float ticks;
        public final BlockPos pos;

        PlacedFade(float ticks, BlockPos pos) {
            this.ticks = ticks;
            this.pos = pos;
        }
    }

    @EventHandler
    private void onRender(Render3DEvent event) {
        placedFades.removeIf(fade -> {
            fade.ticks -= event.tickDelta;
            if (fade.ticks <= 0) return true;

            double fadeMultiplier = fade.ticks / fadeTime.get();
            Color fadedSide = new Color(sideColor.get()).a((int) (fadeMultiplier * sideColor.get().a));
            Color fadedLine = new Color(lineColor.get()).a((int) (fadeMultiplier * lineColor.get().a));
            event.renderer.box(fade.pos, fadedSide, fadedLine, shapeMode.get(), 0);
            return false;
        });
    }


    /// Sorting

    private void sortBlockPrints() {
        Comparator<BlockPrint> comparator = firstAlgorithm.get().algorithm;

        if (firstAlgorithm.get().applySecondSorting && secondAlgorithm.get() != SortingSecond.None) {
            comparator = secondAlgorithm.get().algorithm.thenComparing(comparator);
        }

        if (autoSwitch.get() && allowInventory.get() && hotbarPriority.get()) {
            comparator = hotbarAlgorithm.thenComparing(comparator);
        }

        blockPrints.sort(comparator);
    }

    @SuppressWarnings("unused")
    public enum SortAlgorithm {
        None(false, (a, b) -> 0),
        TopDown(true, Comparator.comparingInt(p -> -p.blockPos.getY())),
        DownTop(true, Comparator.comparingInt(p -> p.blockPos.getY())),
        Nearest(false, Comparator.comparingDouble(p -> distanceToPlayer(p.blockPos))),
        Furthest(false, Comparator.comparingDouble(p -> -distanceToPlayer(p.blockPos)));

        final boolean applySecondSorting;
        final Comparator<BlockPrint> algorithm;

        SortAlgorithm(boolean applySecondSorting, Comparator<BlockPrint> algorithm) {
            this.applySecondSorting = applySecondSorting;
            this.algorithm = algorithm;
        }
    }

    @SuppressWarnings("unused")
    public enum SortingSecond {
        None(SortAlgorithm.None.algorithm),
        Nearest(SortAlgorithm.Nearest.algorithm),
        Furthest(SortAlgorithm.Furthest.algorithm);

        final Comparator<BlockPrint> algorithm;

        SortingSecond(Comparator<BlockPrint> algorithm) {
            this.algorithm = algorithm;
        }
    }

    private static double distanceToPlayer(BlockPos pos) {
        if (MeteorClient.mc.player == null) return 0;

        return MeteorClient.mc.player.position().distanceToSqr(Vec3.atCenterOf(pos));
    }

    private static final Comparator<BlockPrint> hotbarAlgorithm = (a, b) -> {
        Item itemA = a.required.getBlock().asItem();
        Item itemB = b.required.getBlock().asItem();
        boolean aInHotbar = InvUtils.findInHotbar(itemStack -> itemA == itemStack.getItem()).found();
        boolean bInHotbar = InvUtils.findInHotbar(itemStack -> itemB == itemStack.getItem()).found();

        return Boolean.compare(bInHotbar, aInHotbar);
    };
}
