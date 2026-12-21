package org.terraform.data;

import org.apache.commons.lang.NotImplementedException;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.material.MaterialData;
import org.jetbrains.annotations.NotNull;
import org.terraform.coregen.chunkdata.ITfgChunkData;

/**
 * A dud data structure used to discard writes from height transformation to more-quickly
 * get changes
 */
public class DudChunkData implements ITfgChunkData {

    @Override
    public void setBlock(int i, int i1, int i2, @NotNull Material material) {

    }

    @Override
    public void setBlock(int i, int i1, int i2, @NotNull BlockData blockData) {

    }

    @Override
    public void setRegion(int i, int i1, int i2, int i3, int i4, int i5, @NotNull BlockData blockData) {

    }

    @NotNull
    @Override
    public Material getType(int i, int i1, int i2) {
        throw new NotImplementedException();
    }
}
