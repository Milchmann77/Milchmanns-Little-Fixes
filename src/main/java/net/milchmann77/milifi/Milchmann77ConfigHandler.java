package net.milchmann77.milifi;

import net.minecraftforge.common.config.Config;
import net.minecraftforge.common.config.Config.Comment;
import net.minecraftforge.common.config.Config.Name;
import net.minecraftforge.common.config.Config.RangeDouble;
import net.minecraftforge.common.config.Config.RangeInt;
import net.minecraftforge.common.config.Config.RequiresMcRestart;


@Config(modid = "milifi", name = "milchmannslittlefixes")
public class Milchmann77ConfigHandler
{

  //MISC
  @Comment({"The time in ticks between one snow removal event. Increase if you have performance issues! [Default: 1]"})
  @Name("How much ticks between snow removal attempts?")
  @RangeInt(min = 1)
  public static int snowRemoveInterval = 1;

  @Comment({"The farthest the snow melter may reach, in blocks. It always melts the nearest snow "
          + "first - fresh snow close by comes before older snow further out, and a column is "
          + "cleared completely before the next one. So the free circle around it is as big as "
          + "snowfall and power allow: it grows while it melts faster than it snows and shrinks "
          + "while it snows faster. Every step (see the interval above) takes one layer and 1000 FE; "
          + "a snow block counts as 8 layers and becomes a snow layer with 7. 0 means no limit - as "
          + "far as the world around it is loaded. Chunks are never loaded for it. [Default: 0]"})
  @Name("Snow melter maximum radius?")
  @RangeInt(min = 0)
  public static int snowMelterRadius = 0;

  @Comment({"Turn a snow layer with 8 layers (minecraft:snow_layer, layers 8) into a real snow "
          + "block (minecraft:snow). Happens right away when the eighth layer is added, and loaded "
          + "chunks are checked a few at a time for older ones - so the whole world gets converted "
          + "wherever it is loaded. Winter Wonderland only counts snow layers and keeps piling up "
          + "on top of a snow block. [Default: true]"})
  @Name("Turn 8 snow layers into a snow block?")
  public static boolean snowCompactLayers = true;

  @Comment({"How many loaded chunks per tick are checked for older 8-layer snow. 0 switches the "
          + "check off; newly completed layers are still converted right away. [Default: 2]"})
  @Name("Snow compaction chunks per tick?")
  @RangeInt(min = 0, max = 64)
  public static int snowCompactChunksPerTick = 2;

  @Comment({"Winter Wonderland only thaws snow layers and would leave snow blocks lying. With "
          + "this on, a snow block at the top of a column thaws as well whenever and as often as "
          + "Winter Wonderland thaws: it becomes a snow layer with 7 layers, which Winter Wonderland "
          + "then melts further. This includes snow blocks players have built, as far as they are "
          + "open to the sky. Without Winter Wonderland this does nothing. [Default: true]"})
  @Name("Thaw snow blocks with Winter Wonderland?")
  public static boolean snowThawBlocks = true;

  @Comment({"Every food can be put into IndustrialCraft 2's Canning Machine: one empty tin can per "
          + "hunger point goes in, as many filled tin cans come out - bread (5) fills 5 cans. "
          + "Harmful foods too; the effect does not get into the can. Recipes that already exist "
          + "stay as they are - IC2 brings its own for 20 vanilla foods. Needs IC2. "
          + "[Default: true]"})
  @Name("Can any food in IC2 tin cans?")
  @RequiresMcRestart
  public static boolean canAnyFood = true;

  @Comment({"Foods that never get such a recipe, written like the bowel foods: "
          + "modid:item[:meta][{nbt}], e.g. milifi:poop or minecraft:fish:3. [Default: none]"})
  @Name("Foods never put into tin cans?")
  @RequiresMcRestart
  public static String[] canFoodExceptions = new String[] { };
  
  @Comment({"Y-Position of the shown time when holding a clock in one of both hands. [Default: 60]"})
  @Name("Y-Position of time string?")
  @RangeInt(min = 1)
  public static int clockStringOffset = 60;	
  
  //CRYPTO
  @Comment({"The time in milliseconds, how often the price of the cryptocurrencies should update. Increase if you have performance issues! [Default: 3000]"})
  @Name("How much milliseconds between cryptocurrency updates?")
  @RangeInt(min = 1)
  public static int priceUpdateInterval = 3000;
	
  //SOUNDS
  // Der Name stammt noch aus der Zeit, als Woelfe Kothaufen hinterlassen haben. Er
  // bleibt, damit vorhandene Einstellungen gelten; gemeint ist heute die Notdurft.
  @Comment({"How loud the farts are when the bowel has an accident. Set this to 0 if you're annoyed by the sounds [Default: 0.5]"})
  @Name("Wolf fart volume")
  @RangeDouble(min = 0)
  public static float fartVolume = 0.5F;

  //WOLVES
  @Comment({"Range of the dog whistle in blocks. Set to 0 to reach every loaded dog "
          + "of the player in the current dimension. [Default: 64]"})
  @Name("Dog whistle range?")
  @RangeInt(min = 0)
  public static int dogWhistleRadius = 64;
  
  //PICTURE FRAMES
  @Comment({"Blocks the ComputerCraft peripheral attaches to. Leave empty to let the mod "
          + "recognise a frame by its data instead, which also covers other frame mods. "
          + "One registry name per line. [Default: empty]"})
  @Name("Picture frame blocks?")
  public static String[] frameBlocks = new String[] { };

  @Comment({"NBT keys that may hold the image address, tried in this order. Use the Lua "
          + "call getNBT() on a frame to find out what your mod calls it. "
          + "[Default: url, URL, Url, link, texture]"})
  @Name("Picture frame url keys?")
  public static String[] frameUrlKeys = new String[] { "url", "URL", "Url", "link", "texture" };

  @Comment({"Largest radius in blocks that listFrames() may search. Bigger values cost "
          + "more the moment a computer asks. [Default: 32]"})
  @Name("Picture frame search radius?")
  @RangeInt(min = 1)
  public static int frameSearchRadius = 32;

  //NOTDURFT - ALLGEMEIN
  @Comment({"Name of the registered fluid the toilet fills the tank with. Industrial "
          + "Foregoing brings \"sewage\"; anything registered works. Leave empty or name "
          + "something that does not exist and flushing still works, it just does not fill "
          + "a tank. [Default: sewage]"})
  @Name("Needs fluid?")
  public static String needsFluid = "sewage";

  @Comment({"Show the bar above the hotbar when holding food or drink, or when looking at "
          + "a toilet. [Default: true]"})
  @Name("Show needs bar?")
  public static boolean needsHudEnabled = true;

  @Comment({"Distance of the bar from the bottom edge of the screen, in pixels. Raise it if "
          + "it clashes with another mod's overlay. [Default: 85]"})
  @Name("Needs bar height?")
  @RangeInt(min = 20, max = 200)
  public static int needsHudOffsetY = 85;

  @Comment({"How fast what was eaten or drunk arrives, in millibuckets per minute. Eating "
          + "and drinking fills a store first, and this is the speed at which it seeps from "
          + "there into bladder and bowel - both at the same time, they are separate organs. "
          + "That way a single big meal cannot push the bowel over the edge at once. 1.0 is "
          + "deliberately slow: a 500 mB bottle then takes about eight hours of playing. "
          + "Raise it for a livelier server, 20.0 turns those eight hours into 25 minutes. "
          + "[Default: 1.0]"})
  @Name("Needs digest per minute?")
  @RangeDouble(min = 0.0D)
  public static double needsDigestPerMinute = 1.0D;

  @Comment({"On top of the base speed above: this percentage of whatever is still on "
          + "its way moves over every minute. Several meals in a row therefore arrive "
          + "faster than a single one. With 10.0 a store of 500 mB adds 50 mB per minute "
          + "at first, and less and less as the store empties. 0.0 brings back the old "
          + "behaviour: always the same speed, no matter how much is waiting. "
          + "[Default: 10.0]"})
  @Name("Needs digest percent of store per minute?")
  @RangeDouble(min = 0.0D, max = 100.0D)
  public static double needsDigestPercentPerMinute = 10.0D;

  @Comment({"Watch the hunger and thirst bars on top of counting items. Some mods feed and "
          + "water the player without anything being used by hand: IndustrialCraft's QuantumSuit "
          + "helmet eats tin cans straight out of the inventory, and Tough Expansion's Thirst "
          + "Quencher refills thirst from its water tank. Neither fires an event milifi could "
          + "listen to. With this on, any rise of the two bars that nothing else accounted for "
          + "is converted with the two factors \"Millibuckets per food point\" and "
          + "\"Millibuckets per thirst point\" and counted as well - checked every tick, and never "
          + "twice for the same meal. Reading the thirst bar needs a mod that keeps one, "
          + "normally ToughAsNails. [Default: true]"})
  @Name("Watch hunger and thirst bars?")
  public static boolean needsWatchStats = true;

  //NOTDURFT - BLASE
  @Comment({"Master switch for the bladder. [Default: true]"})
  @Name("Enable bladder?")
  public static boolean bladderEnabled = true;

  @Comment({"How much a player can hold before it goes wrong, in millibuckets. [Default: 1000]"})
  @Name("Bladder capacity in mB?")
  @RangeInt(min = 1)
  public static int bladderCapacity = 1000;

  @Comment({"Percentage at which the player gets a warning in the chat. [Default: 75]"})
  @Name("Bladder warning at percent?")
  @RangeInt(min = 1, max = 100)
  public static int bladderWarnPercent = 75;

  @Comment({"Percentage above which the warning moves above the hotbar and keeps repeating. "
          + "[Default: 90]"})
  @Name("Bladder urgent at percent?")
  @RangeInt(min = 1, max = 100)
  public static int bladderUrgentPercent = 90;

  @Comment({"Read drink values from ToughAsNails' config/toughasnails/drink_stats.json. "
          + "The file is read directly, so ToughAsNails itself is not required. [Default: true]"})
  @Name("Use ToughAsNails drink stats?")
  public static boolean bladderUseToughAsNails = true;

  @Comment({"Millibuckets per point of ToughAsNails thirst. A milk bucket is 6 thirst, "
          + "so 50.0 turns it into 300 mB and roughly three buckets fill you up. [Default: 50.0]"})
  @Name("Millibuckets per thirst point?")
  @RangeDouble(min = 0.0D)
  public static double bladderThirstToMilliBuckets = 50.0D;

  @Comment({"Own drinks, one per line, written as modid:item[:meta][{nbt}]=millibuckets. "
          + "Meta may be * for any. The nbt part must be contained in the item, it does not "
          + "have to match exactly. These entries beat everything else. "
          + "Asked after this list comes a small built-in one, currently ToughAsNails' own "
          + "bottles (purified_water_bottle 500, water_bottle 250, all ten fruit_juice kinds 250) "
          + "- those are not in drink_stats.json, that file only holds other mods' items. "
          + "Naming one of them here "
          + "overrides it. "
          + "Use '/harndrang drink' while holding an item to see what it is worth."})
  @Name("Bladder drinks?")
  public static String[] bladderDrinks = new String[] {
      "minecraft:milk_bucket=300",
      "minecraft:potion{Potion:\"minecraft:water\"}=250"
  };

  @Comment({"Empty the bladder when the player dies. [Default: true]"})
  @Name("Reset bladder on death?")
  public static boolean bladderResetOnDeath = true;

  @Comment({"Skip players in creative or spectator mode. Applies to the bowel as well. "
          + "[Default: true]"})
  @Name("Bladder ignores creative?")
  public static boolean bladderIgnoreCreative = true;

  //NOTDURFT - DARM
  @Comment({"Master switch for the bowel. [Default: true]"})
  @Name("Enable bowel?")
  public static boolean bowelEnabled = true;

  @Comment({"How much a player can hold before it goes wrong, in millibuckets. [Default: 1000]"})
  @Name("Bowel capacity in mB?")
  @RangeInt(min = 1)
  public static int bowelCapacity = 1000;

  @Comment({"Millibuckets per hunger point a food restores. Bread restores 5, so 60.0 turns "
          + "it into 300 mB; a steak (8) becomes 480 mB. [Default: 60.0]"})
  @Name("Millibuckets per food point?")
  @RangeDouble(min = 0.0D)
  public static double bowelPerFoodPoint = 60.0D;

  @Comment({"Own food entries, written like the drinks: modid:item[:meta][{nbt}]=millibuckets. "
          + "Only needed for things that are not a normal ItemFood, or to override one. "
          + "Asked after this list comes a small built-in one, currently IndustrialCraft's "
          + "filled_tin_can at 60 - it is not an ItemFood and would otherwise not count. "
          + "Naming it here overrides that. "
          + "Use '/harndrang food' while holding an item to see what it is worth."})
  @Name("Bowel foods?")
  public static String[] bowelFoods = new String[] { };

  @Comment({"Percentage at which the player gets a warning in the chat. [Default: 75]"})
  @Name("Bowel warning at percent?")
  @RangeInt(min = 1, max = 100)
  public static int bowelWarnPercent = 75;

  @Comment({"Percentage above which the warning moves above the hotbar and keeps repeating. "
          + "[Default: 90]"})
  @Name("Bowel urgent at percent?")
  @RangeInt(min = 1, max = 100)
  public static int bowelUrgentPercent = 90;

  @Comment({"Empty the bowel when the player dies. [Default: true]"})
  @Name("Reset bowel on death?")
  public static boolean bowelResetOnDeath = true;

  //NOTDURFT - TOILETTE UND PFUETZE
  @Comment({"What counts as a full toilet, where both needs are taken care of. Every entry "
          + "has to name the block: modid:block matches any state of it, modid:block:3 only "
          + "that metadata, and modid:block{Field:123} additionally requires that value in "
          + "the tile entity data. "
          + "The last form is what decoration mods need: DecoCraft puts every prop into the "
          + "single block props:blockprops and only tells them apart by the field BlockType. "
          + "There is also modid:block#123, which looks for the number anywhere in the data - "
          + "use it only when you do not know the field name, it is less precise. "
          + "Searching for a word in the name is not possible on purpose: mods name their "
          + "decoration freely, and cocricot:toilet is a prop without a bowl. "
          + "Use '/harndrang block' while looking at the toilet to see its real name and data."})
  @Name("Bladder toilets?")
  public static String[] bladderToilets = new String[] {
      "props:blockprops{BlockType:320}",
      "props:blockprops{BlockType:1073}"
  };

  @Comment({"Same syntax, but these only empty the bladder - urinals, where you stay standing "
          + "in front of it. If a block is in both lists this one wins, because listing "
          + "something as a urinal is the narrower statement. "
          + "[Default: the DecoCraft standing urinal]"})
  @Name("Bladder urinals?")
  public static String[] bladderUrinals = new String[] {
      "props:blockprops{BlockType:1072}"
  };

  @Comment({"Same syntax once more: wash basins you can pee into anyway. They work like urinals, "
          + "tank below included, only without the flush, and doing it earns the hidden advancement "
          + "\"Waschbeckenpisser\". Wins over both lists above. Looking at a sink does not bring "
          + "up the needs bar, so the easter egg stays hidden until someone tries it. "
          + "[Default: the DecoCraft sink]"})
  @Name("Bladder sinks?")
  public static String[] bladderSinks = new String[] {
      "props:blockprops{BlockType:344}"
  };

  @Comment({"How much leaves the body per tick while sitting on the toilet, in millibuckets. "
          + "20 ticks are one second, so 1 empties a full 1000 mB bladder in about 50 seconds. "
          + "Bladder first, bowel afterwards - never both at once. [Default: 1]"})
  @Name("Needs relieve per tick?")
  @RangeInt(min = 1)
  public static int needsRelievePerTick = 1;

  @Comment({"Once bladder and bowel are empty and the player stays seated on the toilet, what "
          + "is still on its way - eaten or drunk, but not yet arrived - is pumped off as well, "
          + "in millibuckets per tick, until the player stands up. So you can go AFK on the "
          + "toilet. Bladder first, bowel afterwards; digestion pauses while seated. The flush "
          + "comes when standing up. [Default: 1]"})
  @Name("Needs drain in transit per tick?")
  @RangeInt(min = 1)
  public static int needsTransitDrainPerTick = 1;

  @Comment({"Play the peeing sound while someone empties the bladder on a toilet, urinal or sink. "
          + "Checked on both sides: switched off on a server, nobody hears it; switched off on "
          + "a client, only that player does not. Switched in the in-game config menu, it takes "
          + "effect right away, even halfway through. [Default: true]"})
  @Name("Needs peeing sound?")
  public static boolean needsPeeingSound = true;

  @Comment({"Same for the pooping sound on the toilet. [Default: true]"})
  @Name("Needs pooping sound?")
  public static boolean needsPoopingSound = true;

  @Comment({"How far away from a urinal you may stand and still keep going, in blocks. Step "
          + "back further and it stops. [Default: 1.5]"})
  @Name("Needs urinal range?")
  @RangeDouble(min = 1.0D)
  public static double needsUrinalRange = 1.5D;

  @Comment({"How high above the block the player sits down on a toilet, in blocks. Only used "
          + "when the decoration mod does not seat the player itself. [Default: 0.35]"})
  @Name("Needs seat height?")
  @RangeDouble(min = -1.0D, max = 1.5D)
  public static double needsSeatHeight = 0.35D;

  @Comment({"How many blocks below the toilet to look for a tank. Without a tank down there "
          + "and without a sewage target nearby (see below) the toilet is clogged and cannot "
          + "be used at all. [Default: 2]"})
  @Name("Bladder tank search depth?")
  @RangeInt(min = 1, max = 16)
  public static int bladderTankSearchDepth = 2;

  @Comment({"Blocks that get the sewage first, before any tank below the toilet. They do not "
          + "have to stand under it: anywhere within the radius below will do, hidden in a wall "
          + "or in the basement. The nearest one is filled first, whatever does not fit goes on "
          + "to the next one and finally into the tank below. With one of them nearby a toilet, "
          + "urinal or sink works even without a tank below it. Only loaded chunks are searched. "
          + "[Default: industrialforegoing:sewage_composter_solidifier]"})
  @Name("Needs sewage targets?")
  public static String[] needsSewageTargets = new String[] {
      "industrialforegoing:sewage_composter_solidifier"
  };

  @Comment({"How far from a toilet, urinal or sink those blocks may stand, in blocks. "
          + "[Default: 16]"})
  @Name("Needs sewage target radius?")
  @RangeInt(min = 1, max = 64)
  public static int needsSewageTargetRadius = 16;

  @Comment({"An accident in water turns that water into sewage (the needs fluid) instead of "
          + "leaving a puddle or a pile. Only plain water is touched, no other fluid; sewage "
          + "simply stays sewage. [Default: true]"})
  @Name("Needs pollute water?")
  public static boolean needsPolluteWater = true;

  @Comment({"What wipes a puddle up, written like a drink entry: modid:item[:meta][{nbt}]. "
          + "One is used up per puddle. The puddle cannot be broken by hand, so leaving this "
          + "empty means puddles stay until water washes them away. [Default: minecraft:paper]"})
  @Name("Bladder wipe item?")
  public static String bladderWipeItem = "minecraft:paper";

  @Comment({"What you get back for it, written as modid:item[:meta][*count]. Leave empty to "
          + "get nothing. [Default: milifi:soaked_paper]"})
  @Name("Bladder wipe result?")
  public static String bladderWipeResult = "milifi:soaked_paper";

  //POTIONS
  @Comment({"If set to 'true' potion effects of the same level add up their durations "
          + "instead of just keeping the longer one. [Default: true]"})
  @Name("Stack potion durations?")
  public static boolean potionStackingEnabled = true;

  @Comment({"If set to 'true' ambient effects are left untouched. Beacons re-apply their "
          + "effect every four seconds and would otherwise pile up without end. [Default: true]"})
  @Name("Leave beacon effects alone?")
  public static boolean potionStackingIgnoreAmbient = true;

  @Comment({"Upper limit for a stacked effect in ticks. 20 ticks = 1 second, "
          + "0 means no limit. [Default: 0]"})
  @Name("Maximum stacked duration in ticks?")
  @RangeInt(min = 0)
  public static int potionStackingMaxDuration = 0;

  @Comment({"Effects whose LEVEL adds up as well, not only the duration. Absorption is "
          + "the classic case: two enchanted golden apples then give Absorption VIII and "
          + "16 golden hearts instead of the same 8 twice. One registry name per line. "
          + "[Default: minecraft:absorption]"})
  @Name("Effects that add up their level?")
  public static String[] potionStackingAdditiveLevel = new String[] { "minecraft:absorption" };

  @Comment({"Upper limit for the internal amplifier of an added-up effect. The amplifier "
          + "starts at 0, so 7 means level VIII. 0 uses the technical maximum of 127, "
          + "above which the level no longer fits into the single byte it is sent as. "
          + "[Default: 0]"})
  @Name("Maximum added-up amplifier?")
  @RangeInt(min = 0)
  public static int potionStackingMaxAmplifier = 0;

  @Comment({"Lingering potion clouds apply their effect several times while they shrink - "
          + "exactly five times for a cloud thrown straight down, because it starts at "
          + "radius 3.0 and loses 0.5 per use. Together with the duration stacking that "
          + "would be five times the effect of a drinkable potion, so every single "
          + "application is divided by this number. Set to 1 to switch the correction off. "
          + "[Default: 5]"})
  @Name("Lingering potion divisor?")
  @RangeInt(min = 1)
  public static int potionStackingLingeringDivisor = 5;

  //SANITY
  @Comment({"How many points of sanity one Clarity Capsule restores in total. [Default: 100]"})
  @Name("Sanity per capsule?")
  @RangeInt(min = 1)
  public static int sanityPillTotal = 100;

  @Comment({"How many points of sanity a single step restores. [Default: 1]"})
  @Name("Sanity per step?")
  @RangeInt(min = 1)
  public static int sanityPillStep = 1;

  @Comment({"Ticks between two steps. 20 ticks = 1 second. [Default: 1200]"})
  @Name("Ticks between sanity steps?")
  @RangeInt(min = 1)
  public static int sanityPillInterval = 1200;

  //MATERIE-WERKZEUGE
  @Comment({"Highest charge a matter tool may reach (the ProjectEX colours after red matter). "
          + "The tools inherit ProjectE's own tools, and as there, every charge widens the area "
          + "by one block to each side. Magenta goes one charge beyond red matter, every further "
          + "colour one more - Fading ends at 15, which lets the hammer take 31x31x16 blocks and "
          + "the axe search a box of 151x301x151 in one go. Set a limit here if the server "
          + "struggles; 0 means no limit. Shearing animals is always held at 128 blocks. "
          + "[Default: 0]"})
  @Name("Matter tools: highest charge?")
  @RangeInt(min = 0)
  public static int matterToolMaxCharge = 0;

  //BIOME MUSIC
  @Comment({"Play music that fits the biome you are in. Client side only: on a server or in LAN "
          + "every player hears the music of their own surroundings, and the server does not need "
          + "anything. Switched off, Minecraft plays its own music as usual. [Default: true]"})
  @Name("Biome music?")
  public static boolean biomeMusicEnabled = true;

  @Comment({"Which music plays where, one rule per line: TYPES=music. TYPES are Forge biome "
          + "dictionary types (SNOWY, SANDY, HOT, COLD, FOREST, PLAINS, OCEAN, BEACH, RIVER, "
          + "JUNGLE, SWAMP, MOUNTAIN, HILLS, SAVANNA, MESA, CONIFEROUS, SPOOKY, MUSHROOM, ...), "
          + "separated by commas; the biome must have all of them, and a type with ! in front "
          + "must be missing. * matches every biome. The first matching line wins, so the "
          + "special ones go first. The music is an entry in sounds.json: snow means "
          + "milifi:music.snow, a full name like minecraft:music.game works too. Add your own "
          + "ogg files to those entries, in milifi or in a resource pack. keep means: stay with "
          + "the music that is playing (handy for rivers). If no line matches, Minecraft plays "
          + "its own music."})
  @Name("Biome music rules")
  public static String[] biomeMusicRules = new String[] {
          "RIVER=keep",
          "MUSHROOM=mushroom",
          "SPOOKY=spooky",
          "SWAMP=swamp",
          "JUNGLE=jungle",
          "BEACH=ocean",
          "OCEAN=ocean",
          "SNOWY=snow",
          "MESA=desert",
          "SANDY,HOT=desert",
          "SAVANNA=savanna",
          "MOUNTAIN=mountain",
          "CONIFEROUS=taiga",
          "FOREST=forest",
          "PLAINS=plains",
          "*=default"
  };

  @Comment({"Dimension ids with biome music. Dimensions that bring their own music - the Nether, "
          + "the End and mod dimensions that set their own - always keep it. [Default: 0]"})
  @Name("Biome music dimensions")
  public static int[] biomeMusicDimensions = new int[] { 0 };

  @Comment({"How long you have to stay in a biome before its music takes over, in seconds. Keeps "
          + "the music from flipping back and forth along a border. [Default: 5]"})
  @Name("Biome music switch delay")
  @RangeInt(min = 0, max = 60)
  public static int biomeMusicSwitchDelay = 5;

  @Comment({"How long the playing piece takes to fade out when the music changes, in seconds. "
          + "[Default: 3]"})
  @Name("Biome music fade out")
  @RangeInt(min = 0, max = 30)
  public static int biomeMusicFadeOut = 3;

  @Comment({"How long a new piece takes to fade in, in seconds. 0 starts it at full volume. "
          + "[Default: 2]"})
  @Name("Biome music fade in")
  @RangeInt(min = 0, max = 30)
  public static int biomeMusicFadeIn = 2;

  @Comment({"Shortest pause between two pieces of the same music, in seconds. Minecraft itself "
          + "waits 10 to 20 minutes. Entering a biome with other music starts it right away. "
          + "[Default: 60]"})
  @Name("Biome music pause min")
  @RangeInt(min = 0)
  public static int biomeMusicPauseMin = 60;

  @Comment({"Longest pause between two pieces of the same music, in seconds. [Default: 180]"})
  @Name("Biome music pause max")
  @RangeInt(min = 0)
  public static int biomeMusicPauseMax = 180;

  //COMMAND BLOCKS
  @Comment({"Stone: 1.5, Diamond Ore: 3, Obsidian: 50, Bedrock: 6000000 [Default: 6000000]"})
  @RangeDouble(min = 0.0D)
  @Name("Hardness of all command blocks")
  public static float hardnessCommandBlocks = 6000000.0F;
  
  @Comment({"Stone: 1.5, Diamond Ore: 3, Obsidian: 50, Bedrock: 6000000 [Default: 6000000]"})
  @RangeDouble(min = 0.0D)
  @Name("Hardness of the bedrock door")
  public static float hardnessBedrockDoor = 6000000.0F;  
  
  //TELEPORTATION
  @Comment({"Pitch offset of the custom ender pearl thrown by one of the ender tools [Default: 0]"})
  @RangeDouble(min = 0)
  @Name("Ender pearl pitch Offset")
  public static float pitchOffset = 0.0F;
  
  @Comment({"Velocity of the custom ender pearl thrown by one of the ender Tools [Default: 1.5]"})
  @RangeDouble(min = 0)
  @Name("Ender pearl velocity")
  public static float velocity = 1.5F;
  
  @Comment({"Inaccuracy of the custom ender pearl thrown by one of the ender tools [Default: 1]"})
  @RangeDouble(min = 0)
  @Name("Ender pearl inaccuracy")
  public static float inaccuracy = 1.0F;
  
  @Comment({"The amount of damage it takes from the tool when it's used [Default: 10]"})
  @RangeInt(min = 0)
  @Name("Tool damage per thrown ender pearl")
  public static int enderDamage = 10;
  
  @Comment({"Cooldown length of all ender tools to launch an ender pearl in seconds [Default: 60]"})
  @RangeInt(min = 2)
  @Name("Cooldown timer length")
  public static int cooldown = 60;

  //ELEMENTE
  @Comment({"Add the chemical elements the modpack is missing. At start-up milifi looks at what "
          + "all other mods have put into the ore dictionary (ingotX, dustX, oreX, blockX, ...) and "
          + "at the registered fluids, and adds only the elements nobody has: ore, ingot, dust and "
          + "block where they make sense, gases and liquids as fluids only. "
          + "config/milifi-elemente.txt lists what was found and what was added. [Default: true]"})
  @Name("Add missing chemical elements?")
  @RequiresMcRestart
  public static boolean elementsEnabled = true;

  @Comment({"Element symbols milifi treats as present although nothing was found, one per line, "
          + "e.g. Ne. [Default: none]"})
  @Name("Elements always present?")
  @RequiresMcRestart
  public static String[] elementsPresent = new String[] { };

  @Comment({"Element symbols milifi adds although another mod seems to have them, one per line. "
          + "Iron, gold and carbon are always there and cannot be added. [Default: none]"})
  @Name("Elements always added?")
  @RequiresMcRestart
  public static String[] elementsMissing = new String[] { };

  @Comment({"How the ores of the added elements get into the world: auto (through CoFH World if "
          + "it is installed, otherwise milifi itself), cofhworld, milifi or off. With CoFH World "
          + "milifi writes config/cofh/world/milifi_elements.json at every start - set "
          + "\"milifi-auto\" in it to false to keep your own changes. [Default: auto]"})
  @Name("Element ore generation?")
  @RequiresMcRestart
  public static String elementOreGeneration = "auto";

  @Comment({"Radioactive elements in the inventory give IndustrialCraft 2's radiation sickness, "
          + "like its uranium does; a full hazmat suit protects. Blocks are nine times as "
          + "radioactive as ingots and dust, ores never radiate. Without IC2 it is wither "
          + "instead. [Default: true]"})
  @Name("Radioactive elements irradiate?")
  public static boolean elementRadiation = true;

  @Comment({"Show the chemical symbol under the name of everything that is an element in the ore "
          + "dictionary, items and blocks of other mods too, and a radiation sign on everything "
          + "that irradiates. [Default: true]"})
  @Name("Show chemical symbols?")
  public static boolean elementSymbolTooltips = true;

}