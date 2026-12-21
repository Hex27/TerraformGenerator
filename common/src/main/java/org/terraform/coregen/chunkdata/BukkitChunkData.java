package org.terraform.coregen.chunkdata;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.ChunkGenerator;
import org.jetbrains.annotations.NotNull;

public class BukkitChunkData implements ITfgChunkData{
    final ChunkGenerator.ChunkData chunkData;
    public BukkitChunkData(ChunkGenerator.ChunkData data){
        this.chunkData = data;
    }

    @Override
    public void setRegion(int xMin, int yMin, int zMin, int xMax, int yMax, int zMax, @NotNull BlockData blockData) {
        chunkData.setRegion(xMin,yMin,zMin,xMax,yMax,zMax,blockData);
    }

    @Override
    public void setBlock(int x, int y, int z, @NotNull Material material) {
        chunkData.setBlock(x,y,z,material);
    }

    @Override
    public void setBlock(int x, int y, int z, @NotNull BlockData data) {
        chunkData.setBlock(x,y,z,data);
    }

    @Override
    public @NotNull Material getType(int x, int y, int z) {
        return chunkData.getType(x,y,z);
    }
}
