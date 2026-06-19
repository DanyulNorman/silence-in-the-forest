package com.danyulnorman.silenceintheforest;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SifPackets {

    public record MarkSyncPayload(Map<UUID, Float> playerData) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<MarkSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("silence_in_the_forest", "mark_sync"));

        public static final StreamCodec<FriendlyByteBuf, MarkSyncPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeInt(payload.playerData().size());
                payload.playerData().forEach((uuid, rem) -> { buf.writeUUID(uuid); buf.writeFloat(rem); });
            },
            buf -> {
                int n = buf.readInt();
                Map<UUID, Float> data = new LinkedHashMap<>(n);
                for (int i = 0; i < n; i++) data.put(buf.readUUID(), buf.readFloat());
                return new MarkSyncPayload(data);
            }
        );

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }

    public record TreeDebugSyncPayload(List<BlockPos> trees, List<BlockPos> infected) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<TreeDebugSyncPayload> TYPE =
            new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("silence_in_the_forest", "tree_debug_sync"));

        public static final StreamCodec<FriendlyByteBuf, TreeDebugSyncPayload> CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeInt(payload.trees().size());
                payload.trees().forEach(buf::writeBlockPos);
                buf.writeInt(payload.infected().size());
                payload.infected().forEach(buf::writeBlockPos);
            },
            buf -> {
                int nt = buf.readInt();
                List<BlockPos> trees = new ArrayList<>(nt);
                for (int i = 0; i < nt; i++) trees.add(buf.readBlockPos());
                int ni = buf.readInt();
                List<BlockPos> infected = new ArrayList<>(ni);
                for (int i = 0; i < ni; i++) infected.add(buf.readBlockPos());
                return new TreeDebugSyncPayload(trees, infected);
            }
        );

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() { return TYPE; }
    }
}
