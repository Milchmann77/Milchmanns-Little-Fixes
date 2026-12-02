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

  //GRASS
  @Comment({"After rain, grass grows on grass blocks that are open to the sky - through random "
          + "ticks, the way dirt turns into grass: first a sprout, which then grows on stage by "
          + "stage up to double tall grass (see the stages below). Only where it actually rained: "
          + "not in biomes without rain (desert, savanna, mesa), not where it snowed, and only "
          + "where the rain reaches the ground. While it rains, the grass waits. [Default: true]"})
  @Name("Grass grows after rain?")
  public static boolean grassAfterRain = true;

  @Comment({"How long after a rain the grass keeps growing, in ticks. 20 ticks = 1 second, "
          + "24000 = one Minecraft day. [Default: 12000]"})
  @Name("Grass growth time after rain in ticks?")
  @RangeInt(min = 0)
  public static int grassAfterRainTicks = 12000;

  @Comment({"A random tick that hits a grass block makes it grow one stage with a chance of 1 in "
          + "this number. Vanilla gives every block a random tick about every 68 seconds, so with "
          + "20 a grass block grows about one stage every 23 minutes while the time after rain "
          + "lasts - roughly a third of the open grass grows one stage per rain. 1 means every "
          + "random tick. [Default: 20]"})
  @Name("Grass growth chance (1 in ...)?")
  @RangeInt(min = 1)
  public static int grassAfterRainChance = 20;

  @Comment({"The stages the grass grows through, from the first sprout to the last, one per "
          + "line as modid:block[:meta]. A stage whose mod is missing is skipped. "
          + "[Default: biomesoplenty:plant_0:0, biomesoplenty:plant_0:1, minecraft:tallgrass:1, "
          + "minecraft:double_plant:2]"})
  @Name("Grass growth stages?")
  public static String[] grassAfterRainStages = new String[] { "biomesoplenty:plant_0:0",
          "biomesoplenty:plant_0:1", "minecraft:tallgrass:1", "minecraft:double_plant:2" };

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

  @Comment({"How milifi writes a date - on the clock, at the lightning rod and wherever else it "
          + "shows one. The Milifi date counts the world time from tick 0, which is 1.1.0001 at "
          + "06:00:00; every tick is 3.6 seconds, so a Minecraft day is 24 hours. Java date "
          + "pattern: d day, dd day with zero, M month, MM month with zero, yyyy year, EEEE "
          + "weekday (English). [Default: d.M.yyyy]"})
  @Name("Date format?")
  public static String clockDateFormat = "d.M.yyyy";

  @Comment({"How milifi writes the time of day, same rules as the date: HH hours, mm minutes, "
          + "ss seconds, S tenths of a second. With B3M making the days longer (TimeMultiplier "
          + "in config/B3M.cfg) the seconds still run smoothly between two steps of the world "
          + "time - at 72 the clock runs in real time. [Default: HH:mm:ss]"})
  @Name("Time format?")
  public static String clockTimeFormat = "HH:mm:ss";
  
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
          + "bottles (purified_water_bottle 500, water_bottle 250, and the ten fruit_juice kinds "
          + "by their thirst points times the value above - apple 8, beetroot 10, cactus 9, carrot 8, "
          + "chorus fruit 12, glistering melon 16, golden apple 20, golden carrot 14, melon 8, "
          + "pumpkin 7, so 400 to 1000 mB by default) "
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
          + "Bladder first, bowel afterwards - never both at once. Staying seated afterwards (AFK "
          + "on the toilet), digestion goes on as usual: whatever arrives in bladder or bowel goes "
          + "straight into the toilet, bit by bit - not everything still on its way at once. The "
          + "flush comes when standing up. [Default: 1]"})
  @Name("Needs relieve per tick?")
  @RangeInt(min = 1)
  public static int needsRelievePerTick = 1;

  @Comment({"Play the peeing sound while someone empties the bladder on a toilet, urinal or sink. "
          + "Checked on both sides: switched off on a server, nobody hears it; switched off on "
          + "a client, only that player does not. Switched in the in-game config menu, it takes "
          + "effect right away, even halfway through. [Default: true]"})
  @Name("Needs peeing sound?")
  public static boolean needsPeeingSound = true;

  @Comment({"Same for the pooping sound on the toilet. [Default: true]"})
  @Name("Needs pooping sound?")
  public static boolean needsPoopingSound = true;

  @Comment({"When someone wets or soils themselves, everybody on the server reads about it in "
          + "the chat - a different, not exactly kind line each time (yellow for peeing, brown for "
          + "pooping). Off: only the player concerned gets the usual message. [Default: true]"})
  @Name("Needs: tell everyone about accidents?")
  public static boolean needsShameMessages = true;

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

  @Comment({"Effects whose duration never adds up - they are only refreshed, as in vanilla. "
          + "IndustrialCraft 2 re-applies its radiation every tick while you carry uranium; "
          + "added up, a few seconds of carrying would last for hours. One registry name per "
          + "line. [Default: ic2:radiation]"})
  @Name("Effects that never add up?")
  public static String[] potionStackingExcluded = new String[] { "ic2:radiation" };

  @Comment({"An effect that arrives again within this many ticks of the last time counts as "
          + "refreshed by something that applies it continuously - items in the inventory, "
          + "armour, rings - and does not add up. Drinking a potion takes 32 ticks, so potions "
          + "drunk one after another still add up as long as this stays below 32. Lingering "
          + "clouds work every 20 ticks and are recognised as clouds, so they keep adding up. "
          + "0 switches the check off. [Default: 30]"})
  @Name("Refresh window in ticks?")
  @RangeInt(min = 0)
  public static int potionStackingRefreshTicks = 30;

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
          + "struggles; 0 means no limit. How far shearing animals reaches is set below. "
          + "[Default: 0]"})
  @Name("Matter tools: highest charge?")
  @RangeInt(min = 0)
  public static int matterToolMaxCharge = 0;

  @Comment({"How far the matter shears and katars reach when they shear all animals around you, "
          + "in blocks. As in ProjectE the reach doubles with every charge - 32 blocks for red "
          + "matter, 64 for magenta, and Fading at full charge would reach 131072. 0 switches the "
          + "cap off: then only the loaded chunks set the limit. Beyond a few thousand chunks the "
          + "animals are looked up in the list of loaded entities instead of chunk by chunk, so "
          + "even a huge reach does not stall the server. Animals in unloaded chunks do not exist "
          + "for the server and cannot be sheared. [Default: 0]"})
  @Name("Matter shears: reach cap in blocks?")
  @RangeInt(min = 0)
  public static int matterShearsRange = 0;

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

  @Comment({"Your own music pieces, downloaded instead of shipped in milifi's jar - one line per "
          + "piece: MUSIC=NAME=LINK. MUSIC is a music of the rules above (forest means "
          + "milifi:music.forest; a new name works too, give it a rule), NAME the file name without "
          + "ending (a-z, 0-9, - _ .), LINK where the file is - a Dropbox share link works as it is. "
          + "Ogg Vorbis, MP3 (MPEG-1 with 32, 44.1 or 48 kHz, also MP2) and WAV (PCM with 8 or 16 bit) "
          + "play; milifi tells them apart by their content and refuses anything else. "
          + "milifi downloads each piece once, in the background, and keeps it in milifi/music/ in "
          + "the game folder; what is there is not downloaded again, so upload a changed piece under "
          + "a new name or delete the old file. Without a LINK milifi uses a file you put there "
          + "yourself (NAME.ogg, NAME.mp3 or NAME.wav). As soon as a music has pieces of its own "
          + "they replace Minecraft's pieces there; until a piece is there it plays as before. "
          + "Example: forest=forest1=https://www.dropbox.com/scl/fi/.../forest1.ogg?rlkey=...&dl=0 "
          + "[Default: none]"})
  @Name("Biome music downloads")
  @RequiresMcRestart
  public static String[] biomeMusicDownloads = new String[] { };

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

  //LIGHTNING ROD
  @Comment({"Blocks that conduct a lightning strike down to the ground. A lightning rod only "
          + "works if a chain of these blocks leads from the block below it down to Y=1 - around "
          + "corners and detours as well. Leave empty to let every solid block conduct: then a rod "
          + "on solid ground is always grounded, one on a floating platform is not. Entries: "
          + "modid:block, modid:block:meta or ore:name, e.g. ore:blockIron. [Default: empty]"})
  @Name("Lightning rod grounding blocks?")
  public static String[] lightningRodConductors = new String[] { };

  @Comment({"How many blocks the search for the grounding may look at before it gives up. On "
          + "solid ground the way down is found after a few dozen; detours around caves take "
          + "more. The result is kept for ten seconds. [Default: 32768]"})
  @Name("Lightning rod grounding search limit?")
  @RangeInt(min = 64)
  public static int lightningRodGroundSearch = 32768;

  @Comment({"The fire a strike sets around the lightning rod (on top and at up to four spots "
          + "around it, like any lightning). Random Things' blazing fire spreads faster; if the "
          + "block does not exist, normal fire is used. Only with the game rule doFireTick. "
          + "[Default: randomthings:blazingfire]"})
  @Name("Lightning rod fire?")
  public static String lightningRodFire = "randomthings:blazingfire";

  //WATER WAND
  @Comment({"How far the water wand reaches from the water you click, in blocks in every "
          + "direction. All flowing water connected to that spot within this distance becomes "
          + "source blocks, one bucket from the wand each. [Default: 64]"})
  @Name("Water wand radius?")
  @RangeInt(min = 1, max = 64)
  public static int waterWandRadius = 64;

  @Comment({"How many source blocks the water wand makes with one click at most. [Default: 1000]"})
  @Name("Water wand sources per click?")
  @RangeInt(min = 1)
  public static int waterWandMaxSources = 1000;

  //GEIGER COUNTER
  @Comment({"How far the Geiger counter searches for radioactive ore, in blocks around the player. "
          + "It only searches while you hold it, a few chunk sections per tick; one round over the "
          + "whole range takes about a second at 32, several seconds at 64. Then the needle points "
          + "to the nearest ore it found. [Default: 32]"})
  @Name("Geiger counter range?")
  @RangeInt(min = 4, max = 64)
  public static int geigerRange = 32;

  @Comment({"How loud the Geiger counter clicks, from 0 (silent) to 1. Minecraft's volume slider "
          + "for players applies on top. [Default: 1.0]"})
  @Name("Geiger counter volume?")
  @RangeDouble(min = 0.0D, max = 1.0D)
  public static double geigerVolume = 1.0D;

  @Comment({"Ore dictionary names that count as radioactive ore as well. The ores of all radioactive "
          + "elements (uranium, thorium, plutonium ...) are found anyway, from every mod. Each name "
          + "here also covers its nether and end variant (oreNether..., oreEnd...). Yellorite from "
          + "Extreme Reactors is no real element, so it is listed here. "
          + "[Default: oreYellorite, oreYellorium]"})
  @Name("Geiger counter extra ores?")
  public static String[] geigerExtraOres = new String[] { "oreYellorite", "oreYellorium" };

  @Comment({"Whether the Geiger counter also finds radioactive items, blocks and entities: items "
          + "lying on the ground, radioactive blocks, blocks with radioactive things inside (chests, "
          + "machines, reactors, tanks with radon ...) and entities carrying them (other players, mobs "
          + "holding or wearing them, minecarts, donkeys with chests, item frames ...). While you hold "
          + "it they shoot green sparks like redstone ore, as far as their radiation reaches; the "
          + "sparks fly through everything except shielding blocks, which they bounce off. Now and "
          + "then their element symbol (U, Th ...) floats to you, from the nearest eight sources "
          + "together with the ores. It clicks for them as for ore - the nearest of all sets the "
          + "sound, but not through shielding blocks; the needle stays with the ore. What lies inside "
          + "blocks and what entities carry only the server knows; it looks for every player holding "
          + "a Geiger counter, twice a second. [Default: true]"})
  @Name("Geiger counter finds radioactive items?")
  public static boolean geigerItems = true;

  //COMMAND BLOCKS
  @Comment({"Stone: 1.5, Diamond Ore: 3, Obsidian: 50, Bedrock: 6000000 [Default: 6000000]"})
  @RangeDouble(min = 0.0D)
  @Name("Hardness of all command blocks")
  public static float hardnessCommandBlocks = 6000000.0F;

  @Comment({"Items that count as a Crescent Hammer for command blocks, structure blocks and "
          + "command computers. Only operators holding one of these can take such a block down - "
          + "sneak + right-click, or break it in creative mode. The block comes off with all its "
          + "data (command, mode, name); a command computer keeps its computer id, which is where "
          + "its programs live. Everybody else cannot break or turn them. One registry name per "
          + "line. [Default: thermalfoundation:wrench]"})
  @Name("Command block wrenches?")
  public static String[] commandBlockWrenches = new String[] { "thermalfoundation:wrench" };
  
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

  @Comment({"Dimensions in which ores only come from milifi's ore list config/milifi-erze.csv (milifi "
          + "writes them to config/cofh/world/milifi_erze.json): there no other ore is generated - "
          + "not by Minecraft, not by other CoFH World files, not by the world generators of other "
          + "mods (with TSITL also in Cubic Chunks worlds). The vanilla ores are taken from "
          + "config/cofh/world/00_minecraft.json, every other ore needs an amount in the fourth "
          + "column of the list (elements of the overworld follow the earth's crust). Which "
          + "dimension a line belongs to is told by its host block: stone, sand ... overworld (and "
          + "the overworld-like dimensions below), netherrack nether, end stone end. Needs CoFH World; "
          + "empty list = off. [Default: 0, -1, 1]"})
  @Name("Ores only from milifi's ore list in dimensions?")
  @RequiresMcRestart
  public static int[] oreTakeoverDimensions = new int[] { 0, -1, 1 };

  @Comment({"Overworld-like dimensions: they get the overworld's ores from milifi's ore list, the same "
          + "entries with the same amounts (the lines with stone, sand ... as host block, the vanilla ores "
          + "from config/cofh/world/00_minecraft.json and milifi's element ores), and the ore takeover "
          + "whenever the overworld is in the list above. The defaults are the dimension ids of this pack: "
          + "7 Twilight Forest, -6 Mining World and -12 Sphere World (Aroma1997's Dimensional World), "
          + "111 Lost Cities, -11325 Deep Dark (Extra Utilities 2). In the Mining World the amounts are "
          + "multiplied by its oreGenMultiplier (config/aroma1997/aroma1997sdimension.cfg), it stays the "
          + "richer one. Overworld, nether and end are left out here. [Default: 7, -6, -12, 111, -11325]"})
  @Name("Overworld-like dimensions for ores?")
  @RequiresMcRestart
  public static int[] oreOverworldLikeDimensions = new int[] { 7, -6, -12, 111, -11325 };

  @Comment({"Radioactive elements in the inventory give IndustrialCraft 2's radiation sickness, "
          + "like its uranium does; a full hazmat suit protects. Blocks are nine times as "
          + "radioactive as ingots and dust, ores never radiate. Without IC2 it is wither "
          + "instead. [Default: true]"})
  @Name("Radioactive elements irradiate?")
  public static boolean elementRadiation = true;

  @Comment({"Radioactive things nearby make you sick: items lying on the ground, radioactive blocks "
          + "(never ores), blocks with radioactive items or fluids inside - chests, machines, "
          + "reactors, tanks with radon - and other players, mobs and minecarts carrying something "
          + "radioactive (not lead or tungsten chests). Within their range you get nausea and radiation sickness, "
          + "first for one second, a second later for two and so on: after 15 seconds nearby it "
          + "lasts 15 seconds. Away from them it goes down by one second each second. A shielding "
          + "block on the straight line between you and the source stops it (see below), and so "
          + "does a full hazmat suit. Without IC2 it is wither instead of radiation sickness. "
          + "[Default: true]"})
  @Name("Radioactive things nearby irradiate?")
  public static boolean radiationNearby = true;

  @Comment({"How far radioactive things reach, in blocks, by their strength - four numbers: weak "
          + "(thorium, uranium), medium, strong and extreme (half-life under a year, e.g. radon). "
          + "IC2's things count by their own radiation time: uranium 238 and fuel rods weak, "
          + "uranium medium, plutonium strong, MOX extreme. Blocks reach as far as ingots but hurt "
          + "nine times as much. At most 32. [Default: 3, 5, 8, 12]"})
  @Name("Radiation range by strength?")
  public static int[] radiationRanges = new int[] { 3, 5, 8, 12 };

  @Comment({"Blocks that shield radiation: behind them nobody gets sick, the Geiger counter stays "
          + "silent, and its green sparks bounce off them. Entries: modid:block, modid:block:meta "
          + "or ore:name - ore:blockLead is every lead block of every mod, ore:blockTungsten and "
          + "ore:blockWolfram every tungsten block, ic2:resource:11 IC2's reinforced stone. "
          + "[Default: ore:blockLead, ore:blockTungsten, ore:blockWolfram, ic2:resource:11]"})
  @Name("Radiation shielding blocks?")
  public static String[] radiationShielding = new String[] {
          "ore:blockLead", "ore:blockTungsten", "ore:blockWolfram", "ic2:resource:11" };

  @Comment({"Show the chemical symbol and the atomic number, e.g. \"U (92)\", under the name of "
          + "everything that is an element in the ore dictionary, items and blocks of other mods "
          + "too, and a radiation sign on everything that irradiates. [Default: true]"})
  @Name("Show chemical symbols?")
  public static boolean elementSymbolTooltips = true;

  @Comment({"Radiation hurts mobs as well, not only players: radioactive things nearby and "
          + "radioactive items they hold or wear, the same way as for players. No mob is immune - "
          + "the Wither, which ignores all potion effects, and the Ender Dragon, which only takes "
          + "damage from players and explosions, get the damage directly. A mob in a full hazmat "
          + "suit is protected. [Default: true]"})
  @Name("Radiation hurts mobs?")
  public static boolean radiationMobs = true;

  @Comment({"Elements that are poisonous in real life (arsenic, cadmium, mercury, thallium, lead, "
          + "beryllium ...) poison you while you carry them, unless you wear a full hazmat suit. "
          + "Like radiation nearby: one second of poison more for every second you carry them; "
          + "without them it goes down by one second each second. The most poisonous ones give "
          + "poison II. Ores never poison. [Default: true]"})
  @Name("Poisonous elements poison?")
  public static boolean toxicElements = true;

  @Comment({"IndustrialCraft 2's ores (copper, tin, lead, uranium) only replace natural stone "
          + "(minecraft:stone: stone, granite, diorite, andesite). Without this they also end up "
          + "in the rock of Galacticraft's planets and moons, whose blocks accept any ore. Only "
          + "for newly generated chunks. [Default: true]"})
  @Name("IC2 ores only in stone?")
  public static boolean ic2OresOnlyInStone = true;

  @Comment({"While you hold or wear the Geiger counter, radioactive ores in its range send green "
          + "sparks towards you, and now and then their element symbol (U, Th ...) floats to you. "
          + "[Default: true]"})
  @Name("Geiger counter: ores send sparks?")
  public static boolean geigerOreSparks = true;

  @Comment({"Galacticraft's gas liquefier: how many RF one bucket (1000 mB) of the most common gas of a "
          + "planet costs. Every other gas costs as much more as it is rarer: on Earth nitrogen 90,000 RF, "
          + "oxygen 335,573 RF, argon 7.5 million RF. Gas that comes in through a pipe is already separated "
          + "and always costs this much. The liquefier takes as much energy as it can turn into liquid, "
          + "so more power means faster, never cheaper. [Default: 90000]"})
  @Name("Gas liquefier: RF per bucket of the most common gas?")
  @RangeDouble(min = 1.0D)
  public static double liquefierRfPerBucket = 90000.0D;

  @Comment({"Every axe and every pair of shears of every mod goes into the ore dictionary - axes as "
          + "toolAxe, shears as toolShears. An axe is anything that extends the vanilla axe or calls "
          + "itself an axe tool (chainsaws, paxels, Tinkers' hatchet and lumber axe ...), shears "
          + "likewise. With TreeCapitator all of them fell whole trees or shear the leaves, and they "
          + "are written into config/treecapitator.cfg, each into the section of its mod (axeIDList, "
          + "shearsIDList). Sections TreeCapitator did not load are left alone; their tools go into "
          + "the milifi section. Items in TreeCapitator's itemIDBlacklist stay out. [Default: true]"})
  @Name("Axes and shears: ore dictionary and TreeCapitator?")
  @RequiresMcRestart
  public static boolean axesAndShears = true;

  @Comment({"Tough Expansion's Thirst Quencher only takes purified water (ToughAsNails' purified_water) - "
          + "from tanks, pipes, a right click on a tank or a block of purified water - and gives purified "
          + "water back. A right click on plain water no longer fills it. Off: plain water as well, like "
          + "Tough Expansion itself. Either way emptying it into a tank no longer copies the water (the "
          + "quencher kept what it gave away). [Default: true]"})
  @Name("Thirst Quencher: only purified water?")
  public static boolean thirstQuencherPurifiedOnly = true;

  @Comment({"Items with numbers above 32767 (possible with RoughlyEnoughIDs) only cross the network "
          + "safely if both sides run milifi with its PacketBuffer patch - otherwise the guest is "
          + "kicked the first time such an item is dropped or shown. Every game tests whether the patch "
          + "really works (log line \"Item-IDs: Selbsttest\"). A client that passed tells the server so "
          + "while connecting and gets the real items from the start. PLACEHOLDER: a guest whose milifi "
          + "does not tell (older jar, failed self-test) gets a barrier named like the item instead and "
          + "stays in the game; he and the host are told why. If his client answers later that it can "
          + "read them after all - however late -, inventory and surroundings are sent again with the "
          + "real items. KICK: disconnect such a guest with a clear message once his client has answered "
          + "that it cannot read them. The host of a LAN game is never affected. [Default: PLACEHOLDER]"})
  @Name("Item IDs over 32767: guests whose milifi cannot read them")
  public static net.milchmann77.milifi.util.ItemIdCheck.GuestMode itemIdGuests =
          net.milchmann77.milifi.util.ItemIdCheck.GuestMode.PLACEHOLDER;

  @Comment({"IndustrialCraft 2's cables lose no energy at all, like the cables of every other mod: no "
          + "loss per block in any cable (copper, gold, glass fibre, iron, tin, detector, splitter), and "
          + "none inside machines and storage either. The tooltip then shows a loss of 0. Off: IC2's own "
          + "losses. [Default: true]"})
  @Name("IC2 cables without loss?")
  @RequiresMcRestart
  public static boolean ic2CablesLossless = true;

  @Comment({"Anvils cost experience points instead of levels: as many points as it takes to climb "
          + "from level 0 to the shown cost - the same on every level. 30 levels cost 1,395 points "
          + "(27,900 mB of liquid experience at 20 mB per point), whether you are on level 30 or 300. "
          + "The anvil window shows the cost in points. This applies to every anvil that uses the "
          + "vanilla anvil window (Apotheosis, Anvil Patch and others keep computing the cost; only "
          + "paying changes), to Mekanism's robit, to Ender IO's dark steel anvil and Enchanter and to "
          + "JEI's anvil recipes. Off: vanilla levels. [Default: true]"})
  @Name("Anvil: cost in experience points instead of levels?")
  public static boolean anvilXpPoints = true;

  @Comment({"Thermal Expansion's Arcane Ensorcellator combines two identical enchanted books into the "
          + "next level (Efficiency I + Efficiency I = Efficiency II), exactly as the anvil would - same "
          + "result, same highest level (Apotheosis, Anvil Patch ...), only never \"Too Expensive!\". It "
          + "costs the liquid experience the anvil's cost is worth in points: 20 mB per point, as many "
          + "points as it takes to climb from level 0 to the anvil's cost. [Default: true]"})
  @Name("Arcane Ensorcellator: combine two enchanted books?")
  public static boolean ensorcellatorBooks = true;

  @Comment({"Cyclic's enchantment Reach (chestplate, elytra) by level: every level lets you reach this many "
          + "blocks further - blocks and creatures alike (creatures can normally only be targeted up to 3 "
          + "blocks, and the server accepts hits up to 6). Cyclic itself sets 16 blocks for any level. 0 = "
          + "leave Cyclic as it is. Chests and machines still only open up to 8 blocks away. [Default: 1.0]"})
  @Name("Cyclic Reach: blocks per level")
  @RangeDouble(min = 0.0D, max = 16.0D)
  @RequiresMcRestart
  public static double cyclicReachPerLevel = 1.0D;

  @Comment({"The Arcane Ensorcellator drinks its liquid experience while it works, at a steady rate, "
          + "instead of all at once at the end. It starts as soon as there is any in the tank and waits "
          + "whenever the tank runs dry - so recipes may need far more than the 10,000 mB the tank holds, "
          + "as long as more flows in. What it already drank stays in the machine when a run breaks off "
          + "and goes towards the next one. Off: Thermal Expansion's own way. [Default: true]"})
  @Name("Arcane Ensorcellator: use up experience while working?")
  public static boolean ensorcellatorXpWhileWorking = true;

  @Comment({"How many euros one unit of ForgeEssentials money is worth at the ATM - for exchanging it "
          + "into EMC (1 EMC = 1 euro) or cryptocurrencies, and for paying it out as coins. The "
          + "ForgeEssentials account only exists on a dedicated server. [Default: 1.0]"})
  @Name("ATM: euros per ForgeEssentials unit?")
  @RangeDouble(min = 0.000001D)
  public static double atmEuroPerFeUnit = 1.0D;

  @Comment({"The ATM only trades a cryptocurrency at a price that is at most this many minutes old "
          + "(Binance, Bitpanda). Older: no trade, the ATM asks to try again in a moment. [Default: 10]"})
  @Name("ATM: oldest crypto price for trading, in minutes?")
  @RangeInt(min = 1, max = 1440)
  public static int atmQuoteMaxAgeMinutes = 10;

  //MAPS
  @Comment({"Maps hanging in an item frame update themselves when something changes in their area - "
          + "as if someone were holding them there. Only blocks at the surface count, just like on a "
          + "map in the hand; the change reaches everyone who sees the map (in a frame, in the hand, "
          + "in the inventory). Nether maps stay as they are (Minecraft only draws noise there). "
          + "Chunks are never loaded for it. [Default: true]"})
  @Name("Framed maps update themselves?")
  public static boolean framedMapsUpdate = true;

  @Comment({"Framed maps also update while the frame itself is not loaded - e.g. when you build far "
          + "away from your map wall and nobody is near it. milifi remembers which maps hang in a "
          + "frame (data/milifi_framed_maps.dat in the world). Off: only maps in frames that are "
          + "loaded right now. [Default: true]"})
  @Name("Framed maps: also while the frame is not loaded?")
  public static boolean framedMapsWhileUnloaded = true;

  @Comment({"Framed maps also fill in parts nobody has explored yet when something changes there. "
          + "Off: unexplored parts stay blank, only what is already on the map gets updated. "
          + "[Default: false]"})
  @Name("Framed maps: also fill in unexplored parts?")
  public static boolean framedMapsRevealNew = false;

  @Comment({"Filled maps can be worn as a bauble, in any bauble slot. A worn map keeps exploring as "
          + "if it were held and is shown small on the screen (see below). Needs Baubles. "
          + "[Default: true]"})
  @Name("Maps can be worn as a bauble?")
  public static boolean wornMapBauble = true;

  @Comment({"Show a worn map on the screen. With several worn maps the first one is shown. "
          + "[Default: true]"})
  @Name("Worn map: show on screen?")
  public static boolean wornMapHud = true;

  @Comment({"Corner of the screen for the worn map: top_left, top_right, bottom_left or bottom_right. "
          + "[Default: bottom_left]"})
  @Name("Worn map: screen corner?")
  public static String wornMapHudCorner = "bottom_left";

  @Comment({"Distance of the worn map from the left or right edge of the screen (the side of the "
          + "corner above), in GUI pixels. [Default: 4]"})
  @Name("Worn map: distance from the side edge?")
  @RangeInt(min = 0)
  public static int wornMapHudX = 4;

  @Comment({"Distance of the worn map from the top or bottom edge of the screen (the side of the "
          + "corner above), in GUI pixels. 32 puts it just above the Squeedometer and its jump info "
          + "in the bottom left corner. [Default: 32]"})
  @Name("Worn map: distance from the top or bottom edge?")
  @RangeInt(min = 0)
  public static int wornMapHudY = 32;

  @Comment({"Size of the worn map on the screen including its paper border, in GUI pixels. "
          + "[Default: 64]"})
  @Name("Worn map: size on screen?")
  @RangeInt(min = 16, max = 512)
  public static int wornMapHudSize = 64;

  @Comment({"How far JourneyMap's web map can zoom out. JourneyMap itself stops at -2 (4 blocks per "
          + "pixel); every step further shows four times the area: -3 = 8 blocks per pixel, -4 = 16. "
          + "Each step also needs four times as many tiles, so zooming out gets slower. milifi "
          + "copies the web map's files to .minecraft/milifi/journeymap-web with this limit and "
          + "lets JourneyMap use them. -2 = leave JourneyMap as it is. Reload the web map page "
          + "with Ctrl+F5 after a change. [Default: -8]"})
  @Name("JourneyMap web map: furthest zoom out?")
  @RangeInt(min = -8, max = -2)
  @RequiresMcRestart
  public static int journeyMapWebMinZoom = -8;

  //LOADING SCREEN
  @Comment({"Show an extra bar in Forge's loading screen that grows with the time the game has been "
          + "starting, measured against the average of all earlier starts - milifi measures every start "
          + "from the launch of Java to the main menu and adds a line to config/milifi-ladezeiten.txt "
          + "(delete lines there to forget starts). The first start only shows the running time. "
          + "Purely cosmetic. The loading screen comes before the config is loaded, so it reads this "
          + "setting straight from this file; starts are measured either way. [Default: true]"})
  @Name("Loading screen: show load time bar?")
  public static boolean splashLoadTimeBar = true;

  //FALLS
  @Comment({"Minecraft counts a fall from every movement a player's game reports, but clears it on ladders "
          + "and in water only once per server tick. When the server hangs for a moment, the movements pile up "
          + "and are all counted at once - a quick climb down a ladder (Quark: look down) or a dive then ends in "
          + "a deadly fall at the bottom. On: the fall starts over at every movement made on a ladder (also "
          + "vines, scaffolding ...) or in water, just as it would without the lag. Jumping off a ladder still "
          + "hurts as usual. [Default: true]"})
  @Name("Falls: no fall damage from ladders and water after lag?")
  public static boolean fallResetPerMovement = true;

  //QUARRYPLUS
  @Comment({"QuarryPlus' Chunk Destroyer deletes some blocks instead of mining them: by default stone (with "
          + "granite, diorite and andesite), cobblestone, dirt, grass, netherrack, sandstone and red sandstone "
          + "(the list is config/quarryplus/quarryplus_noDigBlocks.json). On: it mines them like every other "
          + "block and keeps what they drop, as a pickaxe would (with Silk Touch the block itself) - that is a "
          + "lot of items, so give it enough storage. Off: QuarryPlus' list applies. Works right away, no "
          + "restart. [Default: true]"})
  @Name("QuarryPlus: Chunk Destroyer also mines stone, dirt, netherrack ...?")
  public static boolean chunkDestroyerMinesAll = true;

  //IC2 ELECTROLYZER
  @Comment({"IndustrialCraft 2's electrolyzer works without the tanks it otherwise needs above and below "
          + "(IC2's block \"Tank\", which cannot be crafted): as soon as it has EU and water it splits the "
          + "water and keeps hydrogen and oxygen in buffers of its own, 8,000 mB per gas. Water goes in and "
          + "the gases come out on every side - pull them out with pipes, or put a fluid ejector upgrade in "
          + "(it pushes them out by itself). In its window the tooltip of each output shows how full its "
          + "buffer is; while one is full the electrolyzer waits. A tank of IC2 where IC2 wants it (hydrogen "
          + "below, oxygen above - now also bronze, iron, steel and iridium tanks) is still filled first. "
          + "Applies to electrolyzers loaded or placed while this is on. Off: IC2's own way; gases left in "
          + "a buffer are lost at the next world load. [Default: true]"})
  @Name("IC2 electrolyzer: works without tanks?")
  public static boolean ic2ElectrolyzerBuffers = true;

  //WALLET
  @Comment({"Above the experience bar: how much money you just threw away (red, e.g. \"-12,50 EUR\" - with Q or "
          + "the wallet's \"Drop\" button) and picked up (green, also coins that go straight into the wallet). "
          + "Amounts that follow each other quickly are added up; after three seconds the number fades out. "
          + "Only for coins. Client side. [Default: true]"})
  @Name("Wallet: show money dropped and picked up?")
  public static boolean walletMoneyHud = true;

  //DESH
  @Comment({"Unrefined Desh (Galacticraft) from EnderIO's alloy smelter: dilithium (gemDilithium) + einsteinium "
          + "(ingot or dust) + 1000 mB hydrogen -> 1 unrefined Desh. The hydrogen comes in any container - cell, "
          + "bucket, tank, Mekanism gas tank; exactly 1000 mB are taken and the container stays in its slot "
          + "with the rest (from a stack of cells the empty one is ejected). Needs EnderIO and Galacticraft "
          + "Planets. Restart needed. [Default: true]"})
  @Name("Desh: alloy smelter recipe from dilithium?")
  public static boolean deshAlloyRecipe = true;

  //CRAFTING
  @Comment({"When several crafting recipes fit the same items (e.g. a single cactus), a small button below the "
          + "result switches between them: click for the next, shift-click for the previous. The choice stays for "
          + "further items and shift-click, and milifi remembers it for each player permanently - the same items "
          + "give the chosen recipe again until the player switches on. Works in the crafting table (also "
          + "FastWorkbench's), the 2x2 grid of the inventory and other mods' crafting tables that use Minecraft's "
          + "result slot. [Default: true]"})
  @Name("Crafting: choose between recipes for the same items?")
  public static boolean craftingRecipeChoice = true;

  //END
  @Comment({"The End as in Minecraft 1.14 to 26.2: from 370,728 blocks out the outer islands stop, and further out "
          + "islands and void take turns in rings, each narrower than the one before (MC-159283). If the End is a Cubic "
          + "Chunks world, it becomes a planet with rings instead: a sphere of end stone in place of the main island, and "
          + "where the islands come back, a torus of end stone with a perfectly round cross section, as wide as the ring "
          + "(the first one, from 524,288 blocks out, is almost 118,000 blocks thick). Cubic Chunks leaves the End out by "
          + "default: remove 1 from excludedDimensions in cubicchunks.cfg before the End is created. Only for chunks "
          + "generated while this is on. Restart needed. [Default: true]"})
  @Name("End: rings far out (with Cubic Chunks: planet and rings)?")
  @RequiresMcRestart
  public static boolean endRings = true;

  @Comment({"Radius of the planet in the middle of the End, in blocks, if the End is a Cubic Chunks world. Its centre is "
          + "exactly at 0/0/0, so its top is at Y=radius, and the dragon fight takes place up there: the obsidian pillars, "
          + "the exit portal, the gateways and the platform you arrive on, which lies on the surface. Only for new worlds. "
          + "[Default: 300]"})
  @Name("End: planet radius?")
  @RangeInt(min = 128, max = 900)
  public static int endPlanetRadius = 300;

}