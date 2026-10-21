package net.milchmann77.milifi.item;

import java.util.List;
import java.util.UUID;

import com.google.common.base.Predicate;

import net.milchmann77.milifi.Milchmann77ConfigHandler;
import net.milchmann77.milifi.Milifi;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.entity.ai.EntityAISit;
import net.minecraft.entity.passive.EntityWolf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

/**
 * Hundepfeife: ein Rechtsklick setzt alle gezaehmten Hunde des Benutzers hin.
 *
 * Aufstehen kann die Pfeife bewusst nicht - dafuer gibt es bereits ein eigenes
 * Item. Sie schaltet deshalb nicht um, sondern setzt nur hin.
 *
 * Reichweite kommt aus der Config; 0 bedeutet "alle geladenen Hunde in dieser
 * Dimension". Was in einem entladenen Chunk steht, existiert gerade nicht und
 * kann von niemandem erreicht werden.
 */
public class ItemDogWhistle extends Item {

    /** Abklingzeit in Ticks, damit die Pfeife nicht im Dauerfeuer laeuft. */
    private static final int COOLDOWN_TICKS = 20;

    public ItemDogWhistle() {
        setCreativeTab(CreativeTabs.MISC);
        setMaxStackSize(1);
    }

    @Override
    public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack stack = player.getHeldItem(hand);

        // Der erste Parameter ist der Spieler, der den Ton NICHT vom Server
        // geschickt bekommt - er spielt ihn sich clientseitig selbst ab. Deshalb
        // steht der Aufruf vor der isRemote-Pruefung und wird auf beiden Seiten
        // ausgefuehrt: einmal lokal fuer den Benutzer, einmal fuer alle anderen.
        world.playSound(player, player.posX, player.posY, player.posZ,
                SoundEvents.BLOCK_NOTE_PLING, SoundCategory.PLAYERS, 0.7F, 2.0F);

        if (world.isRemote) {
            return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
        }

        List<EntityWolf> dogs = findOwnDogs(world, player);

        int seated = 0;
        for (EntityWolf dog : dogs) {
            if (dog.isSitting()) {
                continue;
            }

            // Genau die Reihenfolge, die Vanilla in EntityWolf.processInteract
            // benutzt: erst die KI, dann das Entity-Flag. Nur setSitting() allein
            // reicht nicht - EntityAISit wuerde dann gar nicht erst anlaufen, der
            // Hund saehe sitzend aus und liefe trotzdem weiter herum.
            EntityAISit ai = dog.getAISit();
            if (ai != null) {
                ai.setSitting(true);
            }
            dog.setSitting(true);
            dog.getNavigator().clearPath();
            dog.setAttackTarget(null);
            seated++;
        }

        player.getCooldownTracker().setCooldown(this, COOLDOWN_TICKS);

        String key;
        int count;
        if (dogs.isEmpty()) {
            key = "item.dog_whistle.none";
            count = 0;
        } else if (seated == 0) {
            key = "item.dog_whistle.already";
            count = dogs.size();
        } else if (seated == 1) {
            key = "item.dog_whistle.one";
            count = 1;
        } else {
            key = "item.dog_whistle.many";
            count = seated;
        }

        // true = ueber der Schnellzugriffsleiste statt im Chat.
        player.sendStatusMessage(new TextComponentTranslation(key, Integer.valueOf(count)), true);

        return new ActionResult<ItemStack>(EnumActionResult.SUCCESS, stack);
    }

    /**
     * Alle lebenden, gezaehmten Hunde des Spielers in dessen Dimension.
     * Verglichen wird die Besitzer-UUID, nicht die Entity - getOwner() muesste
     * dafuer jedes Mal die Welt durchsuchen und kann null liefern.
     */
    private static List<EntityWolf> findOwnDogs(World world, final EntityPlayer player) {
        final UUID ownerId = player.getUniqueID();
        int radius = Milchmann77ConfigHandler.dogWhistleRadius;
        final double maxDistSq = radius > 0 ? (double) radius * (double) radius : -1.0D;

        return world.getEntities(EntityWolf.class, new Predicate<EntityWolf>() {
            @Override
            public boolean apply(EntityWolf dog) {
                if (dog == null || !dog.isEntityAlive() || !dog.isTamed()) {
                    return false;
                }
                UUID id = dog.getOwnerId();
                if (id == null || !id.equals(ownerId)) {
                    return false;
                }
                return maxDistSq < 0.0D
                        || dog.getDistanceSq(player.posX, player.posY, player.posZ) <= maxDistSq;
            }
        });
    }

    @Override
    public void addInformation(ItemStack stack, World world, List<String> list, ITooltipFlag flag) {
        list.add("\u00a77\u00a7o" + Milifi.localize(getUnlocalizedName() + ".tooltip"));
    }
}
