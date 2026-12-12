package com.cultivate.cropjournal.config;

import com.cultivate.cropjournal.CropJournal;
import com.gtnewhorizon.gtnhlib.config.Config;

/**
 * Crop Journal's options. GTNHLib turns every field declared here into an option, so keep helpers elsewhere.
 */
@Config(modid = CropJournal.MODID, category = "general")
@Config.LangKey("cropjournal.config.general")
public class JournalConfig {

    @Config.Comment("Tick off the crops of scanned seeds in your inventory by themselves (checked every second). Ticks are only ever added, never removed.")
    @Config.DefaultBoolean(false)
    @Config.Name("Auto-Tick from Inventory")
    public static boolean autoTickInventory = false;

    @Config.Comment("Tick off the crops of scanned seeds in any chest or other container you open. Ticks are only ever added, never removed.")
    @Config.DefaultBoolean(false)
    @Config.Name("Auto-Tick from Containers")
    public static boolean autoTickContainers = false;

    @Config.Comment("Auto-tick and the seed button only count seeds with at least the minimum stats below, so a crop is ticked off once you have bred it up. Off: any scanned seed counts.")
    @Config.DefaultBoolean(false)
    @Config.Name("Auto-Tick Needs Stats")
    public static boolean autoTickNeedsStats = false;

    @Config.Comment("The growth stat a seed needs when \"Auto-Tick Needs Stats\" is on, and for \"New Crop Ping\" on MIN_STATS.")
    @Config.DefaultInt(31)
    @Config.RangeInt(min = 1, max = 31)
    @Config.Name("Auto-Tick Minimum Growth")
    public static int autoTickMinGrowth = 31;

    @Config.Comment("The gain stat a seed needs when \"Auto-Tick Needs Stats\" is on, and for \"New Crop Ping\" on MIN_STATS.")
    @Config.DefaultInt(31)
    @Config.RangeInt(min = 1, max = 31)
    @Config.Name("Auto-Tick Minimum Gain")
    public static int autoTickMinGain = 31;

    @Config.Comment("The resistance stat a seed needs when \"Auto-Tick Needs Stats\" is on, and for \"New Crop Ping\" on MIN_STATS.")
    @Config.DefaultInt(31)
    @Config.RangeInt(min = 1, max = 31)
    @Config.Name("Auto-Tick Minimum Resistance")
    public static int autoTickMinResistance = 31;

    @Config.Comment("A chat line when a cross crop near you grows a crop that isn't in your journal: OFF, ANY (any new crop) or MIN_STATS (only when its seed has at least the minimum stats above). Click the line to open the crop's page.")
    @Config.DefaultEnum("MIN_STATS")
    @Config.Name("New Crop Ping")
    public static NewCropPing newCropPing = NewCropPing.MIN_STATS;

    @Config.Comment("With the new crop chat line on, how the crop sticks of the new crop are marked in the world until the crop is in your journal or the sticks no longer hold it (the plant or the sticks broken, or another crop on them; harvesting keeps it): OFF, BOX (a glowing box), BEAM (a short beam of light) or BOTH.")
    @Config.DefaultEnum("BEAM")
    @Config.Name("New Crop Mark")
    public static NewCropMark newCropMark = NewCropMark.BEAM;

    @Config.Comment("With the new crop chat line on, the sound played with it: OFF, DING (an experience orb), CHIME (a note block pling), TWINKLE (a firework twinkle) or LEVEL_UP.")
    @Config.DefaultEnum("DING")
    @Config.Name("New Crop Sound")
    public static NewCropSound newCropSound = NewCropSound.DING;

    @Config.Comment("Show a button by Inventory BogoSorter's sort buttons (or in the corner of chests and the inventory without it) that adds the crops of the scanned seeds there to the journal.")
    @Config.DefaultBoolean(true)
    @Config.Name("Scan Button in Inventories")
    public static boolean scanButton = true;

    @Config.Comment("Screens where the seed button never shows, for blocks that hold no seeds. Each line is the start of a screen's class name: tconstruct. is every Tinkers' Construct screen.")
    @Config.DefaultStringList({ "tconstruct.", "net.minecraft.client.gui.inventory.GuiDispenser",
        "net.minecraft.client.gui.GuiHopper", "forestry.core.gui.GuiNaturalistInventory",
        "forestry.factory.gui.GuiWorktable", "forestry.storage.gui.GuiBackpack",
        "crazypants.enderio.machine.buffer.GuiBuffer", "crazypants.enderio.machine.vacuum.GuiVacuumChest",
        "net.blay09.mods.cookingforblockheads." })
    @Config.Name("Scan Button Hidden In")
    public static String[] scanButtonHiddenIn = { "tconstruct.", "net.minecraft.client.gui.inventory.GuiDispenser",
        "net.minecraft.client.gui.GuiHopper", "forestry.core.gui.GuiNaturalistInventory",
        "forestry.factory.gui.GuiWorktable", "forestry.storage.gui.GuiBackpack",
        "crazypants.enderio.machine.buffer.GuiBuffer", "crazypants.enderio.machine.vacuum.GuiVacuumChest",
        "net.blay09.mods.cookingforblockheads." };

    @Config.Comment("Keep one journal for every world and server, instead of one each.")
    @Config.DefaultBoolean(false)
    @Config.Name("One Journal for All Worlds")
    public static boolean sharedJournal = false;

    @Config.Comment("The journal screen's colors: MIDNIGHT (dark blue), GREENHOUSE (dark green), FIELD_JOURNAL (parchment) or GTNH (the pack's dark gray). The journal's settings page (gear button) switches them too.")
    @Config.DefaultEnum("MIDNIGHT")
    @Config.Name("Color Scheme")
    public static ColorScheme colorScheme = ColorScheme.MIDNIGHT;

    @Config.Comment("Show the recipe cards on the Recommended and Pathfinder tabs two per row when the journal is wide enough. Off: one per row.")
    @Config.DefaultBoolean(true)
    @Config.Name("Two Cards per Row")
    public static boolean twoCardsPerRow = true;

    @Config.Comment("The tier of your Crop Breeder: the Pathfinder and the Fixed recipes list then breed every fixed recipe it can run in it, over cross crop sticks. OFF: the Crop Breeder only for recipes nothing else runs.")
    @Config.DefaultEnum("OFF")
    @Config.Name("Prefer Crop Breeder")
    public static CropBreederTier preferCropBreeder = CropBreederTier.OFF;

    @Config.Comment("Show the I have it button on each Pathfinder step, which adds the step's crop to the journal.")
    @Config.DefaultBoolean(true)
    @Config.Name("Show I Have It Button")
    public static boolean showHaveIt = true;

    @Config.Comment("Mark the crops of the Notable Crops list (Recommended tab) with a small golden dot in the corner of their icons, on every page.")
    @Config.DefaultBoolean(true)
    @Config.Name("Mark Notable Crops")
    public static boolean markNotable = true;
}
