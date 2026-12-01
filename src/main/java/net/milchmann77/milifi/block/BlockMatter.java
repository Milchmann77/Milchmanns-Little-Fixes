package net.milchmann77.milifi.block;

import net.milchmann77.milifi.item.matter.IMatterTool;
import net.milchmann77.milifi.item.matter.MatterTab;
import net.milchmann77.milifi.item.matter.MatterTier;
import net.milchmann77.milifi.item.matter.MatterToolType;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;

/**
 * Ein Block aus einer Materie von ProjectEX - aus vier Materie-Items, wie die
 * Bloecke aus Dunkler und Roter Materie bei ProjectE.
 *
 * Wie dort ist er praktisch nicht abzubauen - nur mit einer Spitzhacke, einem
 * Hammer oder Morgenstern aus mindestens derselben Materie, und die nehmen ihn
 * in Sekundenbruchteilen (siehe MatterToolFactory). Explosionen tun ihm
 * nichts, und er taugt als Unterbau fuer ein Leuchtfeuer.
 *
 * Die Farbe kommt beim Zeichnen dazu (MatterBlockColors) - die Textur ist eine
 * graue Vorlage fuer alle zwoelf.
 */
public class BlockMatter extends Block {

    /** Hart wie bei ProjectE: Dunkle Materie 1 000 000, Rote 2 000 000, jede weitere eine Million mehr. */
    static final float HARDNESS_STEP = 1000000.0F;

    private final MatterTier tier;

    public BlockMatter(MatterTier tier) {
        super(Material.IRON);
        this.tier = tier;
        setHardness(HARDNESS_STEP * (2 + tier.stepsAboveRed()));
        setSoundType(SoundType.METAL);
        setCreativeTab(MatterTab.TAB);
    }

    public MatterTier getTier() {
        return this.tier;
    }

    /** Nur Spitzhacke, Hammer und Morgenstern aus mindestens dieser Materie bekommen ihn heraus. */
    @Override
    public boolean canHarvestBlock(IBlockAccess world, BlockPos pos, EntityPlayer player) {
        return breaks(player.getHeldItem(EnumHand.MAIN_HAND), this.tier);
    }

    /** Baut dieses Werkzeug einen Block der Stufe tier ab? */
    public static boolean breaks(ItemStack stack, MatterTier tier) {
        if (stack.isEmpty() || !(stack.getItem() instanceof IMatterTool)) {
            return false;
        }
        Item item = stack.getItem();
        IMatterTool tool = (IMatterTool) item;
        MatterToolType type = tool.getToolType();
        return (type == MatterToolType.PICKAXE || type == MatterToolType.HAMMER
                || type == MatterToolType.MORNING_STAR)
                && tool.getTier().ordinal() >= tier.ordinal();
    }

    @Override
    public boolean isBeaconBase(IBlockAccess world, BlockPos pos, BlockPos beacon) {
        return true;
    }

    @Override
    public int damageDropped(IBlockState state) {
        return 0;
    }
}
