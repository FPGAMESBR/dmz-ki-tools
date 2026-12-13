package com.dmzkitools.worldgen;

import com.dmzkitools.ModRegistry;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.common.world.BiomeModifier;
import net.minecraftforge.common.world.ModifiableBiomeInfo;

import java.util.Optional;

/**
 * Adds the Crystallized Ki surface outcrop to ALL surface biomes across vanilla and modded
 * worldgen (Overworld, Namek, Planet Vegeta, Demon Realm, Biomes O' Plenty, Terralith, etc.),
 * automatically excluding Nether, End, The Void, Hyperbolic Time Chamber, and Otherworld.
 */
public record KiOutcropBiomeModifier(Holder<PlacedFeature> feature) implements BiomeModifier {

    public static final Codec<KiOutcropBiomeModifier> CODEC = RecordCodecBuilder.create(instance ->
            instance.group(
                    PlacedFeature.CODEC.fieldOf("feature").forGetter(KiOutcropBiomeModifier::feature)
            ).apply(instance, KiOutcropBiomeModifier::new)
    );

    @Override
    public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
        if (phase != Phase.ADD) {
            return;
        }
        if (biome.is(BiomeTags.IS_NETHER) || biome.is(BiomeTags.IS_END)) {
            return;
        }
        Optional<ResourceKey<Biome>> keyOpt = biome.unwrapKey();
        if (keyOpt.isPresent()) {
            String id = keyOpt.get().location().toString();
            if (id.equals("minecraft:the_void")
                    || id.equals("dragonminez:hyperbolic_time_chamber")) {
                return;
            }
        }
        builder.getGenerationSettings().addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, feature);
    }

    @Override
    public Codec<? extends BiomeModifier> codec() {
        return ModRegistry.KI_OUTCROP_BIOME_MODIFIER.get();
    }
}
