package org.terraform.v26_4;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import org.bukkit.craftbukkit.block.CraftBiome;
import org.jspecify.annotations.NonNull;
import org.terraform.biome.BiomeBank;
import org.terraform.biome.custombiomes.CustomBiomeType;
import org.terraform.data.TerraformWorld;
import org.terraform.main.TerraformGeneratorPlugin;

import java.util.Objects;
import java.util.Optional;

public class TerraformWorldBiomeResolver implements BiomeResolver {
    private final TerraformWorld tw;
    private final Registry<Biome> registry;
    public TerraformWorldBiomeResolver(TerraformWorld tw) {
        this.tw =tw;
        this.registry = CustomBiomeHandler.getBiomeRegistry();
    }

    @Override
    public @NonNull Holder<Biome> getBiome(int x, int y, int z) {
        // Used for biome generation in NMSChunkGenerator.
        // Left shift x and z
        BiomeBank bank = tw.getBiomeBank(x << 2, z << 2);
        if (bank.getHandler().getCustomBiome() == CustomBiomeType.NONE) {
            //NEVER return custom in bank.getHandler().getBiome()
            return Objects.requireNonNull(CraftBiome.bukkitToMinecraftHolder(bank.getHandler().getBiome()));
        }
        else {
            ResourceKey<Biome> rkey = CustomBiomeHandler.terraformGenBiomeRegistry.get(bank.getHandler()
                                                                                           .getCustomBiome()); // ResourceKey.a(Registry.aP, new MinecraftKey(bank.getHandler().getCustomBiome().getKey()));
            Optional<Holder.Reference<Biome>> holder = registry.get(rkey);
            if (holder.isEmpty()) {
                TerraformGeneratorPlugin.logger.error("Custom biome was not found in the vanilla registry!");
            }

            if (holder.isPresent()) {
                return holder.get();
            }
            else {
                //NEVER return custom in bank.getHandler().getBiome()
                return Objects.requireNonNull(CraftBiome.bukkitToMinecraftHolder(bank.getHandler().getBiome()));
            }
        }
    }
}
