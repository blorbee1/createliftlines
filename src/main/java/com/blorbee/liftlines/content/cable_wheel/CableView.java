package com.blorbee.liftlines.content.cable_wheel;

import com.blorbee.liftlines.CreateLiftLines;
import com.blorbee.liftlines.content.cable.CableStrength;
import com.blorbee.liftlines.content.cable_wheel.client.CableRenderEvents;
import net.createmod.catnip.platform.CatnipServices;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.joml.Vector3d;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record CableView(ResourceLocation dimension, UUID id, CableStrength strength, double speed, List<Section> sections) implements CustomPacketPayload {
    private static final Type<CableView> TYPE = new Type<>(CreateLiftLines.path("cable_view"));
    private static final StreamCodec<RegistryFriendlyByteBuf, CableView> CODEC = StreamCodec.ofMember(CableView::write, CableView::read);

    public record Section(double phase, List<Vector3d> points) {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (view, context) ->
            CatnipServices.PLATFORM.executeOnClientOnly(() -> () -> CableRenderEvents.receive(view)));
    }

    @Override
    public Type<CableView> type() {
        return TYPE;
    }

    static void send(ServerPlayer player, CableWheelBlockEntity wheel, List<Vector3d> loop) {
        List<Section> sections = new ArrayList<>();
        Vector3d eye = new Vector3d(player.getX(), player.getEyeY(), player.getZ());
        double distance = 0;
        int start = -1;
        double phase = 0;

        for (int i = 1; i < loop.size(); i++) {
            Vector3d a = loop.get(i - 1);
            Vector3d b = loop.get(i);
            double length = a.distance(b);
            boolean close = a.distanceSquared(eye) <= (72 + length) * (72 + length);

            if (close && start < 0) {
                start = i - 1;
                phase = wheel.getCablePhase() - distance;
            }

            if (start >= 0 && (!close || i == loop.size() - 1)) {
                sections.add(new Section(phase, loop.subList(start, close ? i + 1 : i)));
                start = -1;
            }
            distance += length;
        }

        if (sections.isEmpty())
            return;

        double speed = wheel.isCableBlocked() ? 0 : wheel.getSpeed() * Math.PI / 600 * wheel.getCableRadius();
        PacketDistributor.sendToPlayer(player, new CableView(player.level().dimension().location(), wheel.getCableId(), wheel.getCableStrength(), speed, sections));
    }

    private void write(RegistryFriendlyByteBuf buffer) {
        buffer.writeResourceLocation(dimension);
        buffer.writeUUID(id);
        buffer.writeEnum(strength);
        buffer.writeDouble(speed);
        buffer.writeVarInt(sections.size());

        for (Section section : sections) {
            buffer.writeDouble(section.phase());
            BlockPos origin = BlockPos.containing(section.points().getFirst().x, section.points().getFirst().y, section.points().getFirst().z);
            buffer.writeBlockPos(origin);
            buffer.writeVarInt(section.points().size());

            for (Vector3d point : section.points()) {
                buffer.writeFloat((float) (point.x - origin.getX()));
                buffer.writeFloat((float) (point.y - origin.getY()));
                buffer.writeFloat((float) (point.z - origin.getZ()));
            }
        }
    }

    private static CableView read(RegistryFriendlyByteBuf buffer) {
        ResourceLocation dimension = buffer.readResourceLocation();
        UUID id = buffer.readUUID();
        CableStrength strength = buffer.readEnum(CableStrength.class);
        double speed = buffer.readDouble();
        int count = buffer.readVarInt();
        List<Section> sections = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            double phase = buffer.readDouble();
            BlockPos origin = buffer.readBlockPos();
            int size = buffer.readVarInt();
            List<Vector3d> points = new ArrayList<>();

            for (int j = 0; j < size; j++) {
                points.add(new Vector3d(buffer.readFloat(), buffer.readFloat(), buffer.readFloat()).add(origin.getX(), origin.getY(), origin.getZ()));
            }

            sections.add(new Section(phase, points));
        }

        return new CableView(dimension, id, strength, speed, sections);
    }
}
