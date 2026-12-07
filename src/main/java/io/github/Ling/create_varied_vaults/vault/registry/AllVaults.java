package io.github.Ling.create_varied_vaults.vault.registry;

import com.mojang.serialization.Codec;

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
import io.github.Ling.create_varied_vaults.vault.inbound.SortingConfigMenu;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlock;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.SendPortBlockItem;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerBlock;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerBlockItem;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseManagerMenu;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlock;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockEntity;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseStationBlockItem;
import io.github.Ling.create_varied_vaults.vault.inbound.WarehouseTaskMenu;
import io.github.Ling.create_varied_vaults.vault.item.MissingItem;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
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
 * 鏂瑰潡 / 鐗╁搧 / 鏂瑰潡瀹炰綋绫诲瀷鐨勬敞鍐屽叆鍙ｏ細**寰幆 {@link VaultVariants#ALL} 鐢熸垚 19 濂?*锛屼笉鎵嬪啓 19 閬? * 锛圥LAN 搂5.2锛夈€傚師鐗?{@code create:item_vault} 鏄?閾?+ 鍘熺増鍔熻兘"閭ｄ竴鏍硷紝鎸夌敤鎴疯姹備繚鎸佸師鏍枫€佷笉娉ㄥ唽涔熶笉鏀广€? *
 * <p>姣忎釜鍙樹綋蹇呴』鏈?*鑷繁鐨?* {@link BlockEntityType}锛欳reate 鐨勫鏂瑰潡杩為€氬彧鐪嬫柟鍧楀疄浣撶被鍨? * 锛圥LAN 搂2.3锛夛紝鍏辩敤绫诲瀷浼氳涓嶅悓妗ｆ/鍔熻兘鎷兼垚涓€涓鏂瑰潡銆? */
public final class AllVaults {

    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(CreateVariedVaults.MODID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(CreateVariedVaults.MODID);
    /** 缂哄け妯＄粍鐗╁搧鐨勫崰浣嶇墿锛涗笉鏀捐繘鍒涢€犻〉锛屽彧鍦ㄦ棫鍐呭缂?id 鏃跺嚭鐜般€?*/
    public static final DeferredItem<MissingItem> MISSING_ITEM = ITEMS.registerItem(
        "missing_item", properties -> new MissingItem(properties.stacksTo(64)));
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
        DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateVariedVaults.MODID);
    public static final DeferredRegister<MenuType<?>> MENUS =
        DeferredRegister.create(Registries.MENU, CreateVariedVaults.MODID);
    public static final DeferredRegister<DataComponentType<?>> DATA_COMPONENTS =
        DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, CreateVariedVaults.MODID);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> WAREHOUSE_REF =
        DATA_COMPONENTS.register("warehouse_ref", () -> DataComponentType.<String>builder()
            .persistent(Codec.STRING)
            .networkSynchronized(ByteBufCodecs.STRING_UTF8)
            .build());
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> WAREHOUSE_UNSELLABLE =
        DATA_COMPONENTS.register("warehouse_unsellable", () -> DataComponentType.<Boolean>builder()
            .persistent(Codec.BOOL)
            .networkSynchronized(ByteBufCodecs.BOOL)
            .build());

    public static final DeferredHolder<MenuType<?>, MenuType<InboundCheckpointMenu>> INBOUND_CHECKPOINT_MENU =
        MENUS.register("inbound_checkpoint", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new InboundCheckpointMenu(
                AllVaults.INBOUND_CHECKPOINT_MENU.get(), id, inventory, data)));
    public static final DeferredHolder<MenuType<?>, MenuType<WarehouseManagerMenu>> WAREHOUSE_MANAGER_MENU =
        MENUS.register("warehouse_manager", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new WarehouseManagerMenu(
                AllVaults.WAREHOUSE_MANAGER_MENU.get(), id, inventory, data)));
    public static final DeferredHolder<MenuType<?>, MenuType<WarehouseTaskMenu>> WAREHOUSE_TASK_MENU =
        MENUS.register("warehouse_task", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new WarehouseTaskMenu(
                AllVaults.WAREHOUSE_TASK_MENU.get(), id, inventory, data)));
    public static final DeferredHolder<MenuType<?>, MenuType<SortingConfigMenu>> SORTING_CONFIG_MENU =
        MENUS.register("sorting_config", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new SortingConfigMenu(
                AllVaults.SORTING_CONFIG_MENU.get(), id, inventory, data)));
    public static final DeferredHolder<MenuType<?>, MenuType<InboundStationMenu>> WAREHOUSE_STATION_MENU =
        MENUS.register("warehouse_station", () -> IMenuTypeExtension.create(
            (id, inventory, data) -> new InboundStationMenu(
                AllVaults.WAREHOUSE_STATION_MENU.get(), id, inventory, data)));

    /** 鍏ュ簱浠撳簱绔欑偣锛氳创瀹瑰櫒/淇濋櫓搴擄紝鍙戝竷鍦板潃涓庡閲忋€?*/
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

    public static final DeferredBlock<WarehouseManagerBlock> WAREHOUSE_MANAGER = BLOCKS.register(
        "warehouse_manager", () -> new WarehouseManagerBlock(
            BlockBehaviour.Properties.of().strength(2.0f).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredItem<BlockItem> WAREHOUSE_MANAGER_ITEM = ITEMS.register(
        "warehouse_manager", () -> new WarehouseManagerBlockItem(
            WAREHOUSE_MANAGER.get(), new Item.Properties()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WarehouseManagerBlockEntity>>
        WAREHOUSE_MANAGER_BE = BLOCK_ENTITY_TYPES.register("warehouse_manager",
            () -> BlockEntityType.Builder.of(WarehouseManagerBlockEntity::new, WAREHOUSE_MANAGER.get())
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

            // 渚涘簲鍟嗗湪娉ㄥ唽琛ㄨВ鏋愭椂鎵嶆墽琛岋紝閭ｆ椂 TYPES_BY_VARIANT 宸茬粡濉弧锛屽彲浠ュ畨鍏ㄨ嚜寮曠敤銆?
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
        DATA_COMPONENTS.register(modEventBus);
    }

    /** 鍙樹綋 鈫?鏂瑰潡瀹炰綋绫诲瀷锛堣仈閫氥€佽兘鍔涖€佽嚜妫€閮借蛋杩欓噷锛夈€?*/
    public static BlockEntityType<VaultBlockEntity> blockEntityType(VaultVariant variant) {
        return require(TYPES_BY_VARIANT, variant).get();
    }

    /** 鍙樹綋 鈫?鏂瑰潡銆傝祫婧愮敓鎴愩€佸鎴风妯″瀷鏇挎崲銆佽嚜妫€閮戒粠杩欓噷鍙栥€?*/
    public static VaultBlock block(VaultVariant variant) {
        return require(BLOCKS_BY_VARIANT, variant).get();
    }

    /** 鍙樹綋 鈫?鏂瑰潡鐗╁搧銆?*/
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

    // 鐢ㄧ嫭绔嬫柟娉曡€屼笉鏄?lambda锛氬瓧娈靛垵濮嬪寲寮忛噷鐩存帴寮曠敤鑷繁浼氳Е鍙?"self-reference in initializer"銆?
    private static BlockEntityType<VaultBlockEntity> createType(VaultVariant variant) {
        return BlockEntityType.Builder.of(
            (pos, state) -> new VaultBlockEntity(TYPES_BY_VARIANT.get(variant).get(), pos, state),
            BLOCKS_BY_VARIANT.get(variant).get()
        ).build(null);
    }

    /** 涓?Create 鐨勪繚闄╁簱鎵嬫劅涓€鑷达細杞噾灞炪€佹姉鐖?1200銆侀渶瑕侀晲锛涘湴鍥鹃鑹叉寜涓讳綋鏉愯川鍖哄垎銆?*/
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

