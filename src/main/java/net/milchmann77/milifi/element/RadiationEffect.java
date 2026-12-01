package net.milchmann77.milifi.element;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import org.apache.logging.log4j.LogManager;

import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.boss.EntityDragon;
import net.minecraft.init.MobEffects;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraftforge.fml.common.Loader;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;

/**
 * Die Strahlenkrankheit selbst. Mit IC2 ist es dessen Effekt (IC2Potion.radiation)
 * samt dessen Schutz (ItemArmorHazmat.hasCompleteHazmat) - ueber Reflexion,
 * damit milifi ohne IC2 auskommt. Ohne IC2: Wither, und nichts schuetzt.
 *
 * Wer den Effekt nicht annimmt - der Wither nimmt gar keinen, der Wither-Skelett
 * keinen Wither -, bekommt den Schaden direkt (RadiationMobs): Treffer fuer
 * Treffer, wie der Effekt ihn machen wuerde (ready, damage). Der Enderdrache
 * nimmt sonst nur Schaden von Spielern und Explosionen; ihn trifft es ueber
 * attackDragonFrom.
 */
public abstract class RadiationEffect {

    private static RadiationEffect instance;

    /** Ist der Traeger geschuetzt? */
    public abstract boolean isProtected(EntityLivingBase entity);

    /** Bestrahlt fuer so viele Ticks mit diesem Verstaerker. */
    public abstract void apply(EntityLivingBase entity, int ticks, int amplifier);

    /** Laeuft der Effekt gerade bei ihm? */
    public abstract boolean active(EntityLivingBase entity);

    /** Trifft der Effekt bei dieser Restdauer (in Ticks)? */
    public abstract boolean ready(int duration, int amplifier);

    /** Ein Treffer, so stark wie der Effekt ihn macht - direkt, fuer die, die ihn nicht annehmen. */
    public abstract void damage(EntityLivingBase entity, int amplifier);

    /** Der Treffer selbst - auch beim Enderdrachen. */
    static void hurt(EntityLivingBase entity, DamageSource source, float amount) {
        if (entity instanceof EntityDragon) {
            try {
                Method attack = dragonAttack();
                if (attack != null) {
                    attack.invoke(entity, source, amount);
                    return;
                }
            } catch (ReflectiveOperationException | RuntimeException e) {
                // dann eben auf dem normalen Weg - der Drache nimmt ihn nicht
            }
        }
        entity.attackEntityFrom(source, amount);
    }

    private static Method dragonAttack;
    private static boolean dragonAttackSearched;

    /** EntityDragon.attackDragonFrom - der Weg am Teile-Schutz des Drachen vorbei. */
    private static Method dragonAttack() {
        if (!dragonAttackSearched) {
            dragonAttackSearched = true;
            try {
                dragonAttack = ObfuscationReflectionHelper.findMethod(EntityDragon.class, "func_82195_e",
                        boolean.class, DamageSource.class, float.class);
            } catch (RuntimeException e) {
                dragonAttack = null;
            }
        }
        return dragonAttack;
    }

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
        private DamageSource source;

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
        public boolean active(EntityLivingBase entity) {
            return potion instanceof Potion && entity.isPotionActive((Potion) potion);
        }

        /** Wie IC2Potion.isReady: alle 25 >> Verstaerker Ticks, ab Verstaerker 5 jeden Tick. */
        @Override
        public boolean ready(int duration, int amplifier) {
            int every = 25 >> Math.min(31, Math.max(0, amplifier));
            return every <= 0 || duration % every == 0;
        }

        /** Wie IC2Potion.performEffect: Verstaerker / 100 + 0,5 (ganzzahlig geteilt), Schadensart Strahlung. */
        @Override
        public void damage(EntityLivingBase entity, int amplifier) {
            hurt(entity, source(), amplifier / 100 + 0.5F);
        }

        private DamageSource source() {
            if (source == null) {
                try {
                    Object value = Class.forName("ic2.core.IC2DamageSource").getField("radiation").get(null);
                    source = value instanceof DamageSource ? (DamageSource) value : DamageSource.MAGIC;
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    source = DamageSource.MAGIC;
                }
            }
            return source;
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
            entity.addPotionEffect(new PotionEffect(MobEffects.WITHER, ticks, level(amplifier)));
        }

        static int level(int amplifier) {
            return amplifier < 100 ? 0 : amplifier < 400 ? 1 : 2;
        }

        @Override
        public boolean active(EntityLivingBase entity) {
            return entity.isPotionActive(MobEffects.WITHER);
        }

        /** Wie Wither in Minecraft: alle 40 >> Stufe Ticks. */
        @Override
        public boolean ready(int duration, int amplifier) {
            int every = 40 >> level(amplifier);
            return every <= 0 || duration % every == 0;
        }

        @Override
        public void damage(EntityLivingBase entity, int amplifier) {
            hurt(entity, DamageSource.WITHER, 1.0F);
        }
    }
}
