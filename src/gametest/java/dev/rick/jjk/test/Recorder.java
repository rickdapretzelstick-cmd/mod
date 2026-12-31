package dev.rick.jjk.test;

import dev.rick.jjk.client.fx.FxClock;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.Channels;
import java.nio.channels.WritableByteChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ArrayBlockingQueue;

/**
 * Films the live client straight into a video file (tools/film.py): the game goes a tick at a time and every picture is drawn once, at
 * the exact moment of the film it belongs to, and handed to ffmpeg as it is. No picture is drawn that isn't kept, and none is
 * ever a file of its own. The sounds that would have played go beside it, with their times.
 */
public final class Recorder {
    /** While on, the game's own frames between two pictures are not drawn ({@code NoWastedFramesMixin}). */
    public static volatile boolean idle;
    private static final int FPS = Integer.parseInt(System.getenv().getOrDefault("JJK_FPS", "30"));
    /** For stills: every pixel's own colour kept. */
    private static final boolean BEST = System.getenv("JJK_BEST") != null;
    private static final byte[] END = new byte[0];

    private Recorder() {}

    /** Films {@code ticks} from here into {@code JJK_FILM/name.mp4}; {@code slow}: 0.5 is half speed, with every picture real. */
    public static void film(ClientGameTestContext ctx, String name, int ticks, double slow, Runnable each) throws IOException {
        Path dir = Path.of(System.getenv().getOrDefault("JJK_FILM", "film"));
        Files.createDirectories(dir);
        int[] size = ctx.computeOnClient(mc -> new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight()});
        Process ff = new ProcessBuilder("ffmpeg", "-y", "-loglevel", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", size[0] + "x" + size[1], "-r", "" + FPS, "-i", "-",
                "-an", "-c:v", "libx264", "-preset", "ultrafast", "-crf", BEST ? "2" : "10", "-threads", "1", "-pix_fmt", BEST ? "yuv444p" : "yuv420p", dir.resolve(name + ".mp4").toString())
                .redirectError(ProcessBuilder.Redirect.INHERIT).start();
        ArrayBlockingQueue<Object> ready = new ArrayBlockingQueue<>(6), free = new ArrayBlockingQueue<>(6);
        for (int i = 0; i < 5; i++) free.add(ByteBuffer.allocateDirect(size[0] * size[1] * 4));
        Thread out = new Thread(() -> {
            try (OutputStream o = ff.getOutputStream(); WritableByteChannel ch = Channels.newChannel(o)) {
                for (Object b; (b = ready.take()) != END; ) {
                    ByteBuffer p = (ByteBuffer) b;
                    while (p.hasRemaining()) ch.write(p);
                    p.clear();
                    free.add(p);
                }
            } catch (IOException | InterruptedException e) {
                throw new RuntimeException(e);
            }
        }, "film");
        out.start();
        long start = ctx.computeOnClient(mc -> mc.level.getGameTime()), began = System.nanoTime();
        double step = 20.0 / FPS * slow, next = 0;
        int drawn = 0;
        SoundLog.take();
        SoundLog.recording = true;
        ctx.runOnClient(mc -> FxClock.pin(() -> mc.level == null ? 0 : (long) ((mc.level.getGameTime() + (double) Math.max(0, ShowcaseCamera.pinnedPartial)) * 50_000_000L)));
        idle = true;
        try {
            for (int t = 0; t < ticks; t++) {
                for (; next < t + 1 - 1e-6; next += step) {
                    float part = (float) (next - t);
                    ByteBuffer to = (ByteBuffer) free.take();
                    ctx.runOnClient(mc -> picture(mc, part, to));
                    ready.put(to);
                    drawn++;
                }
                ctx.runOnClient(mc -> ShowcaseCamera.pinnedPartial = 0);
                if (each != null) each.run();
                ctx.waitTick();
            }
            ready.put(END);
            out.join();
            if (ff.waitFor() != 0) throw new IOException("ffmpeg: " + ff.exitValue());
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            idle = false;
            SoundLog.recording = false;
            ShowcaseCamera.pinnedPartial = -1;
            ctx.runOnClient(mc -> FxClock.pin(null));
        }
        // (Its times from the start of the film, in seconds of it.)
        StringBuilder sounds = new StringBuilder();
        for (String l : SoundLog.take().split("\n")) {
            int sp = l.indexOf(' ');
            if (sp > 0) sounds.append(String.format(java.util.Locale.ROOT, "%.4f", (Double.parseDouble(l.substring(0, sp)) - start) / 20 / slow)).append(l.substring(sp)).append('\n');
        }
        double[] ear = ctx.computeOnClient(mc -> new double[] {mc.player.getX(), mc.player.getY(), mc.player.getZ()});
        Files.writeString(dir.resolve(name + ".sounds"), ear[0] + " " + ear[1] + " " + ear[2] + "\n" + sounds);
        System.out.printf("[film] %s: %d pictures in %.1f s, %.1f a second%n", name, drawn, (System.nanoTime() - began) / 1e9, drawn / ((System.nanoTime() - began) / 1e9));
    }

    private static void picture(Minecraft mc, float part, ByteBuffer to) {
        idle = false;
        ShowcaseCamera.pinnedPartial = part;
        try {
            DeltaTracker at = dev.rick.jjk.test.mixin.FilmDeltaAccessor.jjkTest$at(part);
            mc.gameRenderer.update(at);
            mc.gameRenderer.extract(at, true);
            mc.gameRenderer.render();
            com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().submit();
            boolean[] got = {false};
            Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(), im -> {
                MemoryUtil.memCopy(im.getPointer(), MemoryUtil.memAddress(to), to.capacity());
                im.close();
                got[0] = true;
            });
            // (Handed over once it is drawn, which nobody starts on until told to.)
            com.mojang.blaze3d.systems.RenderSystem.getDevice().createCommandEncoder().submit();
            org.lwjgl.opengl.GL11C.glFinish();
            for (int i = 0; i < 2000 && !got[0]; i++) {
                com.mojang.blaze3d.systems.RenderSystem.executePendingTasks();
                if (!got[0]) Thread.sleep(0, 200_000);
            }
            if (!got[0]) throw new IllegalStateException("No picture");
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            idle = true;
        }
    }
}
