package net.milchmann77.milifi;

import net.milchmann77.milifi.tileentity.TileEntityLightningRod;
import net.milchmann77.milifi.tileentity.TileEntitySnowMelter;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.GameRegistry;

public class Milchmann77TileEntities {
    public static void register() {
        GameRegistry.registerTileEntity(TileEntityLightningRod.class, new ResourceLocation("milifi", "lightning_rod"));
        GameRegistry.registerTileEntity(TileEntitySnowMelter.class, new ResourceLocation("milifi", "snow_melter"));
        GameRegistry.registerTileEntity(net.milchmann77.milifi.tileentity.TileEntityPuddle.class, new ResourceLocation("milifi", "puddle"));
        GameRegistry.registerTileEntity(net.milchmann77.milifi.accelerator.TileEntityIonAccelerator.class,
                new ResourceLocation("milifi", "ion_accelerator"));
        GameRegistry.registerTileEntity(net.milchmann77.milifi.chest.TileEntityShieldedChest.Lead.class,
                new ResourceLocation("milifi", "lead_chest"));
        GameRegistry.registerTileEntity(net.milchmann77.milifi.chest.TileEntityShieldedChest.Tungsten.class,
                new ResourceLocation("milifi", "tungsten_chest"));
        GameRegistry.registerTileEntity(net.milchmann77.milifi.atm.TileEntityAtm.class, new ResourceLocation("milifi", "cash_machine"));
        if (net.milchmann77.milifi.init.MilifiBlocks.hasSubstation()) {
            GameRegistry.registerTileEntity(net.milchmann77.milifi.tileentity.TileEntitySubstation.class,
                    new ResourceLocation("milifi", "substation"));
        }
    }
}
