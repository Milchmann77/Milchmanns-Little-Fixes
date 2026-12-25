package net.milchmann77.milifi.config;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Aufteilung der Einstellungen fuer das Einstellungsmenue (client/config): Kategorien,
 * Abschnitte und ein Symbol fuer jede Einstellung. Die Config-Datei selbst bleibt, wie
 * sie ist - eine Kategorie "general" mit allen Werten.
 *
 * Symbole werden als "modid:item[:meta]" angegeben, mehrere durch Komma getrennt: Das
 * erste, das es gibt und das ein Modell hat, wird gezeichnet (Items anderer Mods mit einem
 * Vanilla-Item dahinter). Gemeint ist der Registry-Name, nicht der Modellname: die
 * Materie-Werkzeuge heissen magenta_pickaxe usw. (Modell matter_pickaxe). Items mit
 * Metadaten brauchen die richtigen - die Elemente haben Modelle nur fuer ihre Ordnungszahl.
 *
 * Jedes Feld aus Milchmann77ConfigHandler gehoert genau einmal hierher. Ein neues Feld,
 * das hier fehlt, landet im Menue unter "Weitere" - es geht also nichts verloren.
 *
 * Texte: milifi.config.cat.ID (Kategorie, .desc fuer den Tooltip), milifi.config.sec.ID
 * (Abschnitt), milifi.config.FELD (Name) und milifi.config.FELD.desc (kurze Beschreibung).
 */
public final class ConfigLayout {

    /** Kategorie auf der Startseite des Menues. */
    public static final class Category {
        public final String id;
        public final String icon;
        public final List<Section> sections;

        Category(String id, String icon, Section... sections) {
            this.id = id;
            this.icon = icon;
            this.sections = Collections.unmodifiableList(Arrays.asList(sections));
        }
    }

    /** Abschnitt innerhalb einer Kategorie. Leere id = ohne Ueberschrift. */
    public static final class Section {
        public final String id;
        public final String icon;
        public final List<Entry> entries;

        Section(String id, String icon, Entry... entries) {
            this.id = id;
            this.icon = icon;
            this.entries = Collections.unmodifiableList(Arrays.asList(entries));
        }
    }

    /** Eine Einstellung: Feldname in Milchmann77ConfigHandler, Symbol und Zusatzangaben. */
    public static final class Entry {
        public final String field;
        public final String icon;
        /** Feste Auswahl fuer Textfelder, die nur bestimmte Werte kennen (null = freier Text). */
        private String[] choices;
        /** Wird nur beim Start gelesen, obwohl das Feld kein @RequiresMcRestart hat. */
        private boolean restart;

        Entry(String field, String icon) {
            this.field = field;
            this.icon = icon;
        }

        Entry withChoices(String... values) {
            this.choices = values.clone();
            return this;
        }

        Entry readAtStart() {
            this.restart = true;
            return this;
        }

        public String[] choices() {
            return choices == null ? null : choices.clone();
        }

        public boolean needsRestart() {
            return restart;
        }
    }

    /** Kategorie fuer Felder, die in der Aufteilung fehlen. */
    public static final String OTHER = "other";
    public static final String OTHER_ICON = "minecraft:paper";

    public static final List<Category> CATEGORIES = Collections.unmodifiableList(Arrays.asList(
        cat("weather", "minecraft:snowball",
            sec("snow", "minecraft:snow_layer",
                e("snowGravity", "minecraft:sand"),
                e("snowCompactLayers", "minecraft:snow"),
                e("snowCompactChunksPerTick", "minecraft:snow_layer"),
                e("snowThawBlocks", "minecraft:water_bucket"),
                e("snowBlockSnowballs", "minecraft:snowball"),
                e("snowBlockRecipe", "minecraft:crafting_table"),
                e("snowMelterRadius", "milifi:snowmelter,minecraft:furnace"),
                e("snowRemoveInterval", "minecraft:clock")),
            sec("grass", "minecraft:tallgrass:1",
                e("grassAfterRain", "minecraft:tallgrass:1"),
                e("grassAfterRainTicks", "minecraft:clock"),
                e("grassAfterRainChance", "minecraft:wheat_seeds"),
                e("grassAfterRainStages", "minecraft:double_plant:2")),
            sec("lightning", "milifi:lightningrod,minecraft:end_rod",
                e("lightningRodConductors", "minecraft:iron_block"),
                e("lightningRodGroundSearch", "minecraft:compass"),
                e("lightningRodFire", "minecraft:flint_and_steel"))),

        cat("needs", "milifi:poop,minecraft:dye:3",
            sec("needs_general", "minecraft:bread",
                e("needsHudEnabled", "minecraft:painting"),
                e("needsHudOffsetY", "minecraft:ladder"),
                e("needsDigestPerMinute", "minecraft:rabbit_stew"),
                e("needsDigestPercentPerMinute", "minecraft:mushroom_stew"),
                e("needsWatchStats", "minecraft:golden_carrot"),
                e("bladderIgnoreCreative", "minecraft:feather")),
            sec("bladder", "toughasnails:purified_water_bottle,minecraft:glass_bottle",
                e("bladderEnabled", "minecraft:lever"),
                e("bladderCapacity", "minecraft:bucket"),
                e("bladderWarnPercent", "minecraft:sign"),
                e("bladderUrgentPercent", "minecraft:redstone_torch"),
                e("bladderUseToughAsNails", "toughasnails:canteen,minecraft:glass_bottle"),
                e("bladderThirstToMilliBuckets", "minecraft:milk_bucket"),
                e("bladderDrinks", "toughasnails:fruit_juice,minecraft:glass_bottle"),
                e("bladderResetOnDeath", "minecraft:skull:0")),
            sec("bowel", "milifi:poop,minecraft:dye:3",
                e("bowelEnabled", "minecraft:lever"),
                e("bowelCapacity", "minecraft:cauldron"),
                e("bowelPerFoodPoint", "minecraft:bread"),
                e("bowelFoods", "minecraft:cooked_beef"),
                e("bowelWarnPercent", "minecraft:sign"),
                e("bowelUrgentPercent", "minecraft:redstone_torch"),
                e("bowelResetOnDeath", "minecraft:skull:0"),
                e("fartVolume", "milifi:fartcoin,minecraft:noteblock")),
            sec("toilet", "minecraft:quartz_block",
                e("bladderToilets", "minecraft:quartz_block"),
                e("bladderUrinals", "minecraft:hopper"),
                e("bladderSinks", "minecraft:cauldron"),
                e("needsRelievePerTick", "minecraft:clock"),
                e("needsPeeingSound", "minecraft:jukebox"),
                e("needsPoopingSound", "minecraft:noteblock"),
                e("needsShameMessages", "minecraft:book"),
                e("needsUrinalRange", "minecraft:lead"),
                e("needsSeatHeight", "minecraft:oak_stairs"),
                e("bladderTankSearchDepth", "minecraft:glass"),
                e("needsFluid", "minecraft:bucket"),
                e("needsSewageTargets", "industrialforegoing:sewage_composter_solidifier,minecraft:dirt"),
                e("needsSewageTargetRadius", "minecraft:compass"),
                e("needsPolluteWater", "minecraft:water_bucket"),
                e("bladderWipeItem", "minecraft:paper"),
                e("bladderWipeResult", "milifi:soaked_paper,minecraft:paper"))),

        cat("health", "minecraft:golden_apple",
            sec("potions", "minecraft:brewing_stand",
                e("potionStackingEnabled", "minecraft:brewing_stand"),
                e("potionStackingIgnoreAmbient", "minecraft:beacon"),
                e("potionStackingMaxDuration", "minecraft:clock"),
                e("potionStackingAdditiveLevel", "minecraft:golden_apple:1"),
                e("potionStackingMaxAmplifier", "minecraft:glowstone_dust"),
                e("potionStackingLingeringDivisor", "minecraft:dragon_breath"),
                e("potionStackingExcluded", "minecraft:milk_bucket"),
                e("potionStackingRefreshTicks", "minecraft:repeater")),
            sec("sanity", "milifi:clarity_capsule,minecraft:sugar",
                e("sanityPillTotal", "milifi:clarity_capsule,minecraft:sugar"),
                e("sanityPillStep", "minecraft:sugar"),
                e("sanityPillInterval", "minecraft:clock")),
            sec("thirst", "toughasnails:canteen,minecraft:glass_bottle",
                e("tanDrinksWhenFull", "toughasnails:canteen,minecraft:glass_bottle"),
                e("thirstQuencherPurifiedOnly",
                    "tanaddons:thirst_quencher,toughasnails:purified_water_bottle,minecraft:glass_bottle")),
            sec("falls", "minecraft:ladder",
                e("fallResetPerMovement", "minecraft:ladder"))),

        cat("elements", "milifi:geiger_counter,minecraft:emerald",
            sec("elements", "milifi:element_ingot:83,minecraft:iron_ingot",
                e("elementsEnabled", "milifi:element_ingot:83,minecraft:iron_ingot"),
                e("elementsPresent", "minecraft:book"),
                e("elementsMissing", "milifi:element_dust:16,minecraft:glowstone_dust"),
                e("elementSymbolTooltips", "minecraft:name_tag"),
                e("centrifugeMinerals", "thermalexpansion:machine:10,minecraft:emerald"),
                e("compressorMinerals", "galacticraftcore:machine:12,minecraft:emerald")),
            sec("ores", "minecraft:iron_ore",
                e("elementOreGeneration", "minecraft:iron_ore")
                    .withChoices("auto", "cofhworld", "milifi", "off"),
                e("oreTakeoverDimensions", "minecraft:diamond_ore"),
                e("oreOverworldLikeDimensions", "minecraft:grass"),
                e("oreMystcraftAgesLikeOverworld", "minecraft:writable_book"),
                e("oreRftoolsLikeOverworld", "rftoolsdim:realized_dimension_tab,minecraft:ender_eye"),
                e("orePoorShare", "minecraft:iron_nugget"),
                e("ic2OresOnlyInStone", "minecraft:stone")),
            sec("radiation", "ic2:uranium_fuel_rod,minecraft:fermented_spider_eye",
                e("elementRadiation", "ic2:uranium_fuel_rod,minecraft:fermented_spider_eye"),
                e("radiationNearby", "minecraft:slime_ball"),
                e("radiationRanges", "minecraft:compass"),
                e("radiationShielding", "milifi:lead_chest,minecraft:obsidian"),
                e("radiationMobs", "minecraft:skull:2"),
                e("toxicElements", "minecraft:poisonous_potato")),
            sec("geiger", "milifi:geiger_counter,minecraft:compass",
                e("geigerRange", "milifi:geiger_counter,minecraft:compass"),
                e("geigerVolume", "minecraft:noteblock"),
                e("geigerExtraOres", "minecraft:emerald_ore"),
                e("geigerItems", "minecraft:chest"),
                e("geigerOreSparks", "minecraft:redstone_ore"))),

        cat("tools", "milifi:ender_pickaxe,minecraft:iron_pickaxe",
            sec("ender_tools", "milifi:ender_pickaxe,minecraft:ender_pearl",
                e("cooldown", "minecraft:clock"),
                e("enderDamage", "minecraft:anvil"),
                e("velocity", "minecraft:ender_pearl"),
                e("pitchOffset", "minecraft:arrow"),
                e("inaccuracy", "minecraft:ender_eye")),
            sec("matter_tools", "milifi:magenta_pickaxe,minecraft:diamond_pickaxe",
                e("matterToolMaxCharge", "milifi:magenta_hammer,minecraft:diamond_pickaxe"),
                e("matterShearsRange", "milifi:magenta_shears,minecraft:shears")),
            sec("gadgets", "milifi:water_wand,minecraft:blaze_rod",
                e("waterWandRadius", "milifi:water_wand,minecraft:blaze_rod"),
                e("waterWandMaxSources", "minecraft:water_bucket"),
                e("dogWhistleRadius", "milifi:dog_whistle,minecraft:bone")),
            sec("axes", "minecraft:iron_axe",
                e("axesAndShears", "minecraft:iron_axe")),
            sec("gold", "minecraft:golden_pickaxe",
                e("goldTools", "minecraft:golden_pickaxe"))),

        cat("crafting", "minecraft:crafting_table",
            sec("crafting_grid", "minecraft:crafting_table",
                e("craftingRecipeChoice", "minecraft:crafting_table")),
            sec("anvil", "minecraft:anvil",
                e("anvilXpPoints", "minecraft:anvil"),
                e("anvilBooksAnyItem", "minecraft:diamond_axe"),
                e("ensorcellatorBooks", "minecraft:enchanted_book"),
                e("ensorcellatorXpWhileWorking", "minecraft:experience_bottle")),
            sec("enchantments", "minecraft:enchanting_table",
                e("cyclicReachPerLevel", "minecraft:elytra"))),

        cat("maps", "minecraft:filled_map",
            sec("framed_maps", "minecraft:item_frame",
                e("framedMapsUpdate", "minecraft:item_frame"),
                e("framedMapsWhileUnloaded", "minecraft:compass"),
                e("framedMapsRevealNew", "minecraft:map")),
            sec("worn_map", "minecraft:filled_map",
                e("wornMapBauble", "baubles:ring,minecraft:filled_map"),
                e("wornMapHud", "minecraft:painting"),
                e("wornMapHudCorner", "minecraft:sign")
                    .withChoices("top_left", "top_right", "bottom_left", "bottom_right"),
                e("wornMapHudX", "minecraft:stick"),
                e("wornMapHudY", "minecraft:ladder"),
                e("wornMapHudSize", "minecraft:filled_map")),
            sec("journeymap", "minecraft:compass",
                e("journeyMapWebMinZoom", "minecraft:compass"),
                e("journeyMapKilometersFrom", "minecraft:map")),
            sec("waystones", "waystones:waystone,minecraft:compass",
                e("waystoneCompassHud", "milifi:waystone_compass,minecraft:compass"),
                e("waystoneCompassTowns", "minecraft:emerald"),
                e("waystoneEveryVillage", "waystones:waystone"),
                e("waystoneXpPoints", "minecraft:experience_bottle"),
                e("waystoneXpBlocksPerPoint", "minecraft:leather_boots"))),

        cat("money", "milifi:wallet,minecraft:gold_nugget",
            sec("wallet", "milifi:wallet,minecraft:gold_nugget",
                e("walletMoneyHud", "milifi:wallet,minecraft:gold_nugget")),
            sec("atm", "milifi:cash_machine,minecraft:gold_block",
                e("atmEuroPerFeUnit", "milifi:cash_machine,minecraft:gold_ingot"),
                e("atmQuoteMaxAgeMinutes", "minecraft:clock")),
            sec("trade_o_mat", "ic2:te:67,minecraft:emerald",
                e("ic2TradeOMatMoney", "ic2:te:67,milifi:wallet,minecraft:emerald")),
            sec("crypto", "milifi:btc,minecraft:gold_nugget",
                e("priceUpdateInterval", "milifi:btc,minecraft:gold_nugget").readAtStart()),
            sec("own_dimensions", "mystcraft:agebook,rftoolsdim:realized_dimension_tab,minecraft:writable_book",
                e("cubeBillingMode", "mystcraft:agebook,rftoolsdim:realized_dimension_tab,minecraft:writable_book"),
                e("cubeBillingPrice", "milifi:cash_machine,minecraft:gold_ingot"))),

        cat("machines", "minecraft:piston",
            sec("ic2", "ic2:wrench,minecraft:iron_ingot",
                e("canAnyFood", "ic2:filled_tin_can,minecraft:bread"),
                e("canFoodExceptions", "minecraft:rotten_flesh"),
                e("ic2CablesLossless", "ic2:cable,minecraft:redstone"),
                e("ic2ElectrolyzerBuffers", "ic2:fluid_cell,minecraft:bucket")),
            sec("galacticraft", "minecraft:fireworks",
                e("liquefierRfPerBucket", "minecraft:redstone"),
                e("deshAlloyRecipe", "minecraft:furnace").readAtStart(),
                e("oxygenTankContainers", "galacticraftcore:oxygen_tank_light_full,minecraft:bucket")),
            sec("energy", "minecraft:redstone_block",
                e("noPassiveEnergyLoss", "galacticraftcore:machine_tiered,minecraft:redstone_block")),
            sec("quarryplus", "minecraft:diamond_pickaxe",
                e("chunkDestroyerMinesAll", "minecraft:diamond_pickaxe")),
            sec("picture_frames", "minecraft:painting",
                e("frameSvg", "minecraft:painting"),
                e("frameBlocks", "minecraft:item_frame"),
                e("frameUrlKeys", "minecraft:name_tag"),
                e("frameSearchRadius", "minecraft:compass"))),

        cat("railway", "milifi:track_gauge,minecraft:rail",
            sec("portal_trains", "minecraft:obsidian",
                e("irPortalTrains", "minecraft:minecart"),
                e("irPortalPhantomRails", "minecraft:rail")),
            sec("track_gauge", "milifi:track_gauge,minecraft:rail",
                e("trackGaugeLateralAcceleration", "milifi:track_gauge,minecraft:rail"),
                e("trackGaugeRange", "minecraft:compass"),
                e("trackGaugeOverlay", "minecraft:stained_glass_pane:5,minecraft:rail"),
                e("trackGaugeOverlayRange", "minecraft:ender_eye"),
                e("trackGaugeGreenSpeed", "minecraft:dye:10"),
                e("trackGaugeMergeLength", "minecraft:golden_rail"),
                e("trackChainageRange", "minecraft:sign"),
                e("trackChainageMeterRange", "minecraft:paper")),
            sec("train_cab", "minecraft:clock",
                e("irOdometer", "minecraft:clock"),
                e("irCabScreen", "minecraft:item_frame"),
                e("irGradeInfo", "minecraft:activator_rail")),
            sec("electric_trains", "milifi:substation,minecraft:redstone_block",
                e("irElectric", "milifi:substation,minecraft:redstone_block"),
                e("irElectricAlways", "minecraft:dye:10"),
                e("irElectricNever", "minecraft:dye:1"),
                e("irCatenaryWords", "minecraft:name_tag"),
                e("irCatenaryTracks", "minecraft:detector_rail"),
                e("irCatenaryHeight", "minecraft:ladder"),
                e("irElectricConsumptionPercent", "minecraft:redstone"),
                e("irElectricIdlePercent", "minecraft:redstone_lamp"),
                e("irSubstationStorage", "milifi:substation,minecraft:redstone_block"),
                e("irSubstationChargePercent", "minecraft:comparator,minecraft:redstone"),
                e("irBatteryChargeRate", "minecraft:glowstone_dust"),
                e("irRegenerativeBraking", "minecraft:golden_rail")),
            sec("top_speed", "minecraft:golden_rail,minecraft:clock",
                e("irSpeedGovernor", "minecraft:golden_rail,minecraft:clock"),
                e("irDieselBatteries", "minecraft:minecart,minecraft:redstone")),
            sec("derailment", "minecraft:tnt_minecart",
                e("irDerail", "minecraft:tnt_minecart"),
                e("irDerailTolerancePercent", "milifi:track_gauge,minecraft:compass"),
                e("irDerailExplosion", "minecraft:tnt"),
                e("irDerailExplosionStrength", "minecraft:gunpowder"),
                e("irDerailBlockDamage", "minecraft:gravel"),
                e("irDerailPassengerDamage", "minecraft:iron_helmet"),
                e("irDerailEmergencyBrake", "minecraft:activator_rail"),
                e("irDerailTrackEnd", "minecraft:rail"),
                e("irDerailTrackEndSpeed", "minecraft:clock"),
                e("irDerailBufferStopSpeed", "minecraft:iron_bars"))),

        cat("music", "minecraft:record_cat",
            sec("", "minecraft:record_cat",
                e("biomeMusicEnabled", "minecraft:jukebox"),
                e("biomeMusicRules", "minecraft:record_mall"),
                e("biomeMusicDownloads", "minecraft:record_wait"),
                e("biomeMusicDimensions", "minecraft:obsidian"),
                e("biomeMusicSwitchDelay", "minecraft:compass"),
                e("biomeMusicFadeOut", "minecraft:record_11"),
                e("biomeMusicFadeIn", "minecraft:record_13"),
                e("biomeMusicPauseMin", "minecraft:clock"),
                e("biomeMusicPauseMax", "minecraft:clock"))),

        cat("end", "minecraft:ender_eye",
            sec("end_world", "minecraft:end_stone",
                e("endRings", "minecraft:end_stone"),
                e("endRingFill", "minecraft:end_bricks"),
                e("endPlanetRadius", "minecraft:dragon_egg"),
                e("endHills", "minecraft:chorus_flower")),
            sec("v10verlap", "minecraft:end_portal_frame",
                e("v10verlapHeights", "minecraft:ladder"),
                e("v10verlapMargin", "minecraft:feather"),
                e("v10verlapVoid", "minecraft:bedrock"))),

        cat("display", "minecraft:painting",
            sec("clock", "minecraft:clock",
                e("clockStringOffset", "minecraft:clock"),
                e("clockDateFormat", "minecraft:paper"),
                e("clockTimeFormat", "minecraft:daylight_detector")),
            sec("loading_screen", "minecraft:redstone_lamp",
                e("splashLoadTimeBar", "minecraft:redstone_lamp").readAtStart(),
                e("worldLoadBar", "minecraft:grass"),
                e("tipsAtBottom", "minecraft:book")),
            sec("textures", "minecraft:painting",
                e("svgTextures", "minecraft:painting"),
                e("svgResolution", "minecraft:map")
                    .withChoices("16", "32", "64", "128", "256", "512", "1024", "svg"),
                e("svgVectors", "minecraft:diamond"))),

        cat("server", "minecraft:command_block",
            sec("command_blocks", "minecraft:command_block",
                e("hardnessCommandBlocks", "minecraft:command_block").readAtStart(),
                e("commandBlockWrenches", "thermalfoundation:wrench,minecraft:iron_ingot"),
                e("hardnessBedrockDoor", "milifi:item_bedrock_door,minecraft:iron_door").readAtStart()),
            sec("network", "minecraft:barrier",
                e("itemIdGuests", "minecraft:barrier"))),

        cat("mods", "minecraft:knowledge_book",
            sec("", "minecraft:knowledge_book",
                e("farPlaneHideJoinWarning", "minecraft:sign"),
                e("farPlaneNoGeneration", "minecraft:map"),
                e("tektopiaStarterBook", "minecraft:written_book"),
                e("gulliverCrushInterval", "minecraft:iron_boots"),
                e("topHideVehicle", "theoneprobe:probe,minecraft:minecart"),
                e("ivRecipes", "mts:mts.vehiclebench,minecraft:crafting_table"),
                e("ivRecipesOnly", "mts:mts.vehiclebench,minecraft:barrier"),
                e("mekanismWalkieTalkie", "mekanism:walkietalkie,minecraft:noteblock")),
            sec("sleep", "minecraft:bed:14",
                e("sleepTimeLapse", "minecraft:bed:14"),
                e("sleepTimeLapseSpeed", "minecraft:clock"),
                e("sleepTimeLapseBudget", "minecraft:repeater")))));

    private ConfigLayout() {
    }

    /** Alle Feldnamen der Aufteilung in Reihenfolge (fuer Pruefungen). */
    public static List<String> fields() {
        List<String> out = new ArrayList<String>();
        for (Category category : CATEGORIES) {
            for (Section section : category.sections) {
                for (Entry entry : section.entries) {
                    out.add(entry.field);
                }
            }
        }
        return out;
    }

    private static Category cat(String id, String icon, Section... sections) {
        return new Category(id, icon, sections);
    }

    private static Section sec(String id, String icon, Entry... entries) {
        return new Section(id, icon, entries);
    }

    private static Entry e(String field, String icon) {
        return new Entry(field, icon);
    }
}
