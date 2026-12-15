package dev.rick.jjk.compat.client;

import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Function;

/** A client resource reloader: prepare off-thread from the resources, then apply on the main thread. */
public final class Reload {
    private Reload() {}

    public static <T> void register(ResourceLocation id, Function<ResourceManager, T> prepare, Consumer<T> apply) {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleResourceReloadListener<T>() {
            @Override
            public ResourceLocation getFabricId() {
                return id;
            }

            @Override
            public CompletableFuture<T> load(ResourceManager rm, ProfilerFiller profiler, Executor executor) {
                return CompletableFuture.supplyAsync(() -> prepare.apply(rm), executor);
            }

            @Override
            public CompletableFuture<Void> apply(T data, ResourceManager rm, ProfilerFiller profiler, Executor executor) {
                return CompletableFuture.runAsync(() -> apply.accept(data), executor);
            }
        });
    }
}
