package net.milchmann77.milifi.needs;

import javax.annotation.Nullable;

import net.minecraft.util.math.BlockPos;

/** Schlichte Umsetzung von {@link INeeds}. */
public class Needs implements INeeds {

    private int urine;
    private int feces;

    private int pendingUrine;
    private int pendingFeces;

    /**
     * Angefangene Millibucket aus der Verdauung.
     *
     * Bei einem mB pro Minute kommt pro Tick nur ein winziger Bruchteil dazu;
     * der wird hier gesammelt, bis ein ganzes mB daraus geworden ist. Nicht
     * gespeichert - beim Ausloggen geht hoechstens ein mB verloren.
     */
    private transient double carryUrine;
    private transient double carryFeces;

    private transient BlockPos activePos;
    private transient boolean activeUrinal;

    private transient boolean warnedUrine;
    private transient boolean warnedFeces;

    private transient int sound;

    private transient int sentUrine = -1;
    private transient int sentFeces = -1;
    private transient int sentPendingUrine = -1;
    private transient int sentPendingFeces = -1;
    private transient boolean sentBusy;

    // ------------------------------------------------------------------

    @Override
    public int getUrine() {
        return this.urine;
    }

    @Override
    public void setUrine(int milliBuckets) {
        this.urine = Math.max(0, milliBuckets);
        if (this.urine == 0) {
            this.warnedUrine = false;
        }
    }

    @Override
    public int addUrine(int milliBuckets) {
        setUrine(this.urine + milliBuckets);
        return this.urine;
    }

    @Override
    public int getFeces() {
        return this.feces;
    }

    @Override
    public void setFeces(int milliBuckets) {
        this.feces = Math.max(0, milliBuckets);
        if (this.feces == 0) {
            this.warnedFeces = false;
        }
    }

    @Override
    public int addFeces(int milliBuckets) {
        setFeces(this.feces + milliBuckets);
        return this.feces;
    }

    // ------------------------------------------------------------------

    @Override
    public int getPendingUrine() {
        return this.pendingUrine;
    }

    @Override
    public void addPendingUrine(int milliBuckets) {
        this.pendingUrine = Math.max(0, this.pendingUrine + milliBuckets);
    }

    @Override
    public int getPendingFeces() {
        return this.pendingFeces;
    }

    @Override
    public void addPendingFeces(int milliBuckets) {
        this.pendingFeces = Math.max(0, this.pendingFeces + milliBuckets);
    }

    @Override
    public void digest(double perTick, double sharePerTick, int ticks) {
        if (ticks <= 0 || (perTick <= 0.0D && sharePerTick <= 0.0D)) {
            return;
        }

        if (this.pendingUrine > 0) {
            this.carryUrine += (perTick + this.pendingUrine * sharePerTick) * ticks;
            int whole = (int) this.carryUrine;
            if (whole > 0) {
                this.carryUrine -= whole;
                int moved = Math.min(whole, this.pendingUrine);
                this.pendingUrine -= moved;
                addUrine(moved);
            }
        } else {
            this.carryUrine = 0.0D;
        }

        if (this.pendingFeces > 0) {
            this.carryFeces += (perTick + this.pendingFeces * sharePerTick) * ticks;
            int whole = (int) this.carryFeces;
            if (whole > 0) {
                this.carryFeces -= whole;
                int moved = Math.min(whole, this.pendingFeces);
                this.pendingFeces -= moved;
                addFeces(moved);
            }
        } else {
            this.carryFeces = 0.0D;
        }
    }

    // ------------------------------------------------------------------

    @Nullable
    @Override
    public BlockPos getActivePos() {
        return this.activePos;
    }

    @Override
    public boolean isActiveUrinal() {
        return this.activeUrinal;
    }

    @Override
    public void setActive(@Nullable BlockPos pos, boolean urinal) {
        this.activePos = pos;
        this.activeUrinal = urinal;
    }

    // ------------------------------------------------------------------

    @Override
    public boolean isWarned(boolean bowel) {
        return bowel ? this.warnedFeces : this.warnedUrine;
    }

    @Override
    public void setWarned(boolean bowel, boolean warned) {
        if (bowel) {
            this.warnedFeces = warned;
        } else {
            this.warnedUrine = warned;
        }
    }

    @Override
    public int getSound() {
        return this.sound;
    }

    @Override
    public void setSound(int sound) {
        this.sound = sound;
    }

    @Override
    public boolean needsSync(int urine, int feces, int pendingUrine, int pendingFeces, boolean busy) {
        return urine != this.sentUrine || feces != this.sentFeces
                || pendingUrine != this.sentPendingUrine || pendingFeces != this.sentPendingFeces
                || busy != this.sentBusy;
    }

    @Override
    public void markSynced(int urine, int feces, int pendingUrine, int pendingFeces, boolean busy) {
        this.sentUrine = urine;
        this.sentFeces = feces;
        this.sentPendingUrine = pendingUrine;
        this.sentPendingFeces = pendingFeces;
        this.sentBusy = busy;
    }
}
