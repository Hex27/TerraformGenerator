package org.terraform.v26_4;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.objects.ObjectArraySet;
import net.minecraft.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Util;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.feature.FeatureCountTracker;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.structures.*;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.generator.CraftChunkData;
import org.bukkit.generator.WorldInfo;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.terraform.coregen.bukkit.TerraformGenerator;
import org.terraform.coregen.chunkdata.BukkitChunkData;
import org.terraform.data.CoordPair;
import org.terraform.data.MegaChunk;
import org.terraform.data.TerraformWorld;
import org.terraform.main.TerraformGeneratorPlugin;
import org.terraform.main.config.TConfig;
import org.terraform.structure.SingleMegaChunkStructurePopulator;
import org.terraform.structure.StructureLocator;
import org.terraform.structure.StructurePopulator;
import org.terraform.structure.StructureRegistry;
import org.terraform.structure.VanillaStructurePopulator;
import org.terraform.structure.ancientcity.AncientCityPopulator;
import org.terraform.structure.mineshaft.MineshaftPopulator;
import org.terraform.structure.monument.MonumentPopulator;
import org.terraform.structure.pillager.mansion.MansionPopulator;
import org.terraform.structure.pyramid.PyramidPopulator;
import org.terraform.structure.small.buriedtreasure.BuriedTreasurePopulator;
import org.terraform.structure.small.camp.AbandonedCampPopulator;
import org.terraform.structure.stronghold.StrongholdPopulator;
import org.terraform.structure.trialchamber.TrialChamberPopulator;
import org.terraform.structure.warmoceanruins.WarmOceanRuinsPopulator;
import org.terraform.utils.version.TerraformFieldHandler;
import org.terraform.utils.version.TerraformMethodHandler;

import java.lang.reflect.InvocationTargetException;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class NMSChunkGenerator extends ChunkGenerator {
    private final @NotNull ChunkGenerator delegate;
    private final @NotNull TerraformWorld tw;
    private final @NotNull MapRenderWorldProviderBiome mapRendererBS;
    private final @NotNull TerraformMethodHandler createStructuresForSets;
    private final ArrayList<Identifier> possibleStructureSets = new ArrayList<>();

    private final @NotNull TerraformMethodHandler getWriteableArea;
    private final @NotNull Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep;

    public NMSChunkGenerator(String worldName, long seed, @NotNull ChunkGenerator delegate)
            throws NoSuchMethodException, SecurityException, NoSuchFieldException, IllegalAccessException
    {
        super(
                new TerraformWorldProviderBiome(TerraformWorld.get(worldName, seed)), // BiomeSource d() is getBiomeSource()
                delegate.generationSettingsGetter); // Idk what generationSettingsGetter is
        tw = TerraformWorld.get(worldName, seed);
        this.delegate = delegate;

        //REPLACE uncachedBiomeResolver inside serverLevel.
        // This helps to make maps render correctly, as it queries that cache.
        ServerLevel level = ((CraftWorld)tw.getWorld()).getHandle();
        var uncachedBiomeResolver = new TerraformFieldHandler(ServerLevel.class,"uncachedBiomeResolver");
        uncachedBiomeResolver.field.set(level, new BiomeManager(this.biomeSource.createUncachedResolver(level.getChunkSource().randomState()), BiomeManager.obfuscateSeed(seed)));

        // Set the long term biome handler to this one. The normal behaving one
        // is initiated inside the cave carver
        mapRendererBS = new MapRenderWorldProviderBiome(tw);

        //This is needed for addVanillaFeatures (c)

        featuresPerStep = (Supplier<List<FeatureSorter.StepFeatureData>>) new TerraformFieldHandler(ChunkGenerator.class, "featuresPerStep", "c")
                .field.get(delegate);

        //a
        getWriteableArea = new TerraformMethodHandler(ChunkGenerator.class,
                new String[]{"getWritableArea", "a"}, ChunkAccess.class);

        // This is tryGenerateStructure
        // Register VanillaStructurePopulators to allow Minecraft to properly
        // handle them
        for(StructurePopulator pop : StructureRegistry.getAllPopulators())
        {
            if(pop instanceof VanillaStructurePopulator vsp)
            {
                possibleStructureSets.add(Identifier.parse(vsp.structureRegistryKey)); // Identifier.create
            }
        }
        createStructuresForSets = new TerraformMethodHandler(ChunkGenerator.class,
                new String[]{"createStructuresForSets"},
                List.class,
                HolderGetter.Provider.class,
                ChunkGeneratorStructureState.class,
                StructureManager.class,
                ChunkAccess.class,
                StructureTemplateManager.class,
                ResourceKey.class);
    }

//    @Override
//    public CompletableFuture<ChunkAccess> createBiomes(NoiseBiomeResolver noiseBiomeResolver, RandomState randomState, ChunkAccess protoChunk) {
//        return CompletableFuture.supplyAsync(() -> {
//            //Do not fill biomes at this step
//            //protoChunk.fillBiomes(new CachedChunkBiomeResolver(protoChunk, noiseBiomeResolver, BiomeManager.obfuscateSeed(randomState.seed())));
//            return protoChunk;
//        }, Util.backgroundExecutor().forName("createBiomes"));
//    }
//
//    @Override
//    public CompletableFuture<ChunkAccess> createNoiseBiomes(RandomState randomState, Blender blender, ProtoChunk protoChunk, PalettedContainerFactory containerFactory) {
//        return CompletableFuture.completedFuture(protoChunk);
//        //return delegate.createNoiseBiomes(randomState, blender, protoChunk, containerFactory);
//    }
//
//    @Override
//    protected NoiseBiomeResolver decorateBiomeResolver(Blender blender, ProtoChunk protoChunk, NoiseBiomeResolver biomeResolver) {
//        return mapRendererBS.createResolver(null);
//    }
//
//
//    @Override // getBiomeSource
//    public @NotNull BiomeSource getBiomeSource() {
//        return mapRendererBS;
//        //return delegate.getBiomeSource();
//    }

    public @NotNull TerraformWorld getTerraformWorld() {
        return tw;
    }

    @Override
    protected @NotNull MapCodec<? extends ChunkGenerator> codec() {
        return MapCodec.unit(null);
    }

    @Override // findNearestMapStructure
    public Pair<BlockPos, Holder<Structure>> findNearestMapStructure(ServerLevel ServerLevel, @NotNull HolderSet<Structure> holderset,
                                                    @NotNull BlockPos BlockPos, int i, boolean flag) {

        int pX = BlockPos.getX(); // getX
        int pZ = BlockPos.getZ(); // getZ

        for(Holder<Structure> holder:holderset) {
            Structure feature = holder.value();
            // StructureGenerator<?> structuregenerator = feature.;
            TerraformGeneratorPlugin.logger.info("Vanilla locate for " + feature.getClass().getName() + " invoked.");

            if (holder.value().getClass() == StrongholdStructure.class) { // stronghold
                int[] coords = new StrongholdPopulator().getNearestFeature(tw, pX, pZ);
                return new Pair<>(new BlockPos(coords[0], 20, coords[1]), holder);
            }
            else if(!TConfig.c.DEVSTUFF_VANILLA_LOCATE_DISABLE)
            {
                if (holder.value().getClass() == OceanMonumentStructure.class) {

                    int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new MonumentPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                    return new Pair<>
                            (new BlockPos(coords[0], 50, coords[1]), holder);
                } else if (holder.value().getClass() == WoodlandMansionStructure.class) {

                    int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new MansionPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                    return new Pair<>
                            (new BlockPos(coords[0], 50, coords[1]), holder);
                } else if (holder.value().getClass() == DesertPyramidStructure.class) {

                    int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new PyramidPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                    return new Pair<>
                            (new BlockPos(coords[0], 50, coords[1]), holder);
                }else if (holder.value().getClass() == MineshaftStructure.class) {

                    int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new MineshaftPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                    return new Pair<>
                            (new BlockPos(coords[0], 50, coords[1]), holder);
                }else if (holder.value().getClass() == OceanRuinStructure.class) {

                    int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new WarmOceanRuinsPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                    return new Pair<>
                            (new BlockPos(coords[0], 50, coords[1]), holder);
                }  else if (holder.value().getClass() == BuriedTreasureStructure.class) {
                    // Buried Treasure
                    int[] coords = StructureLocator.locateMultiMegaChunkStructure(tw, new MegaChunk(pX, 0, pZ), new BuriedTreasurePopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);
                    if(coords == null) return null;
                    return new Pair<>
                            (new BlockPos(coords[0], 50, coords[1]), holder);
                } else if (holder.value() instanceof JigsawStructure){
                    Class<? extends StructurePopulator> populator = JigsawStructureMap.JIGSAW_STRUCTURES.get().get(holder.value());
                    if(populator == AncientCityPopulator.class){
                        int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new AncientCityPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                        return new Pair<>
                                (new BlockPos(coords[0], 50, coords[1]), holder);
                    }else if(populator == TrialChamberPopulator.class){
                        int[] coords = StructureLocator.locateSingleMegaChunkStructure(tw, pX, pZ, new TrialChamberPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS);

                        return new Pair<>
                                (new BlockPos(coords[0], 50, coords[1]), holder);
                    }else if(populator == AbandonedCampPopulator.class){
                        //Skip 1 for this to avoid locating itself.
                        int[] coords = StructureLocator.locateMultiMegaChunkStructure(tw, new MegaChunk(pX, 0, pZ), new AbandonedCampPopulator(), TConfig.c.DEVSTUFF_VANILLA_LOCATE_TIMEOUTMILLIS, 1);
                        if(coords == null) return null;
                        return new Pair<>
                                (new BlockPos(coords[0], 50, coords[1]), holder);
                    }
                }
            }
        }
        return null;
    }

    @Override // applyBiomeDecoration
    public void applyBiomeDecoration(WorldGenLevel worldGenLevel, ChunkAccess ChunkAccess, StructureManager structuremanager) {
        delegate.applyBiomeDecoration(worldGenLevel, ChunkAccess, structuremanager);

        // This triggers structure gen. Needed for VanillaStructurePopulator
        addVanillaDecorations(worldGenLevel,ChunkAccess, structuremanager);
    }

    //This has to be overridden because calling the normal one will make vanilla
    // generate ores. The giant commented swath of stuff did it
    @Override
    public void addVanillaDecorations(WorldGenLevel level, ChunkAccess chunk, StructureManager structureManager) { // CraftBukkit
        ChunkPos chunkpos = chunk.getPos();

        if (!SharedConstants.debugVoidTerrain(chunkpos)) {
            SectionPos sectionpos = SectionPos.of(chunkpos, level.getMinSectionY());
            BlockPos blockpos = sectionpos.origin();
            Registry<Structure> registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            Map<Integer, List<Structure>> map = (Map) registry.stream().collect(Collectors.groupingBy((structure) -> {
                return structure.step().ordinal();
            }));
            List<FeatureSorter.StepFeatureData> list = (List) this.featuresPerStep.get();
            WorldgenRandom worldgenrandom = new WorldgenRandom(new XoroshiroRandomSource(RandomSupport.generateUniqueSeed()));
            long i = worldgenrandom.setDecorationSeed(level.getSeed(), blockpos.getX(), blockpos.getZ());
            Set<Holder<Biome>> set = new ObjectArraySet();

            ChunkPos.rangeClosed(sectionpos.chunk(), 1).forEach((chunkpos1) -> {
                ChunkAccess chunkaccess1 = level.getChunk(chunkpos1.x(), chunkpos1.z());

                chunkaccess1.collectBiomesInPalette(set);
            });
            set.retainAll(this.biomeSource.possibleBiomes());
            int j = list.size();
            FeaturePlacer featureplacer = new FeaturePlacer(level, this);

            try {
                Registry<PlacedFeature> registry1 = level.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);
                int k = Math.max(GenerationStep.Decoration.values().length, j);

                for (int l = 0; l < k; ++l) {
                    int i1 = 0;

                    if (structureManager.shouldGenerateStructures()) {
                        for (Structure structure : map.getOrDefault(l, Collections.emptyList())) {
                            worldgenrandom.setFeatureSeed(i, i1, l);
                            Supplier<String> supplier = () -> {
                                Optional optional = registry.getResourceKey(structure).map(Object::toString);

                                Objects.requireNonNull(structure);
                                return (String) optional.orElseGet(structure::toString);
                            };

                            try {
                                level.setCurrentlyGenerating(supplier);
                                structureManager.startsForStructure(sectionpos.x(), sectionpos.z(), structure).forEach((structurestart) -> {
                                    try {
                                        structurestart.placeInChunk(level, structureManager, this, worldgenrandom, (BoundingBox) getWriteableArea.method.invoke(null,chunk), chunkpos);
                                    }catch(IllegalAccessException | InvocationTargetException e){
                                        CrashReport crashreport = CrashReport.forThrowable(e, "TerraformGenerator");
                                        throw new ReportedException(crashreport);
                                    }
                                });
                            } catch (Exception exception) {
                                CrashReport crashreport = CrashReport.forThrowable(exception, "Feature placement");
                                CrashReportCategory crashreportcategory = crashreport.addCategory("Feature");

                                Objects.requireNonNull(supplier);
                                crashreportcategory.setDetail("Description", supplier::get);
                                throw new ReportedException(crashreport);
                            }

                            ++i1;
                        }
                    }
                    //This section creates ores. In order to see what the other stuff is,
                    // refer to previous version's code.
                    /*
                    if (l < j) {
                        IntSet intset = new IntArraySet();

                        for (Holder<Biome> holder : set) {
                            List<HolderSet<PlacedFeature>> list1 = ((BiomeGenerationSettings) this.generationSettingsGetter.apply(holder)).features();

                            if (l < list1.size()) {
                                HolderSet<PlacedFeature> holderset = (HolderSet) list1.get(l);
                                FeatureSorter.StepFeatureData featuresorter_stepfeaturedata = (FeatureSorter.StepFeatureData) list.get(l);

                                holderset.stream().map(Holder::value).forEach((placedfeature) -> {
                                    intset.add(featuresorter_stepfeaturedata.indexMapping().applyAsInt(placedfeature));
                                });
                            }
                        }

                        int j1 = intset.size();
                        int[] aint = intset.toIntArray();

                        Arrays.sort(aint);
                        FeatureSorter.StepFeatureData featuresorter_stepfeaturedata1 = (FeatureSorter.StepFeatureData) list.get(l);

                        for (int k1 = 0; k1 < j1; ++k1) {
                            int l1 = aint[k1];
                            PlacedFeature placedfeature = (PlacedFeature) featuresorter_stepfeaturedata1.features().get(l1);
                            Supplier<String> supplier1 = () -> {
                                Optional optional = registry1.getResourceKey(placedfeature).map(Object::toString);

                                Objects.requireNonNull(placedfeature);
                                return (String) optional.orElseGet(placedfeature::toString);
                            };

                            worldgenrandom.setFeatureSeed(i, l1, l);

                            try {
                                level.setCurrentlyGenerating(supplier1);
                                featureplacer.placeWithBiomeCheck(placedfeature, worldgenrandom, blockpos);
                            } catch (Exception exception1) {
                                CrashReport crashreport1 = CrashReport.forThrowable(exception1, "Feature placement");
                                CrashReportCategory crashreportcategory1 = crashreport1.addCategory("Feature");

                                Objects.requireNonNull(supplier1);
                                crashreportcategory1.setDetail("Description", supplier1::get);
                                throw new ReportedException(crashreport1);
                            }
                        }
                    }*/
                }

                level.setCurrentlyGenerating((Supplier) null);
                if (SharedConstants.DEBUG_FEATURE_COUNT) {
                    FeatureCountTracker.chunkDecorated(level.getLevel());
                }

            } catch (Exception exception2) {
                CrashReport crashreport2 = CrashReport.forThrowable(exception2, "Biome decoration");

                crashreport2.addCategory("Generation").setDetail("CenterX", chunkpos.x()).setDetail("CenterZ", chunkpos.z()).setDetail("Decoration Seed", i);
                throw new ReportedException(crashreport2);
            }
        }

    }


    @Override // applyCarvers
    public @NonNull CompletableFuture<ChunkAccess> buildTerrain(
            @NonNull ChunkAccess chunkAccess,
            @NonNull Blender blender,
            @NonNull RandomState randomState,
            @NonNull StructureManager structuremanager,
            @Nullable WorldGenRegion worldGenRegion,
            @NonNull Set<Holder<Biome>> biome)
    {
        // POPULATES BIOMES. IMPORTANT
        // Use twBS as it is the biome provider that actually calculates biomes.
        // The other one only returns river/plains
        return CompletableFuture.supplyAsync(()->{
            //biomeSource should be TerraformWorldproviderBiome, which accepts a null sampler.
            chunkAccess.fillBiomes(new CachedChunkBiomeResolver(chunkAccess,
                    biomeSource.createResolver(null), BiomeManager.obfuscateSeed(randomState.seed())));

            // In Paper's fix of #14561, buildTerain no longer writes non-air and stone blocks.
            // This fix took 2 weeks. I am going to bypass the api entirely.
            // This commented return value calls the server software's fill handler, which I
            // no longer want to deal with.
            // return delegate.buildTerrain(chunkAccess,blender,randomState, structuremanager, worldGenRegion, biome)
            //        .join();
            CraftChunkData craftChunkData = new CraftChunkData(tw.getWorld(), chunkAccess);
            TerraformGenerator.tfgFillChunk(tw,
                    tw.getHashedRand(87950143, chunkAccess.locX, chunkAccess.locZ),
                    chunkAccess.locX, chunkAccess.locZ,
                    new BukkitChunkData(craftChunkData));
            craftChunkData.breakLink();
            return chunkAccess;
        }, Util.backgroundExecutor().forName("buildTerrain"));
    }

    @Override // getGenDepth
    public int getGenDepth() {
        return delegate.getGenDepth();
    }

    /**
     * Overridden to allow VanillaStructurePopulator to work.
     * The code comes from createStructures, but with a lot of the in-built
     * checks cut out and replaced with TFG code.
     */
    @Override
    public @NonNull CompletableFuture<ChunkAccess> createStructures(HolderGetter.Provider registryAccess, ChunkGeneratorStructureState state, StructureManager structureManager, ChunkAccess centerChunk, StructureTemplateManager structureTemplateManager, ResourceKey<Level> level) {
        ChunkPos chunkpos = centerChunk.getPos(); // getPos
        MegaChunk mc = new MegaChunk(chunkpos.x(), chunkpos.z());
        SingleMegaChunkStructurePopulator[] spops = StructureRegistry.getLargeStructureForMegaChunk(tw, mc);
        CoordPair centerCoords = mc.getCenterBiomeSectionChunkCoords();
        Registry<StructureSet> structureSetRegistry = MinecraftServer.getServer().registryAccess().lookup(Registries.STRUCTURE_SET).orElseThrow();
        //If TerraformGenerator doesn't want to spawn a structure here, do nothing.
        if (spops == null
            || centerCoords.x() != chunkpos.x()
            || centerCoords.z() != chunkpos.z())
            return CompletableFuture.completedFuture(centerChunk);

        //If it does, check which structure it wants to spawn, then add it to this list.
        List<Holder<StructureSet>> list = new ArrayList<>();
        for(SingleMegaChunkStructurePopulator pop:spops)
        {
            if(!(pop instanceof VanillaStructurePopulator vpop)) continue;
            // possibleStructureSets
            possibleStructureSets.stream()
                .filter((resourceLoc) -> {
                   return vpop.structureRegistryKey.equals(
                           resourceLoc.getPath()); // Identifier.getPath()
                })
                //Registries.STRUCTURE_SET
                .map(structureSetRegistry::getValue)
                .filter(Objects::nonNull)
                .map(structureSetRegistry::wrapAsHolder)
                .forEachOrdered(list::add);

        }
        return list.isEmpty() ? CompletableFuture.completedFuture(centerChunk) : CompletableFuture.supplyAsync(() -> {
            try{
                return (ChunkAccess) createStructuresForSets.method.invoke(this, list, registryAccess, state, structureManager, centerChunk, structureTemplateManager, level);
            }
            catch(Throwable t)
            {
                TerraformGeneratorPlugin.logger.info(chunkpos.x() + "," + chunkpos.z() + " Failed to generate a vanilla structure");
                TerraformGeneratorPlugin.logger.stackTrace(t);
                return centerChunk;
            }
        }, Util.backgroundExecutor().forName("createStructures"));
    }
    @Override // createReferences. Structure related
    public void createReferences(WorldGenLevel gas,StructureManager manager,ChunkAccess ica)
    {
        delegate.createReferences(gas, manager, ica);
    }


    @Override // getSpawnHeight
    public int getSpawnHeight(LevelHeightAccessor levelheightaccessor) {
        return 64;
    }


    @Override // getBaseColumn
    public NoiseColumn getBaseColumn(int i, int j, LevelHeightAccessor levelheightaccessor, RandomState randomstate) {
        return this.delegate.getBaseColumn(i,j,levelheightaccessor,randomstate);
    }

    // spawnOriginalMobs
    public void spawnOriginalMobs(WorldGenRegion WorldGenRegion) {
        this.delegate.spawnOriginalMobs(WorldGenRegion);
    }


    // getSeaLevel
    @Override
    public int getSeaLevel() {
        return TerraformGenerator.seaLevel;
    }

    // getMinY
    @Override
    public int getMinY() {
        return this.delegate.getMinY();
    }

    @Override // getFirstFreeHeight
    public int getFirstFreeHeight(int i, int j, Heightmap.Types heightmap_type,
                 LevelHeightAccessor levelheightaccessor, RandomState randomstate) {
        return this.getFirstFreeHeight(i, j, heightmap_type, levelheightaccessor, randomstate);
    }


    @Override // getFirstOccupiedHeight
    public int getFirstOccupiedHeight(int i, int j, Heightmap.Types heightmap_type,
                 LevelHeightAccessor levelheightaccessor, RandomState randomstate) {
        return this.getFirstOccupiedHeight(i, j, heightmap_type, levelheightaccessor, randomstate) - 1;
    }

    @Override
    public void addDebugScreenInfo(BiConsumer<String, String> biConsumer,
                                   RandomState randomState,
                                   BlockPos blockPos,
                                   SamplerContext samplerContext)
    {
        delegate.addDebugScreenInfo(biConsumer, randomState, blockPos, samplerContext);
    }

}
