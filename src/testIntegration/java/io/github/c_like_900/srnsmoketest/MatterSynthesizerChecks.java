package io.github.c_like_900.srnsmoketest;

import com.mojang.authlib.GameProfile;

import io.github.c_like_900.simpleresourcenetwork.block.StorageBusBlock;
import io.github.c_like_900.simpleresourcenetwork.blockentity.ControllerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageBusBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.blockentity.StorageDrawerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorConfig;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorFeature;
import io.github.c_like_900.simpleresourcenetwork.generator.GeneratorStatus;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerBlockEntity;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerData;
import io.github.c_like_900.simpleresourcenetwork.generator.MatterSynthesizerMenu;
import io.github.c_like_900.simpleresourcenetwork.init.ModBlocks;
import io.github.c_like_900.simpleresourcenetwork.network.ResourceNetwork;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.transfer.DelegatingResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.item.VanillaContainerWrapper;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

import java.util.List;
import java.util.UUID;

/** Exercises server-owned progress, real inventories, transactional capabilities, menus and physical drops. */
final class MatterSynthesizerChecks {
    private static final long DEFAULT_REQUIRED = 1_000_000_000L;
    private final ServerLevel level;
    private final FakePlayer player;
    private int nextFixture;
    private int checks;

    private MatterSynthesizerChecks(ServerLevel level) {
        this.level = level;
        player =
                new FakePlayer(
                        level,
                        new GameProfile(UUID.fromString("45d7f1be-4222-43ad-bcf4-87d34d79e475"), "MatterChecks"));
    }

    static int run(ServerLevel level) {
        MatterSynthesizerChecks suite = new MatterSynthesizerChecks(level);
        suite.samplesAndDonations();
        suite.menuPhaseTransition();
        suite.creativeTraining();
        suite.persistenceAndLongCounters();
        suite.generationAndPause();
        suite.transactionalAutomation();
        suite.networkDonation();
        suite.failingNetworkTransactions();
        suite.physicalBreakAndPlacement();
        suite.configurationOverrides();
        suite.player.containerMenu = suite.player.inventoryMenu;
        return suite.checks;
    }

    private void check(boolean condition, String message) {
        checks++;
        if (!condition) {
            throw new AssertionError("Matter synthesizer: " + message);
        }
    }

    private MatterSynthesizerBlockEntity machine() {
        BlockPos pos = new BlockPos(160 + nextFixture++ * 4, 120, 160);
        level.getChunkAt(pos);
        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(pos, GeneratorFeature.BLOCK.get().defaultBlockState(), 3);
        return (MatterSynthesizerBlockEntity) level.getBlockEntity(pos);
    }

    private MatterSynthesizerMenu menu(MatterSynthesizerBlockEntity machine) {
        BlockPos pos = machine.getBlockPos();
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 1.5);
        var menu = (MatterSynthesizerMenu) machine.createMenu(230 + nextFixture, player.getInventory(), player);
        player.containerMenu = menu;
        return menu;
    }

    private void tick(MatterSynthesizerBlockEntity machine, int count) {
        for (int i = 0; i < count; i++) {
            machine.serverTick();
        }
    }

    private MatterSynthesizerData state(
            long contributed,
            long required,
            boolean unlocked,
            boolean paused,
            int energy,
            int progress,
            ItemStack input,
            ItemStack output) {
        return new MatterSynthesizerData(
                new ItemStack(Items.IRON_INGOT),
                contributed,
                required,
                unlocked,
                paused,
                energy,
                progress,
                input,
                output);
    }

    private void samplesAndDonations() {
        var machine = machine();
        var menu = menu(machine);
        check(
                machine.getSample().isEmpty() && machine.getContributed() == 0 && !machine.isUnlocked(),
                "new block contains no sample, progress or unlocked output");
        check(
                GeneratorConfig.threshold(new ItemStack(Items.IRON_INGOT)) == DEFAULT_REQUIRED,
                "default global research threshold is one billion items");
        ItemStack cursor = new ItemStack(Items.IRON_INGOT, 37);
        menu.setCarried(cursor);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().getCount() == 37
                        && machine.getSample().is(Items.IRON_INGOT)
                        && machine.getSample().getCount() == 1
                        && machine.getContributed() == 0,
                "ghost click copies a one-item sample without consuming cursor or donating");
        check(
                menu.slots.size() == 39
                        && !menu.slots.get(0).mayPickup(player)
                        && menu.quickMoveStack(player, 0).isEmpty(),
                "ghost sample is never a physical extractable inventory stack");
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(machine.getSample().isEmpty(), "empty cursor can clear a sample before any contribution");

        ItemStack named = new ItemStack(Items.IRON_INGOT);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Uncopyable name"));
        check(
                !machine.selectSample(named) && machine.getSample().isEmpty(),
                "named component state cannot become a synthesis sample");
        ItemStack contents = new ItemStack(Items.SHULKER_BOX);
        contents.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.DIAMOND))));
        check(
                !machine.selectSample(contents) && machine.getSample().isEmpty(),
                "container component state cannot duplicate stored contents");
        check(
                !machine.selectSample(new ItemStack(GeneratorFeature.ITEM.get())),
                "the synthesizer cannot research and replicate itself");
        check(machine.selectSample(new ItemStack(Items.IRON_INGOT)), "ordinary default-component item is accepted");
        check(
                !menu.slots.get(1).mayPlace(new ItemStack(Items.GOLD_INGOT))
                        && !menu.slots.get(2).mayPlace(new ItemStack(Items.IRON_INGOT)),
                "server menu rejects a wrong donation item and insertion into generated output");
        machine.getInventory().setItem(0, new ItemStack(Items.GOLD_INGOT, 4));
        machine.serverTick();
        check(
                machine.getContributed() == 0
                        && machine.getInventory().getItem(0).is(Items.GOLD_INGOT)
                        && machine.getInventory().getItem(0).getCount() == 4,
                "a mismatched item retained by old save data cannot pay research or be silently deleted");
        machine.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 17));
        machine.serverTick();
        check(
                machine.getContributed() == 17
                        && machine.getInventory().getItem(0).isEmpty()
                        && !machine.isUnlocked()
                        && machine.getInventory().getItem(1).isEmpty(),
                "manual matching donation consumes exactly the supplied 17 items and creates no output");
        check(
                !machine.selectSample(new ItemStack(Items.GOLD_INGOT))
                        && !machine.selectSample(ItemStack.EMPTY)
                        && machine.getSample().is(Items.IRON_INGOT)
                        && machine.getContributed() == 17,
                "the first contribution locks the sample against replacement and clearing");
        menu.setCarried(new ItemStack(Items.GOLD_INGOT, 8));
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                menu.getCarried().getCount() == 8 && machine.getSample().is(Items.IRON_INGOT),
                "forged ghost replacement after progress neither alters the sample nor consumes the cursor");
        menu.setCarried(ItemStack.EMPTY);

        machine.restoreData(
                state(
                        DEFAULT_REQUIRED - 2,
                        DEFAULT_REQUIRED,
                        false,
                        false,
                        0,
                        0,
                        new ItemStack(Items.IRON_INGOT, 5),
                        ItemStack.EMPTY));
        machine.serverTick();
        check(
                machine.isUnlocked()
                        && machine.getContributed() == DEFAULT_REQUIRED
                        && machine.getInventory().getItem(0).getCount() == 3,
                "crossing one billion consumes only the two missing items and retains three leftovers");
        tick(machine, 3);
        check(
                machine.getContributed() == DEFAULT_REQUIRED && machine.getInventory().getItem(0).getCount() == 3,
                "unlocked machine never pays the research threshold again");
        check(machine.getInventory().getItem(1).isEmpty(), "research completion without energy creates no item");
    }

    private void persistenceAndLongCounters() {
        var machine = machine();
        long required = 9_876_543_210L;
        long contributed = required - 7;
        machine.restoreData(
                state(
                        contributed,
                        required,
                        false,
                        true,
                        76_543,
                        0,
                        new ItemStack(Items.IRON_INGOT, 5),
                        ItemStack.EMPTY));
        var saved = machine.saveCustomOnly(level.registryAccess());
        var restored = new MatterSynthesizerBlockEntity(machine.getBlockPos(), machine.getBlockState());
        restored.setLevel(level);
        restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
        check(
                restored.getContributed() == contributed && restored.getRequired() == required,
                "actual NBT save/load preserves counters beyond signed int without truncation");
        check(
                restored.getSample().is(Items.IRON_INGOT)
                        && restored.isPaused()
                        && !restored.isUnlocked()
                        && restored.getEnergy() == 76_543
                        && restored.getInventory().getItem(0).getCount() == 5,
                "NBT reload preserves sample, paused mode, energy and physical donation buffer");
        var ops = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        var encoded = MatterSynthesizerData.CODEC.encodeStart(ops, machine.getSynthesizerData()).getOrThrow();
        var decoded = MatterSynthesizerData.CODEC.parse(ops, encoded).getOrThrow();
        check(
                decoded.contributed() == contributed && decoded.required() == required,
                "item data codec also preserves the complete long research counters");

        var source = menu(machine);
        // A real menu listener traverses the same integer data entries used by container packets. Narrow each
        // entry to signed 16 bits so an unsplit counter cannot accidentally pass this transport test.
        var remote = new MatterSynthesizerMenu(299, player.getInventory(), (MatterSynthesizerBlockEntity) null);
        source.addSlotListener(
                new ContainerListener() {
                    @Override
                    public void slotChanged(AbstractContainerMenu changed, int slot, ItemStack stack) {
                        remote.getSlot(slot).set(stack.copy());
                    }

                    @Override
                    public void dataChanged(AbstractContainerMenu changed, int index, int value) {
                        remote.setData(index, (short) value);
                    }
                });
        source.broadcastChanges();
        check(
                remote.getContributed() == contributed && remote.getRequired() == required,
                "container synchronization reconstructs long counters through signed 16-bit packet values");
        check(
                remote.getEnergy() == 76_543 && remote.isPaused() && !remote.isUnlocked(),
                "container synchronization preserves energy and research state flags");
        check(
                remote.getSample().is(Items.IRON_INGOT) && remote.slots.get(1).getItem().getCount() == 5,
                "container slot synchronization carries the ghost sample and physical input separately");
    }

    private void menuPhaseTransition() {
        var machine = machine();
        player.getInventory().clearContent();
        var source = menu(machine);
        var remote = new MatterSynthesizerMenu(298, player.getInventory(), (MatterSynthesizerBlockEntity) null);
        source.addSlotListener(
                new ContainerListener() {
                    @Override
                    public void slotChanged(AbstractContainerMenu changed, int slot, ItemStack stack) {
                        remote.getSlot(slot).set(stack.copy());
                    }

                    @Override
                    public void dataChanged(AbstractContainerMenu changed, int index, int value) {
                        remote.setData(index, (short) value);
                    }
                });
        source.broadcastChanges();
        check(
                !remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && !remote.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive(),
                "no unused machine slots are exposed before sample selection");
        check(
                remote.slots.stream()
                        .allMatch(
                                slot ->
                                        slot.x >= 0
                                                && slot.y >= 0
                                                && slot.x + 16 <= MatterSynthesizerMenu.WIDTH
                                                && slot.y + 16 <= MatterSynthesizerMenu.HEIGHT),
                "all physical and ghost slots fit the new compact menu");
        source.setCarried(new ItemStack(Items.IRON_INGOT));
        source.clicked(MatterSynthesizerMenu.SAMPLE_SLOT, 0, ContainerInput.PICKUP, player);
        source.setCarried(ItemStack.EMPTY);
        check(
                remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && !remote.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive()
                        && remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).mayPlace(new ItemStack(Items.IRON_INGOT)),
                "training exposes donation input after the real ghost-slot update");
        machine.restoreData(
                state(
                        DEFAULT_REQUIRED - 1,
                        DEFAULT_REQUIRED,
                        false,
                        false,
                        0,
                        0,
                        new ItemStack(Items.IRON_INGOT, 5),
                        ItemStack.EMPTY));
        machine.serverTick();
        source.broadcastChanges();
        check(
                remote.isUnlocked() && remote.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive(),
                "an already open synchronized menu transitions to synthesis on its final contribution");
        check(
                remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).getItem().getCount() == 4
                        && !remote.slots
                                .get(MatterSynthesizerMenu.INPUT_SLOT)
                                .mayPlace(new ItemStack(Items.IRON_INGOT)),
                "synthesis keeps excess input recoverable without accepting new donations");
        ItemStack recovered = source.quickMoveStack(player, MatterSynthesizerMenu.INPUT_SLOT);
        source.broadcastChanges();
        check(
                recovered.getCount() == 4
                        && machine.getInventory().getItem(0).isEmpty()
                        && !remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).isActive()
                        && remote.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive(),
                "recovering the remainder hides only the emptied input, preserving output access");
        machine.restoreData(
                state(DEFAULT_REQUIRED - 1, DEFAULT_REQUIRED, false, true, 0, 0, ItemStack.EMPTY, ItemStack.EMPTY));
        source.broadcastChanges();
        check(
                remote.isPaused()
                        && !remote.isUnlocked()
                        && source.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_PAUSE)
                        && !remote.isPaused(),
                "training paused by an older interface remains resumable through the same server menu");
    }

    private void creativeTraining() {
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().clearContent();
        var machine = machine();
        var menu = menu(machine);
        check(machine.selectSample(new ItemStack(Items.IRON_INGOT)), "creative fixture accepts a normal sample");
        check(
                menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK)
                        && !machine.isUnlocked()
                        && machine.getContributed() == 0,
                "the same button cannot finish survival research without a network contribution");
        player.setGameMode(GameType.CREATIVE);
        long required = 9_876_543_210L;
        machine.restoreData(state(7, required, false, true, 0, 0, new ItemStack(Items.IRON_INGOT, 5), ItemStack.EMPTY));
        player.getInventory().setItem(9, new ItemStack(Items.IRON_INGOT, 11));
        var remote = new MatterSynthesizerMenu(297, player.getInventory(), (MatterSynthesizerBlockEntity) null);
        menu.addSlotListener(
                new ContainerListener() {
                    @Override
                    public void slotChanged(AbstractContainerMenu changed, int slot, ItemStack stack) {
                        remote.getSlot(slot).set(stack.copy());
                    }

                    @Override
                    public void dataChanged(AbstractContainerMenu changed, int index, int value) {
                        remote.setData(index, (short) value);
                    }
                });
        check(
                menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK)
                        && machine.isUnlocked()
                        && machine.getContributed() == required
                        && machine.getRequired() == required,
                "creative finishes the saved long threshold immediately through the existing button, without a"
                        + " network");
        check(
                machine.getEnergy() == 0
                        && machine.isPaused()
                        && machine.getProgressTicks() == 0
                        && machine.getInventory().getItem(0).getCount() == 5
                        && machine.getInventory().getItem(1).isEmpty()
                        && player.getInventory().getItem(9).getCount() == 11,
                "instant learning preserves real input, inventory, output, energy and the player's pause setting");
        check(
                remote.isUnlocked()
                        && remote.getContributed() == required
                        && remote.slots.get(MatterSynthesizerMenu.OUTPUT_SLOT).isActive()
                        && remote.slots.get(MatterSynthesizerMenu.INPUT_SLOT).hasItem(),
                "the existing synchronized menu changes phase and retains access to input remainders");
        check(
                menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK)
                        && machine.getContributed() == required
                        && machine.getInventory().getItem(0).getCount() == 5,
                "a repeated creative learning click is idempotent");
        var restored = new MatterSynthesizerBlockEntity(machine.getBlockPos(), machine.getBlockState());
        restored.setLevel(level);
        restored.loadWithComponents(
                TagValueInput.create(
                        ProblemReporter.DISCARDING,
                        level.registryAccess(),
                        machine.saveCustomOnly(level.registryAccess())));
        check(
                restored.isUnlocked() && restored.getContributed() == required,
                "creative learning persists through the real block-entity save/load path");
        menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_PAUSE);
        tick(machine, machine.getCycleTicks() + 1);
        check(
                machine.getInventory().getItem(1).isEmpty() && machine.getStatus() == GeneratorStatus.NO_ENERGY,
                "creative research completion does not bypass production energy requirements");

        machine = machine();
        menu = menu(machine);
        check(
                menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK) && !machine.isUnlocked(),
                "creative learning still requires a selected sample");
        machine.selectSample(new ItemStack(Items.IRON_INGOT));
        player.setGameMode(GameType.SURVIVAL);
        check(
                menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK)
                        && !machine.isUnlocked()
                        && machine.getContributed() == 0,
                "switching back to survival before the button click removes instant-learning authority");
        player.setGameMode(GameType.CREATIVE);
        player.setPos(machine.getBlockPos().getX() + 20, machine.getBlockPos().getY(), machine.getBlockPos().getZ());
        check(
                !menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK) && !machine.isUnlocked(),
                "a distant creative player cannot train a machine through an invalid menu");
        menu = menu(machine);
        player.containerMenu = player.inventoryMenu;
        check(
                !menu.clickMenuButton(player, MatterSynthesizerMenu.BUTTON_DONATE_NETWORK) && !machine.isUnlocked(),
                "a closed creative menu cannot be replayed to finish learning");
        player.setGameMode(GameType.SURVIVAL);
    }

    private void generationAndPause() {
        var machine = machine();
        machine.restoreData(
                state(DEFAULT_REQUIRED, DEFAULT_REQUIRED, true, false, 0, 0, ItemStack.EMPTY, ItemStack.EMPTY));
        int cycle = machine.getCycleTicks();
        int price = machine.getEnergyPerItem();
        check(
                cycle > 0 && cycle <= 72_000 && price > 0,
                "generation cadence and per-item FE price are bounded positive values");
        tick(machine, cycle + 1);
        check(
                machine.getInventory().getItem(1).isEmpty()
                        && machine.getEnergy() == 0
                        && machine.getStatus() == GeneratorStatus.NO_ENERGY,
                "an unlocked block cannot create an item without FE");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    machine.getEnergyStorage().insert(price * 3, transaction) == price * 3,
                    "real energy capability accepts FE for three item cycles");
            transaction.commit();
        }
        tick(machine, cycle - 1);
        check(machine.getInventory().getItem(1).isEmpty(), "generation waits for the whole configured cycle");
        machine.serverTick();
        check(
                machine.getInventory().getItem(1).is(Items.IRON_INGOT)
                        && machine.getInventory().getItem(1).getCount() == 1
                        && machine.getEnergy() == price * 2,
                "one complete cycle creates exactly one item and charges exactly one FE price");
        var menu = menu(machine);
        check(menu.clickMenuButton(player, 1) && machine.isPaused(), "server pause button pauses generation");
        int pausedProgress = machine.getProgressTicks();
        tick(machine, cycle * 2);
        check(
                machine.getEnergy() == price * 2
                        && machine.getInventory().getItem(1).getCount() == 1
                        && machine.getProgressTicks() == pausedProgress,
                "paused generation does not advance, spend FE or create output");
        check(menu.clickMenuButton(player, 1) && !machine.isPaused(), "pause button can resume generation");
        tick(machine, cycle);
        check(
                machine.getInventory().getItem(1).getCount() == 2 && machine.getEnergy() == price,
                "resumed block makes the next single item for exactly one FE charge");
        machine.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 64));
        int fullEnergy = machine.getEnergy();
        tick(machine, cycle * 2);
        check(
                machine.getInventory().getItem(1).getCount() == 64
                        && machine.getEnergy() == fullEnergy
                        && machine.getStatus() == GeneratorStatus.OUTPUT_FULL,
                "bounded full output buffer cannot overflow or burn FE");
        check(
                !menu.clickMenuButton(player, -1) && !menu.clickMenuButton(player, 2_147_483_647),
                "server rejects forged button identifiers");
        player.setPos(machine.getBlockPos().getX() + 100, 120, 160);
        check(
                !menu.stillValid(player) && !menu.clickMenuButton(player, 1) && !machine.isPaused(),
                "distant player cannot retain or operate an old synthesizer menu");
        machine.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 3));
        check(
                menu.quickMoveStack(player, 1).isEmpty() && machine.getInventory().getItem(0).getCount() == 3,
                "forged distant shift-click cannot extract the physical donation buffer");
        var empty = machine();
        var distantMenu = menu(empty);
        player.setPos(empty.getBlockPos().getX() + 100, 120, 160);
        distantMenu.setCarried(new ItemStack(Items.IRON_INGOT, 9));
        distantMenu.clicked(0, 0, ContainerInput.PICKUP, player);
        check(
                empty.getSample().isEmpty() && distantMenu.getCarried().getCount() == 9,
                "forged distant ghost click cannot select a sample or alter the carried stack");
        distantMenu.setCarried(ItemStack.EMPTY);
    }

    private void transactionalAutomation() {
        var machine = machine();
        machine.selectSample(new ItemStack(Items.IRON_INGOT));
        ItemResource iron = ItemResource.of(new ItemStack(Items.IRON_INGOT));
        ItemResource gold = ItemResource.of(new ItemStack(Items.GOLD_INGOT));
        for (Direction side : Direction.values()) {
            var handler = level.getCapability(Capabilities.Item.BLOCK, machine.getBlockPos(), side);
            check(
                    handler != null && handler.size() == 2,
                    "real block exposes only two physical automation slots from " + side);
            try (Transaction transaction = Transaction.openRoot()) {
                int expectedInput = side == Direction.DOWN ? 0 : 4;
                check(
                        handler.insert(0, iron, 4, transaction) == expectedInput
                                && handler.insert(0, gold, 4, transaction) == 0
                                && handler.insert(1, iron, 4, transaction) == 0,
                        "automation accepts matching input except from below and rejects output insertion from "
                                + side);
            }
            check(
                    machine.getInventory().getItem(0).isEmpty() && machine.getContributed() == 0,
                    "aborted hopper insertion leaves physical input and progress unchanged from " + side);
        }
        var handler = level.getCapability(Capabilities.Item.BLOCK, machine.getBlockPos(), Direction.UP);
        var energy = level.getCapability(Capabilities.Energy.BLOCK, machine.getBlockPos(), Direction.UP);
        check(
                energy != null && energy.getCapacityAsLong() == machine.getEnergyCapacity(),
                "registered FE capability exposes the bounded machine energy buffer");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    energy.insert(1_234, transaction) == 1_234 && energy.extract(100, transaction) == 0,
                    "external FE capability accepts input and cannot drain generation energy");
        }
        check(machine.getEnergy() == 0, "aborted FE insertion restores the real energy buffer");
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    handler.insert(0, iron, 11, transaction) == 11,
                    "committed hopper transaction accepts exactly eleven inputs");
            transaction.commit();
        }
        check(
                machine.getInventory().getItem(0).getCount() == 11 && machine.getContributed() == 0,
                "committed automation updates input before the research tick");
        machine.serverTick();
        check(
                machine.getContributed() == 11 && machine.getInventory().getItem(0).isEmpty(),
                "server tick donates a committed input once");

        machine.restoreData(
                state(
                        DEFAULT_REQUIRED,
                        DEFAULT_REQUIRED,
                        true,
                        false,
                        0,
                        0,
                        new ItemStack(Items.IRON_INGOT, 3),
                        new ItemStack(Items.IRON_INGOT, 7)));
        for (Direction side : Direction.values()) {
            var sided = level.getCapability(Capabilities.Item.BLOCK, machine.getBlockPos(), side);
            try (Transaction transaction = Transaction.openRoot()) {
                int expectedInput = side == Direction.DOWN ? 0 : 3;
                int expectedOutput = side == Direction.UP ? 0 : 2;
                check(
                        sided.extract(0, iron, 3, transaction) == expectedInput
                                && sided.extract(1, iron, 2, transaction) == expectedOutput,
                        "top automation recovers input, bottom takes output, horizontal sides recover either from "
                                + side);
            }
            check(
                    machine.getInventory().getItem(0).getCount() == 3
                            && machine.getInventory().getItem(1).getCount() == 7,
                    "aborted extraction restores output and cannot consume input from " + side);
        }
        try (Transaction transaction = Transaction.openRoot()) {
            var outputHandler = level.getCapability(Capabilities.Item.BLOCK, machine.getBlockPos(), Direction.DOWN);
            check(
                    outputHandler.extract(1, iron, 2, transaction) == 2,
                    "output transaction extracts the requested two items");
            transaction.commit();
        }
        check(
                machine.getInventory().getItem(1).getCount() == 5,
                "committed output extraction reduces the buffer exactly once");

        var mixed = machine();
        mixed.selectSample(new ItemStack(Items.IRON_INGOT));
        for (boolean energyFirst : new boolean[] {true, false}) {
            try (Transaction transaction = Transaction.openRoot()) {
                if (energyFirst) {
                    mixed.getEnergyStorage().insert(1_234, transaction);
                    mixed.getItemHandler().insert(0, iron, 5, transaction);
                } else {
                    mixed.getItemHandler().insert(0, iron, 5, transaction);
                    mixed.getEnergyStorage().insert(1_234, transaction);
                }
                check(
                        mixed.getEnergy() == 1_234 && mixed.getInventory().getItem(0).getCount() == 5,
                        "shared root transaction changes both real buffers before abort, energy first=" + energyFirst);
            }
            check(
                    mixed.getEnergy() == 0 && mixed.getInventory().getItem(0).isEmpty() && mixed.getContributed() == 0,
                    "aborting mixed FE/item transactions restores both journals, energy first=" + energyFirst);
        }
    }

    private void networkDonation() {
        var machine = machine();
        BlockPos controllerPos = machine.getBlockPos().north(4);
        BlockPos drawerPos = controllerPos.east(2);
        level.getChunkAt(controllerPos);
        level.getChunkAt(drawerPos);
        level.setBlock(controllerPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(drawerPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        level.setBlock(drawerPos, ModBlocks.STORAGE_DRAWER.get().defaultBlockState(), 3);
        var controller = (ControllerBlockEntity) level.getBlockEntity(controllerPos);
        var drawer = (StorageDrawerBlockEntity) level.getBlockEntity(drawerPos);
        ResourceNetwork network = new ResourceNetwork(level, controllerPos);
        network.addNode(drawer);
        level.setBlock(
                controllerPos.east(),
                ModBlocks.STORAGE_BUS.get().defaultBlockState().setValue(StorageBusBlock.FACING, Direction.EAST),
                3);
        network.addNode((StorageBusBlockEntity) level.getBlockEntity(controllerPos.east()));
        network.setActive(true);
        machine.setNetwork(network);
        ItemResource iron = ItemResource.of(new ItemStack(Items.IRON_INGOT));
        try (Transaction transaction = Transaction.openRoot()) {
            check(
                    drawer.getItemHandler().insert(0, iron, 100, transaction) == 100,
                    "real network storage fixture contains one hundred iron ingots");
            transaction.commit();
        }
        machine.restoreData(
                state(DEFAULT_REQUIRED - 2, DEFAULT_REQUIRED, false, false, 0, 0, ItemStack.EMPTY, ItemStack.EMPTY));
        tick(machine, 3);
        check(
                drawer.getStoredCount() == 100 && machine.getContributed() == DEFAULT_REQUIRED - 2,
                "ordinary server ticks never automatically sacrifice network inventory");
        network.setActive(false);
        check(
                machine.donateFromNetwork() == 0 && drawer.getStoredCount() == 100,
                "inactive network cannot donate or lose any stored items");
        machine.setNetwork(null);
        check(
                machine.donateFromNetwork() == 0 && drawer.getStoredCount() == 100,
                "disconnected machine cannot donate or lose stored items");
        network.setActive(true);
        machine.setNetwork(network);
        var menu = menu(machine);
        check(menu.clickMenuButton(player, 0), "nearby server menu accepts explicit network donation");
        check(
                machine.isUnlocked() && machine.getContributed() == DEFAULT_REQUIRED && drawer.getStoredCount() == 98,
                "explicit donation extracts exactly the two missing items through the real network");
        check(
                machine.donateFromNetwork() == 0 && drawer.getStoredCount() == 98,
                "repeated donation after unlock cannot consume more network resources");
        check(
                controller.getEnergyStorage().getEnergyStored() == 0 && machine.getInventory().getItem(1).isEmpty(),
                "research donation is not a free energy source or generated item");

        int price = machine.getEnergyPerItem();
        controller.getEnergyStorage().setEnergyDirectly(price);
        tick(machine, machine.getCycleTicks());
        check(
                controller.getEnergyStorage().getEnergyStored() == 0 && machine.getEnergy() == 0,
                "network-powered synthesis spends exactly the controller FE price without a local FE buffer");
        check(
                drawer.getStoredCount() == 98 && machine.getInventory().getItem(1).getCount() == 1,
                "network-powered cycle keeps its synthesized item inside the local output slot");
        tick(machine, 20);
        check(
                drawer.getStoredCount() == 98 && machine.getInventory().getItem(1).getCount() == 1,
                "connected synthesizer never auto-pushes generated resources into network storage");

        int localShare = price / 2;
        machine.restoreData(
                state(
                        DEFAULT_REQUIRED,
                        DEFAULT_REQUIRED,
                        true,
                        false,
                        localShare,
                        0,
                        ItemStack.EMPTY,
                        ItemStack.EMPTY));
        controller.getEnergyStorage().setEnergyDirectly(price - localShare);
        tick(machine, machine.getCycleTicks());
        check(
                machine.getEnergy() == 0 && controller.getEnergyStorage().getEnergyStored() == 0,
                "one output transaction combines exact local and controller energy shares");
        check(
                drawer.getStoredCount() == 98 && machine.getInventory().getItem(1).getCount() == 1,
                "mixed energy payment creates exactly one item in the local output slot without network insertion");

        machine.getInventory().setItem(1, new ItemStack(Items.IRON_INGOT, 64));
        controller.getEnergyStorage().setEnergyDirectly(price * 2);
        tick(machine, machine.getCycleTicks() * 2 + 20);
        check(
                drawer.getStoredCount() == 98
                        && machine.getInventory().getItem(1).getCount() == 64
                        && controller.getEnergyStorage().getEnergyStored() == price * 2
                        && machine.getStatus() == GeneratorStatus.OUTPUT_FULL,
                "connected synthesizer stops at 64 in its own output slot without pushing to the network or burning"
                        + " FE");
    }

    private StorageBusBlockEntity endpoint(BlockPos pos, ResourceHandler<ItemResource> handler) {
        level.getChunkAt(pos);
        var node =
                new StorageBusBlockEntity(pos, ModBlocks.STORAGE_BUS.get().defaultBlockState()) {
                    @Override
                    public ResourceHandler<ItemResource> getItemHandler() {
                        return handler;
                    }

                    @Override
                    public boolean canInsert(ItemStack stack) {
                        return true;
                    }

                    @Override
                    public boolean canExtract(ItemStack stack) {
                        return true;
                    }
                };
        node.setLevel(level);
        return node;
    }

    private void failingNetworkTransactions() {
        var machine = machine();
        BlockPos controllerPos = machine.getBlockPos().north(4);
        level.getChunkAt(controllerPos);
        level.setBlock(controllerPos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(controllerPos, ModBlocks.CONTROLLER.get().defaultBlockState(), 3);
        SimpleContainer firstTarget = new SimpleContainer(1);
        firstTarget.setItem(0, new ItemStack(Items.IRON_INGOT, 61));
        SimpleContainer secondTarget = new SimpleContainer(1);
        int[] unexpectedOutputCalls = {0};
        var brokenInsert =
                new DelegatingResourceHandler<ItemResource>(VanillaContainerWrapper.of(secondTarget)) {
                    @Override
                    public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                        unexpectedOutputCalls[0]++;
                        throw new IllegalStateException("Synthesizer must not auto-push output into network storage");
                    }
                };
        var network = new ResourceNetwork(level, controllerPos);
        network.addNode(endpoint(controllerPos.east(2), VanillaContainerWrapper.of(firstTarget)));
        network.addNode(endpoint(controllerPos.east(3), brokenInsert));
        machine.setNetwork(network);
        machine.restoreData(
                state(
                        DEFAULT_REQUIRED,
                        DEFAULT_REQUIRED,
                        true,
                        true,
                        321,
                        0,
                        ItemStack.EMPTY,
                        new ItemStack(Items.IRON_INGOT, 7)));
        tick(machine, 20);
        check(
                unexpectedOutputCalls[0] == 0
                        && firstTarget.getItem(0).getCount() == 61
                        && secondTarget.isEmpty()
                        && machine.getInventory().getItem(1).getCount() == 7
                        && machine.getEnergy() == 321,
                "connected synthesizer never attempts to insert its output buffer into network storage endpoints");

        SimpleContainer firstSource = new SimpleContainer(1);
        firstSource.setItem(0, new ItemStack(Items.IRON_INGOT, 5));
        SimpleContainer secondSource = new SimpleContainer(1);
        secondSource.setItem(0, new ItemStack(Items.IRON_INGOT, 4));
        int[] failedDonationCalls = {0};
        var brokenExtract =
                new DelegatingResourceHandler<ItemResource>(VanillaContainerWrapper.of(secondSource)) {
                    @Override
                    public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
                        check(
                                firstSource.isEmpty(),
                                "first donation source tentatively lost five items before the second failed");
                        failedDonationCalls[0]++;
                        throw new IllegalStateException("Deliberately failing later donation source");
                    }
                };
        var donationNetwork = new ResourceNetwork(level, controllerPos);
        donationNetwork.addNode(endpoint(controllerPos.east(2), VanillaContainerWrapper.of(firstSource)));
        donationNetwork.addNode(endpoint(controllerPos.east(3), brokenExtract));
        machine.setNetwork(donationNetwork);
        machine.restoreData(state(100, DEFAULT_REQUIRED, false, false, 321, 0, ItemStack.EMPTY, ItemStack.EMPTY));
        check(
                machine.donateFromNetwork() == 0
                        && failedDonationCalls[0] == 1
                        && firstSource.getItem(0).getCount() == 5
                        && secondSource.getItem(0).getCount() == 4
                        && machine.getContributed() == 100
                        && !machine.isUnlocked()
                        && machine.getEnergy() == 321,
                "a later failed source rolls back earlier extraction without granting permanent research credit");
    }

    private void physicalBreakAndPlacement() {
        var machine = machine();
        BlockPos pos = machine.getBlockPos();
        machine.restoreData(
                state(
                        9_876_543_210L,
                        9_876_543_210L,
                        true,
                        true,
                        98_765,
                        3,
                        new ItemStack(Items.IRON_INGOT, 3),
                        new ItemStack(Items.IRON_INGOT, 7)));
        var expected = machine.getSynthesizerData();
        AABB area = new AABB(pos).inflate(2);
        List<ItemEntity> previous = level.getEntitiesOfClass(ItemEntity.class, area);
        for (var entity : previous) {
            entity.discard();
        }
        check(level.destroyBlock(pos, true, player), "normal server block destruction removes the physical machine");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(
                drops.size() == 1
                        && drops.getFirst().getItem().is(GeneratorFeature.ITEM.get())
                        && drops.getFirst().getItem().getCount() == 1,
                "normal break creates one stateful machine item and no separate duplicated inventory drops");
        ItemStack dropped = drops.getFirst().getItem().copy();
        check(dropped.has(GeneratorFeature.DATA.get()), "normal loot pipeline attaches persistent synthesizer data");
        check(
                !level.destroyBlock(pos, true, player) && level.getEntitiesOfClass(ItemEntity.class, area).size() == 1,
                "repeated removal of the former position cannot duplicate the machine or its contents");
        level.setBlock(pos.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, dropped);
        var context =
                new BlockPlaceContext(
                        level,
                        player,
                        InteractionHand.MAIN_HAND,
                        dropped,
                        new BlockHitResult(
                                Vec3.atCenterOf(pos.below()).add(0, 0.5, 0), Direction.UP, pos.below(), false));
        ((BlockItem) dropped.getItem()).place(context);
        var restored = (MatterSynthesizerBlockEntity) level.getBlockEntity(pos);
        check(restored != null && dropped.isEmpty(), "physical BlockItem placement consumes the dropped block item");
        var ops = RegistryOps.create(NbtOps.INSTANCE, level.registryAccess());
        check(
                MatterSynthesizerData.CODEC
                        .encodeStart(ops, expected)
                        .getOrThrow()
                        .equals(
                                MatterSynthesizerData.CODEC
                                        .encodeStart(ops, restored.getSynthesizerData())
                                        .getOrThrow()),
                "placement component hooks restore all sample, long progress, FE, mode and inventory state");
        for (var entity : drops) {
            entity.discard();
        }
    }

    @SuppressWarnings("unchecked")
    private void configurationOverrides() {
        check(GeneratorConfig.SPEC.isLoaded(), "dedicated server has loaded the registered generator configuration");
        ModConfigSpec.LongValue required =
                GeneratorConfig.SPEC.getValues().get(List.of("matterSynthesizer", "requiredItems"));
        ModConfigSpec.ConfigValue<List<? extends String>> overrides =
                GeneratorConfig.SPEC.getValues().get(List.of("matterSynthesizer", "itemThresholds"));
        long oldRequired = required.get();
        List<? extends String> oldOverrides = overrides.get();
        try {
            required.set(4_294_967_301L);
            overrides.set(List.of("minecraft:iron_ingot=13"));
            check(
                    GeneratorConfig.threshold(new ItemStack(Items.IRON_INGOT)) == 13
                            && GeneratorConfig.threshold(new ItemStack(Items.GOLD_INGOT)) == 4_294_967_301L,
                    "item override takes precedence while other resources retain the long global threshold");
            var machine = machine();
            check(
                    machine.selectSample(new ItemStack(Items.IRON_INGOT)) && machine.getRequired() == 13,
                    "new sample captures its configured item-specific threshold");
            overrides.set(List.of("minecraft:iron_ingot=21"));
            check(
                    machine.selectSample(new ItemStack(Items.IRON_INGOT)) && machine.getRequired() == 13,
                    "reselecting the same sample after a config update cannot rewrite its saved threshold");
            machine.getInventory().setItem(0, new ItemStack(Items.IRON_INGOT, 15));
            machine.serverTick();
            check(
                    machine.isUnlocked()
                            && machine.getContributed() == 13
                            && machine.getInventory().getItem(0).getCount() == 2,
                    "saved override unlocks at its original exact threshold after configuration changes");
        } finally {
            required.set(oldRequired);
            overrides.set(oldOverrides);
        }
        check(
                GeneratorConfig.threshold(new ItemStack(Items.GOLD_INGOT)) == oldRequired,
                "configuration fixture restores the server's original global balance");
    }
}
