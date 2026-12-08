package com.seibel.distanthorizons.core.file.fullDatafile.V2;

import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiGeneratorPlan;
import com.seibel.distanthorizons.api.enums.worldGeneration.EDhApiWorldGeneratorReturnType;
import com.seibel.distanthorizons.api.interfaces.override.worldGenerator.IDhApiWorldGenerator;
import com.seibel.distanthorizons.core.config.Config;
import com.seibel.distanthorizons.core.generation.tasks.DataSourceRetrievalResult;
import com.seibel.distanthorizons.core.level.ClientLevelModule.ClientRenderState;
import com.seibel.distanthorizons.core.level.DhClientServerLevel;
import com.seibel.distanthorizons.core.level.IDhLevel;
import com.seibel.distanthorizons.core.pos.DhSectionPos;
import com.seibel.distanthorizons.core.pos.blockPos.DhBlockPos2D;
import com.seibel.distanthorizons.core.util.LodUtil;
import com.seibel.distanthorizons.core.util.WorldGenUtil;
import com.seibel.distanthorizons.coreapi.DependencyInjection.WorldGeneratorInjector;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadPoolExecutor;

public final class RadiusScope {
    private RadiusScope() {}

    public static int regenerationDistance(FullDataSourceProviderV2 provider) {
        int configured = WorldGenUtil.getMaxRegenDistanceInBlocks();
        if (!isSeedPreview(provider)) return configured;
        int radius = Config.Client.Advanced.Graphics.Quality.lodChunkRenderDistanceRadius.get() * LodUtil.CHUNK_WIDTH;
        return configured < 0 ? radius : Math.min(configured, radius);
    }

    private static boolean isSeedPreview(FullDataSourceProviderV2 provider) {
        if (provider.getGeneratorPlan() != EDhApiGeneratorPlan.CHUNKS_ONLY) return false;
        IDhApiWorldGenerator generator = WorldGeneratorInjector.INSTANCE.get(provider.levelWrapper);
        return isSeedPreviewGenerator(generator);
    }

    public static boolean usesClientDemand(FullDataSourceProviderV2 provider, IDhLevel level) {
        return level instanceof DhClientServerLevel && isSeedPreview(provider);
    }

    public static boolean isSeedPreviewGenerator(IDhApiWorldGenerator generator) {
        return generator != null && generator.getClass().getName().equals("seedgen.RwgRoughAddon$Generator")
                && generator.getReturnType() == EDhApiWorldGeneratorReturnType.API_DATA_SOURCES;
    }

    public static int distanceToSection(long pos, DhBlockPos2D playerPos) {
        return Math.max(0, DhSectionPos.getChebyshevSignedBlockDistance(pos, playerPos));
    }

    public static boolean intersectsView(long pos, DhBlockPos2D center, long radius) {
        long x = DhSectionPos.getMinCornerBlockX(pos), z = DhSectionPos.getMinCornerBlockZ(pos);
        long width = DhSectionPos.getBlockWidth(pos);
        return x + width > center.x - radius && x < center.x + radius
                && z + width > center.z - radius && z < center.z + radius;
    }

    public static void afterResize(FullDataSourceProviderV2 provider, ClientRenderState oldState) {
        int diameter = ClientRenderState.getViewDiameterInBlocks();
        if (oldState.viewDiameterInBlocks <= diameter || !isSeedPreview(provider)) return;
        DhBlockPos2D center = oldState.quadtree.getCenterBlockPos();
        long radius = diameter / 2;
        synchronized (provider) {
            provider.removeRetrievalRequestIf(pos -> !intersectsView(pos, center, radius));
            provider.setEstimatedRemainingRetrievalChunkCount(0);
        }
    }

    public static CompletableFuture<DataSourceRetrievalResult> submit(FullDataSourceProviderV2 provider, Long pos,
            ThreadPoolExecutor producer) {
        synchronized (provider) {
            if (producer.isShutdown() && isSeedPreview(provider)) return null;
            return provider.queuePositionForRetrieval(pos);
        }
    }

    public static void estimate(FullDataSourceProviderV2 provider, long count, ThreadPoolExecutor producer) {
        synchronized (provider) {
            if (producer.isShutdown() && isSeedPreview(provider)) return;
            provider.setEstimatedRemainingRetrievalChunkCount(count);
        }
    }

    public static void allowRegeneration(FullDataSourceProviderV2 provider, boolean allow, ThreadPoolExecutor producer) {
        synchronized (provider) {
            if (producer.isShutdown() && isSeedPreview(provider)) return;
            provider.setCanRegenerate(allow);
        }
    }
}
