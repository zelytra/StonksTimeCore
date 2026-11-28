package com.github.timepsilon.packets.client;

import com.github.timepsilon.block.entity.server.StonksTemporalChronoscopeEntity;
import com.github.timepsilon.client.gui.StonksTemporalChronoscopeMenu;
import com.github.timepsilon.packets.ModPackets;
import com.github.timepsilon.time.PlayerOutData;
import io.netty.buffer.ByteBuf;
import net.createmod.catnip.net.base.ServerboundPacketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public record StonksTemporalChronoscopeMoneyPacket(BlockPos STCPos) implements ServerboundPacketPayload {

    private static final double MAX_DISTANCE_SQR = 8 * 8;

    public static final StreamCodec<ByteBuf, StonksTemporalChronoscopeMoneyPacket> STREAM_CODEC = BlockPos.STREAM_CODEC.map(
            StonksTemporalChronoscopeMoneyPacket::new, StonksTemporalChronoscopeMoneyPacket::STCPos
    );

    @Override
    public PacketTypeProvider getTypeProvider() {
        return ModPackets.COMPUTE_SCT;
    }


    @Override
    public void handle(ServerPlayer player) {
        // The position comes from the client: only accept the chronoscope the player currently has open.
        // Otherwise any client could sell the content of any chronoscope in the world (and load its chunk),
        // even while being out of time.
        if (!(player.containerMenu instanceof StonksTemporalChronoscopeMenu menu)) return;
        StonksTemporalChronoscopeEntity stcBE = menu.contentHolder;
        if (stcBE == null || stcBE.isRemoved() || !stcBE.getBlockPos().equals(STCPos)) return;
        if (stcBE.getLevel() != player.level() || !menu.stillValid(player)) return;
        if (player.distanceToSqr(Vec3.atCenterOf(STCPos)) > MAX_DISTANCE_SQR) return;
        if (PlayerOutData.getPlayerOutData(player.server).isOut(player.getUUID())) return;

        stcBE.computeSCTAmount(player);
    }
}
