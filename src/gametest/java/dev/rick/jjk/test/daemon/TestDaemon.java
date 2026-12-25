package dev.rick.jjk.test.daemon;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.gametest.framework.GameTestBatch;
import net.minecraft.gametest.framework.GameTestBatchFactory;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestInstance;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.MultipleTestTracker;
import net.minecraft.gametest.framework.StructureGridSpawner;
import net.minecraft.server.level.ServerLevel;

/**
 * The warm test server behind {@code tools/testd/testd} (docs/FAST_TEST_PROMPT.md). Active only with
 * {@code -Djjk.testd.port=<port>}: the game test server then stays up after its (empty) first run and takes requests on
 * a localhost socket, one line each: {@code run <selector>}. It answers {@code FAIL <id> <message>} per failed test,
 * then {@code DONE <total> <failed> <ms>}. Never part of the mod jar (gametest source set only).
 */
public final class TestDaemon {
    public static final int PORT = Integer.getInteger("jjk.testd.port", 0);
    public static final boolean ENABLED = PORT > 0;

    private record Request(String selector, PrintWriter out, CountDownLatch done) {}

    private static final ConcurrentLinkedQueue<Request> QUEUE = new ConcurrentLinkedQueue<>();
    private static final ConcurrentLinkedQueue<Request> listQueue = new ConcurrentLinkedQueue<>();
    private static Request current;
    private static MultipleTestTracker tracker;
    private static List<GameTestInfo> all = List.of();
    private static long startedAt;
    private static long startTick;
    private static GameTestServer serverRef;
    private static volatile boolean ready;

    private TestDaemon() {}

    /** True while nothing is running or queued: the server may sleep between ticks. */
    public static boolean idle() {
        return ready && current == null && QUEUE.isEmpty() && listQueue.isEmpty();
    }

    public static void listen() {
        ready = true;
        Thread t = new Thread(TestDaemon::acceptLoop, "jjk-testd");
        t.setDaemon(true);
        t.start();
    }

    private static void acceptLoop() {
        try (ServerSocket server = new ServerSocket(PORT, 8, InetAddress.getLoopbackAddress())) {
            System.out.println("[testd] listening on " + PORT);
            while (true) {
                try (Socket s = server.accept()) {
                    BufferedReader in = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
                    PrintWriter out = new PrintWriter(s.getOutputStream(), true, StandardCharsets.UTF_8);
                    String line = in.readLine();
                    if (line == null) continue;
                    line = line.trim();
                    if (line.equals("ping")) { out.println("pong"); continue; }
                    if (line.equals("stop")) { out.println("bye"); out.flush(); Runtime.getRuntime().halt(0); }
                    if (line.startsWith("list ")) {
                        Request r = new Request(line.substring(5).trim(), out, new CountDownLatch(1));
                        listQueue.add(r);
                        r.done().await();
                        continue;
                    }
                    boolean cont = line.startsWith("cont ");
                    if (!line.startsWith("run ") && !cont) { out.println("ERR unknown request"); continue; }
                    Request r = new Request((cont ? "+" : "") + line.substring(line.indexOf(' ') + 1).trim(), out, new CountDownLatch(1));
                    QUEUE.add(r);
                    r.done().await();
                } catch (Exception e) {
                    System.out.println("[testd] request failed: " + e);
                }
            }
        } catch (Exception e) {
            System.out.println("[testd] cannot listen: " + e);
        }
    }

    /** Called on the server thread at the end of every tick. */
    public static void tick(GameTestServer server) {
        Request list = listQueue.poll();
        if (list != null) {
            try {
                // Registration order, as vanilla batches a full run: the client rebuilds exactly those batches.
                java.util.Set<net.minecraft.resources.Identifier> wanted = new java.util.HashSet<>();
                GameTestServer.getTestsForSelection(server.registryAccess(), list.selector())
                        .forEach(h -> wanted.add(h.key().identifier()));
                server.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.TEST_INSTANCE).listElements()
                        .filter(h -> !h.value().manualOnly() && wanted.contains(h.key().identifier()))
                        .forEach(h -> list.out().println("ID " + h.key().identifier() + " "
                                + h.value().batch().unwrapKey().map(k -> k.identifier().toString()).orElse("?")));
            } catch (Exception e) {
                list.out().println("ERR " + oneLine(String.valueOf(e)));
            }
            list.out().println("END");
            list.out().flush();
            list.done().countDown();
        }
        if (current != null) {
            if (tracker.isDone()) finish();
            return;
        }
        Request next = QUEUE.poll();
        if (next == null) return;
        current = next;
        try {
            start(server, next.selector());
        } catch (Exception e) {
            next.out().println("ERR " + oneLine(String.valueOf(e)));
            next.out().println("DONE 0 0 0");
            next.done().countDown();
            current = null;
        }
    }

    private static StructureGridSpawner spawner;

    private static void start(GameTestServer server, String selector) {
        boolean continueGrid = selector.startsWith("+");
        if (continueGrid) selector = selector.substring(1);
        ServerLevel level = server.overworld();
        // One selector, or several separated by spaces (the sharded full run sends explicit test ids).
        java.util.LinkedHashMap<net.minecraft.resources.Identifier, Holder.Reference<GameTestInstance>> picked = new java.util.LinkedHashMap<>();
        for (String one : selector.split("\\s+")) {
            GameTestServer.getTestsForSelection(server.registryAccess(), one)
                    .filter(h -> !h.value().manualOnly()).forEach(h -> picked.putIfAbsent(h.key().identifier(), h));
        }
        List<Holder.Reference<GameTestInstance>> tests = List.copyOf(picked.values());
        if (tests.isEmpty()) throw new IllegalArgumentException("no tests match " + selector);
        List<GameTestBatch> batches = GameTestBatchFactory.divideIntoBatches(tests, GameTestBatchFactory.DIRECT, server);
        if (!continueGrid || spawner == null) {
            var random = level.getRandom();
            // Exactly as vanilla's startTests: y 4, and the world spawn moved there so the test chunks stay loaded.
            BlockPos origin = new BlockPos(random.nextIntBetweenInclusive(-14999992, 14999992), 4,
                    random.nextIntBetweenInclusive(-14999992, 14999992));
            level.setRespawnData(net.minecraft.world.level.storage.LevelData.RespawnData.of(level.dimension(), origin, 0, 0));
            spawner = new StructureGridSpawner(dim -> origin, 8, false);
        }
        // "cont" requests keep laying tests out on the same grid, the way one vanilla run lays out all its batches.
        GameTestRunner runner = GameTestRunner.Builder.fromBatches(batches, server).newStructureSpawner(spawner).build();
        all = runner.getTestInfos();
        tracker = new MultipleTestTracker(all);
        startedAt = System.nanoTime();
        serverRef = server;
        startTick = server.getTickCount();
        runner.start();
    }

    private static void finish() {
        long ms = (System.nanoTime() - startedAt) / 1_000_000;
        List<GameTestInfo> failed = new ArrayList<>(tracker.getFailedRequired());
        failed.addAll(tracker.getFailedOptional());
        for (GameTestInfo info : failed) {
            Throwable err = info.getError();
            String msg = err == null ? "failed" : err instanceof net.minecraft.gametest.framework.GameTestException g
                    ? g.getDescription().getString() : String.valueOf(err.getMessage());
            current.out().println("FAIL " + info.id() + " " + oneLine(msg));
        }
        for (GameTestInfo info : all) {
            current.out().println("TIME " + info.id() + " " + info.getTest().batch().unwrapKey().map(k -> k.identifier().toString()).orElse("?")
                    + " " + info.getTick());
        }
        current.out().println("DONE " + tracker.getTotalCount() + " " + tracker.getFailedRequiredCount() + " " + ms
                + " " + (serverRef.getTickCount() - startTick));
        current.out().flush();
        current.done().countDown();
        current = null;
        tracker = null;
    }

    private static String oneLine(String s) {
        return s.replace('\n', ' ').replace('\r', ' ');
    }
}
