package net.milchmann77.milifi.compat.ic2;

import mekanism.api.energy.IStrictEnergyAcceptor;
import mekanism.common.config.MekanismConfig;
import net.milchmann77.milifi.util.TickGuard;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.CapabilityInject;

/**
 * Mekanism rechnet in Joule und mit Kommazahlen - anders als Forge Energy, das
 * nur ganze Einheiten kennt. Darum bekommen Kabel und Maschinen von Mekanism am
 * Reaktor die Energie ueber Mekanisms eigene Schnittstelle (IStrictEnergyAcceptor):
 * 19.660,8 EU/t kommen jeden Tick als 19.660,8 J an, nicht als 19.660.
 *
 * Umgerechnet wird wie bisher ueber FE: EU * FE_PER_EU * Mekanisms FE-Faktor
 * (general.FROM_FORGE, im Pack 1). Es kommt also genau so viel an wie ueber FE,
 * nur ohne Abrunden.
 *
 * Mekanism-Kabel im Modus "Ziehen" nehmen keine geschobene Energie an; sie
 * ziehen weiter FE und bekommen den Bruchteil ueber den Uebertrag in
 * ReactorEnergy (im Schnitt genauso exakt).
 *
 * Nur aufrufen, wenn Mekanism geladen ist (ReactorEnergy.MEKANISM). Forge setzt
 * ACCEPTOR, sobald Mekanism seine Faehigkeit anmeldet; ohne Mekanism wird diese
 * Klasse nie geladen. Geht etwas schief (andere Mekanism-Version), schaltet sie
 * sich ab, und alles laeuft wie vorher ueber FE.
 */
public final class MekanismEnergy {

    @CapabilityInject(IStrictEnergyAcceptor.class)
    public static Capability<IStrictEnergyAcceptor> ACCEPTOR = null;

    /** Nach einem Fehler aus Mekanism: nur noch FE. */
    private static volatile boolean off;

    private MekanismEnergy() {
    }

    /**
     * Schiebt hoechstens eu EU an einen Abnehmer von Mekanism. Gibt zurueck, wie
     * viel EU er genommen hat - 0 oder weniger, wenn nichts (dann versucht es
     * ReactorEnergy mit FE).
     */
    static double push(TileEntity te, EnumFacing side, double eu) {
        Capability<IStrictEnergyAcceptor> cap = ACCEPTOR;
        if (off || cap == null || !(eu > 0.0D)) {
            return 0.0D;
        }
        try {
            if (!te.hasCapability(cap, side)) {
                return 0.0D;
            }
            IStrictEnergyAcceptor acceptor = te.getCapability(cap, side);
            if (acceptor == null || !acceptor.canReceiveEnergy(side)) {
                return 0.0D;
            }
            double perEu = ReactorEnergy.FE_PER_EU * MekanismConfig.current().general.FROM_FORGE.val();
            if (!(perEu > 0.0D) || Double.isInfinite(perEu)) {
                return 0.0D;
            }
            double joules = eu * perEu;
            double wanted = acceptor.acceptEnergy(side, joules, true);
            if (!(wanted > 0.0D)) {
                return 0.0D;
            }
            double done = acceptor.acceptEnergy(side, Math.min(wanted, joules), false);
            return done > 0.0D ? Math.min(eu, done / perEu) : 0.0D;
        } catch (RuntimeException | LinkageError e) {
            off = true;
            TickGuard.fail("Reaktor-Energie (Mekanism)", e);
            return 0.0D;
        }
    }
}
