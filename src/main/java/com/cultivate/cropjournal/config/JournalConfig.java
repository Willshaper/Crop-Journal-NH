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

    @Config.Comment("Auto-tick only counts seeds with at least the stats below, so a crop is ticked off once you have bred it up. Off: any scanned seed counts.")
    @Config.DefaultBoolean(false)
    @Config.Name("Auto-Tick Needs Stats")
    public static boolean autoTickNeedsStats = false;

    @Config.Comment("The growth stat a seed needs for auto-tick, when \"Auto-Tick Needs Stats\" is on.")
    @Config.DefaultInt(31)
    @Config.RangeInt(min = 1, max = 31)
    @Config.Name("Auto-Tick Minimum Growth")
    public static int autoTickMinGrowth = 31;

    @Config.Comment("The gain stat a seed needs for auto-tick, when \"Auto-Tick Needs Stats\" is on.")
    @Config.DefaultInt(31)
    @Config.RangeInt(min = 1, max = 31)
    @Config.Name("Auto-Tick Minimum Gain")
    public static int autoTickMinGain = 31;

    @Config.Comment("The resistance stat a seed needs for auto-tick, when \"Auto-Tick Needs Stats\" is on.")
    @Config.DefaultInt(31)
    @Config.RangeInt(min = 1, max = 31)
    @Config.Name("Auto-Tick Minimum Resistance")
    public static int autoTickMinResistance = 31;

    @Config.Comment("Show a button by Inventory BogoSorter's sort buttons (or in the corner of chests and the inventory without it) that adds the crops of the scanned seeds there to the journal.")
    @Config.DefaultBoolean(true)
    @Config.Name("Scan Button in Inventories")
    public static boolean scanButton = true;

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

    @Config.Comment("Mark the crops of the Notable Crops list (Recommended tab) with a small golden dot in the corner of their icons, on every page.")
    @Config.DefaultBoolean(true)
    @Config.Name("Mark Notable Crops")
    public static boolean markNotable = true;
}
