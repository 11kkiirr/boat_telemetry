package dev.boattrainer.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** CPU rasterization runs off-thread; an unchanged chart is one textured quad per frame. */
final class ChartTexture implements AutoCloseable {
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Boat Telemetry charts"); thread.setDaemon(true); return thread;
    });
    private static final AtomicInteger IDS = new AtomicInteger();
    static final AtomicInteger BUILDS = new AtomicInteger();
    static final AtomicInteger FAILURES = new AtomicInteger();
    private record Raster(int width, int height, int[] pixels) { }
    private final Identifier id = Identifier.fromNamespaceAndPath("boat_telemetry", "chart/" + IDS.incrementAndGet());
    private CompletableFuture<Raster> pending;
    private int width = -1, height = -1, scale;
    private long revision = Long.MIN_VALUE;
    private boolean registered, closed;

    void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h, long revision, Consumer<Graphics2D> painter) {
        if (closed || w < 1 || h < 1) return;
        int scale = Math.clamp(Minecraft.getInstance().getWindow().getGuiScale(), 2, 4);
        if (width != w || height != h || this.scale != scale || this.revision != revision) {
            width = w; height = h; this.scale = scale; this.revision = revision;
            if (pending != null) pending.cancel(false);
            pending = CompletableFuture.supplyAsync(() -> raster(w, h, scale, painter), WORKER);
        }
        if (pending != null && pending.isDone()) {
            try {
                Raster raster = pending.join();
                NativeImage pixels = new NativeImage(raster.width(), raster.height(), false);
                pixels.getPixelBytes().order(ByteOrder.nativeOrder()).asIntBuffer().put(raster.pixels());
                Minecraft.getInstance().getTextureManager().register(id, new LinearTexture(pixels));
                registered = true;
            } catch (RuntimeException e) { FAILURES.incrementAndGet(); BoatTelemetryClient.LOGGER.error("Cannot create chart texture", e); }
            pending = null;
        }
        if (registered) graphics.blit(id, x, y, x + w, y + h, 0, 1, 0, 1);
        else graphics.fill(x, y, x + w, y + h, 0xFF0B1420);
    }
    private static Raster raster(int width, int height, int scale, Consumer<Graphics2D> painter) {
        BUILDS.incrementAndGet();
        BufferedImage image = new BufferedImage(width * scale, height * scale, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        try {
            g.scale(scale, scale);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            painter.accept(g);
        } finally { g.dispose(); }
        int[] pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        for (int i = 0; i < pixels.length; i++) {
            int pixel = pixels[i];
            pixels[i] = (pixel & 0xFF00FF00) | ((pixel >>> 16) & 255) | ((pixel & 255) << 16);
        }
        return new Raster(image.getWidth(), image.getHeight(), pixels);
    }
    private static final class LinearTexture extends DynamicTexture {
        LinearTexture(NativeImage image) {
            super(() -> "Boat Telemetry chart", image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }
    @Override public void close() {
        closed = true;
        if (pending != null) { pending.cancel(false); pending = null; }
        if (registered) { Minecraft.getInstance().getTextureManager().release(id); registered = false; }
    }
    static void shutdown() { WORKER.shutdownNow(); }
}
