package net.milchmann77.milifi.item.matter;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.google.common.collect.Multimap;

import moze_intel.projecte.gameObjs.ObjHandler;
import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.block.BlockMatter;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.SharedMonsterAttributes;
import net.minecraft.entity.ai.attributes.AttributeModifier;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.inventory.EntityEquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Baut die Materie-Werkzeuge und haelt, was allen neun gemeinsam ist.
 *
 * Die Werkzeuge erben von den Werkzeugklassen aus ProjectE und verhalten sich
 * deshalb genau wie deren rote Vorbilder: Ladung mit der Lade-Taste, Modi,
 * Erzadern, Baeume, Flaechen. Unsere Stufen legen nur Ladungen, Tempo und
 * Schaden drauf.
 *
 * WICHTIG: Diese Klasse und die Werkzeugklassen duerfen nur angefasst werden,
 * wenn ProjectE geladen ist - sonst fehlen ihre Oberklassen und das Spiel
 * stuerzt beim Laden ab. MilifiMatterTools prueft das vorher.
 */
public final class MatterToolFactory {

    /** So schnell bauen die Werkzeuge von ProjectE ihre eigenen Materiebloecke ab. */
    static final float MATTER_SPEED = 1200000.0F;

    private MatterToolFactory() {
    }

    /** Alle neun Werkzeuge einer Stufe, in fester Reihenfolge. */
    public static List<Item> create(MatterTier tier) {
        List<Item> tools = new ArrayList<Item>(9);
        tools.add(new ItemMatterPickaxe(tier));
        tools.add(new ItemMatterShovel(tier));
        tools.add(new ItemMatterAxe(tier));
        tools.add(new ItemMatterHoe(tier));
        tools.add(new ItemMatterSword(tier));
        tools.add(new ItemMatterShears(tier));
        tools.add(new ItemMatterHammer(tier));
        tools.add(new ItemMatterKatar(tier));
        tools.add(new ItemMatterStar(tier));
        return tools;
    }

    // ------------------------------------------------------------------
    // Gemeinsam fuer alle neun
    // ------------------------------------------------------------------

    /** Registry-Name und Kreativ-Tab - ProjectE haette sonst seinen eigenen gesetzt. */
    static void setup(Item item, MatterTier tier, MatterToolType type) {
        item.setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, tier.id() + "_" + type.id()));
        item.setCreativeTab(MatterTab.TAB);
    }

    /**
     * Sprachschluessel, z.B. item.magenta_pickaxe. ProjectE haengt beim Setzen
     * sonst "pe_" davor, deshalb geben die Werkzeuge ihn direkt zurueck.
     */
    static String translationKey(MatterTier tier, MatterToolType type) {
        return "item." + tier.id() + "_" + type.id();
    }

    /**
     * Abbautempo: was ProjectE fuer Rote Materie rechnet, mal dem Faktor der
     * Stufe. Die Sonderwerte fuer Materiebloecke bleiben, wie sie sind.
     *
     * @param breaksMatter Spitzhacke, Hammer, Morgenstern: auch Dunkle und
     *                     Rote Materie in Sekundenbruchteilen, wie die rote
     *                     Spitzhacke von ProjectE
     */
    static float speed(MatterTier tier, IBlockState state, float peSpeed, boolean breaksMatter) {
        if (breaksMatter && isMatter(state)) {
            return MATTER_SPEED;
        }
        if (breaksMatter && state.getBlock() instanceof BlockMatter) {
            // Die Materiebloecke von milifi: so schnell wie ProjectEs Block aus
            // Dunkler Materie, aber nur bis zur eigenen Stufe.
            BlockMatter block = (BlockMatter) state.getBlock();
            if (block.getTier().ordinal() <= tier.ordinal()) {
                return MATTER_SPEED * (2 + block.getTier().stepsAboveRed());
            }
        }
        if (peSpeed >= MATTER_SPEED) {
            return peSpeed;
        }
        return peSpeed > 1.0F ? peSpeed * tier.speedFactor() : peSpeed;
    }

    /** Materieblock oder Materie-Ofen aus ProjectE? */
    static boolean isMatter(IBlockState state) {
        Block block = state.getBlock();
        return block == ObjHandler.matterBlock
                || block == ObjHandler.dmFurnaceOff || block == ObjHandler.dmFurnaceOn
                || block == ObjHandler.rmFurnaceOff || block == ObjHandler.rmFurnaceOn;
    }

    /** Ersetzt den Angriffsschaden, den ProjectE eingetragen hat, durch den der Stufe. */
    static Multimap<String, AttributeModifier> withDamage(Multimap<String, AttributeModifier> map,
                                                          EntityEquipmentSlot slot, UUID id, float damage) {
        if (slot != EntityEquipmentSlot.MAINHAND || damage <= 0.0F) {
            return map;
        }
        String key = SharedMonsterAttributes.ATTACK_DAMAGE.getName();
        map.removeAll(key);
        map.put(key, new AttributeModifier(id, "Tool modifier", damage, 0));
        return map;
    }

    /**
     * Materiebloecke von ProjectE lassen sich nur mit den Werkzeugen von
     * ProjectE selbst ernten - der Block vergleicht das Item in der Hand mit
     * seinen eigenen Werkzeugen. Unsere wuerden ihn zwar in einem Wimpernschlag
     * abbauen, bekaemen aber nichts heraus. Deshalb erledigt das Werkzeug
     * diesen einen Fall selbst, bevor Minecraft weitermacht.
     *
     * Das Break-Event ist an dieser Stelle schon durch; Schutzgebiete haben also
     * bereits ja gesagt.
     *
     * @return true, wenn es ein Materieblock war - dann macht Minecraft nicht weiter
     */
    static boolean breakMatterBlock(BlockPos pos, EntityPlayer player) {
        World world = player.world;
        IBlockState state = world.getBlockState(pos);
        Block block = state.getBlock();
        if (block != ObjHandler.matterBlock) {
            return false;
        }
        if (!world.isRemote && block.removedByPlayer(state, world, pos, player, true)) {
            block.onBlockDestroyedByPlayer(world, pos, state);
            world.playEvent(2001, pos, Block.getStateId(state));
            if (!player.capabilities.isCreativeMode) {
                Block.spawnAsEntity(world, pos, new ItemStack(block, 1, block.damageDropped(state)));
            }
        }
        return true;
    }
}
