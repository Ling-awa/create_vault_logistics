package io.github.Ling.create_varied_vaults.vault.registry;

import java.util.LinkedHashMap;
import java.util.Map;

import io.github.Ling.create_varied_vaults.CreateVariedVaults;
import io.github.Ling.create_varied_vaults.vault.VaultFunction;
import io.github.Ling.create_varied_vaults.vault.VaultVariant;
import io.github.Ling.create_varied_vaults.vault.VaultVariants;
import io.github.Ling.create_varied_vaults.vault.block.VaultBlock;
import io.github.Ling.create_varied_vaults.vault.block.VaultBlockItem;
import io.github.Ling.create_varied_vaults.vault.blockentity.VaultBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlock;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointBlockItem;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundCheckpointMenu;
import io.github.Ling.create_varied_vaults.vault.inbound.InboundStationMenu;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlock;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlockItem;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlock;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockItem;
import io.github.Ling.create_varied_vaults.vault.item.MissingItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块 / 物品 / 方块实体类型的注册入口：**循环 {@link VaultVariants#ALL} 生成 19 套**，不手写 19 遍
 * （PLAN §5.2）。原版 {@code create:item_vault} 是"铁 + 原版功能"那一格，按用户要求保持原样、不注册也不改。
 *
 * <p>每个变体必须有**自己的** {@link BlockEntityType}：Create 的多方块连通只看方块实体类型
 * （PLAN §2.3），共用类型会让不同档次/功能拼成一个多方块。
 */
public final class AllVaults {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateVariedVaults.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateVariedVaults.MODID);
    /** 缺失模组物品的占位物；不放进创造页，只在旧内容缺 id 时出现。 */
    public static final DeferredItem<MissingItem> MISSING_ITEM = ITEMS.registerItem(
        "missing_item", properties -> new MissingItem(properties.stacksTo(64)));
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateVariedVaults.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, CreateVariedVaults.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<InboundCheckpointMenu>> INBOUND_CHECKPOINT_MENU =
        MENUS.register("inbound_checkpoint", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new InboundCheckpointMenu(
                AllVaults.INBOUND_CHECKPOINT_MENU.get(), id, inventory, data)));
    public static final DeferredHolder<MenuType<?>, MenuType<InboundStationMenu>> WAREHOUSE_STATION_MENU =
        MENUS.register("warehouse_station", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new InboundStationMenu(
                AllVaults.WAREHOUSE_STATION_MENU.get(), id, inventory, data)));

    /** 入库仓库站点：贴容器/保险库，发布地址与容量。 */
    public static final DeferredBlock<WarehouseStationBlock> WAREHOUSE_STATION = BLOCKS.register(
        "warehouse_station", () -> new WarehouseStationBlock(
            BlockBehaviour.Properties.of().strength(2.0f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> WAREHOUSE_STATION_ITEM = ITEMS.register(
        "warehouse_station", () -> new WarehouseStationBlockItem(WAREHOUSE_STATION.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WarehouseStationBlockEntity>>
        WAREHOUSE_STATION_BE = BLOCK_ENTITY_TYPES.register("warehouse_station",
            () -> BlockEntityType.Builder.of(WarehouseStationBlockEntity::new, WAREHOUSE_STATION.get())
                .build(null));

    public static final DeferredBlock<InboundCheckpointBlock> INBOUND_CHECKPOINT = BLOCKS.register(
        "inbound_checkpoint", () -> new InboundCheckpointBlock(
            BlockBehaviour.Properties.of().strength(2.0f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> INBOUND_CHECKPOINT_ITEM = ITEMS.register(
        "inbound_checkpoint", () -> new InboundCheckpointBlockItem(
            INBOUND_CHECKPOINT.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InboundCheckpointBlockEntity>>
        INBOUND_CHECKPOINT_BE = BLOCK_ENTITY_TYPES.register("inbound_checkpoint",
            () -> BlockEntityType.Builder.of(InboundCheckpointBlockEntity::new, INBOUND_CHECKPOINT.get())
                .build(null));

    public static final DeferredBlock<SendPortBlock> SEND_PORT = BLOCKS.register(
        "send_port", () -> new SendPortBlock(
            BlockBehaviour.Properties.of().strength(2.0f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> SEND_PORT_ITEM = ITEMS.register(
        "send_port", () -> new SendPortBlockItem(SEND_PORT.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SendPortBlockEntity>>
        SEND_PORT_BE = BLOCK_ENTITY_TYPES.register("send_port",
            () -> BlockEntityType.Builder.of(SendPortBlockEntity::new, SEND_PORT.get())
                .build(null));

    private static final Map<VaultVariant, DeferredBlock<VaultBlock>> BLOCKS_BY_VARIANT = new LinkedHashMap<>();
    private static final Map<VaultVariant, DeferredItem<VaultBlockItem>> ITEMS_BY_VARIANT = new LinkedHashMap<>();
    private static final Map<VaultVariant, DeferredHolder<BlockEntityType<?>, BlockEntityType<VaultBlockEntity>>>
        TYPES_BY_VARIANT = new LinkedHashMap<>();

    static {
        for (VaultVariant variant : VaultVariants.ALL) {
            DeferredBlock<VaultBlock> block = BLOCKS.register(
                variant.id(), () -> new VaultBlock(vaultProperties(variant), variant)
            );
            BLOCKS_BY_VARIANT.put(variant, block);

            ITEMS_BY_VARIANT.put(variant, ITEMS.register(
                variant.id(), () -> new VaultBlockItem(block.get(), new Item.Properties())
            ));

            // 供应商在注册表解析时才执行，那时 TYPES_BY_VARIANT 已经填满，可以安全自引用。
            TYPES_BY_VARIANT.put(variant, BLOCK_ENTITY_TYPES.register(variant.id(), () -> createType(variant)));
        }
    }

    private AllVaults() {
    }

    public static void register(IEventBus modEventBus) {
        BLOCKS.register(modEventBus);
        ITEMS.register(modEventBus);
        BLOCK_ENTITY_TYPES.register(modEventBus);
        MENUS.register(modEventBus);
    }

    /** 变体 → 方块实体类型（联通、能力、自检都走这里）。 */
    public static BlockEntityType<VaultBlockEntity> blockEntityType(VaultVariant variant) {
        return require(TYPES_BY_VARIANT, variant).get();
    }

    /** 变体 → 方块。资源生成、客户端模型替换、自检都从这里取。 */
    public static VaultBlock block(VaultVariant variant) {
        return require(BLOCKS_BY_VARIANT, variant).get();
    }

    /** 变体 → 方块物品。 */
    public static VaultBlockItem item(VaultVariant variant) {
        return require(ITEMS_BY_VARIANT, variant).get();
    }

    public static int count() {
        return BLOCKS_BY_VARIANT.size();
    }

    private static <T> T require(Map<VaultVariant, T> map, VaultVariant variant) {
        T value = map.get(variant);
        if (value == null) {
            throw new IllegalArgumentException("No registry entry for vault variant " + variant.id());
        }
        return value;
    }

    // 用独立方法而不是 lambda：字段初始化式里直接引用自己会触发 "self-reference in initializer"。
    private static BlockEntityType<VaultBlockEntity> createType(VaultVariant variant) {
        return BlockEntityType.Builder.of(
            (pos, state) -> new VaultBlockEntity(TYPES_BY_VARIANT.get(variant).get(), pos, state),
            BLOCKS_BY_VARIANT.get(variant).get()
        ).build(null);
    }

    /** 与 Create 的保险库手感一致：软金属、抗爆 1200、需要镐；地图颜色按主体材质区分。 */
    private static BlockBehaviour.Properties vaultProperties(VaultVariant variant) {
        return BlockBehaviour.Properties.of()
            .mapColor(mapColor(variant.function()))
            .sound(SoundType.NETHERITE_BLOCK)
            .strength(3.0F, 6.0F)
            .explosionResistance(1200.0F)
            .requiresCorrectToolForDrops();
    }

    private static MapColor mapColor(VaultFunction function) {
        return switch (function) {
            case ITEM -> MapColor.TERRACOTTA_BLUE;
            case ANDESITE -> MapColor.TERRACOTTA_LIGHT_GRAY;
            case COPPER -> MapColor.TERRACOTTA_ORANGE;
            case BRASS -> MapColor.TERRACOTTA_YELLOW;
            case STURDY -> MapColor.TERRACOTTA_BLACK;
        };
    }
}
