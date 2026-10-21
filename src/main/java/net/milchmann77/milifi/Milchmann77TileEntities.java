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
    }
}
