package org.terraform.coregen.chunkdata;

import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.NotNull;

public interface ITfgChunkData {
    public void setRegion(int xMin,
                          int yMin,
                          int zMin,
                          int xMax,
                          int yMax,
                          int zMax,
                          @NotNull org.bukkit.block.data.BlockData blockData);

    public void setBlock(
            int x,
            int y,
            int z,
            @NotNull org.bukkit.Material material
    );

    public void setBlock(
            int x,
            int y,
            int z,
            @NotNull BlockData data
    );

    public @NotNull org.bukkit.Material getType(
            int x,
            int y,
            int z);

}
