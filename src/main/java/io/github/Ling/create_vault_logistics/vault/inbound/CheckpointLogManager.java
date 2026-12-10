package io.github.Ling.create_vault_logistics.vault.inbound;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import io.github.Ling.create_vault_logistics.CreateVaultLogistics;
import io.github.Ling.create_vault_logistics.vault.warehouse.GasContent;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.fluids.FluidStack;

/**
 * Per-checkpoint diagnostic log files.
 *
 * <p>Logging is opt-in through {@code /vaultlogistics inbound log start}. Each enable creates
 * one file under {@code logs/create_vault_logistics/inbound/} named from the dimension,
 * checkpoint coordinates and start time. A separate {@code .snapshot.log} contains the
 * initial warehouse inventory, so the main file stays a chronological operation log.
 *
 * <p>The session is intentionally kept outside the block entity: a chunk unload/load does
 * not silently stop an active log. The checkpoint persists the file name so a server
 * restart resumes appending to the same session instead of creating a new file.
 */
public final class CheckpointLogManager {

    private static final DateTimeFormatter FILE_TIME =
        DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final DateTimeFormatter LINE_TIME =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Map<Key, Session> SESSIONS = new HashMap<>();

    private CheckpointLogManager() {
    }

    public record Key(ResourceKey<Level> dimension, BlockPos pos) {
    }

    /** Start a new file and return its file name (stored in the checkpoint NBT). */
    public static synchronized String start(ServerLevel level,
                                            InboundCheckpointBlockEntity checkpoint) throws IOException {
        Key key = new Key(level.dimension(), checkpoint.getBlockPos());
        stopLocked(key);
        String fileName = uniqueFileName(level, checkpoint.getBlockPos());
        Session session = open(level, checkpoint, fileName, true);
        SESSIONS.put(key, session);
        return fileName;
    }

    /** Re-open an existing file after a restart or chunk load. */
    public static synchronized void resume(ServerLevel level,
                                           InboundCheckpointBlockEntity checkpoint,
                                           String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return;
        }
        Key key = new Key(level.dimension(), checkpoint.getBlockPos());
        if (SESSIONS.containsKey(key)) {
            return;
        }
        try {
            SESSIONS.put(key, open(level, checkpoint, sanitize(fileName), false));
        } catch (IOException failure) {
            CreateVaultLogistics.LOGGER.warn(
                "[checkpoint-log] could not resume {} for {}: {}",
                fileName, checkpoint.getBlockPos(), failure.toString());
        }
    }

    public static synchronized void stop(ServerLevel level, BlockPos pos) {
        stopLocked(new Key(level.dimension(), pos));
    }

    public static synchronized void stopAll() {
        for (Session session : new ArrayList<>(SESSIONS.values())) {
            session.close();
        }
        SESSIONS.clear();
    }

    public static synchronized boolean isActive(ServerLevel level, BlockPos pos) {
        return SESSIONS.containsKey(new Key(level.dimension(), pos));
    }

    public static synchronized Path currentFile(ServerLevel level, BlockPos pos) {
        Session session = SESSIONS.get(new Key(level.dimension(), pos));
        return session == null ? null : session.mainFile;
    }

    public static synchronized int lineCount(ServerLevel level, BlockPos pos) {
        Session session = SESSIONS.get(new Key(level.dimension(), pos));
        return session == null ? 0 : session.lines;
    }

    /** Write one event; a no-op when logging is not active for this checkpoint. */
    public static void log(ServerLevel level, BlockPos pos, String category, String message) {
        Session session;
        synchronized (CheckpointLogManager.class) {
            session = SESSIONS.get(new Key(level.dimension(), pos));
        }
        if (session != null) {
            session.write(level.getGameTime(), category, message);
        }
    }

    /**
     * Send a warehouse change to every active checkpoint on the same network. Warehouse
     * audits are network-scoped, while logs are checkpoint-scoped.
     */
    public static void logNetwork(ServerLevel level, UUID network, String category,
                                  String message) {
        if (network == null) {
            return;
        }
        List<Session> sessions;
        synchronized (CheckpointLogManager.class) {
            sessions = new ArrayList<>(SESSIONS.values());
        }
        for (Session session : sessions) {
            if (session.network != null && session.network.equals(network)
                && session.key.dimension().equals(level.dimension())) {
                session.write(level.getGameTime(), category, message);
            }
        }
    }

    // ------------------------------------------------------------------ files

    private static String uniqueFileName(ServerLevel level, BlockPos pos) {
        String dimension = level.dimension().location().toString()
            .replace(':', '_').replace('/', '_');
        String base = "inbound_" + dimension + "_" + pos.getX() + "_" + pos.getY()
            + "_" + pos.getZ() + "_" + LocalDateTime.now().format(FILE_TIME);
        Path dir = logDirectory();
        String name = base + ".log";
        int suffix = 1;
        while (Files.exists(dir.resolve(name))) {
            name = base + "_" + suffix++ + ".log";
        }
        return name;
    }

    private static String sanitize(String fileName) {
        return Path.of(fileName).getFileName().toString();
    }

    private static Session open(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                String fileName, boolean fresh) throws IOException {
        Path dir = logDirectory();
        Files.createDirectories(dir);
        Path main = dir.resolve(fileName);
        String snapshotName = fileName.endsWith(".log")
            ? fileName.substring(0, fileName.length() - 4) + ".snapshot.log"
            : fileName + ".snapshot.log";
        Path snapshot = dir.resolve(snapshotName);
        boolean created = fresh || !Files.exists(main);
        BufferedWriter writer = Files.newBufferedWriter(main, StandardCharsets.UTF_8,
            StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        Session session = new Session(new Key(level.dimension(), checkpoint.getBlockPos()),
            checkpoint.frequency(), main, snapshot, writer);
        try {
            if (created) {
                session.write(level.getGameTime(), "SESSION",
                    "started checkpoint=" + checkpoint.getBlockPos().toShortString()
                        + " dimension=" + level.dimension().location()
                        + " frequency=" + checkpoint.frequency()
                        + " staging=" + checkpoint.stagingAddress()
                        + " addresses=" + checkpoint.addresses().size()
                        + " file=" + main.getFileName());
                writeSnapshot(level, checkpoint, snapshot);
                session.write(level.getGameTime(), "SESSION", "snapshot=" + snapshot.getFileName());
            } else {
                session.write(level.getGameTime(), "SESSION",
                    "resumed checkpoint=" + checkpoint.getBlockPos().toShortString()
                        + " file=" + main.getFileName());
                if (Files.notExists(snapshot)) {
                    writeSnapshot(level, checkpoint, snapshot);
                    session.write(level.getGameTime(), "SESSION",
                        "recreated missing snapshot=" + snapshot.getFileName());
                }
            }
            return session;
        } catch (IOException | RuntimeException failure) {
            session.close();
            throw failure;
        }
    }

    private static void writeSnapshot(ServerLevel level, InboundCheckpointBlockEntity checkpoint,
                                      Path path) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8,
            StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            writer.write("# checkpoint snapshot\n");
            writer.write("# checkpoint=" + checkpoint.getBlockPos().toShortString()
                + " dimension=" + level.dimension().location()
                + " gameTime=" + level.getGameTime() + "\n");
            writer.write("# created=" + LocalDateTime.now().format(LINE_TIME) + "\n");
            for (String line : checkpoint.debugLines()) {
                writer.write(line);
                writer.write('\n');
            }
            for (String address : checkpoint.addresses()) {
                WarehouseStationBlockEntity station =
                    InboundNetwork.station(level, checkpoint.frequency(), address);
                if (station == null) {
                    writer.write("station " + address + " <missing>\n");
                    continue;
                }
                writer.write("station " + address + " pos=" + station.getBlockPos().toShortString()
                    + " target=" + (station.target() == null ? "<none>"
                    : station.target().getClass().getSimpleName()) + "\n");
                for (ItemStack stack : station.stockContents()) {
                    if (!stack.isEmpty()) {
                        writer.write("  item " + describe(stack) + "\n");
                    }
                }
                for (FluidStack fluid : station.fluidContents()) {
                    if (!fluid.isEmpty()) {
                        writer.write("  fluid " + fluid.getHoverName().getString()
                            + " " + fluid.getAmount() + "mB\n");
                    }
                }
                for (GasContent gas : io.github.Ling.create_vault_logistics.vault.compat.ccb
                    .GasCompatLoader.gasVirtualContents(station)) {
                    writer.write("  gas " + gas.stack().getHoverName().getString()
                        + " " + gas.amount() + " GU\n");
                }
            }
        }
    }

    private static String describe(ItemStack stack) {
        return stack.getHoverName().getString() + " x" + stack.getCount()
            + " components=" + stack.getComponents();
    }

    private static Path logDirectory() {
        return FMLPaths.GAMEDIR.get().resolve("logs")
            .resolve("create_vault_logistics").resolve("inbound");
    }

    private static void stopLocked(Key key) {
        Session session = SESSIONS.remove(key);
        if (session != null) {
            session.close();
        }
    }

    private static final class Session {
        private final Key key;
        private final UUID network;
        private final Path mainFile;
        private final Path snapshotFile;
        private final BufferedWriter writer;
        private int lines;
        private boolean broken;

        private Session(Key key, UUID network, Path mainFile, Path snapshotFile,
                        BufferedWriter writer) {
            this.key = key;
            this.network = network;
            this.mainFile = mainFile;
            this.snapshotFile = snapshotFile;
            this.writer = writer;
        }

        private synchronized void write(long gameTime, String category, String message) {
            if (broken) {
                return;
            }
            String clean = message == null ? "" : message.replace('\r', ' ')
                .replace('\n', ' ');
            String line = "[" + LocalDateTime.now().format(LINE_TIME) + "]"
                + "[tick=" + gameTime + "][" + category + "] " + clean;
            try {
                writer.write(line);
                writer.newLine();
                writer.flush();
                lines++;
            } catch (IOException failure) {
                broken = true;
                // Logging must never break the server tick; report once and keep going.
                CreateVaultLogistics.LOGGER.warn(
                    "[checkpoint-log] write {} failed; session disabled: {}",
                    mainFile, failure.toString());
            }
        }

        private synchronized void close() {
            try {
                writer.close();
            } catch (IOException failure) {
                CreateVaultLogistics.LOGGER.warn(
                    "[checkpoint-log] close {} failed: {}", mainFile, failure.toString());
            }
        }
    }
}
