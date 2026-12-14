package io.github.Ling.create_vault_logistics.vault.client.ponder;

import java.util.Iterator;
import java.util.List;

import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorBlockEntity;
import com.simibubi.create.content.kinetics.chainConveyor.ChainConveyorPackage;
import com.simibubi.create.content.logistics.box.PackageItem;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagePort.frogport.FrogportBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.WiFiParticle;
import com.simibubi.create.foundation.ponder.CreateSceneBuilder;

import io.github.Ling.create_vault_logistics.vault.registry.AllVaults;

import net.createmod.catnip.math.Pointing;
import net.createmod.ponder.api.PonderPalette;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * A single walk-through of the inbound checkpoint: bind the network, place the
 * checkpoint and stations, insert a package, watch the transit packagers send it
 * through frogports and chain conveyors, then configure the task/parallelism.
 *
 * <p>The Ponder world is only a stage: the animations below modify the same block
 * entity fields that Create's own packager/frogport/chain-conveyor Ponder scenes use,
 * instead of running the real logistics network.
 */
public final class VaultPonderScenes {

    private VaultPonderScenes() {
    }

    public static void inboundCheckpoint(SceneBuilder builder, SceneBuildingUtil util) {
        CreateSceneBuilder scene = new CreateSceneBuilder(builder);
        scene.title("inbound_checkpoint", "Inbound Checkpoint");
        scene.configureBasePlate(0, 0, 11);
        scene.scaleSceneView(0.8f);
        scene.setSceneOffsetY(-0.5f);
        scene.showBasePlate();
        scene.rotateCameraY(180);

        Selection vaults = util.select()
            .fromTo(1, 1, 2, 3, 1, 4)
            .add(util.select().fromTo(5, 1, 2, 7, 1, 2));
        Selection chain = util.select()
            .position(3, 4, 3)
            .add(util.select().fromTo(9, 1, 3, 9, 4, 3));
        Selection stockTicker = util.select().position(7, 1, 3);
        Selection checkpoint = util.select().position(6, 1, 3);
        Selection stations = util.select().fromTo(1, 2, 3, 3, 2, 3);
        Selection destinationPackagers = util.select().fromTo(1, 1, 5, 3, 1, 5);
        Selection destinationLinks = util.select().fromTo(1, 1, 6, 3, 1, 6);
        Selection senderFrogs = util.select().fromTo(1, 2, 5, 3, 2, 5);
        Selection inboundPackagers = util.select().fromTo(1, 2, 2, 3, 2, 2);
        Selection receiverFrogs = util.select().fromTo(1, 3, 2, 3, 3, 2);
        Selection transitPackager = util.select().position(5, 2, 2);
        Selection transitFrog = util.select().position(5, 3, 2);
        Selection hatch = util.select().position(5, 1, 3);
        Selection burners = util.select().position(6, 1, 4)
            .add(util.select().position(7, 1, 4));

        BlockPos stockTickerPos = new BlockPos(7, 1, 3);
        BlockPos checkpointPos = new BlockPos(6, 1, 3);
        BlockPos transitPackagerPos = new BlockPos(5, 2, 2);
        BlockPos transitFrogPos = new BlockPos(5, 3, 2);
        BlockPos hatchPos = new BlockPos(5, 1, 3);
        BlockPos baseChainPos = new BlockPos(3, 4, 3);

        scene.idle(10);
        show(scene, vaults, Direction.UP);
        scene.idle(10);
        show(scene, chain, Direction.DOWN);
        scene.world().setKineticSpeed(chain, 32);
        scene.idle(20);
        narrate(scene, util, 80,
            "Vaults, shafts and chain conveyors form the basic warehouse structure.",
            new BlockPos(3, 1, 3));
        scene.idle(60);

        show(scene, stockTicker, Direction.DOWN);
        scene.idle(15);
        scene.overlay()
            .showControls(util.vector().topOf(stockTickerPos), Pointing.DOWN, 40)
            .rightClick()
            .withItem(AllVaults.INBOUND_CHECKPOINT_ITEM.get().getDefaultInstance());
        scene.idle(10);
        narrate(scene, util, 90,
            "Hold the Inbound Checkpoint or a Warehouse Station and right-click the Stock Ticker to copy its frequency.",
            stockTickerPos);
        scene.idle(60);

        show(scene, checkpoint, Direction.DOWN);
        scene.idle(15);
        narrate(scene, util, 90,
            "Place the Inbound Checkpoint against a container. The attached container becomes the transit warehouse.",
            checkpointPos);
        scene.idle(60);

        show(scene, stations, Direction.DOWN);
        scene.idle(10);
        narrate(scene, util, 90,
            "Warehouse Stations must also be attached to a container; they report its contents and address.",
            new BlockPos(2, 2, 3));
        scene.idle(50);

        narrate(scene, util, 80,
            "Right-click a Warehouse Station with an empty hand to edit its address.",
            new BlockPos(2, 2, 3));
        scene.idle(20);
        scene.overlay()
            .showControls(util.vector().topOf(new BlockPos(1, 2, 3)), Pointing.DOWN, 25)
            .rightClick();
        label(scene, util, "A", new BlockPos(1, 2, 3));
        scene.idle(10);
        label(scene, util, "B", new BlockPos(2, 2, 3));
        scene.idle(10);
        label(scene, util, "C", new BlockPos(3, 2, 3));
        scene.idle(50);

        show(scene, destinationPackagers, Direction.DOWN);
        scene.idle(5);
        show(scene, destinationLinks, Direction.DOWN);
        scene.idle(5);
        show(scene, senderFrogs, Direction.DOWN);
        scene.idle(15);
        narrate(scene, util, 90,
            "These are the outbound packagers: link them to the network with Stock Links; their frogports send ordered items out.",
            new BlockPos(1, 1, 5));
        scene.idle(60);

        show(scene, transitPackager, Direction.DOWN);
        scene.idle(5);
        show(scene, transitFrog, Direction.DOWN);
        scene.idle(5);
        show(scene, hatch, Direction.DOWN);
        scene.idle(10);
        narrate(scene, util, 100,
            "The transit warehouse needs a plain packager and a frogport. Do not link it to the network or power it.",
            transitPackagerPos);
        scene.idle(60);

        show(scene, burners, Direction.DOWN);
        scene.idle(10);
        narrate(scene, util, 80,
            "Both the checkpoint and the Stock Ticker need a Stock Keeper, such as a blaze burner.",
            new BlockPos(6, 1, 4));
        scene.idle(50);

        narrate(scene, util, 110,
            "Sneak-right-click the checkpoint to configure sorting. Every lower bound must be met, or any upper bound forces sorting.",
            checkpointPos);
        scene.idle(20);
        scene.overlay()
            .showControls(util.vector().topOf(checkpointPos), Pointing.DOWN, 40)
            .rightClick();
        scene.idle(50);

        ItemStack boxA = box("A");
        scene.overlay()
            .showControls(util.vector().topOf(hatchPos), Pointing.DOWN, 40)
            .rightClick()
            .withItem(boxA);
        scene.idle(10);
        narrate(scene, util, 90,
            "Insert a package into the transit warehouse through an Item Hatch. The checkpoint will read and sort it.",
            hatchPos);
        scene.idle(50);

        scene.world().setKineticSpeed(chain, 32);
        ItemStack boxB = box("B");
        ItemStack boxC = box("C");
        animateTransit(scene, transitPackagerPos, transitFrogPos, boxA);
        animateTransit(scene, transitPackagerPos, transitFrogPos, boxB);
        animateTransit(scene, transitPackagerPos, transitFrogPos, boxC);
        spreadLoopingPackages(scene, baseChainPos);
        narrate(scene, util, 100,
            "The checkpoint repacks the sorted contents with the transit packagers and sends them to A, B and C.",
            transitPackagerPos);
        scene.idle(70);

        show(scene, inboundPackagers, Direction.DOWN);
        scene.idle(5);
        show(scene, receiverFrogs, Direction.DOWN);
        scene.idle(10);
        narrate(scene, util, 80,
            "The inbound packagers are not linked. Their frogports receive packages and unpack them into the vaults.",
            new BlockPos(1, 3, 2));
        scene.idle(20);
        receiveAndUnpack(scene, baseChainPos, 1, boxA);
        receiveAndUnpack(scene, baseChainPos, 2, boxB);
        receiveAndUnpack(scene, baseChainPos, 3, boxC);
        scene.idle(40);

        wifi(scene, stockTickerPos);
        wifi(scene, new BlockPos(1, 1, 6));
        create(scene, new BlockPos(1, 1, 5), boxA);
        narrate(scene, util, 100,
            "Stock Links on destination packagers let the Stock Ticker order items from those warehouses. Right-click the keeper to order.",
            new BlockPos(1, 1, 5));
        scene.idle(60);

        narrate(scene, util, 100,
            "Right-click the checkpoint to set the transit address, priority and filters.",
            checkpointPos);
        scene.idle(30);
        narrate(scene, util, 90,
            "After setting the address, sneak-right-click the keeper to create a sorting task.",
            new BlockPos(6, 1, 4));
        scene.idle(40);

        narrate(scene, util, 100,
            "The task sorts by filter and moves items into sturdy or brass vaults by the configured thresholds.",
            new BlockPos(1, 1, 2));
        scene.idle(60);

        narrate(scene, util, 90,
            "Add more plain packagers and frogports to the transit warehouse to increase parallelism; set the limit per address in the checkpoint.",
            transitPackagerPos);
        scene.idle(40);
        narrate(scene, util, 80,
            "The number of packagers on the transit warehouse limits the maximum parallel speed.",
            transitPackagerPos);
        scene.idle(60);
    }

    private static void show(CreateSceneBuilder scene, Selection selection, Direction direction) {
        scene.world().showSection(selection, direction);
    }

    private static void narrate(CreateSceneBuilder scene, SceneBuildingUtil util, int duration,
                                String text, BlockPos point) {
        scene.overlay()
            .showText(duration)
            .text(text)
            .attachKeyFrame()
            .placeNearTarget()
            .pointAt(util.vector().centerOf(point));
        // Keep the next line from appearing before this one has finished.
        scene.idle(duration + 5);
    }

    private static void label(CreateSceneBuilder scene, SceneBuildingUtil util, String text, BlockPos point) {
        scene.overlay()
            .showText(20)
            .text(text)
            .colored(PonderPalette.BLUE)
            .placeNearTarget()
            .pointAt(util.vector().centerOf(point));
        scene.idle(25);
    }

    private static ItemStack box(String address) {
        ItemStack box = PackageItem.containing(List.of(new ItemStack(Items.DIAMOND, 4)));
        PackageItem.addAddress(box, address);
        return box;
    }

    private static void animateTransit(CreateSceneBuilder scene, BlockPos packagerPos, BlockPos frogPos,
                                       ItemStack box) {
        create(scene, packagerPos, box);
        scene.idle(20);
        clear(scene, packagerPos);
        send(scene, frogPos, box);
        scene.idle(25);
    }

    private static void receiveAndUnpack(CreateSceneBuilder scene, BlockPos chainPos, int lane, ItemStack box) {
        receive(scene, new BlockPos(lane, 3, 2), box);
        scene.idle(15);
        removeLoopingPackage(scene, chainPos, box);
        unpack(scene, new BlockPos(lane, 2, 2), box);
        scene.idle(35);
    }

    private static void removeLoopingPackage(CreateSceneBuilder scene, BlockPos chainPos, ItemStack box) {
        String address = PackageItem.getAddress(box);
        scene.world().modifyBlockEntity(chainPos, ChainConveyorBlockEntity.class, be -> {
            for (Iterator<ChainConveyorPackage> iterator = be.getLoopingPackages().iterator(); iterator.hasNext(); ) {
                ChainConveyorPackage pkg = iterator.next();
                if (address == null || address.equals(PackageItem.getAddress(pkg.item))) {
                    iterator.remove();
                    return;
                }
            }
        });
    }

    private static void spreadLoopingPackages(CreateSceneBuilder scene, BlockPos chainPos) {
        scene.world().modifyBlockEntity(chainPos, ChainConveyorBlockEntity.class, be -> {
            List<ChainConveyorPackage> packages = be.getLoopingPackages();
            for (int i = 0; i < packages.size(); i++) {
                packages.get(i).chainPosition = i * 1.5f;
            }
        });
    }

    private static void create(CreateSceneBuilder scene, BlockPos pos, ItemStack box) {
        scene.world().modifyBlockEntity(pos, PackagerBlockEntity.class, be -> {
            be.animationTicks = PackagerBlockEntity.CYCLE;
            be.animationInward = false;
            be.heldBox = box.copy();
        });
    }

    private static void unpack(CreateSceneBuilder scene, BlockPos pos, ItemStack box) {
        scene.world().modifyBlockEntity(pos, PackagerBlockEntity.class, be -> {
            be.animationTicks = PackagerBlockEntity.CYCLE;
            be.animationInward = true;
            be.previouslyUnwrapped = box.copy();
        });
    }

    private static void clear(CreateSceneBuilder scene, BlockPos pos) {
        scene.world().modifyBlockEntity(pos, PackagerBlockEntity.class,
            be -> be.heldBox = ItemStack.EMPTY);
    }

    private static void send(CreateSceneBuilder scene, BlockPos frogPos, ItemStack box) {
        scene.world().modifyBlockEntity(frogPos, FrogportBlockEntity.class,
            be -> be.startAnimation(box.copy(), true));
    }

    private static void receive(CreateSceneBuilder scene, BlockPos frogPos, ItemStack box) {
        scene.world().modifyBlockEntity(frogPos, FrogportBlockEntity.class,
            be -> be.startAnimation(box.copy(), false));
    }

    private static void wifi(CreateSceneBuilder scene, BlockPos pos) {
        scene.addInstruction(s -> {
            Vec3 vec = Vec3.atCenterOf(pos);
            s.getWorld().addParticle(new WiFiParticle.Data(), vec.x, vec.y, vec.z, 1, 1, 1);
        });
    }
}
