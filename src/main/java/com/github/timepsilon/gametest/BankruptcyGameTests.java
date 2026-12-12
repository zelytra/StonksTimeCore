package com.github.timepsilon.gametest;

import com.github.timepsilon.Core;
import com.github.timepsilon.config.STCConfigServer;
import com.github.timepsilon.debt.DebtCollectorManager;
import com.github.timepsilon.debt.DebtData;
import com.github.timepsilon.entity.custom.DebtCollectorEntity;
import com.github.timepsilon.items.ModItems;
import com.github.timepsilon.time.PlayerOutData;
import com.github.timepsilon.time.PlayerOutHandler;
import com.mojang.authlib.GameProfile;
import dev.ithundxr.createnumismatics.Numismatics;
import dev.ithundxr.createnumismatics.content.backend.BankAccount;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.registration.ChannelAttributes;

import java.util.List;
import java.util.UUID;

/**
 * Qualification of the whole bankruptcy cycle, on a real server with mock players: {@code ./gradlew runGameTestServer}.
 * Only registered when the game tests of the mod are enabled (dev run configs).
 */
@GameTestHolder(Core.MODID)
@PrefixGameTestTemplate(false)
public class BankruptcyGameTests {

    private static final String FLOOR = "qualification_floor";

    private static ServerPlayer mockPlayer(GameTestHelper helper, UUID uuid, String name) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(uuid, name), false);
        ServerPlayer player = new ServerPlayer(helper.getLevel().getServer(), helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        // The mock client accepts every mod payload, as a real client with the modpack would
        connection.channel().attr(ChannelAttributes.ADHOC_CHANNELS).set(new java.util.HashSet<>() {
            @Override
            public boolean contains(Object o) {
                return true;
            }
        });
        helper.getLevel().getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = helper.absoluteVec(new Vec3(4, 1, 4));
        player.teleportTo(helper.getLevel(), at.x, at.y, at.z, 0, 0);
        return player;
    }

    private static void logout(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    private static BankAccount account(ServerPlayer player) {
        return Numismatics.BANK.getOrCreateAccount(player.getUUID(), BankAccount.Type.PLAYER);
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        int n = 0;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(item)) n += stack.getCount();
        }
        return n;
    }

    private static List<DebtCollectorEntity> collectorsOf(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(DebtCollectorEntity.class, new AABB(player.blockPosition()).inflate(80),
                c -> player.getUUID().equals(c.getTargetId()));
    }

    /** Vaults lying on the ground around the player, as they drop on death */
    private static List<ItemStack> droppedVaults(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(player.blockPosition()).inflate(6),
                e -> e.getItem().is(ModItems.VAULT.get()) && player.getUUID().equals(vaultOwner(e.getItem())))
                .stream().map(e -> e.getItem()).toList();
    }

    private static UUID vaultOwner(ItemStack vault) {
        net.minecraft.nbt.CompoundTag tag = vault.getOrDefault(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                net.minecraft.world.item.component.CustomData.EMPTY).copyTag();
        return tag.hasUUID("owner") ? tag.getUUID("owner") : null;
    }

    private static int countIn(ItemStack vault, net.minecraft.world.item.Item item) {
        return vault.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY)
                .nonEmptyStream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    /** Running out of time, dying while bankrupt, paying the debt back */
    @GameTest(template = FLOOR, timeoutTicks = 400)
    public static void bankruptcyCycle(GameTestHelper helper) {
        ServerPlayer[] p = {mockPlayer(helper, UUID.randomUUID(), "qualif_cycle")};
        DebtData debt = DebtData.getPlayerDebtData(helper.getLevel().getServer());
        PlayerOutData out = PlayerOutData.getPlayerOutData(helper.getLevel().getServer());
        float[] debtAfterBankruptcy = {0};
        helper.onEachTick(() -> { if (p[0].isAlive()) p[0].doTick(); });

        helper.startSequence()
                .thenExecute(() -> {
                    check(account(p[0]).getBalance() > 0, "a new player must get some time");
                    check(!out.isOut(p[0].getUUID()), "a new player must not be bankrupt");
                    check(count(p[0], ModItems.VAULT.get()) == 0, "first join must not pawn anything");
                    p[0].getInventory().add(new ItemStack(Items.DIAMOND, 5));
                    p[0].setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
                    account(p[0]).setBalance(0);
                })
                // The timer kills the player, who goes bankrupt
                .thenWaitUntil(() -> check(out.isOut(p[0].getUUID()), "not bankrupt yet"))
                .thenExecute(() -> {
                    check(debt.getBankruptAmount(p[0].getUUID()) == 1, "first bankruptcy must be counted once, got " + debt.getBankruptAmount(p[0].getUUID()));
                    check(debt.getDebt(p[0].getUUID()) > 0, "a debt must be started");
                    // Died at 0: the vault is pawned then dropped with the rest, where the player died
                    List<ItemStack> vaults = droppedVaults(helper, p[0]);
                    check(vaults.size() == 1, "one dropped vault expected, got " + vaults.size());
                    check(countIn(vaults.getFirst(), Items.DIAMOND) == 5, "the diamonds must be in the vault");
                    check(countIn(vaults.getFirst(), Items.IRON_HELMET) == 1, "the armor must be in the vault");
                    check(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(p[0].blockPosition()).inflate(6),
                            e -> e.getItem().is(Items.DIAMOND)).isEmpty(), "no diamond may drop outside the vault");
                    // Respawn and die again while bankrupt
                    p[0] = p[0].server.getPlayerList().respawn(p[0], false, Entity.RemovalReason.KILLED);
                    p[0].setGameMode(GameType.SURVIVAL);
                    debtAfterBankruptcy[0] = debt.getDebt(p[0].getUUID());
                    p[0].getInventory().add(new ItemStack(Items.EMERALD, 3));
                    p[0].kill();
                })
                .thenExecuteAfter(5, () -> {
                    check(out.isOut(p[0].getUUID()), "still bankrupt after dying");
                    // Died where it respawned: what it carried drops as is, no new vault
                    check(droppedVaults(helper, p[0]).isEmpty(), "dying while bankrupt must not pawn again, vaults: " + droppedVaults(helper, p[0]).size());
                    check(!helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(p[0].blockPosition()).inflate(6),
                            e -> e.getItem().is(Items.EMERALD)).isEmpty(), "the emeralds must drop as they are");
                    check(debt.getBankruptAmount(p[0].getUUID()) == 1, "dying while bankrupt must not count a new bankruptcy, got " + debt.getBankruptAmount(p[0].getUUID()));
                    check(debt.getDebt(p[0].getUUID()) >= debtAfterBankruptcy[0], "dying while bankrupt must not reset the debt");
                    p[0] = p[0].server.getPlayerList().respawn(p[0], false, Entity.RemovalReason.KILLED);
                    p[0].setGameMode(GameType.SURVIVAL);
                    p[0].getInventory().add(new ItemStack(Items.GOLD_INGOT, 7));
                    // Pays the debt back (as a sale at the chronoscope would)
                    account(p[0]).deposit((int) debt.getDebt(p[0].getUUID()) + 100 * STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt());
                })
                .thenWaitUntil(() -> check(!out.isOut(p[0].getUUID()), "the debt is paid, still bankrupt"))
                .thenExecute(() -> {
                    check(count(p[0], Items.GOLD_INGOT) == 7, "getting out of bankruptcy must not pawn the inventory again");
                    check(debt.getGracePeriod(p[0].getUUID()) > 0, "a grace period must start");
                    check(account(p[0]).getBalance() > 0, "the free time must be given");
                    logout(p[0]);
                })
                .thenSucceed();
    }

    /** Bankrupt while offline: the items are pawned on the next login, the debt is not restarted twice */
    @GameTest(template = FLOOR, timeoutTicks = 200)
    public static void offlineBankruptcy(GameTestHelper helper) {
        UUID uuid = UUID.randomUUID();
        ServerPlayer first = mockPlayer(helper, uuid, "qualif_offline");
        first.getInventory().add(new ItemStack(Items.DIAMOND, 2));
        logout(first);

        PlayerOutHandler.setOut(uuid, true);
        PlayerOutHandler.setOut(uuid, true); // twice: must not restart anything
        DebtData debt = DebtData.getPlayerDebtData(helper.getLevel().getServer());
        check(debt.getBankruptAmount(uuid) == 1, "setting bankrupt twice must count once, got " + debt.getBankruptAmount(uuid));
        check(debt.isPendingConfiscation(uuid), "the confiscation must wait for the login");

        helper.startSequence()
                .thenExecuteAfter(2, () -> {
                    ServerPlayer back = mockPlayer(helper, uuid, "qualif_offline");
                    check(!debt.isPendingConfiscation(uuid), "the confiscation must be done on login");
                    check(count(back, Items.DIAMOND) == 0, "the diamonds must be pawned on login");
                    check(count(back, ModItems.VAULT.get()) == 1, "a vault expected on login");
                    PlayerOutHandler.setOut(back, false);
                    logout(back);
                })
                .thenSucceed();
    }

    /** A bankrupt player is hunted, only they see the collector, and being caught costs debt */
    @GameTest(template = FLOOR, timeoutTicks = 600)
    public static void debtCollectorCatchesBankrupt(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper, UUID.randomUUID(), "qualif_hunted");
        ServerPlayer other = mockPlayer(helper, UUID.randomUUID(), "qualif_other");
        helper.onEachTick(() -> { if (player.isAlive()) player.doTick(); });
        PlayerOutHandler.setOut(player, true);
        DebtData debt = DebtData.getPlayerDebtData(helper.getLevel().getServer());
        float[] before = {0};
        DebtCollectorEntity[] collector = {null};

        helper.startSequence()
                .thenExecute(() -> DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.BANKRUPT, -1))
                .thenWaitUntil(() -> {
                    List<DebtCollectorEntity> found = collectorsOf(helper, player);
                    check(found.size() == 1, "one collector expected, found " + found.size());
                    collector[0] = found.getFirst();
                })
                .thenExecute(() -> {
                    double distance = collector[0].distanceTo(player);
                    check(distance >= 11 && distance <= 60, "the collector must show up on the horizon, at " + distance);
                    check(collector[0].broadcastToPlayer(player), "the target must see it");
                    check(!collector[0].broadcastToPlayer(other), "nobody else may see it");
                    check(!collector[0].hurt(helper.getLevel().damageSources().playerAttack(other), 100), "it must not take damage");
                    check(!collector[0].canBeSeenAsEnemy(), "no mob may target it");
                    before[0] = debt.getDebt(player.getUUID());
                    collector[0].teleportTo(player.getX() + 0.5, player.getY(), player.getZ());
                })
                .thenWaitUntil(() -> check(!player.isAlive(), "the caught player must die"))
                .thenExecute(() -> {
                    float added = (debt.getDebt(player.getUUID()) - before[0]) / STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt();
                    check(added >= STCConfigServer.CONFIG.DEBT_COLLECTOR_PENALTY_BANKRUPT.getAsInt(), "the penalty must be added to the debt, added " + added);
                    check(DebtCollectorManager.getHunt(player.getUUID()) == null, "the hunt must end once caught");
                    check(!collector[0].isAlive(), "the collector must vanish");
                    check(DebtData.getPlayerDebtData(player.server).getBankruptAmount(player.getUUID()) == 1, "being caught must not count a bankruptcy");
                    logout(player);
                    logout(other);
                })
                .thenSucceed();
    }

    /** A night hunt on a player that is not bankrupt: being caught takes time, and can make them bankrupt */
    @GameTest(template = FLOOR, timeoutTicks = 600)
    public static void nightHuntPushesToBankruptcy(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper, UUID.randomUUID(), "qualif_night");
        helper.onEachTick(() -> { if (player.isAlive()) player.doTick(); });
        PlayerOutData out = PlayerOutData.getPlayerOutData(helper.getLevel().getServer());
        int penalty = STCConfigServer.CONFIG.DEBT_COLLECTOR_PENALTY_BANKRUPT.getAsInt() * STCConfigServer.CONFIG.TIME_TO_MONEY.getAsInt();

        helper.startSequence()
                .thenExecute(() -> {
                    account(player).setBalance(penalty / 2); // less than the penalty: caught means bankrupt
                    DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.NIGHT,
                            helper.getLevel().getServer().overworld().getGameTime() + 20 * 60);
                })
                .thenWaitUntil(() -> check(!collectorsOf(helper, player).isEmpty(), "no collector yet"))
                .thenExecute(() -> {
                    DebtCollectorEntity collector = collectorsOf(helper, player).getFirst();
                    collector.teleportTo(player.getX() + 0.5, player.getY(), player.getZ());
                })
                .thenWaitUntil(() -> check(!player.isAlive(), "the caught player must die"))
                .thenExecute(() -> {
                    check(out.isOut(player.getUUID()), "a player caught with less than the penalty must go bankrupt");
                    check(DebtData.getPlayerDebtData(player.server).getBankruptAmount(player.getUUID()) == 1, "one bankruptcy expected");
                    logout(player);
                })
                .thenSucceed();
    }

    /** A night hunt that times out gives up; a dismissed bankrupt hunt does not come back right away */
    @GameTest(template = FLOOR, timeoutTicks = 300)
    public static void huntsEnd(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper, UUID.randomUUID(), "qualif_ends");
        ServerLevel level = helper.getLevel();
        helper.startSequence()
                .thenExecute(() -> DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.NIGHT, level.getServer().overworld().getGameTime() + 40))
                .thenExecuteAfter(80, () -> check(DebtCollectorManager.getHunt(player.getUUID()) == null, "the night hunt must give up"))
                .thenExecute(() -> {
                    PlayerOutHandler.setOut(player, true);
                    DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.BANKRUPT, -1);
                    DebtCollectorManager.dismiss(level.getServer(), player.getUUID());
                })
                .thenExecuteAfter(45, () -> {
                    check(DebtCollectorManager.getHunt(player.getUUID()) == null, "a dismissed hunt must not restart right away");
                    PlayerOutHandler.setOut(player, false);
                    logout(player);
                })
                .thenSucceed();
    }

    /** The vault stays locked while bankrupt, only opens for its owner, and gives everything back */
    @GameTest(template = FLOOR, timeoutTicks = 100)
    public static void vaultLocking(GameTestHelper helper) {
        ServerPlayer owner = mockPlayer(helper, UUID.randomUUID(), "qualif_vault");
        ServerPlayer thief = mockPlayer(helper, UUID.randomUUID(), "qualif_thief");
        owner.getInventory().add(new ItemStack(Items.DIAMOND, 4));
        owner.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        PlayerOutHandler.setOut(owner, true);
        check(count(owner, ModItems.VAULT.get()) == 1, "a vault expected");
        check(owner.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "the chestplate must be pawned");

        // Locked while bankrupt
        owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, findVault(owner));
        owner.getMainHandItem().use(helper.getLevel(), owner, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(count(owner, Items.DIAMOND) == 0, "a bankrupt player must not open the vault");

        // Not for someone else
        ItemStack stolen = owner.getMainHandItem().copy();
        thief.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stolen);
        thief.getMainHandItem().use(helper.getLevel(), thief, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(count(thief, Items.DIAMOND) == 0, "another player must not open the vault");

        // Back to normal: everything is given back, the armor worn again
        PlayerOutHandler.setOut(owner, false);
        owner.getMainHandItem().use(helper.getLevel(), owner, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(count(owner, Items.DIAMOND) == 4, "the diamonds must come back, got " + count(owner, Items.DIAMOND));
        check(owner.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE), "the chestplate must be worn again");
        check(count(owner, ModItems.VAULT.get()) == 0, "the vault must be used up");
        logout(owner);
        logout(thief);
        helper.succeed();
    }

    private static ItemStack findVault(ServerPlayer player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(ModItems.VAULT.get())) {
                player.getInventory().setItem(i, ItemStack.EMPTY);
                return stack;
            }
        }
        throw new GameTestAssertException("no vault");
    }

    /** A target too far away: the collector shows up again on its horizon */
    @GameTest(template = FLOOR, timeoutTicks = 400)
    public static void collectorFollowsAcrossTheMap(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper, UUID.randomUUID(), "qualif_far");
        helper.onEachTick(() -> { if (player.isAlive()) player.doTick(); });
        DebtCollectorEntity[] collector = {null};
        helper.startSequence()
                .thenExecute(() -> {
                    account(player).setBalance(10_000);
                    DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.NIGHT,
                            helper.getLevel().getServer().overworld().getGameTime() + 20 * 60);
                })
                .thenWaitUntil(() -> {
                    check(!collectorsOf(helper, player).isEmpty(), "no collector yet");
                    collector[0] = collectorsOf(helper, player).getFirst();
                })
                .thenExecute(() -> {
                    // A real player keeps the chunks around them ticking; the mock one needs them forced
                    int cx = ((int) player.getX() + 150) >> 4;
                    int cz = (int) player.getZ() >> 4;
                    for (int dx = -5; dx <= 5; dx++) for (int dz = -5; dz <= 5; dz++) helper.getLevel().setChunkForced(cx + dx, cz + dz, true);
                    player.teleportTo(helper.getLevel(), player.getX() + 150, player.getY(), player.getZ(), 0, 0);
                })
                .thenWaitUntil(() -> {
                    double d = collector[0].isAlive() ? collector[0].distanceTo(player) : Double.MAX_VALUE;
                    DebtCollectorEntity current = collectorsOf(helper, player).stream().findFirst().orElse(null);
                    check(current != null && current.distanceTo(player) < 70, "the collector must come back on the horizon, at " + d);
                })
                .thenExecute(() -> {
                    DebtCollectorManager.endHunt(player.server, player.getUUID());
                    logout(player);
                })
                .thenSucceed();
    }

    /** Walled in with blocks: the collector gets stuck, then walks through the walls and catches the player anyway */
    @GameTest(template = FLOOR, timeoutTicks = 4000, batch = "bunker")
    public static void bunkerDoesNotSave(GameTestHelper helper) {
        ServerPlayer player = mockPlayer(helper, UUID.randomUUID(), "qualif_bunker");
        helper.onEachTick(() -> { if (player.isAlive()) player.doTick(); });
        PlayerOutData out = PlayerOutData.getPlayerOutData(helper.getLevel().getServer());
        long[] caughtAt = {-1};

        // A glass box around the player, roof and floor included
        net.minecraft.core.BlockPos feet = player.blockPosition();
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 2; dy++) for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dz == 0 && (dy == 0 || dy == 1)) continue;
            helper.getLevel().setBlockAndUpdate(feet.offset(dx, dy, dz), net.minecraft.world.level.block.Blocks.GLASS.defaultBlockState());
        }
        PlayerOutHandler.setOut(player, true);

        helper.startSequence()
                .thenExecute(() -> DebtCollectorManager.startHunt(player, DebtCollectorManager.HuntType.BANKRUPT, -1))
                .thenWaitUntil(() -> check(collectorsOf(helper, player).stream().anyMatch(DebtCollectorEntity::isPhasing),
                        "the collector must end up walking through the walls"))
                .thenWaitUntil(() -> {
                    check(DebtCollectorManager.isBeingCollected(player.getUUID()) || !player.isAlive(), "not caught yet");
                    if (caughtAt[0] < 0) caughtAt[0] = helper.getTick();
                })
                .thenExecute(() -> check(player.isAlive(), "the player must stay alive during the screamer"))
                .thenWaitUntil(() -> check(!player.isAlive(), "the caught player must die after the screamer"))
                .thenExecute(() -> {
                    check(helper.getTick() - caughtAt[0] >= 25, "the death must wait for the screamer, waited " + (helper.getTick() - caughtAt[0]));
                    check(out.isOut(player.getUUID()), "still bankrupt");
                    logout(player);
                })
                .thenSucceed();
    }
}
