package org.terraform.biome.cavepopulators;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.NotNull;
import org.terraform.coregen.populatordata.PopulatorDataICABiomeWriterAbstract;
import org.terraform.data.SimpleBlock;
import org.terraform.data.TerraformWorld;
import org.terraform.data.Wall;
import org.terraform.main.TerraformGeneratorPlugin;
import org.terraform.utils.BlockUtils;
import org.terraform.utils.GenUtils;
import org.terraform.utils.StalactiteBuilder;
import org.terraform.utils.version.V_26_3;
import org.terraform.utils.version.V_26_4;
import org.terraform.utils.version.Version;

import java.util.Random;

public class FrozenCavePopulator extends AbstractCavePopulator {

    @Override
    public void populate(TerraformWorld tw,
                         @NotNull Random random,
                         @NotNull SimpleBlock ceil,
                         @NotNull SimpleBlock floor)
    {

        int caveHeight = ceil.getY() - floor.getY();

        // Don't touch slabbed floors or stalagmites
        if (Tag.SLABS.isTagged(floor.getType()) || Tag.WALLS.isTagged(floor.getType())) {
            return;
        }

        // =========================
        // Upper decorations
        // =========================

        // Upper Ice
        Material[] ceiltypes = new Material[]{Material.PACKED_ICE, Material.PACKED_ICE, Material.PACKED_ICE, Material.CALCITE};
        ceil.setType(ceiltypes);
        ceil.getUp().RSolSetType(ceiltypes);

        // Block Stalactites
        if (GenUtils.chance(random, 1, 30)) {
            Wall w = new Wall(ceil.getDown(), BlockFace.NORTH);
            // w.downLPillar(random, h, Material.ICE);

            new StalactiteBuilder(Material.PACKED_ICE).setSolidBlockType(Material.PACKED_ICE)
                                               .setFacingUp(false)
                                               .setVerticalSpace(caveHeight)
                                               .build(random, w);
        }else if (Version.VERSION.isAtLeast(Version.v26_4)
            && GenUtils.chance(random, 1, 4)) {
            // Icicles
            int h = caveHeight / 4;
            if (h < 1) {
                h = 1;
            }
            if (h > 4) {
                h = 4;
            }
            V_26_4.downLIcicle(GenUtils.randInt(1, h), ceil.getDown());
        }

        // =========================
        // Lower decorations
        // =========================

        // Lower Ice
        Material[] floorTypes = new Material[]{Material.PACKED_ICE, Material.PACKED_ICE, Material.PACKED_ICE, V_26_4.BRITTLE_ICE};
        floor.setType(floorTypes);
        floor.getDown().RSolSetType(floorTypes);

        // Block Stalagmites
        if (GenUtils.chance(random, 1, 30)) {
            Wall w = new Wall(floor.getUp());
            if (w.getType() == Material.CAVE_AIR)
            // w.LPillar(h, random, Material.ICE);
            {
                new StalactiteBuilder(Material.PACKED_ICE).setSolidBlockType(Material.PACKED_ICE)
                                                   .setFacingUp(true)
                                                   .setVerticalSpace(caveHeight)
                                                   .build(random, w);
            }
        }
        else if (Version.VERSION.isAtLeast(Version.v26_4)
            && GenUtils.chance(random, 1, 25)) {
            // Ice crystals
            floor.getUp().setType(V_26_4.ICE_CRYSTAL);
        }

        // =========================
        // Biome Setter
        // =========================
        if (Version.VERSION.isAtLeast(Version.v26_4)
            && TerraformGeneratorPlugin.injector.getICAData(ceil.getPopData()) instanceof PopulatorDataICABiomeWriterAbstract data) {
            while (floor.getY() < ceil.getY()) {
                data.setBiome(floor.getX(), floor.getY(), floor.getZ(), V_26_4.ICE_CAVES);
                floor = floor.getUp();
            }
        }
    }
}
