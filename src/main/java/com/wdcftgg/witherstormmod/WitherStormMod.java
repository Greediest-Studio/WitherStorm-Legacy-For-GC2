package com.wdcftgg.witherstormmod;

import com.wdcftgg.witherstormmod.common.advancement.ModCriteriaTriggers;
import com.wdcftgg.witherstormmod.common.advancement.ExternalAdvancements;
import com.wdcftgg.witherstormmod.api.common.ai.witherstorm.WitherStormWorldInteractions;
import com.wdcftgg.witherstormmod.common.capability.WitherSicknessCapability;
import com.wdcftgg.witherstormmod.common.command.WitherStormAdminCommand;
import com.wdcftgg.witherstormmod.common.command.WitherStormSelectorHandler;
import com.wdcftgg.witherstormmod.common.init.ModBlocks;
import com.wdcftgg.witherstormmod.common.init.ModAttributes;
import com.wdcftgg.witherstormmod.common.init.ModCreatureAttributes;
import com.wdcftgg.witherstormmod.common.init.ModEntities;
import com.wdcftgg.witherstormmod.common.init.ModEffects;
import com.wdcftgg.witherstormmod.common.init.ModItems;
import com.wdcftgg.witherstormmod.common.init.ModPaintings;
import com.wdcftgg.witherstormmod.common.init.ModRecipes;
import com.wdcftgg.witherstormmod.common.init.ModTileEntities;
import com.wdcftgg.witherstormmod.common.init.ModSounds;
import com.wdcftgg.witherstormmod.common.loot.LootConditions;
import com.wdcftgg.witherstormmod.common.loot.LootFunctions;
import com.wdcftgg.witherstormmod.common.loot.ExternalLootTables;
import com.wdcftgg.witherstormmod.common.network.ModNetwork;
import com.wdcftgg.witherstormmod.common.proxy.CommonProxy;
import com.wdcftgg.witherstormmod.common.gui.ModGuiHandler;
import com.wdcftgg.witherstormmod.common.resource.BundledResources;
import com.wdcftgg.witherstormmod.common.resource.UpstreamBlockTags;
import com.wdcftgg.witherstormmod.common.resource.UpstreamEntityTags;
import com.wdcftgg.witherstormmod.common.resource.UpstreamItemTags;
import com.wdcftgg.witherstormmod.common.taint.TaintingData;
import com.wdcftgg.witherstormmod.common.world.BowelsDimensions;
import com.wdcftgg.witherstormmod.common.world.ChunkLoadingManager;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLConstructionEvent;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLServerAboutToStartEvent;
import net.minecraftforge.fml.common.event.FMLServerStartingEvent;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.time.LocalDate;

@Mod(modid = Tags.MOD_ID, name = Tags.MOD_NAME, version = Tags.VERSION,
        dependencies = "required-after:futuremc",
        guiFactory = "com.wdcftgg.witherstormmod.client.config.WitherStormGuiFactory")
public class WitherStormMod {

    public static final Logger LOGGER = LogManager.getLogger(Tags.MOD_NAME);

    @Mod.Instance(Tags.MOD_ID)
    public static WitherStormMod INSTANCE;

    @SidedProxy(
            clientSide = "com.wdcftgg.witherstormmod.common.proxy.ClientProxy",
            serverSide = "com.wdcftgg.witherstormmod.common.proxy.CommonProxy")
    public static CommonProxy proxy;


    public static boolean isAprilFools() {
        LocalDate date = LocalDate.now();
        return date.getMonthValue() == 4 && date.getDayOfMonth() == 1;
    }

    private static void initializeBundledResources() {
        try {
            BundledResources.initialize();
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Unable to initialize the bundled Wither Storm resources", exception);
        }
    }

    @Mod.EventHandler
    public void construct(FMLConstructionEvent event) {
        initializeBundledResources();
        proxy.construct(event);
    }

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        WitherStormSelectorHandler.register();
        initializeBundledResources();
        UpstreamBlockTags.initialize();
        UpstreamEntityTags.initialize();
        UpstreamItemTags.initialize();
        TaintingData.initialize();
        WitherStormWorldInteractions.initialize();
        WitherSicknessCapability.register();
        LootConditions.register();
        LootFunctions.register();
        ExternalLootTables.initialize();
        ModNetwork.register();
        BowelsDimensions.register();
        ChunkLoadingManager.INSTANCE.register(this);
        ModBlocks.bootstrap();
        ModItems.bootstrap();
        ModEffects.bootstrap();
        ModSounds.bootstrap();
        ModAttributes.bootstrap();
        ModCreatureAttributes.bootstrap();
        ModEntities.register();
        ModCriteriaTriggers.register();
        ModTileEntities.register();
        ModPaintings.register();
        NetworkRegistry.INSTANCE.registerGuiHandler(this, new ModGuiHandler());
        proxy.preInit(event);
        LOGGER.info("Loaded {} with bundled upstream resources", Tags.MOD_NAME);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        ModRecipes.registerSmelting();
        ModRecipes.registerStonecutting();
        proxy.init(event);
    }

    @Mod.EventHandler
    public void serverAboutToStart(FMLServerAboutToStartEvent event) {
        try {
            ExternalAdvancements.install(event.getServer());
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(
                    "Unable to prepare advancements from the bundled Wither Storm resources", exception);
        }
    }

    @Mod.EventHandler
    public void serverStarting(FMLServerStartingEvent event) {
        event.registerServerCommand(new WitherStormAdminCommand());
    }
}
