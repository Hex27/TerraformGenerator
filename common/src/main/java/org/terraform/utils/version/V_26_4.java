package org.terraform.utils.version;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.PointedDripstone;
import org.jetbrains.annotations.NotNull;
import org.terraform.data.SimpleBlock;
import org.terraform.main.config.TConfig;

public class V_26_4 {
    public static Material BRITTLE_ICE = Version.VERSION.isAtLeast(Version.v26_4) ?
                                            Material.valueOf("BRITTLE_ICE") : Material.ICE;
    public static Material ICE_CRYSTAL = Version.VERSION.isAtLeast(Version.v26_4) ?
                                            Material.valueOf("ICE_CRYSTAL") : Material.AIR;

    public static Biome ICE_CAVES = Version.VERSION.isAtLeast(Version.v26_4) ?
                                         Biome.valueOf("ICE_CAVES") : Biome.PLAINS;

    //Apparently upward icicles don't spawn naturally, so only down is enough.
    public static void downLIcicle(int height, @NotNull SimpleBlock base) {
        if (!TConfig.areDecorationsEnabled()) {
            return;
        }

        int realHeight = 0;
        while (!base.getRelative(0, -realHeight, 0).isSolid() && height > 0) {
            realHeight++;
            height--;
        }
        if (base.getRelative(0, -realHeight, 0).isSolid()) {
            realHeight--;
        }

        if (realHeight <= 0) {
            return;
        }

        for (int i = realHeight; i > 0; i--) {
            PointedDripstone.Thickness thickness = PointedDripstone.Thickness.MIDDLE;
            if (i == 1) {
                thickness = PointedDripstone.Thickness.TIP;
            }
            if (i == 2) {
                thickness = PointedDripstone.Thickness.FRUSTUM;
            }
            if (i == realHeight && realHeight > 2) {
                thickness = PointedDripstone.Thickness.BASE;
            }

            PointedDripstone dripstone = (PointedDripstone) Bukkit.createBlockData(Material.POINTED_DRIPSTONE);
            dripstone.setVerticalDirection(BlockFace.DOWN);
            dripstone.setThickness(thickness);
            base.getRelative(0, -(realHeight - i), 0).setBlockData(swapOutPointedDripstone(dripstone));
        }
    }


    /**
     * Same terrible hack as in V_26_2 for sulfur spikes
     */
    private static BlockData swapOutPointedDripstone(BlockData in){
        //27 is the length of "minecraft:pointed_dripstone"
        return Bukkit.createBlockData("minecraft:icicle" + in.getAsString().substring(27));
    }
}
