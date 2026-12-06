package io.github.Ling.create_varied_vaults.vault.network;

import java.util.List;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBinding;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseBindingStatus;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseRef;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import com.simibubi.create.content.logistics.packager.PackagingRequest;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;

import org.apache.commons.lang3.mutable.MutableBoolean;

/** 自定义出库：假物品只做路由，真正抽库的是带 WarehouseRef 的真实物品。 */
@EventBusSubscriber(modid = CreateVariedVaults.MODID)
public final class WarehouseOrderNetwork {

    private static final double MAX_DISTANCE_SQR = 10 * 10;

    private WarehouseOrderNetwork() {
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(WarehouseOrderPayload.TYPE, WarehouseOrderPayload.STREAM_CODEC,
            WarehouseOrderNetwork::handle);
    }

    private static void handle(WarehouseOrderPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            ServerLevel level = player.serverLevel();
            if (player.getEyePosition().distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE_SQR) {
                return;
            }
            if (!(level.getBlockEntity(payload.pos()) instanceof WarehouseManagerBlockEntity manager)) {
                return;
            }
            if (payload.address().isBlank() || payload.warehouse().isBlank()) {
                return;
            }
            WarehouseBinding binding = manager.bindings().stream()
                .filter(candidate -> candidate.address().equals(payload.warehouse()))
                .filter(candidate -> candidate.status() == WarehouseBindingStatus.READY)
                .findFirst().orElse(null);
            if (binding == null) {
                return;
            }
            ItemStack real = WarehouseRef.strip(payload.item());
            if (real.isEmpty() || real.getCount() <= 0) {
                return;
            }
            int count = Math.max(1, payload.count());
            PackagerBlockEntity packager = binding.packagers().stream()
                .filter(candidate -> level.getBlockEntity(candidate.getBlockPos().above())
                    instanceof com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity)
                .findFirst().orElse(null);
            if (packager == null) {
                return;
            }
            PackagingRequest request = PackagingRequest.create(
                real.copyWithCount(1), count, payload.address(), 0,
                new MutableBoolean(true), 1, level.random.nextInt(), null);
            packager.attemptToSend(List.of(request));
        });
    }

    public record WarehouseOrderPayload(BlockPos pos, String warehouse, ItemStack item, int count,
                                        String address) implements CustomPacketPayload {
        public static final Type<WarehouseOrderPayload> TYPE =
            new Type<>(CreateVariedVaults.asResource("warehouse_order"));
        public static final StreamCodec<RegistryFriendlyByteBuf, WarehouseOrderPayload> STREAM_CODEC =
            StreamCodec.composite(
                BlockPos.STREAM_CODEC, WarehouseOrderPayload::pos,
                ByteBufCodecs.STRING_UTF8, WarehouseOrderPayload::warehouse,
                ItemStack.OPTIONAL_STREAM_CODEC, WarehouseOrderPayload::item,
                ByteBufCodecs.VAR_INT, WarehouseOrderPayload::count,
                ByteBufCodecs.STRING_UTF8, WarehouseOrderPayload::address,
                WarehouseOrderPayload::new
            );

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
