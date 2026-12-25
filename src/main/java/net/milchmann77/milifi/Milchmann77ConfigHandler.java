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

  @Comment({"Snow falls: a snow layer or snow block drops like sand when the block below it is "
          + "removed, and a snow block put into the air falls right away. Falling layers add up "
          + "when they land on a layer - 5 and 6 make a full block with 3 on top. Where snow cannot "
          + "lie - on a torch, a sapling, a flower, a fence, a slab, in water - it breaks into "
          + "snowballs as if mined: a layer of n gives n + 1, a snow block as many as set below; in "
          + "lava it evaporates. A layer that loses its hold without room to fall breaks right "
          + "there. Snow that already floats only falls once something below it changes. "
          + "[Default: true]"})
  @Name("Snow falls?")
  public static boolean snowGravity = true;

  @Comment({"How many snowballs a snow block gives when mined, melted, blown up or broken by "
          + "falling (vanilla: 4). Mods that press snowballs into snow blocks then need at least as "
          + "many: the IC2 compressor, the Storage Drawers compacting drawer, the Cyclic packager "
          + "and the Blood Magic sigil of compression; in ProjectE a snow block is worth at least "
          + "that many snowballs. Otherwise snowballs could be multiplied out of nothing. "
          + "[Default: 16]"})
  @Name("Snowballs per snow block")
  @RangeInt(min = 1, max = 16)
  @RequiresMcRestart
  public static int snowBlockSnowballs = 16;

  @Comment({"Keep the vanilla crafting recipe of 4 snowballs into a snow block. Off, because with "
          + "more than 4 snowballs per snow block it would multiply snowballs. [Default: false]"})
  @Name("Craft snow blocks from 4 snowballs?")
  @RequiresMcRestart
  public static boolean snowBlockRecipe = false;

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
  @Comment({"Picture frames from LittleFrames (and those from LittleTiles) also show SVG files, and pictures that are "
          + "part of the address itself: Base64 (data:image/png;base64,... or just the Base64 of a PNG, JPEG, GIF or "
          + "SVG) and SVGs as text. Paste one into the address field of a frame and it replaces the old address - up "
          + "to 60,000 characters, about 43 KB; an SVG is packed if it needs to be. Up close, SVGs are true vectors "
          + "(see textures: true vectors), otherwise a texture whose longer side is as wide as 16 blocks in the "
          + "resolution of SVG textures, at most 2048 pixels. Files on your computer: "
          + "minecraft://folder/picture.svg is in the game folder. If LittleFrames only allows certain sites, "
          + "pictures in the address are not allowed either. Takes effect when a frame loads its picture (its "
          + "reload button, with Shift for all frames). [Default: true]"})
  @Name("Picture frames: SVG and Base64?")
  public static boolean frameSvg = true;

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

  @Comment({"Mystcraft ages get milifi's ore list like the overworld: every age, also the ones written later, "
          + "gets the entries of the overworld, the nether and the end with the same amounts - each only places ores "
          + "in its own rock: stone, sand ... the overworld ores, netherrack the nether ores (Netherending Ores too), "
          + "end stone the end ores - and the ore takeover (ores only from that list, in cubic worlds together with "
          + "TSITL), whenever the overworld is in the list of the ore takeover. With Mystcraft's symbol Dense Ores "
          + "the amounts are doubled. Cubes and chunks that already exist stay as they are. Off: the ores of all "
          + "mods, as before. [Default: true]"})
  @Name("Mystcraft ages like the overworld for ores?")
  @RequiresMcRestart
  public static boolean oreMystcraftAgesLikeOverworld = true;

  @Comment({"RFTools dimensions get milifi's ore list like the overworld, just like the Mystcraft ages: the entries "
          + "of the overworld, the nether and the end with the same amounts, each only in its own rock, and the ore "
          + "takeover (ores only from that list - also instead of RFTools' dimensional shards, OresAPlenty and the "
          + "ore blocks of the feature Oregen), whenever the overworld is in the list of the ore takeover. With the "
          + "feature dimlet OresAPlenty the amounts are doubled. Terrain made of an ore block (material dimlet) "
          + "stays. Cubes and chunks that already exist stay as they are. Off: the ores of all mods, as before. "
          + "[Default: true]"})
  @Name("RFTools dimensions like the overworld for ores?")
  @RequiresMcRestart
  public static boolean oreRftoolsLikeOverworld = true;

  @Comment({"Poor ores (Railcraft, orePoor...) compared with a normal ore of the same metal: 0.25 = a quarter as "
          + "many blocks, in ordinary veins (no giant veins); 0 = none; 1 = as many. The metal they don't carry goes "
          + "to the normal ores - in total there is as much of each metal as before. An ore that only exists as a "
          + "poor ore keeps all of it. [Range: 0 - 1, Default: 0.5]"})
  @Name("Ores: poor ores compared with normal ones?")
  @RangeDouble(min = 0, max = 1)
  @RequiresMcRestart
  public static double orePoorShare = 0.5;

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

  @Comment({"Minerals split into their elements in the Centrifugal Separator of Thermal Expansion: one crystal "
          + "or dust is one formula unit, every atom of a solid element gives one dust (or the item or gem the "
          + "pack has for it: silicon as itemSilicon), every atom of a gas 1000 mB. Anglesite PbSO4 gives 1 lead "
          + "dust, 1 sulfur dust and 4000 mB oxygen. For that the separator gets two more output slots and a "
          + "second tank, both tanks hold 32000 mB; oxygen goes into the first tank, other gases into the second. "
          + "Elements the pack only has as ingots (magnesium) get milifi's dust. Recipes other mods already have "
          + "stay. Restart needed. [Default: true]"})
  @Name("Centrifuge: split minerals into elements?")
  @RequiresMcRestart
  public static boolean centrifugeMinerals = true;

  @Comment({"Galacticraft's compressors make minerals from their elements - the reverse of the centrifuge: put one "
          + "formula unit into the grid, solid elements as dust, ingot, item or gem (one per atom), gases and liquids "
          + "in any container - bucket, cell, tank, Mekanism gas tank - 1000 mB per atom. Only the contents are used "
          + "up, the container stays. Stacks count: a slot may hold more, the compressor takes what one run needs. "
          + "Nothing else may lie in the grid except empty containers and one piece of the mineral as a template: it "
          + "stays and decides which form comes out (without one the first, e.g. nether quartz; ruby before "
          + "sapphire). One normal run of the compressor; Galacticraft's own recipes come first. JEI shows the "
          + "recipes after a restart. [Default: true]"})
  @Name("Compressor: make minerals from their elements?")
  public static boolean compressorMinerals = true;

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

  @Comment({"Gold tools, weapons and armor of every mod sit exactly between iron and diamond: durability, "
          + "attack damage, attack speed, armor and toughness are the average of the iron and the diamond "
          + "version, the harvest level is that of iron. Gold keeps its strengths - mining speed and "
          + "enchantability stay. Counts for every item with \"gold\" in its registry name and a "
          + "durability; iron and diamond are the items of the same mod named alike, with iron/diamond "
          + "instead of golden/gold (golden_sword -> iron_sword, diamond_sword). Without them, items "
          + "made of vanilla gold measure against the vanilla tools or armor of their kind; all others "
          + "stay as they are and are listed in the log. Special values of single mods (arrow damage of "
          + "bows, luck of fishing rods ...) stay. [Default: true]"})
  @Name("Gold tools: between iron and diamond?")
  @RequiresMcRestart
  public static boolean goldTools = true;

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

  @Comment({"No passive energy loss: machines that are switched on but have nothing to do no longer drain their "
          + "storage. Galacticraft: cargo loader and unloader (only with a rocket to load or unload), short range "
          + "telepad (only while teleporting - a teleport still costs its energy), launch controller (only with a "
          + "rocket on its pad), terraformer (only while its bubble grows or it has something to plant or turn "
          + "green), More Planets' space warp pad (a warp still costs its energy) and the slow discharge of all "
          + "machines. Railcraft: charge networks lose nothing (its own config only goes down to 0.2). EnderIO: the "
          + "simple machines lose nothing per tick. Efficiencies stay as they are. Works at once. [Default: true]"})
  @Name("No passive energy loss (Galacticraft, Railcraft, EnderIO)?")
  public static boolean noPassiveEnergyLoss = true;

  @Comment({"Anvils cost experience points instead of levels: as many points as it takes to climb "
          + "from level 0 to the shown cost - the same on every level. 30 levels cost 1,395 points "
          + "(27,900 mB of liquid experience at 20 mB per point), whether you are on level 30 or 300. "
          + "The anvil window shows the cost in points. This applies to every anvil that uses the "
          + "vanilla anvil window (Apotheosis, Anvil Patch and others keep computing the cost; only "
          + "paying changes), to Mekanism's robit, to Ender IO's dark steel anvil and Enchanter and to "
          + "JEI's anvil recipes. Off: vanilla levels. [Default: true]"})
  @Name("Anvil: cost in experience points instead of levels?")
  public static boolean anvilXpPoints = true;

  @Comment({"Enchanted books work on every item that doesn't stack - tools, weapons, armour and the matter "
          + "tools of milifi and ProjectE alike, from every mod -, as in creative mode. Only the kind of "
          + "item no longer matters: enchantments that exclude each other (Silk Touch and Fortune, "
          + "Sharpness and Smite ...) still don't go together, the highest level and the cost stay as "
          + "Minecraft, Apotheosis or Anvil Patch compute them. Items that stack (wood, dirt ...) stay as "
          + "they are; items that refuse books on purpose (Tinkers' tools) take them too. Applies to "
          + "every anvil with the vanilla window (also Apotheosis' and Mekanism's robit) and to Anvil "
          + "Patch. Off: vanilla rules. [Default: true]"})
  @Name("Anvil: enchanted books on every single item?")
  public static boolean anvilBooksAnyItem = true;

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

  @Comment({"Cubic Chunks: in dimensions players create themselves, every newly generated cube (16x16x16 "
          + "blocks) costs something. Mystcraft ages (descriptive book): money from their owner - from his "
          + "ForgeEssentials account if it holds enough, otherwise as EMC from ProjectE (EMC only while he is "
          + "online); the owner is the player who used the new descriptive book first (ages from before and "
          + "from commands are free). RFTools dimensions: only RF, from the energy buffer of the dimension that "
          + "its dimension builder fills - in return they need no upkeep, low power has no consequences and "
          + "the buffer has no limit. If a whole cube can't be paid, no new cubes appear in that dimension "
          + "until there is enough again; what is already generated stays and loads for free. Before entering "
          + "(Mystcraft link, RFTools matter transmitter or charged porter) the cubes that will probably be "
          + "generated around the arrival point at the current view distances are counted - if the balance "
          + "doesn't cover them, the player can't go in. A new Mystcraft age is only created if its creator "
          + "can pay for his first arrival. OFF: free, RFTools as usual. SERVER: only on a dedicated server, "
          + "never in singleplayer or LAN. ALWAYS: also there, to try it out. Applies to dimensions loaded "
          + "afterwards. [Default: OFF]"})
  @Name("Own dimensions: new cubes cost money?")
  @Config.RequiresWorldRestart
  public static net.milchmann77.milifi.compat.cubic.CubeBilling.BillingMode cubeBillingMode =
          net.milchmann77.milifi.compat.cubic.CubeBilling.BillingMode.OFF;

  @Comment({"What one new cube in an own dimension costs, in euros - 4096 is one euro per block. Mystcraft: "
          + "taken whole from the ForgeEssentials account (converted with \"ATM: euros per ForgeEssentials "
          + "unit\", rounded up to whole units) or whole as EMC (1 EMC = 1 euro), never split between the two. "
          + "RFTools: 1000 RF per euro from the energy buffer of the dimension (1000 RF = 1 EMC), so 4096000 RF "
          + "per cube at 4096. Applies at once. [Default: 4096]"})
  @Name("Own dimensions: euros per new cube?")
  @RangeInt(min = 1)
  public static int cubeBillingPrice = 4096;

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

  @Comment({"JourneyMap shows waypoint distances (beacons in the world and the waypoint list) in kilometres "
          + "from this many metres on: below 100 km with one decimal (12.3km), above in whole kilometres "
          + "(12,345km instead of 12345678m); comma and point follow the game language. 0 = always metres. "
          + "[Range: 0 ~ 100000000, Default: 10000]"})
  @Name("JourneyMap: kilometres from (metres)")
  @RangeInt(min = 0, max = 100000000)
  public static int journeyMapKilometersFrom = 10000;

  //WAYSTONES
  @Comment({"Show the target of the waystone compass (name and distance) under the crosshair while it is in a "
          + "hand. [Default: true]"})
  @Name("Waystone compass: show target and distance?")
  public static boolean waystoneCompassHud = true;

  @Comment({"The waystone compass also points to towns whose waystone the server has not seen yet: in Terra++ "
          + "worlds the towns of The Sky Is The Limit (one village with a waystone per real town), in other "
          + "worlds without Cubic Chunks the nearest village that is not generated yet. Off: only waystones "
          + "the server has seen in loaded chunks. [Default: true]"})
  @Name("Waystone compass: also towns not explored yet?")
  public static boolean waystoneCompassTowns = true;

  @Comment({"Every new village gets its waystone. Waystones only adds it as one more random building of the village "
          + "(\"Generate in Villages\" is just the chance that it may appear at all), so many villages got none - "
          + "also the villages of The Sky Is The Limit in Terra++ worlds. Now a village that should have one but did "
          + "not get it has the building closest to its centre replaced by the waystone; if it fits nowhere, that "
          + "village is not generated (The Sky Is The Limit then rolls the town again). Villages that already have "
          + "a waystone stay exactly as they were, already generated ones are not changed. [Default: true]"})
  @Name("Waystones: a waystone in every village?")
  public static boolean waystoneEveryVillage = true;

  @Comment({"Waystones take experience points instead of levels, like the anvil: by distance (blocks per "
          + "point below), and where there is no distance (into another dimension) or with 0 blocks per point "
          + "the levels Waystones computes, as the points needed to get from level 0 to that level (1 level "
          + "= 7 points, 2 = 16, 3 = 27). This applies wherever Waystones charges experience: waystones, warp "
          + "stones, warp scrolls and the inventory button. Off: levels as in Waystones. [Default: true]"})
  @Name("Waystones: cost in experience points instead of levels?")
  public static boolean waystoneXpPoints = true;

  @Comment({"With experience points: a teleport costs one point per this many blocks between you and the "
          + "target waystone (straight line, like Waystones measures it); 16 = 1 point per 16 blocks, 5 km "
          + "= 312 points. Waystones' Blocks per XP Level, Maximum XP Cost and Short Travel is Free do not "
          + "apply then. 0 = the levels Waystones computes, as points. [Range: 0 ~ 1000000, Default: 16]"})
  @Name("Waystones: blocks per experience point")
  @RangeInt(min = 0, max = 1000000)
  public static int waystoneXpBlocksPerPoint = 16;

  //LOADING SCREEN
  @Comment({"Show an extra bar in Forge's loading screen that grows with the time the game has been "
          + "starting, measured against the average of all earlier starts - milifi measures every start "
          + "from the launch of Java to the main menu and adds a line to config/milifi-ladezeiten.txt "
          + "(delete lines there to forget starts). The first start only shows the running time. "
          + "Purely cosmetic. The loading screen comes before the config is loaded, so it reads this "
          + "setting straight from this file; starts are measured either way. [Default: true]"})
  @Name("Loading screen: show load time bar?")
  public static boolean splashLoadTimeBar = true;

  @Comment({"Show two bars on the dirt screen while a world is created or loaded, in the style of Forge's loading "
          + "screen (colors from config/splash.properties): the upper one for the whole thing with the time so far, "
          + "the lower one for the step it is at - preparing mods, loading dimensions, preparing the spawn area "
          + "(with Cubic Chunks cube by cube) and starting mods - with the numbers counting up. Only for worlds "
          + "of your own, purely cosmetic, works right away. [Default: true]"})
  @Name("Loading screen: progress bars while a world loads?")
  public static boolean worldLoadBar = true;

  @Comment({"Tips of the Tips mod (the text at the bottom of loading screens) sit flush with the bottom edge: a "
          + "longer tip grows upwards instead of running off the bottom of the screen; a tip of two lines stays "
          + "where it was. Off: as in the Tips mod (title at a fixed height, the text below it). [Default: true]"})
  @Name("Loading screen: tips flush with the bottom edge?")
  public static boolean tipsAtBottom = true;

  //SVG TEXTURES
  @Comment({"Textures may be SVG files instead of PNG: whenever Minecraft or a mod asks for name.png and a "
          + "name.svg lies in the same or a higher resource pack, milifi draws the SVG and uses it instead - "
          + "blocks, items, GUIs, entities, fonts, color maps. How large, see the resolution below. In the same "
          + "pack the SVG wins, so the PNG can stay there for players without milifi. Animations and other "
          + "settings still come from name.png.mcmeta (an animation is a strip of frames, one below the other). "
          + "Drawn like in a browser, including CSS, gradients, masks and filters; animations inside the SVG stand "
          + "still, and nothing is loaded from outside it. An SVG that cannot be drawn is skipped with a warning in "
          + "the log. Takes effect with the next resource reload (F3+T). [Default: true]"})
  @Name("Textures: SVG instead of PNG?")
  public static boolean svgTextures = true;

  @Comment({"How finely milifi draws SVG textures, as the width of a block or item in pixels: 16 (like Minecraft's "
          + "own textures), 32, 64, 128, 256, 512 or 1024. All other textures (GUIs, entities ...) grow by the same "
          + "factor compared to the PNG the SVG replaces - 64 is four times as wide and high, at most 2048 pixels. "
          + "An SVG that is not square is centered in the square of the block or item. svg: exactly as large as the "
          + "SVG says itself (width and height, otherwise the viewBox). If too many large ones do not fit into the "
          + "texture atlas, milifi draws the rest smaller. With true vectors (below) this only matters at a "
          + "distance, in windows and for animations - 64 is plenty then. In picture frames, the longer side of an "
          + "SVG is as wide as 16 blocks, at most 2048 pixels. Takes effect with the next resource reload (F3+T). "
          + "[Default: 64]"})
  @Name("Textures: resolution of SVG textures")
  public static String svgResolution = "64";

  @Comment({"Up close, the graphics card draws SVG textures on blocks and items, and SVGs in picture frames, directly "
          + "from their shapes instead of pixels: perfectly sharp no matter how near you are. At a distance (where "
          + "the block covers fewer than about 15 to 25 pixels on the screen), for animations, particles and in "
          + "Farplane Two the texture in the resolution above is used. Not with a shader pack or OptiFine's "
          + "antialiasing / anisotropic filtering, and not for SVGs with embedded images, soft masks, filters or "
          + "blended colors (mix-blend-mode) - they stay textures. Needs OpenGL 3.0. Switching off works right away, "
          + "switching on with the next resource reload (F3+T), in picture frames when they load their picture. "
          + "[Default: true]"})
  @Name("Textures: true vectors on blocks and items?")
  public static boolean svgVectors = true;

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

  //IC2 TRADE-O-MAT
  @Comment({"IndustrialCraft 2's Trade-O-Mat trades goods for money instead of goods for goods. Whoever places it "
          + "owns it and sets the goods per trade, the price (e.g. 12,345.67) and the direction: selling (customers "
          + "pay, the goods come from chests next to it) or buying (customers bring the goods, they go into the "
          + "chests, the money comes from the machine's till). Other players only see the price. They pay with coins "
          + "or put in their whole wallet - it pays once if it holds enough; their credit is shown, and \"Money back\" "
          + "or closing the window returns it. The till is the coins in the chests next to it: what customers pay "
          + "goes in there, change and the money for goods bought come from there - the machine never makes coins. "
          + "Needs Thermal Foundation's coins. Works at once. Off: IC2's goods for goods. Either way a Trade-O-Mat "
          + "never has infinite stock any more, not even for operators. [Default: true]"})
  @Name("IC2 Trade-O-Mat: trade for money?")
  public static boolean ic2TradeOMatMoney = true;

  //DESH
  @Comment({"Unrefined Desh (Galacticraft) from EnderIO's alloy smelter: dilithium (gemDilithium) + einsteinium "
          + "(ingot or dust) + 1000 mB hydrogen -> 1 unrefined Desh. The hydrogen comes in any container - cell, "
          + "bucket, tank, Mekanism gas tank; exactly 1000 mB are taken and the container stays in its slot "
          + "with the rest (from a stack of cells the empty one is ejected). Needs EnderIO and Galacticraft "
          + "Planets. Restart needed. [Default: true]"})
  @Name("Desh: alloy smelter recipe from dilithium?")
  public static boolean deshAlloyRecipe = true;

  @Comment({"Oxygen tanks work as fluid containers filled with oxygen: every item with oxygen_tank in its registry "
          + "name (Galacticraft, ExtraPlanets, GalaxySpace). The amount is the tank's damage: full at 0, one point "
          + "= 1 mB of Galacticraft's fluid \"oxygen\". Pipes, tanks and machines of other mods can fill and empty "
          + "them; filling also takes what milifi counts as oxygen (ic2oxygen, liquid oxygen). Works at once. "
          + "[Default: true]"})
  @Name("Oxygen tanks as fluid containers?")
  public static boolean oxygenTankContainers = true;

  //CRAFTING
  @Comment({"When several crafting recipes fit the same items (e.g. a single cactus), a small button below the "
          + "result switches between them: click for the next, shift-click for the previous. The choice stays for "
          + "further items and shift-click, and milifi remembers it for each player permanently - the same items "
          + "give the chosen recipe again until the player switches on. Works in the crafting table (also "
          + "FastWorkbench's), the 2x2 grid of the inventory and other mods' crafting tables that use Minecraft's "
          + "result slot. [Default: true]"})
  @Name("Crafting: choose between recipes for the same items?")
  public static boolean craftingRecipeChoice = true;

  //OTHER MODS
  @Comment({"Hide the warning FarPlane Two sends every time you enter a world (\"FarPlaneTwo pre-pre-pre-alpha "
          + "build: use at your own risk!\"). Client side. [Default: true]"})
  @Name("FarPlane Two: hide the warning when entering a world?")
  public static boolean farPlaneHideJoinWarning = true;

  @Comment({"FarPlane Two shows far terrain. In worlds without a rough generator of their own (CubicWorldGen, flat "
          + "worlds, milifi's End planet) it generates the real cubes for that instead - out to the full far view, "
          + "which hardly ends, makes the world huge, lets Terra++ load map data and costs the owner of an own "
          + "dimension every cube. On: there the far view only shows what already exists and generates nothing. "
          + "Server side, for worlds loaded afterwards. [Default: true]"})
  @Name("FarPlane Two: far view only from existing terrain?")
  @Config.RequiresWorldRestart
  public static boolean farPlaneNoGeneration = true;

  @Comment({"TekTopia gives every new player a guide book on the first login that only contains a link to a "
          + "website. Off: new players don't get it; books already handed out stay. [Default: false]"})
  @Name("TekTopia: give new players the guide book?")
  public static boolean tektopiaStarterBook = false;

  @Comment({"Gulliver Reborn checks every tick for every living creature whether a giant crushes something "
          + "below it, which costs a lot with many mobs. milifi lets it check only every n ticks (1 = every tick, "
          + "as the mod does). The damage stays the same: a creature can only be hurt every 10 ticks anyway. On "
          + "the client, while the creature sneaks and with crushing off in Gulliver's config it doesn't check "
          + "at all - nothing would happen there. [Range: 1 ~ 20, Default: 5]"})
  @Name("Gulliver Reborn: check for crushing every n ticks")
  @RangeInt(min = 1, max = 20)
  public static int gulliverCrushInterval = 5;

  @Comment({"TheOneProbe does not show the vehicle you are sitting in. In a train of Immersive Railroading your "
          + "eyes are inside the vehicle, so Minecraft always aims at it and the probe window at the top showed it "
          + "all the time. Other vehicles you look at are still shown, animals you ride too. [Default: true]"})
  @Name("TheOneProbe: hide the vehicle you sit in?")
  public static boolean topHideVehicle = true;

  @Comment({"Vehicles and parts from the packs of Immersive Vehicles are made by milifi's recipes instead of the "
          + "packs' own: from many different parts and materials of many mods, rare elements included - vehicles "
          + "depending on their kind and weight, parts on their kind and size (engines, wheels, body parts, weapons, "
          + "ammo, instruments, signs, items and decor of all packs). Parts a pack already asks for stay. At most 14 "
          + "different ingredients per recipe, so the bench shows them all at once; everything fits into the "
          + "inventory. Ingredients that don't exist in the game are left out, and typos of the packs in the extra "
          + "ingredients of variants (paint) are corrected - such variants could never be made. Your own "
          + "config/mtscraftingoverrides.json still comes first. Off: the packs' recipes. [Default: true]"})
  @Name("Immersive Vehicles: vehicles by milifi's recipes?")
  @RequiresMcRestart
  public static boolean ivRecipes = true;

  @Comment({"Only milifi's recipes at the benches of Immersive Vehicles: what has no recipe from milifi can't be made "
          + "there - that is only what the packs themselves keep out of reach (barrier, lore, admin tools) and what "
          + "packs added later bring along. The packs' crafting table recipes no longer work for items with a recipe "
          + "from milifi; those of the benches and tools of Immersive Vehicles itself stay. Off: everything else "
          + "keeps the recipes of its pack. Needs milifi's recipes on. [Default: true]"})
  @Name("Immersive Vehicles: only milifi's recipes?")
  @RequiresMcRestart
  public static boolean ivRecipesOnly = true;

  //MEKANISM WALKIE-TALKIE
  @Comment({"Makes Mekanism's walkie-talkie work (Mekanism 9.8.3). Mekanism only saw the very first moment of the "
          + "talk key, so it never sent anything; now it sends as long as the key is held and no window is open "
          + "(chat), in pieces of 20 ms right away instead of quarter seconds, without keeping a processor core busy. "
          + "Playback no longer trips over half samples (that shifted everything after it into noise). In LAN only "
          + "the host needs the voice server switched on (WalkieTalkieServerEnabled in config/mekanism.cfg), guests "
          + "follow the server. Off: as in Mekanism. [Default: true]"})
  @Name("Mekanism: working walkie-talkie?")
  public static boolean mekanismWalkieTalkie = true;

  @Comment({"Replaces the time-lapse of SleepingOverhaul. SleepingOverhaul speeds up the whole server through "
          + "Tickrate Changer (every dimension, saving, networking), so a busy server hardly gets faster - and with "
          + "its vote action NONE it never starts at all. On: while everyone sleeps (or its sleep vote has passed), "
          + "milifi runs extra overworld ticks after each server tick - everything as usual (time, weather, plants, "
          + "machines, animals, monsters, sleeping players with hunger and thirst), but without the other "
          + "dimensions, saving and networking per extra tick. Getting up ends it. Needs SleepingOverhaul; "
          + "Tickrate Changer is no longer needed for it. [Default: true]"})
  @Name("SleepingOverhaul: faster time-lapse")
  public static boolean sleepTimeLapse = true;

  @Comment({"The time-lapse runs at most this many times as fast as normal; 50 = a night in about 10 seconds. "
          + "If the server cannot manage that within the time per tick below, it runs correspondingly slower. "
          + "[Range: 2 ~ 1000, Default: 50]"})
  @Name("SleepingOverhaul: time-lapse at most times as fast")
  @RangeInt(min = 2, max = 1000)
  public static int sleepTimeLapseSpeed = 50;

  @Comment({"Milliseconds the time-lapse may compute after each server tick. More = faster, but the server "
          + "answers more slowly - the players are asleep anyway. The log then says \"Can't keep up\", that is "
          + "intended. [Range: 5 ~ 2000, Default: 100]"})
  @Name("SleepingOverhaul: time-lapse milliseconds per tick")
  @RangeInt(min = 5, max = 2000)
  public static int sleepTimeLapseBudget = 100;

  @Comment({"Tough As Nails ignores drinks from drink_stats.json (juices, milk, wine ...) as long as the thirst bar "
          + "is full, so their points were lost. On: they count anyway - the bar stays full and the hydration (the "
          + "light blue outline of the drops) rises as it does at 19 of 20 thirst, by thirst x hydration x 2, up to "
          + "20. Water bottles and potions stay as they are. [Default: true]"})
  @Name("Tough As Nails: drinks count into hydration with a full thirst bar?")
  public static boolean tanDrinksWhenFull = true;

  @Comment({"Immersive Railroading trains drive through BetterPortals portals as one train: the world they came "
          + "from keeps running the whole train until the last car is through, the cars already on the other "
          + "side follow the track there, and passengers ride along. Near a portal trains break no blocks. Lay the "
          + "track up to the portal and continue it behind the portal on the other side; leave the track out behind "
          + "the portal on this side. Off: every car goes through on its own and the train comes apart, as without "
          + "milifi. Needs BetterPortals. [Default: true]"})
  @Name("Immersive Railroading: trains drive through portals in one piece?")
  public static boolean irPortalTrains = true;

  @Comment({"Draw a piece of Immersive Railroading track inside the bottom portal block of a BetterPortals portal "
          + "when track lies right in front of the portal on this side and right behind the other portal in the other "
          + "world. Real track cannot lie in a portal block, so without this there is a gap of one block. Only drawn, "
          + "trains do not need it. Needs BetterPortals. [Default: true]"})
  @Name("Immersive Railroading: draw track inside the portal block?")
  public static boolean irPortalPhantomRails = true;

  @Comment({"Track gauge (Immersive Railroading): the sideways (lateral) acceleration in m/s^2 that its recommended top "
          + "speed allows in a curve, v = sqrt(a * r). Immersive Railroading track has no cant (superelevation), so all of "
          + "it pulls sideways. 0.65 is comfortable for passengers, 0.85 is what railways allow on track without cant "
          + "(about 130 mm cant deficiency on standard gauge), 1.0 to 1.5 is sporty. [Range: 0.1 ~ 5.0, Default: 0.85]"})
  @Name("Track gauge: lateral acceleration for the recommended speed (m/s^2)")
  @RangeDouble(min = 0.1D, max = 5.0D)
  public static double trackGaugeLateralAcceleration = 0.85D;

  @Comment({"How far away the track gauge measures the track you look at, in blocks. [Range: 5 ~ 128, Default: 64]"})
  @Name("Track gauge: range in blocks")
  @RangeInt(min = 5, max = 128)
  public static int trackGaugeRange = 64;

  @Comment({"Track gauge: while you hold it or wear it as a bauble, all Immersive Railroading track around you is "
          + "coloured by the speed its curves allow (same lateral acceleration), rounded down to 10 km/h steps: red "
          + "is slow, then yellow, green is fast or straight. A white mark stands exactly where the step changes, "
          + "the number (km/h) floats above every slower section. [Default: true]"})
  @Name("Track gauge: colour the track by speed?")
  public static boolean trackGaugeOverlay = true;

  @Comment({"How far around you the track gauge colours the track, in blocks. [Range: 16 ~ 512, Default: 128]"})
  @Name("Track gauge: colouring range in blocks")
  @RangeInt(min = 16, max = 512)
  public static int trackGaugeOverlayRange = 128;

  @Comment({"From this speed in km/h on, the track gauge colours a curve green without a number - like a straight. "
          + "[Range: 30 ~ 400, Default: 160]"})
  @Name("Track gauge: green from (km/h)")
  @RangeInt(min = 30, max = 400)
  public static int trackGaugeGreenSpeed = 160;

  @Comment({"A faster section between two slower ones that is shorter than this (in blocks) is coloured like the "
          + "faster of its two neighbours - no train speeds up for a few metres and brakes again. Slower sections "
          + "are never merged away, however short, and no boundary moves. 0: every section as it is. "
          + "[Range: 0 ~ 200, Default: 10]"})
  @Name("Track gauge: merge faster sections shorter than (blocks)")
  @RangeInt(min = 0, max = 200)
  public static int trackGaugeMergeLength = 10;

  @Comment({"Chainage of the track gauge (right-click a track with it): hectometre boards every 100 m are shown up to "
          + "this many blocks away. [Range: 16 ~ 1024, Default: 256]"})
  @Name("Track gauge: chainage boards up to (blocks)")
  @RangeInt(min = 16, max = 1024)
  public static int trackChainageRange = 256;

  @Comment({"Chainage of the track gauge: small numbers every metre on the track up to this many blocks away. "
          + "0: no metre numbers. [Range: 0 ~ 64, Default: 24]"})
  @Name("Track gauge: chainage metre numbers up to (blocks)")
  @RangeInt(min = 0, max = 64)
  public static int trackChainageMeterRange = 24;

  //ODOMETER AND DRIVER'S DISPLAY (IMMERSIVE RAILROADING)
  @Comment({"Odometer for Immersive Railroading: milifi counts the real distance every locomotive and car travels "
          + "(1 block = 1 m). Immersive Railroading's own counter only turns the wheels and starts again at 0 after "
          + "32 km. Shown in the window of diesel and electric locomotives and in the tooltip of a vehicle item - "
          + "picking a vehicle up keeps it. Off: nothing is counted or shown. [Default: true]"})
  @Name("Immersive Railroading: odometer?")
  public static boolean irOdometer = true;

  @Comment({"Electric locomotives get a driver's display instead of the diesel tank window of Immersive Railroading: "
          + "power source, speed, odometer, estimated range with the batteries, consumption or regenerative braking, "
          + "pantograph and battery level, with the two battery slots. Off: the tank window as before. "
          + "[Default: true]"})
  @Name("Immersive Railroading: driver's display for electric locomotives?")
  public static boolean irCabScreen = true;

  @Comment({"Shows which gradient a locomotive or train can climb, worked out with Immersive Railroading's own "
          + "physics from power, tractive effort, adhesion and weight: in the tooltip of a locomotive item for the "
          + "locomotive alone (empty, dry rail), and in the track gauge display for the train you look at or ride "
          + "in (as loaded, in the current weather) - starting from a stop and at top speed, with every locomotive "
          + "at full power. [Default: true]"})
  @Name("Immersive Railroading: show which gradient locomotives and trains can climb?")
  public static boolean irGradeInfo = true;

  //ELECTRIC LOCOMOTIVES (IMMERSIVE RAILROADING)
  @Comment({"Immersive Railroading 1.10 only knows steam and diesel, so packs define electric locomotives and trams "
          + "as diesels that burn fuel. With this on, every locomotive whose model has a pantograph (an animation, "
          + "control or model part named PANT, PANTO, PANTOGRAPH ... or STROMABNEHMER) runs on electricity instead: "
          + "from the overhead wire with the pantograph raised - fed by a substation placed under a catenary pole "
          + "(or a track with wire) of that line, which feeds everything connected to it - or from Forge Energy "
          + "batteries in its two fuel slots, which the wire recharges. It no longer takes fuel. Full power draws its "
          + "horsepower x 735.5 W (1 RF = 1 J). Off: everything stays diesel. [Default: true]"})
  @Name("Immersive Railroading: locomotives with a pantograph run on electricity?")
  public static boolean irElectric = true;

  @Comment({"Locomotives that run on electricity even though no pantograph was found, one per line: the file name "
          + "of the definition without .json (e.g. br425) or the whole id (rolling_stock/locomotives/br425.json). "
          + "[Default: none]"})
  @Name("Immersive Railroading: always electric")
  public static String[] irElectricAlways = new String[] {};

  @Comment({"Locomotives that stay diesel although they have a pantograph, written like the list above. "
          + "[Default: none]"})
  @Name("Immersive Railroading: never electric")
  public static String[] irElectricNever = new String[] {};

  @Comment({"Words that mark a track type as track with an overhead wire (or as the wire itself), looked for in the "
          + "name and id of the track type, upper or lower case alike. The tram pack calls its types \"Tram rails "
          + "(wire)\", \"Catenary pole\", \"Wire\" ... The wire counts under a bogie and up to the height below "
          + "above it, so a wire laid as its own \"track\" above the rails works too. [Default: wire, catenary, "
          + "overhead, oberleitung, fahrleitung, fahrdraht]"})
  @Name("Immersive Railroading: words for overhead wire track types")
  public static String[] irCatenaryWords = new String[] {"wire", "catenary", "overhead", "oberleitung", "fahrleitung", "fahrdraht"};

  @Comment({"Further track types with an overhead wire, one per line: the name from the pack's track.json (e.g. "
          + "rails_wire) or the whole id. [Default: none]"})
  @Name("Immersive Railroading: more overhead wire track types")
  public static String[] irCatenaryTracks = new String[] {};

  @Comment({"How many blocks above the track the wire may hang when it is laid as its own track type (the tram "
          + "pack's \"Wire\"), and how far above a substation its pole may be. Wire pieces, poles and tracks with "
          + "wire count as connected when one is at most this many blocks above the other and at most two blocks "
          + "to the side. 0: only track types with the wire built in. [Range: 0 ~ 32, Default: 8]"})
  @Name("Immersive Railroading: overhead wire search height")
  @RangeInt(min = 0, max = 32)
  public static int irCatenaryHeight = 8;

  @Comment({"Power consumption of electric locomotives in percent of horsepower x 735.5 W at full power. 100 is "
          + "exactly that. What counts is the power that really reaches the rails (tractive force times speed): at "
          + "top speed only what it takes to hold it, nothing while standing or coasting. "
          + "[Range: 0 ~ 1000, Default: 100]"})
  @Name("Immersive Railroading: electric consumption in percent")
  @RangeInt(min = 0, max = 1000)
  public static int irElectricConsumptionPercent = 100;

  @Comment({"What a switched-on electric locomotive draws without traction - standing or coasting with the "
          + "throttle at zero (lights, compressor, heating) - in percent of its full power. 0 = nothing; then it "
          + "only draws power while the throttle pulls. [Range: 0 ~ 100, Default: 0]"})
  @Name("Immersive Railroading: electric standby consumption in percent")
  @RangeInt(min = 0, max = 100)
  public static int irElectricIdlePercent = 0;

  @Comment({"How much RF a substation stores. Several substations on the same overhead wire add up: first goes what "
          + "they hold above their charging limit (see below), then the one nearest to the locomotive gives first. "
          + "Only loaded substations give power. [Range: 1000.0 ~ 9.0E15, Default: 2147483648 (2^31)]"})
  @Name("Immersive Railroading: substation storage in RF")
  @RangeDouble(min = 1000.0D, max = 9.0E15D)
  public static double irSubstationStorage = 2147483648.0D;

  @Comment({"Up to how many percent of its storage a substation charges itself from the supply: it takes RF from the "
          + "energy blocks next to it and from cables, any amount per tick. The rest stays free for the energy of "
          + "braking locomotives; as long as it holds more than this, it takes nothing new from the supply. 50 of "
          + "2^31 RF is 2^30 RF. 100: it fills up completely, and braking energy only fits in once locomotives have "
          + "drawn some. 0: it only stores braking energy. [Range: 0 ~ 100, Default: 50]"})
  @Name("Immersive Railroading: substation charges itself up to this percentage")
  @RangeInt(min = 0, max = 100)
  public static int irSubstationChargePercent = 50;

  @Comment({"How fast the overhead wire recharges the batteries in an electric locomotive, in RF per tick, on top "
          + "of what it draws for driving. 0: the wire never charges them. [Range: 0 ~ 2000000000, Default: 20000]"})
  @Name("Immersive Railroading: battery charging rate in RF per tick")
  @RangeInt(min = 0, max = 2000000000)
  public static int irBatteryChargeRate = 20000;

  @Comment({"Regenerative braking of electric locomotives: while one is switched on, does not pull and brakes (train "
          + "brake or independent brake), this share of the energy it loses - its motion (1/2 m v^2) and, downhill, "
          + "its height (m g h) - becomes electricity again: first into the overhead wire (the substations of that "
          + "line), whatever does not fit there into the batteries in its slots. At most its full power per tick, "
          + "scaled by the consumption percentage like the consumption. A decimal number: 0.0 = off, 0.7 = 70 "
          + "percent, 1.0 = everything (no real motor does that). [Range: 0.0 ~ 1.0, Default: 0.7]"})
  @Name("Immersive Railroading: regenerative braking efficiency (0.0 - 1.0)")
  @RangeDouble(min = 0.0D, max = 1.0D)
  public static double irRegenerativeBraking = 0.7D;

  @Comment({"All locomotives keep their manufacturer's top speed - a train is as fast as its slowest locomotive, "
          + "wagons alone have no limit. If it would go faster (downhill, pushed), it brakes by itself without "
          + "moving the throttle; the energy comes back like regenerative braking (electric: overhead wire, then "
          + "batteries; diesel: batteries in its tank slots, see below). Works at once. [Default: true]"})
  @Name("Immersive Railroading: hold the top speed?")
  public static boolean irSpeedGovernor = true;

  @Comment({"Diesel locomotives take batteries (Forge Energy) in their two tank slots besides fuel containers. "
          + "Braking - with the brakes, or while the top speed is held - charges them with the efficiency of "
          + "regenerative braking. They never drive with them. A battery in a slot blocks refuelling with "
          + "buckets; pipes and fluid loaders still work. Works at once. [Default: true]"})
  @Name("Immersive Railroading: diesel locomotives charge batteries when braking?")
  public static boolean irDieselBatteries = true;

  //DERAILMENT (IMMERSIVE RAILROADING)
  @Comment({"Immersive Railroading trains derail when they take a curve faster than the speed the track gauge "
          + "recommends (v = sqrt(a * r) with its lateral acceleration and the radius under a bogie) plus the "
          + "tolerance below. The car leaves its train, slides on along its direction of travel and outwards, and "
          + "stays next to the track as a wreck lying on its side. Sneak and hit the wreck to pick it up, as with "
          + "any rolling stock. [Default: true]"})
  @Name("Immersive Railroading: derailments?")
  public static boolean irDerail = true;

  @Comment({"How much faster than the recommended speed a car may take a curve before it derails, in percent. "
          + "10: it derails above 110 percent of the recommended speed. [Range: 0 ~ 1000, Default: 10]"})
  @Name("Immersive Railroading: derailment tolerance in percent")
  @RangeInt(min = 0, max = 1000)
  public static int irDerailTolerancePercent = 10;

  @Comment({"A derailing car explodes, the faster the stronger (strength below). Off: it only crashes. "
          + "[Default: true]"})
  @Name("Immersive Railroading: derailment explosion?")
  public static boolean irDerailExplosion = true;

  @Comment({"Strength of the derailment explosion at 100 km/h. It grows with the speed (half as strong at 50 km/h), "
          + "up to three times this value. 4 is TNT. [Range: 0.0 ~ 20.0, Default: 4.0]"})
  @Name("Immersive Railroading: derailment explosion strength at 100 km/h")
  @RangeDouble(min = 0.0D, max = 20.0D)
  public static double irDerailExplosionStrength = 4.0D;

  @Comment({"The derailment explosion breaks blocks. Off: it only hurts players and mobs. It never destroys other "
          + "rolling stock. [Default: true]"})
  @Name("Immersive Railroading: derailment explosion breaks blocks?")
  public static boolean irDerailBlockDamage = true;

  @Comment({"Damage the passengers of a derailing car take at 100 km/h, in half hearts. It grows with the speed. "
          + "They are thrown out of the car; the explosion spares them. 0: no damage. "
          + "[Range: 0.0 ~ 1000.0, Default: 10.0]"})
  @Name("Immersive Railroading: passenger damage at 100 km/h")
  @RangeDouble(min = 0.0D, max = 1000.0D)
  public static double irDerailPassengerDamage = 10.0D;

  @Comment({"When a car derails, the rest of its train gets an emergency brake application, as when the brake pipe "
          + "tears: train brake and independent brake fully on, throttle off. [Default: true]"})
  @Name("Immersive Railroading: emergency braking after a derailment?")
  public static boolean irDerailEmergencyBrake = true;

  @Comment({"A car that runs over the end of a track derails (when it was at least as fast as the speed below) "
          + "instead of just stopping there as before. It rolls on straight ahead and stays next to the end as a "
          + "wreck. [Default: true]"})
  @Name("Immersive Railroading: derail at the end of a track?")
  public static boolean irDerailTrackEnd = true;

  @Comment({"From this speed (km/h) a car derails at the end of a track. Slower, it stops there as before. "
          + "[Range: 0 ~ 1000, Default: 5]"})
  @Name("Immersive Railroading: track end derails from km/h")
  @RangeInt(min = 0, max = 1000)
  public static int irDerailTrackEndSpeed = 5;

  @Comment({"A solid block right in front of a car at the end of a track (a buffer stop, a wall) stops it up to this "
          + "speed (km/h); a faster car crashes into it and derails. [Range: 0 ~ 1000, Default: 15]"})
  @Name("Immersive Railroading: buffer stop holds up to km/h")
  @RangeInt(min = 0, max = 1000)
  public static int irDerailBufferStopSpeed = 15;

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

  @Comment({"What the rings of the End are made of, if the End is a Cubic Chunks world. SOLID: each ring is one solid "
          + "torus of end stone. ISLANDS: floating end islands fill the torus at every height, in layers of 128 blocks, "
          + "like an asteroid belt; where they reach the edge of the torus they are cut off. Either way the End gets "
          + "the height the widest ring (Y=-58928 to 58928) and the planet need, whatever cubicchunks.cfg says. Only for "
          + "cubes generated after the change. [Default: SOLID]"})
  @Name("End: rings made of")
  @Config.RequiresWorldRestart
  public static net.milchmann77.milifi.util.EndRings.Fill endRingFill = net.milchmann77.milifi.util.EndRings.Fill.SOLID;

  @Comment({"Radius of the planet in the middle of the End, in blocks, if the End is a Cubic Chunks world. Its centre is "
          + "exactly at 0/0/0, so it reaches from Y=-radius to Y=radius, and the dragon fight takes place on top: the "
          + "obsidian pillars, the exit portal, the gateways and the platform you arrive on, which lies on the surface. "
          + "A planet wider than 1000 blocks swallows the outer islands in reach; the gateways then lead beyond its edge. "
          + "The End always gets room for the planet plus 256 blocks for the fight, whatever cubicchunks.cfg says. "
          + "Only for new worlds. [Default: 58928]"})
  @Name("End: planet radius?")
  @RangeInt(min = 128, max = 300000)
  public static int endPlanetRadius = 58928;

  @Comment({"How rough the planet and the rings of the End are, if the End is a Cubic Chunks world: the height of their "
          + "hills in blocks. 0 makes them perfectly round. Above 0 the surface rolls in highlands, basins and hills down "
          + "to bumps of a few blocks, and is pocked with craters of every size with a wall around each - like a real "
          + "planet or moon. Most of the surface stays within about this value of the round shape, the deepest craters "
          + "and highest peaks reach up to three times as far. Hills are at most an eighth of the planet's radius or of "
          + "a ring's thickness. The circle around the north pole with the dragon fight stays smooth. The End gets the "
          + "extra height it needs. Only for cubes generated after the change. [Default: 128]"})
  @Name("End: hill height?")
  @RangeInt(min = 0, max = 4096)
  @Config.RequiresWorldRestart
  public static int endHills = 128;

  @Comment({"If V10verlap is installed and the world is a Cubic Chunks world: milifi enters the heights at which V10verlap "
          + "moves you into the next dimension into V10verlap.cfg, for every dimension linked there - this many blocks "
          + "(see below) above the build limit of Cubic Chunks (maxY) and below the bottom of the world (minY). It takes "
          + "the heights the worlds really have, including the End with its planet; a dimension not loaded yet counts "
          + "with the height of the overworld. Done whenever a world starts, so a new height in cubicchunks.cfg carries "
          + "over to new worlds. [Default: true]"})
  @Name("V10verlap: heights from Cubic Chunks?")
  public static boolean v10verlapHeights = true;

  @Comment({"How far above the build limit and below the bottom of the world V10verlap moves you into the next "
          + "dimension, in blocks (see above). [Default: 1600]"})
  @Name("V10verlap: blocks beyond the build limit?")
  @RangeInt(min = 0, max = 100000000)
  public static int v10verlapMargin = 1600;

  @Comment({"In a dimension V10verlap links downwards, void damage starts this many blocks below V10verlap's minY instead "
          + "of 64 blocks below the bottom of the world - otherwise you would die in the void on the way down to the next "
          + "dimension. Never higher up than without milifi. -1 leaves the void damage where Cubic Chunks puts it. "
          + "[Default: 64]"})
  @Name("V10verlap: void damage below the limit?")
  @RangeInt(min = -1, max = 100000000)
  public static int v10verlapVoid = 64;

}