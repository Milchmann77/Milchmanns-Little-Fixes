package net.milchmann77.milifi.element;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.apache.logging.log4j.LogManager;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.fml.common.Loader;

/**
 * Die Strahlenkrankheit selbst. Mit IC2 ist es dessen Effekt (IC2Potion.radiation)
 * samt dessen Schutz (ItemArmorHazmat.hasCompleteHazmat) - ueber Reflexion,
 * damit milifi ohne IC2 auskommt. Ohne IC2: Wither, und nichts schuetzt.
 */
public abstract class RadiationEffect {

    private static RadiationEffect instance;

    /** Ist der Traeger geschuetzt? */
    public abstract boolean isProtected(EntityLivingBase entity);

    /** Bestrahlt fuer so viele Ticks mit diesem Verstaerker. */
    public abstract void apply(EntityLivingBase entity, int ticks, int amplifier);

    public static RadiationEffect get() {
        if (instance == null) {
            instance = create();
        }
        return instance;
    }

    static void set(RadiationEffect effect) {
        instance = effect;
    }

    private static RadiationEffect create() {
        if (Loader.isModLoaded("ic2")) {
            try {
                return new IC2();
            } catch (ReflectiveOperationException | RuntimeException e) {
                LogManager.getLogger("milifi").warn(
                        "Elemente: IC2 ist da, aber seine Strahlung laesst sich nicht ansprechen - es gibt Wither.", e);
            }
        }
        return new Wither();
    }

    /** IC2: die Strahlenkrankheit, wie sie Uran und Plutonium geben; der Hazmat-Anzug schuetzt. */
    static final class IC2 extends RadiationEffect {
        private final Object potion;
        private final Method applyTo;
        private final Method hazmat;

        IC2() throws ReflectiveOperationException {
            this(Class.forName("ic2.core.IC2Potion"), Class.forName("ic2.core.item.armor.ItemArmorHazmat"));
        }

        IC2(Class<?> potionClass, Class<?> hazmatClass) throws ReflectiveOperationException {
            Field field = potionClass.getField("radiation");
            this.potion = field.get(null);
            if (this.potion == null) {
                throw new IllegalStateException("IC2Potion.radiation ist noch nicht angelegt");
            }
            this.applyTo = potionClass.getMethod("applyTo", EntityLivingBase.class, int.class, int.class);
            this.hazmat = hazmatClass.getMethod("hasCompleteHazmat", EntityLivingBase.class);
        }

        @Override
        public boolean isProtected(EntityLivingBase entity) {
            try {
                return (Boolean) hazmat.invoke(null, entity);
            } catch (ReflectiveOperationException e) {
                return false;
            }
        }

        @Override
        public void apply(EntityLivingBase entity, int ticks, int amplifier) {
            try {
                applyTo.invoke(potion, entity, ticks, amplifier);
            } catch (ReflectiveOperationException e) {
                LogManager.getLogger("milifi").warn("Elemente: IC2-Strahlung fehlgeschlagen.", e);
            }
        }
    }

    /** Ohne IC2: Wither - Stufe I fuer schwache Strahler, darueber staerker. */
    static final class Wither extends RadiationEffect {
        @Override
        public boolean isProtected(EntityLivingBase entity) {
            return false;
        }

        @Override
        public void apply(EntityLivingBase entity, int ticks, int amplifier) {
            int level = amplifier < 100 ? 0 : amplifier < 400 ? 1 : 2;
            entity.addPotionEffect(new PotionEffect(MobEffects.WITHER, ticks, level));
        }
    }
}
