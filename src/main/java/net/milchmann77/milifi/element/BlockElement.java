package net.milchmann77.milifi.element;

import net.milchmann77.milifi.Milchmann77Constants;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.NonNullList;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Bloecke der Elemente, je 16 in einem Block: element_block_1 traegt die
 * Ordnungszahlen 16 bis 31, die Metadaten sind Ordnungszahl % 16. So bleibt
 * jedes Element fest an seinem Platz, auch wenn spaeter welche dazukommen.
 */
public abstract class BlockElement extends Block {

    public static final PropertyInteger ELEMENT = PropertyInteger.create("element", 0, 15);

    /** Erste Ordnungszahl / 16 */
    protected final int group;
    protected final ElementForm form;

    protected BlockElement(Material material, ElementForm form, int group) {
        super(material);
        this.form = form;
        this.group = group;
        setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, "element_" + form.prefix + "_" + group));
        setUnlocalizedName(Milchmann77Constants.MODID + ".element_" + form.prefix);
        setCreativeTab(ElementTab.TAB);
        setDefaultState(blockState.getBaseState().withProperty(ELEMENT, 0));
    }

    public ElementForm form() {
        return form;
    }

    public int group() {
        return group;
    }

    /** Das Element an diesem Platz - null, wenn es dort keines in dieser Form gibt. */
    public Element element(int meta) {
        Element e = Element.byZ((group << 4) | (meta & 15));
        return e != null && form.has(e) ? e : null;
    }

    public Element element(IBlockState state) {
        return element(state.getValue(ELEMENT));
    }

    public IBlockState stateOf(Element e) {
        return getDefaultState().withProperty(ELEMENT, e.z & 15);
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, ELEMENT);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(ELEMENT, meta & 15);
    }

    @Override
    public int getMetaFromState(IBlockState state) {
        return state.getValue(ELEMENT);
    }

    @Override
    public int damageDropped(IBlockState state) {
        return getMetaFromState(state);
    }

    /**
     * Erzkoerner und Strahlenzeichen liegen als zweite Ebene mit durchsichtigen
     * Stellen ueber dem Grund - dafuer braucht es die Cutout-Ebene wie beim
     * Grasblock, sonst waeren die durchsichtigen Stellen schwarz.
     */
    @SideOnly(Side.CLIENT)
    @Override
    public BlockRenderLayer getBlockLayer() {
        return BlockRenderLayer.CUTOUT_MIPPED;
    }

    @Override
    public void getSubBlocks(CreativeTabs tab, NonNullList<ItemStack> items) {
        for (int meta = 0; meta < 16; meta++) {
            Element e = element(meta);
            if (e != null && Elements.isActive(e)) {
                items.add(new ItemStack(this, 1, meta));
            }
        }
    }
}
