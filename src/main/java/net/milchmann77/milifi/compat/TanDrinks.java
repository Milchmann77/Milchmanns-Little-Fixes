package net.milchmann77.milifi.compat;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;

/**
 * Tough As Nails wertet Getraenke aus drink_stats.json (Saefte, Milch, Wein ...)
 * nur aus, solange der Durstbalken nicht voll ist: DrinkHandler.onItemUseFinish
 * beginnt mit "if (thirstHandler.isThirsty())". Mit vollem Balken gingen ihre
 * Punkte verloren, auch die Hydration (der hellblaue Rand der Tropfen, den
 * Water Skin zeichnet) stieg nicht. Bei 19 von 20 dagegen rechnet TAN wie bei
 * gereinigtem Wasser: Durst hoechstens bis 20, Hydration plus Durst x Hydration
 * x 2, hoechstens bis zum Durststand.
 *
 * core/TanDrinkTransformer setzt hinter isThirsty() den Aufruf von thirsty. Auch
 * mit vollem Balken zaehlt das Getraenk dann: Der Balken bleibt voll, die
 * Hydration steigt nach derselben Rechnung.
 *
 * Wasser- und Trankflaschen (minecraft:potion, fest in TAN eingebaut) bleiben
 * wie bisher - ungefiltertes Wasser soll mit vollem Balken nicht aus Versehen
 * Durst machen. TANs eigene Getraenke (gereinigtes Wasser, Saefte, Feldflasche)
 * laesst TAN mit vollem Balken gar nicht erst trinken; daran aendert sich nichts.
 */
public final class TanDrinks {

    private TanDrinks() {
    }

    /** Statt isThirsty() allein: auch mit vollem Balken, ausser bei minecraft:potion. */
    public static boolean thirsty(boolean thirsty, LivingEntityUseItemEvent.Finish event) {
        if (thirsty || !Milchmann77ConfigHandler.tanDrinksWhenFull || event == null) {
            return thirsty;
        }
        ItemStack stack = event.getItem();
        if (stack == null || stack == ItemStack.EMPTY) {
            return false;
        }
        // Ein aufgebrauchter Stapel (0 Stueck) nennt sein Item nicht - wie TAN kurz auf 1 setzen.
        boolean zero = stack.getCount() <= 0;
        if (zero) {
            stack.setCount(1);
        }
        boolean potion = stack.getItem() == Items.POTIONITEM;
        if (zero) {
            stack.setCount(0);
        }
        return !potion;
    }
}
