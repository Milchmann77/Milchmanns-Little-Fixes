package net.milchmann77.milifi.compat.cc;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import dan200.computercraft.api.ComputerCraftAPI;
import dan200.computercraft.api.lua.IComputerSystem;
import dan200.computercraft.api.lua.ILuaAPI;
import dan200.computercraft.api.lua.ILuaAPIFactory;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.IPeripheralProvider;

import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.MinecraftForge;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Anbindung an ComputerCraft / CC:Tweaked.
 *
 * Diese Klasse und alles unter compat.cc darf nur angefasst werden, wenn
 * ComputerCraft wirklich installiert ist - sonst fliegt beim Laden der Klasse
 * ein NoClassDefFoundError. Deshalb gibt es genau einen Einstiegspunkt, und der
 * wird in Milifi hinter einer Loader-Abfrage aufgerufen.
 *
 * Es werden zwei Wege angeboten:
 *   - die globale Tabelle "frames", ohne Kabel auf jedem Rechner verfuegbar,
 *   - das Peripheriegeraet "picture_frame" fuer alle, die lieber verkabeln.
 */
public final class CCIntegration {

    private static final Logger LOG = LogManager.getLogger("milifi");

    private CCIntegration() {
    }

    /**
     * Meldet beides bei ComputerCraft an.
     *
     * Nur aufrufen, wenn ComputerCraft geladen ist - die Abfrage steht bewusst
     * in Milifi.java, damit diese Klasse gar nicht erst angefasst wird, solange
     * die CC-Klassen fehlen koennten.
     */
    public static void register() {
        ComputerCraftAPI.registerPeripheralProvider(new IPeripheralProvider() {
            @Nullable
            @Override
            public IPeripheral getPeripheral(@Nonnull World world, @Nonnull BlockPos pos,
                                             @Nonnull EnumFacing side) {
                if (world.isRemote) {
                    return null;
                }
                // Der Provider wird nur beim Anlegen der Verbindung gefragt,
                // die Pruefung darf also etwas kosten.
                if (!FrameNBT.isFrame(world, pos)) {
                    return null;
                }
                return new FramePeripheral(world, pos);
            }
        });

        ComputerCraftAPI.registerAPIFactory(new ILuaAPIFactory() {
            @Nullable
            @Override
            public ILuaAPI create(@Nonnull IComputerSystem computer) {
                return new FrameAPI(computer);
            }
        });

        // Die Textverarbeitung "word" (und ihre Hilfe) im ROM jedes Computers.
        ComputerCraftAPI.registerAPIFactory(new ILuaAPIFactory() {
            @Nullable
            @Override
            public ILuaAPI create(@Nonnull IComputerSystem computer) {
                return new RomPrograms(computer);
            }
        });

        // Rahmen und Computer gehoeren Spielern; fremde Computer duerfen fremde Rahmen nicht aendern.
        MinecraftForge.EVENT_BUS.register(FrameGuard.class);

        LOG.info("ComputerCraft gefunden - Bilderrahmen sind ueber die globale Tabelle "
                + "\"frames\" und als Peripheriegeraet \"picture_frame\" ansprechbar.");
    }
}
