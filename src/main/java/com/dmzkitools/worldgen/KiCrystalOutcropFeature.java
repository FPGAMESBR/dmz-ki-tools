package com.dmzkitools.worldgen;

import com.dmzkitools.ModRegistry;
import com.dmzkitools.config.KiToolsCommonConfig;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Generates a rare surface Crystallized Ki boulder outcrop with 1 to 3 Crystallized Ki Ore blocks
 * embedded inside dimension/biome-matched natural rock:
 * - Overworld / Sacred Kai / Modded: Stone + Cobblestone + ki_crystal_ore
 * - DMZ Rocky Canyon: rocky_stone + rocky_cobblestone + rocky_ki_crystal_ore
 * - Namek: namek_stone + namek_cobblestone + namek_ki_crystal_ore
 * - Demon Realm (Makai — all 3 stacked levels: 1st, 2nd, 3rd Demon Worlds): matched rock + makai_ki_crystal_ore
 * - Otherworld (Hell floor below the cloud layer): hell_stone + hell_deepstone + hell_ki_crystal_ore
 */
public class KiCrystalOutcropFeature extends Feature<NoneFeatureConfiguration> {

    private static final int[][] DEMON_REALM_BANDS = {
            {20, 235},   // 1st Demon World
            {275, 470},  // 2nd Demon World
            {505, 740}   // 3rd Demon World
    };

    public KiCrystalOutcropFeature(Codec<NoneFeatureConfiguration> codec) {
        super(codec);
    }

    private static BlockState resolveBlock(String id, Block fallback) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl != null) {
            Block b = ForgeRegistries.BLOCKS.getValue(rl);
            if (b != null && b != Blocks.AIR) {
                return b.defaultBlockState();
            }
        }
        return fallback.defaultBlockState();
    }

    /**
     * Deterministic seed-hashed jittered grid spacing (similar to vanilla Minecraft structure spacing/separation).
     * Guarantees a strict minimum distance (~5+ chunks = 80+ blocks at default rarity) between any two
     * Crystallized Ki outcrops so 2-3 outcrops NEVER cluster right next to each other, while remaining
     * completely organic (zero visible grid lines) and independent across Demon Realm's 3 stacked layers.
     */
    private static boolean isSelectedChunk(long worldSeed, String dimStr, int layerIndex,
                                           int chunkX, int chunkZ, int rarity) {
        if (rarity <= 0) {
            return false;
        }
        if (rarity == 1) {
            return true;
        }
        int cellSize = Math.max(2, (int) Math.ceil(Math.sqrt(rarity)));
        int margin = (cellSize >= 5)
                ? Math.max(2, (int) Math.round(cellSize * 0.40))
                : (cellSize >= 3 ? 1 : 0);
        int span = Math.max(1, cellSize - margin);

        int cellX = Math.floorDiv(chunkX, cellSize);
        int cellZ = Math.floorDiv(chunkZ, cellSize);
        int localX = Math.floorMod(chunkX, cellSize);
        int localZ = Math.floorMod(chunkZ, cellSize);

        long h = worldSeed
                ^ ((long) dimStr.hashCode() * 0x9E3779B97F4A7C15L)
                ^ ((long) (layerIndex + 1) * 0xBF58476D1CE4E5B9L)
                ^ ((long) cellX * 0x94D049BB133111EBL)
                ^ ((long) cellZ * 0xD6E8FEB86659FD93L);
        long h1 = mix64(h ^ 0x2545F4914F6CDD1DL);
        long h2 = mix64(h ^ 0x9E3779B97F4A7C15L);

        int targetX = Math.floorMod((int) (h1 >>> 16), span);
        int targetZ = Math.floorMod((int) (h2 >>> 16), span);
        return localX == targetX && localZ == targetZ;
    }

    private static long mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel level = ctx.level();
        RandomSource rand = ctx.random();
        BlockPos origin = ctx.origin();

        String dimStr = level.getLevel().dimension().location().toString();
        boolean isDemonRealm = dimStr.equals("dragonminez:demon_realm");
        boolean isOtherworld = dimStr.equals("dragonminez:otherworld");
        int chunkX = origin.getX() >> 4;
        int chunkZ = origin.getZ() >> 4;
        long worldSeed = level.getSeed();

        // Demon Realm has 3 independent stacked worlds separated by solid ceilings (~Y=64, ~Y=320, ~Y=580).
        // Each layer gets its own independent jittered spacing salt so outcrops never cluster OR align vertically!
        if (isDemonRealm) {
            int layerRarity = KiToolsCommonConfig.MAKAI_LAYER_CHUNK_RARITY.get();
            if (layerRarity <= 0) {
                return false;
            }
            int chunkMinX = chunkX << 4;
            int chunkMinZ = chunkZ << 4;
            boolean anyPlaced = false;
            for (int bandIdx = 0; bandIdx < DEMON_REALM_BANDS.length; bandIdx++) {
                if (!isSelectedChunk(worldSeed, dimStr, bandIdx, chunkX, chunkZ, layerRarity)) {
                    continue;
                }
                int[] band = DEMON_REALM_BANDS[bandIdx];
                int ox = chunkMinX + rand.nextInt(16);
                int oz = chunkMinZ + rand.nextInt(16);
                BlockPos floor = findFloorInBand(level, ox, oz, band[0], band[1]);
                if (floor != null && placeOutcropAt(level, rand, floor, dimStr)) {
                    anyPlaced = true;
                }
            }
            return anyPlaced;
        }

        // Per-dimension configurable jittered grid spacing (guaranteed minimum separation, zero clumping!)
        int rarity;
        if (isOtherworld) {
            rarity = KiToolsCommonConfig.OTHERWORLD_CHUNK_RARITY.get();
        } else if (dimStr.equals("dragonminez:namek")) {
            rarity = KiToolsCommonConfig.NAMEK_CHUNK_RARITY.get();
        } else if (dimStr.equals("minecraft:overworld")) {
            rarity = KiToolsCommonConfig.OVERWORLD_CHUNK_RARITY.get();
        } else {
            rarity = KiToolsCommonConfig.MODDED_DIM_CHUNK_RARITY.get();
        }
        if (!isSelectedChunk(worldSeed, dimStr, 0, chunkX, chunkZ, rarity)) {
            return false;
        }

        // Otherworld has cloud layers at Y=100 and Y=260; Hell terrain lies below Y=90 down to Y=-55.
        if (isOtherworld) {
            BlockPos floor = findFloorInBand(level, origin.getX(), origin.getZ(), -55, 88);
            if (floor == null) {
                return false;
            }
            return placeOutcropAt(level, rand, floor, dimStr);
        }

        int y = origin.getY();
        if (y < 20 || y > 240) {
            return false;
        }
        return placeOutcropAt(level, rand, origin, dimStr);
    }

    private boolean placeOutcropAt(WorldGenLevel level, RandomSource rand, BlockPos origin, String dimStr) {
        BlockPos groundPos = origin.below();
        BlockState ground = level.getBlockState(groundPos);
        if (!isValidSurfaceGround(level, groundPos, ground, origin)) {
            return false;
        }

        Holder<Biome> biome = level.getBiome(origin);
        String biomeId = biome.unwrapKey().map(k -> k.location().toString()).orElse("");

        BlockState primaryRock;
        BlockState secondaryRock;
        BlockState kiOre;
        if (dimStr.equals("dragonminez:namek")) {
            primaryRock = resolveBlock("dragonminez:namek_cobblestone", Blocks.COBBLESTONE);
            secondaryRock = resolveBlock("dragonminez:namek_stone", Blocks.STONE);
            kiOre = ModRegistry.NAMEK_KI_CRYSTAL_ORE.get().defaultBlockState();
        } else if (dimStr.equals("dragonminez:demon_realm")) {
            if (biomeId.equals("dragonminez:second_demon_world")) {
                primaryRock = resolveBlock("dragonminez:turquoise_rock", Blocks.COBBLESTONE);
                secondaryRock = resolveBlock("dragonminez:namek_stone", Blocks.STONE);
                kiOre = ModRegistry.TURQUOISE_KI_CRYSTAL_ORE.get().defaultBlockState();
            } else if (biomeId.equals("dragonminez:third_demon_world")) {
                primaryRock = resolveBlock("dragonminez:makai_stone", Blocks.COBBLESTONE);
                secondaryRock = resolveBlock("dragonminez:makai_strata_stone", Blocks.STONE);
                kiOre = ModRegistry.MAKAI_KI_CRYSTAL_ORE.get().defaultBlockState();
            } else {
                primaryRock = resolveBlock("dragonminez:demon_rock", Blocks.COBBLESTONE);
                secondaryRock = resolveBlock("dragonminez:demon_magma_rock", Blocks.STONE);
                kiOre = ModRegistry.DEMON_KI_CRYSTAL_ORE.get().defaultBlockState();
            }
        } else if (dimStr.equals("dragonminez:otherworld")) {
            primaryRock = resolveBlock("dragonminez:hell_stone", Blocks.COBBLESTONE);
            secondaryRock = resolveBlock("dragonminez:hell_deepstone", Blocks.STONE);
            kiOre = ModRegistry.HELL_KI_CRYSTAL_ORE.get().defaultBlockState();
        } else if (biomeId.equals("dragonminez:rocky")) {
            primaryRock = resolveBlock("dragonminez:rocky_cobblestone", Blocks.COBBLESTONE);
            secondaryRock = resolveBlock("dragonminez:rocky_stone", Blocks.STONE);
            kiOre = ModRegistry.ROCKY_KI_CRYSTAL_ORE.get().defaultBlockState();
        } else {
            primaryRock = Blocks.COBBLESTONE.defaultBlockState();
            secondaryRock = Blocks.STONE.defaultBlockState();
            kiOre = ModRegistry.KI_CRYSTAL_ORE.get().defaultBlockState();
        }

        // Slight disturbed dirt rim on vanilla grass
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int distSq = dx * dx + dz * dz;
                if (distSq >= 3 && distSq <= 5 && rand.nextFloat() < 0.6f) {
                    BlockPos rim = origin.offset(dx, -1, dz);
                    if (level.getBlockState(rim).is(Blocks.GRASS_BLOCK)) {
                        level.setBlock(rim, Blocks.COARSE_DIRT.defaultBlockState(), 2);
                    }
                }
            }
        }

        List<BlockPos> moundPositions = new ArrayList<>(20);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                boolean isCorner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                if (isCorner && rand.nextFloat() < 0.45f) {
                    continue;
                }
                moundPositions.add(origin.offset(dx, -1, dz));
                if (!isCorner || rand.nextFloat() < 0.55f) {
                    moundPositions.add(origin.offset(dx, 0, dz));
                }
            }
        }

        moundPositions.add(origin.above(1));
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) == 1 && rand.nextFloat() < 0.65f) {
                    moundPositions.add(origin.offset(dx, 1, dz));
                }
            }
        }
        if (rand.nextFloat() < 0.5f) {
            moundPositions.add(origin.above(2));
        }

        List<BlockPos> oreCandidates = new ArrayList<>();
        for (BlockPos pos : moundPositions) {
            BlockState existing = level.getBlockState(pos);
            if (existing.hasBlockEntity() || existing.is(Blocks.BEDROCK)) {
                continue;
            }
            if (existing.isAir() || existing.is(BlockTags.REPLACEABLE)
                    || existing.isCollisionShapeFullBlock(level, pos)) {
                BlockState rock = rand.nextFloat() < 0.58f ? primaryRock : secondaryRock;
                level.setBlock(pos, rock, 2);
                if (pos.getY() >= origin.getY()) {
                    oreCandidates.add(pos);
                }
            }
        }

        if (oreCandidates.isEmpty()) {
            return false;
        }

        Collections.shuffle(oreCandidates, new java.util.Random(rand.nextLong()));
        int oreCount = 1 + rand.nextInt(3); // 1 to 3 max
        for (int i = 0; i < Math.min(oreCount, oreCandidates.size()); i++) {
            level.setBlock(oreCandidates.get(i), kiOre, 2);
        }

        return true;
    }

    private static boolean isValidSurfaceGround(WorldGenLevel level, BlockPos groundPos,
                                                BlockState ground, BlockPos airPos) {
        if (ground.isAir() || ground.hasBlockEntity() || !ground.isCollisionShapeFullBlock(level, groundPos)) {
            return false;
        }
        if (!level.getFluidState(airPos).isEmpty() || !level.getFluidState(groundPos).isEmpty()) {
            return false;
        }
        if (ground.is(BlockTags.LEAVES) || ground.is(BlockTags.LOGS) || ground.is(BlockTags.ICE)
                || ground.is(Blocks.BEDROCK) || ground.is(Blocks.WATER) || ground.is(Blocks.LAVA)) {
            return false;
        }
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(ground.getBlock());
        if (key != null && (key.toString().equals("dragonminez:otherworld_cloud")
                || key.toString().equals("dragonminez:dark_sea_cloud"))) {
            return false;
        }
        return true;
    }

    /**
     * Scans top-down across a bounded vertical band to find an open surface with at least
     * 3 blocks of air headroom (skips caves/ceilings/cloud layers).
     */
    private static BlockPos findFloorInBand(WorldGenLevel level, int x, int z, int minY, int maxY) {
        int clampedMin = Math.max(level.getMinBuildHeight() + 4, minY);
        int clampedMax = Math.min(level.getMaxBuildHeight() - 4, maxY);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, clampedMax, z);
        int consecutiveAir = 0;
        for (int y = clampedMax; y >= clampedMin; y--) {
            cursor.setY(y);
            BlockState state = level.getBlockState(cursor);
            if (state.isAir()) {
                consecutiveAir++;
            } else {
                if (consecutiveAir >= 3) {
                    BlockPos airAbove = cursor.above();
                    if (isValidSurfaceGround(level, cursor, state, airAbove)) {
                        return airAbove.immutable();
                    }
                }
                consecutiveAir = 0;
            }
        }
        return null;
    }
}
