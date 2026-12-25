package net.milchmann77.milifi.compat.waystones;

import java.lang.reflect.Constructor;
import java.util.List;

import javax.annotation.Nullable;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.util.EnumFacing;
import net.minecraft.world.gen.structure.MapGenVillage;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.gen.structure.StructureComponent;
import net.minecraft.world.gen.structure.StructureVillagePieces;

/**
 * Ein Wegstein in jedem Dorf (seit 17.12.2026) - Haken am Ende von MapGenVillage$Start
 * (core/VillageWaystoneTransformer).
 *
 * Warum Waystones nicht immer einen setzt: Sein Wegstein ist ein gewoehnliches Bauteil des Dorfes
 * (VillageWaystoneCreationHandler: Gewicht 3, hoechstens einer; "Generate in Villages" ist nur die Chance, dass er
 * ueberhaupt in Frage kommt). Minecraft wuerfelt fuer jeden Platz an einer Strasse ein Bauteil nach Gewicht aus,
 * zusammen mit Haeusern, Feldern und Kirche (Gewichte zusammen gut 100) - in vielen Doerfern faellt der Wegstein so
 * nie. Das gilt in jeder Welt; The Sky Is The Limit baut seine Doerfer in Terra++ mit genau diesem Code.
 *
 * Jetzt: Kommt der Wegstein fuer ein Dorf in Frage, ist aber nicht gefallen, tritt er an die Stelle des Bauteils, das
 * der Dorfmitte am naechsten liegt und an dessen Platz er passt: gleiche Ecke an der Strasse, gleiche Richtung, 7 x 7
 * Bloecke, ohne ein anderes Bauteil zu beruehren (meist ein Haus oder Feld, die sind gross genug). Passt er nirgends,
 * entsteht das Dorf nicht - The Sky Is The Limit wuerfelt den Ort dann neu aus. Alles andere bleibt genau so, wie
 * Minecraft es ausgewuerfelt hat; ein Dorf, das seinen Wegstein schon hat, aendert sich gar nicht. Das ist wichtig,
 * weil The Sky Is The Limit Doerfer immer wieder neu aus dem Seed plant und schon erzeugte Teile dazu passen muessen.
 * Kein Zufall dabei: dasselbe Dorf wird immer gleich. Schon gespeicherte Doerfer (Vanilla, aus dem NBT) bleiben.
 */
public final class VillageWaystones {

    private static final Logger LOG = LogManager.getLogger("milifi");
    static final String COMPONENT = "net.blay09.mods.waystones.worldgen.ComponentVillageWaystone";
    /** Groesse des Wegstein-Bauteils von Waystones 4.1.0 (ComponentVillageWaystone.buildComponent). */
    static final int WIDTH = 7;
    static final int HEIGHT = 6;
    static final int DEPTH = 7;
    /** Hoechstens so tief darf ein Dorfbauteil nicht liegen (StructureVillagePieces.Village.canVillageGoDeeper). */
    static final int MIN_Y = 10;
    /** So viele Faelle kommen ins Log (je Art). */
    static final int LOGGED = 3;

    /** Was ensure mit einem Dorf getan hat. */
    enum Outcome {
        /** Es hat seinen Wegstein schon. */
        HAS,
        /** Waystones hat fuer dieses Dorf keinen vorgesehen (oder es ist kein gewoehnliches Dorf). */
        NOT_PLANNED,
        /** Der Wegstein steht jetzt an Stelle eines anderen Bauteils. */
        ADDED,
        /** Er passt nirgends hin - das Dorf entfaellt. */
        IMPOSSIBLE
    }

    /** Baut das Wegstein-Bauteil (im Spiel: Konstruktor von ComponentVillageWaystone). */
    interface Factory {
        StructureComponent make(StructureVillagePieces.Start start, int type, StructureBoundingBox box,
                EnumFacing facing) throws ReflectiveOperationException;
    }

    private static Class<?> component;
    private static Constructor<?> constructor;
    private static boolean looked;
    private static int added;
    private static int dropped;
    private static boolean failed;

    private VillageWaystones() {
    }

    /**
     * Am Ende von MapGenVillage$Start(World, Random, int, int, int): sorgt fuer den Wegstein. Gibt zurueck, ob das Dorf
     * entsteht - sizeable, ausser es braucht einen Wegstein und der passt nirgends hin.
     */
    public static boolean ensure(MapGenVillage.Start start, boolean sizeable) {
        if (!sizeable || !Milchmann77ConfigHandler.waystoneEveryVillage) {
            return sizeable;
        }
        try {
            final Constructor<?> make = constructor();
            if (make == null) {
                return sizeable;
            }
            List<StructureComponent> parts = start.getComponents();
            StructureComponent stone = null;
            Outcome outcome = place(parts, component, (s, type, box, facing) -> {
                return (StructureComponent) make.newInstance(s, type, box, facing);
            });
            switch (outcome) {
                case ADDED:
                    for (StructureComponent c : parts) {
                        if (component.isInstance(c)) {
                            stone = c;
                            start.getBoundingBox().expandTo(c.getBoundingBox());
                        }
                    }
                    if (++added <= LOGGED && stone != null) {
                        StructureBoundingBox b = stone.getBoundingBox();
                        LOG.info("Waystones: Das Dorf bei {} {} hatte keinen Wegstein - er steht jetzt bei {} {}.",
                                start.getBoundingBox().minX, start.getBoundingBox().minZ, b.minX, b.minZ);
                    }
                    return sizeable;
                case IMPOSSIBLE:
                    if (++dropped <= LOGGED) {
                        LOG.info("Waystones: Im Dorf bei {} {} passt kein Wegstein hin - das Dorf entfaellt.",
                                start.getBoundingBox().minX, start.getBoundingBox().minZ);
                    }
                    return false;
                default:
                    return sizeable;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            if (!failed) {
                failed = true;
                LOG.error("Waystones: Wegstein im Dorf liess sich nicht setzen - Doerfer bleiben, wie Waystones sie "
                        + "auswuerfelt.", e);
            }
            return sizeable;
        }
    }

    /**
     * Der Konstruktor ComponentVillageWaystone(Start, int, StructureBoundingBox, EnumFacing), oder null ohne
     * Waystones.
     */
    @Nullable
    private static synchronized Constructor<?> constructor() {
        if (!looked) {
            looked = true;
            try {
                component = Class.forName(COMPONENT);
                constructor = component.getConstructor(StructureVillagePieces.Start.class, int.class,
                        StructureBoundingBox.class, EnumFacing.class);
            } catch (ClassNotFoundException e) {
                component = null; // ohne Waystones
            } catch (ReflectiveOperationException | LinkageError e) {
                component = null;
                LOG.warn("Waystones: kein passendes Wegstein-Bauteil ({}) - Doerfer bleiben, wie Waystones sie "
                        + "auswuerfelt.", COMPONENT, e);
            }
        }
        return component == null ? null : constructor;
    }

    /**
     * Der Kern ohne Reflection: Hat das Dorf (parts, das erste ist der Brunnen) keinen Wegstein (Klasse waystone), hat
     * Waystones aber einen vorgesehen, tritt er an die Stelle des Bauteils, das der Dorfmitte am naechsten liegt und
     * an dessen Platz er passt.
     */
    static Outcome place(List<StructureComponent> parts, Class<?> waystone, Factory factory)
            throws ReflectiveOperationException {
        if (parts.isEmpty() || !(parts.get(0) instanceof StructureVillagePieces.Start)) {
            return Outcome.NOT_PLANNED;
        }
        StructureVillagePieces.Start well = (StructureVillagePieces.Start) parts.get(0);
        for (StructureComponent c : parts) {
            if (waystone.isInstance(c)) {
                return Outcome.HAS;
            }
        }
        if (!planned(well, waystone)) {
            return Outcome.NOT_PLANNED;
        }
        StructureBoundingBox middle = well.getBoundingBox();
        double cx = (middle.minX + middle.maxX) / 2.0, cz = (middle.minZ + middle.maxZ) / 2.0;
        int best = -1;
        StructureBoundingBox bestBox = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (int i = 1; i < parts.size(); i++) {
            StructureComponent c = parts.get(i);
            if (!(c instanceof StructureVillagePieces.Village) || c instanceof StructureVillagePieces.Road
                    || c instanceof StructureVillagePieces.Well) {
                continue;
            }
            EnumFacing facing = c.getCoordBaseMode();
            if (facing == null || facing.getAxis() == EnumFacing.Axis.Y) {
                continue;
            }
            StructureBoundingBox box = box(c.getBoundingBox(), facing);
            if (box.minY <= MIN_Y || collides(parts, i, box)) {
                continue;
            }
            double dx = (box.minX + box.maxX) / 2.0 - cx, dz = (box.minZ + box.maxZ) / 2.0 - cz;
            double d = dx * dx + dz * dz;
            if (d < bestDistance) {
                bestDistance = d;
                best = i;
                bestBox = box;
            }
        }
        if (best < 0) {
            return Outcome.IMPOSSIBLE;
        }
        StructureComponent old = parts.get(best);
        parts.set(best, factory.make(well, old.getComponentType(), bestBox, old.getCoordBaseMode()));
        return Outcome.ADDED;
    }

    /** Hat Waystones den Wegstein fuer dieses Dorf vorgesehen (steht in der Liste der Bauteile, noch nicht gesetzt)? */
    static boolean planned(StructureVillagePieces.Start well, Class<?> waystone) {
        List<StructureVillagePieces.PieceWeight> weights = well.structureVillageWeightedPieceList;
        if (weights == null) {
            return false;
        }
        for (StructureVillagePieces.PieceWeight w : weights) {
            if (w.villagePieceClass == waystone && w.villagePiecesLimit > 0 && w.villagePieceWeight > 0
                    && w.villagePiecesSpawned < w.villagePiecesLimit) {
                return true;
            }
        }
        return false;
    }

    /**
     * Der Platz des Wegsteins an Stelle eines Bauteils mit diesem Rahmen und dieser Richtung: dieselbe Ecke an der
     * Strasse, von der aus Minecraft es angelegt hat (StructureBoundingBox.getComponentToAddBoundingBox mit Versatz 0,
     * wie bei allen Bauteilen von Minecraft), 7 breit, 6 hoch, 7 tief.
     */
    static StructureBoundingBox box(StructureBoundingBox old, EnumFacing facing) {
        int x, z;
        switch (facing) {
            case NORTH:
                x = old.minX;
                z = old.maxZ;
                break;
            case WEST:
                x = old.maxX;
                z = old.minZ;
                break;
            case SOUTH:
            case EAST:
            default:
                x = old.minX;
                z = old.minZ;
                break;
        }
        return StructureBoundingBox.getComponentToAddBoundingBox(x, old.minY, z, 0, 0, 0, WIDTH, HEIGHT, DEPTH, facing);
    }

    /** Beruehrt box ein anderes Bauteil als das an Stelle skip? */
    static boolean collides(List<StructureComponent> parts, int skip, StructureBoundingBox box) {
        for (int j = 0; j < parts.size(); j++) {
            StructureBoundingBox other = parts.get(j).getBoundingBox();
            if (j != skip && other != null && other.intersectsWith(box)) {
                return true;
            }
        }
        return false;
    }
}
