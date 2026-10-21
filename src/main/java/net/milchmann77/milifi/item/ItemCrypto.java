package net.milchmann77.milifi.item;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.text.DateFormat;
import java.text.NumberFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import javax.annotation.Nullable;

import net.milchmann77.milifi.Milchmann77Constants;
import net.milchmann77.milifi.util.CryptoPriceService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.creativetab.CreativeTabs;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

/**
 * Eine Kryptowaehrung als Item.
 *
 * Welche Muenzen es gibt, steht in assets/milifi/coins.txt; MilifiCoins legt
 * daraus die Items an. Der Name kommt von dort und nicht aus den
 * Sprachdateien - bei ueber 800 Muenzen waeren das sonst 800 Zeilen je Sprache
 * mit immer demselben Inhalt.
 */
public class ItemCrypto extends Item {

	/** Eigener Reiter im Kreativmenue. Symbol ist Bitcoin. */
	public static final CreativeTabs TAB = new CreativeTabs(Milchmann77Constants.MODID + "_crypto") {
		@Override
		@SideOnly(Side.CLIENT)
		public ItemStack getTabIconItem() {
			Item bitcoin = Item.getByNameOrId(Milchmann77Constants.MODID + ":btc");
			return new ItemStack(bitcoin != null ? bitcoin : Items.GOLD_NUGGET);
		}
	};

	/** Ab diesem Alter steht im Tooltip, von wann der Kurs ist. */
	private static final long SHOW_AGE_AFTER_MS = 60L * 1000L;

	/** Aeltere Kurse bekommen zur Uhrzeit auch das Datum. */
	private static final long SHOW_DATE_AFTER_MS = 12L * 60L * 60L * 1000L;

	private final String symbol;
	private final String name;
	private final char color;

	/** Frueheres Binance-Handelspaar, nur noch fuer getPair(). */
	private final String pair;

	/**
	 * @param symbol Kuerzel wie an der Boerse, z.B. "BTC". Klein geschrieben die Registry-ID.
	 * @param name   Anzeigename, z.B. "Bitcoin"
	 * @param color  Minecraft-Farbcode 0-9/a-f fuer Name und Tooltip
	 */
	public ItemCrypto(String symbol, String name, char color) {
		this.symbol = symbol.toUpperCase(Locale.ROOT);
		this.name = name;
		this.color = color;
		this.pair = "USDT".equals(this.symbol) ? "EUR" + this.symbol : this.symbol + "EUR";

		String id = this.symbol.toLowerCase(Locale.ROOT);
		setRegistryName(new ResourceLocation(Milchmann77Constants.MODID, id));
		setUnlocalizedName(Milchmann77Constants.MODID + ".crypto." + id);
		setCreativeTab(TAB);
		setMaxStackSize(Integer.MAX_VALUE);

		// Nur anmelden. Der eine gemeinsame Abfrage-Thread startet
		// clientseitig in ClientProxy.init().
		CryptoPriceService.register(this.symbol);
	}

	public String getSymbol() {
		return symbol;
	}

	public String getCryptoName() {
		return name;
	}

	public char getColor() {
		return color;
	}

	public String getPair() {
		return pair;
	}

	/** "Bitcoin (BTC)" - oder nur "XDC", wenn der Name genau das Kuerzel ist ("Sui (SUI)" bleibt). */
	public String getLabel() {
		return name.equals(symbol) ? symbol : name + " (" + symbol + ")";
	}

	@Override
	public String getItemStackDisplayName(ItemStack stack) {
		return "\u00a7" + color + "\u00a7l" + getLabel();
	}

	@Override
	@SideOnly(Side.CLIENT)
	public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
		String style = "\u00a7" + color + "\u00a7o";

		if (!GuiScreen.isShiftKeyDown()) {
			tooltip.add(style + I18n.format("crypto.help"));
			return;
		}

		// Erst hier fragen: jede Abfrage haelt den Kursdienst fuer diese Muenze wach.
		CryptoPriceService.Quote quote = CryptoPriceService.quote(symbol);
		if (quote == null) {
			tooltip.add(style + (CryptoPriceService.isLoading()
					? I18n.format("crypto.loading") + "\u2026"
					: I18n.format("crypto.unavailable")));
			return;
		}

		Locale locale = gameLocale();
		String label = getLabel();
		tooltip.add(style + "1 " + label + " \u2259 " + formatAmount(quote.eur, locale) + " EUR");
		tooltip.add(style + "1 EUR \u2259 " + formatAmount(1.0D / quote.eur, locale) + " " + label);

		String source = I18n.format("crypto.source", quote.source);
		long age = quote.ageMillis();
		if (age >= SHOW_AGE_AFTER_MS) {
			DateFormat when = age >= SHOW_DATE_AFTER_MS
					? DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale)
					: DateFormat.getTimeInstance(DateFormat.SHORT, locale);
			source += ", " + I18n.format("crypto.asof", when.format(new Date(quote.time)));
		}
		tooltip.add("\u00a78" + source);
	}

	/**
	 * Sieben gueltige Stellen, Tausender- und Dezimaltrennzeichen nach der
	 * Spielsprache: 98.765,43 - 0,00001012503 - 1.234.568.000
	 */
	@SideOnly(Side.CLIENT)
	private static String formatAmount(double value, Locale locale) {
		if (Double.isNaN(value) || Double.isInfinite(value) || value <= 0.0D) {
			return "?";
		}
		BigDecimal rounded = new BigDecimal(value)
				.round(new MathContext(7, RoundingMode.HALF_UP))
				.stripTrailingZeros();
		NumberFormat format = NumberFormat.getNumberInstance(locale);
		format.setGroupingUsed(true);
		format.setMinimumFractionDigits(0);
		format.setMaximumFractionDigits(Math.max(0, rounded.scale()));
		return format.format(rounded);
	}

	/** Spielsprache als Locale, z.B. "de_de" -> de_DE. */
	@SideOnly(Side.CLIENT)
	private static Locale gameLocale() {
		String code = Minecraft.getMinecraft().gameSettings.language;
		if (code == null || code.isEmpty()) {
			return Locale.getDefault();
		}
		String[] parts = code.split("_", 2);
		return parts.length == 2
				? new Locale(parts[0], parts[1].toUpperCase(Locale.ROOT))
				: new Locale(parts[0]);
	}
}
