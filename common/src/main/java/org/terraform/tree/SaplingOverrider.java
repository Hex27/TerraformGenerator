package org.terraform.tree;

import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.StructureGrowEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.terraform.biome.flat.DappledForestHandler;
import org.terraform.biome.flat.PaleForestHandler;
import org.terraform.coregen.bukkit.TerraformGenerator;
import org.terraform.coregen.populatordata.PopulatorDataPostGen;
import org.terraform.coregen.populatordata.PopulatorDataDeferredWrite;
import org.terraform.data.SimpleBlock;
import org.terraform.data.SimpleLocation;
import org.terraform.data.TerraformWorld;
import org.terraform.main.TerraformGeneratorPlugin;
import org.terraform.main.config.TConfig;
import org.terraform.utils.GenUtils;
import org.terraform.utils.version.V_1_20;
import org.terraform.utils.version.V_1_21_4;
import org.terraform.utils.version.V_26_3;
import org.terraform.utils.version.Version;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;

public class SaplingOverrider implements Listener {

    /**
     * Use priority lowest to intercept the event before anything else tries
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onTreeGrow(@NotNull StructureGrowEvent event) {
        if(event instanceof TerraformStructureGrowEvent) {
            return;
        }
        if (!TConfig.areTreesEnabled()) {
            return;
        }

        if (!(event.getWorld().getGenerator() instanceof TerraformGenerator)) {
            return;
        }
        TerraformWorld tw = TerraformWorld.get(event.getWorld());
        //Commit is NOT called, so writes do not go through. This is handled entirely by
        // blockstate.update instead.
        PopulatorDataDeferredWrite data = new PopulatorDataDeferredWrite(new PopulatorDataPostGen(event.getLocation().getChunk()));
        int x = event.getLocation().getBlockX();
        int y = event.getLocation().getBlockY();
        int z = event.getLocation().getBlockZ();

        boolean isLarge = event.getBlocks().size() > 150;
        List<BlockState> baseBlocks = event.getBlocks()
                                           .stream()
                                           .filter((b) -> Tag.LEAVES.isTagged(b.getType()))
                                           .toList();
        if (baseBlocks.isEmpty()) {   // Leafless trees are not trees
            return;
        }
        BlockState baseBlock = baseBlocks.get(0);

        // This used to use event.getSpecies(), but some weird bug
        // made event.getSpecies() give incorrect values.
        switch (baseBlock.getType()) {
            case ACACIA_LEAVES:
                new FractalTreeBuilder(FractalTypes.Tree.SAVANNA_SMALL).skipGradientCheck().build(tw, data, x, y, z);
                break;
            case OAK_LEAVES:
                FractalTypes.Tree.NORMAL_SMALL.build(
                        tw,
                        new SimpleBlock(data, x, y, z),
                        (nt -> {
                            nt.setCheckGradient(false);
                            nt.setPrePlacement(null); //Do NOT set leaf litters
                            //Let grown trees spawn beehives
                            if(GenUtils.RANDOMIZER.nextInt(5) == 0)
                                nt.setSpawnBees(true);
                        })
                );
                break;
            case BIRCH_LEAVES:
                new FractalTreeBuilder(FractalTypes.Tree.BIRCH_SMALL).skipGradientCheck().build(tw, data, x, y, z);
                break;
            case JUNGLE_LEAVES:

                if(isLarge){
                    if (TConfig.c.MISC_SAPLING_CUSTOM_TREES_BIGTREES_JUNGLE) {
                        new FractalTreeBuilder(FractalTypes.Tree.JUNGLE_BIG).skipGradientCheck().build(tw, data, x, y, z);
                    } else {
                        return;
                    }
                }
                else {
                    TreeDB.spawnSmallJungleTree(true, tw, data, x, y, z);
                }
                break;
            case DARK_OAK_LEAVES:
                FractalTypes.Tree.DARK_OAK_SMALL.build(
                        tw,
                        new SimpleBlock(data, x, y, z),
                        (nt -> nt.setCheckGradient(false))
                );
                break;
            case SPRUCE_LEAVES:
                if (isLarge) {
                    if(TConfig.c.MISC_SAPLING_CUSTOM_TREES_BIGTREES_SPRUCE){
                        FractalTypes.Tree.TAIGA_BIG
                                .build(tw,
                                new SimpleBlock(data, x, y, z),
                                (nt -> nt
                                        .setPrePlacement(null) //Do NOT set podzol
                                        .setCheckGradient(false))
                        );
                        // Set the original podzol radius
                        event.getBlocks()
                             .stream()
                             .filter((b) -> b.getType() == Material.PODZOL)
                             .forEach((b) -> data.setType(b.getX(), b.getY(), b.getZ(), b.getType()));
                    }else {
                        return;
                    }
                }
                else {
                    FractalTypes.Tree.TAIGA_SMALL.build(tw,
                            new SimpleBlock(data, x, y, z),
                            (nt -> nt
                                    .setPrePlacement(null) //Do NOT set podzol
                                    .setCheckGradient(false))
                    );
                }
                break;
            default:
                if (baseBlock.getType() == V_1_20.CHERRY_LEAVES) {
                    new FractalTreeBuilder(FractalTypes.Tree.CHERRY_SMALL).skipGradientCheck().build(tw, data, x, y, z);
                }
                else if ( baseBlock.getType() == V_1_21_4.PALE_OAK_LEAVES) {
                    FractalTypes.Tree.DARK_OAK_SMALL
                            .build(
                                tw,
                                new SimpleBlock(data, x, y, z),
                                (nt -> {
                                    nt.setCheckGradient(false);
                                    new PaleForestHandler().paleTreeMutator(nt);
                                })
                            );
                }
                else if(Version.VERSION.isAtLeast(Version.v26_3))
                {
                    if (Set.of(V_26_3.RED_POPLAR_LEAVES,
                               V_26_3.ORANGE_POPLAR_LEAVES,
                               V_26_3.YELLOW_POPLAR_LEAVES)
                           .contains(baseBlock.getType())) {
                        FractalTypes.Tree.NORMAL_SMALL.build(
                                tw, new SimpleBlock(data, x, y, z), (nt -> {
                                    nt.setCheckGradient(false);
                                    DappledForestHandler.PoplarMutator(nt);
                                })
                        );
                    }
                }else{
                    // Not handled by TG
                    return;
                }
        }
        if(!data.written.isEmpty()){
            event.setCancelled(true);
            ArrayList<BlockState> states = new ArrayList<>();
            data.written.forEach((loc,blockData)->{
                var s = event.getWorld().getBlockState(loc.x(),loc.y(),loc.z());
                s.setBlockData(blockData);
                states.add(s);
            });
            var newEv = new TerraformStructureGrowEvent(event.getLocation(),
                    event.getSpecies(), event.isFromBonemeal(),
                    event.getPlayer(),
                    states);
            Bukkit.getServer().getPluginManager().callEvent(newEv);
            if(!newEv.isCancelled()){
                states.forEach(bs->bs.update(true));
            }
        }
    }

    public static class TerraformStructureGrowEvent extends StructureGrowEvent{

        public TerraformStructureGrowEvent(@NotNull Location location,
                                           @NotNull TreeType species,
                                           boolean bonemeal,
                                           @Nullable Player player,
                                           @NotNull List<BlockState> blocks)
        {
            super(location, species, bonemeal, player, blocks);
        }
    }
}
