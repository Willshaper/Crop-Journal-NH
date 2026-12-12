package com.cultivate.cropjournal.client.gui;

import java.util.ArrayDeque;
import java.util.Deque;

import com.cultivate.cropjournal.breeding.FarmMath;
import com.cultivate.cropjournal.breeding.Planner;
import com.cultivate.cropjournal.data.BiomeInfo;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Notable;

/** What the journal window shows, kept between openings until the game closes. */
final class State {

    JournalScreen.Tab tab = JournalScreen.Tab.CROPS;
    /** The tab the gear button goes back to. */
    JournalScreen.Tab beforeSettings = JournalScreen.Tab.CROPS;
    /** The crop whose page the Crops tab shows, or null for the grid. */
    CropInfo detail;
    /** Where the crop pages shown were opened from, the last first, for the page's back link. */
    final Deque<Place> back = new ArrayDeque<>();
    CropInfo pathTarget;
    /** How the Pathfinder picks the way to each crop. */
    Planner.Route route = Planner.Route.FASTEST;
    CropInfo biomeCrop;
    /** The Biomes table is sorted by name instead of by how many crops each biome helps. */
    boolean biomesByName;
    /** Goes up on every change of what is shown. */
    int revision;

    // The Crops grid's filters: indexes into each filter's choices, 0 for "any".
    int status;
    int tier;
    int pool;
    int soil;
    int subSoil;
    int special;
    /** The filter whose choices are shown (1 to 6), or 0. */
    int openFilter;
    /** The number field being typed into (Farm Sim or settings), and what is typed so far. */
    String editField;
    String editText = "";

    /** What the Recommended tab shows. */
    Recommend recommend = Recommend.READY;
    Planner.Sort sort = Planner.Sort.FEWEST_UNWANTED;
    /** The power tier of notable crops shown, or null for every tier. */
    Notable.Tier notableTier;
    /** The notable entry the mouse was on last, which the box under the list describes. */
    Notable.Entry notableShown;
    /** The settings page lists every journal backup instead of the newest few. */
    boolean allBackups;

    enum Recommend {
        READY,
        POOLS,
        NOTABLE
    }

    // The Farm Sim tab.
    CropInfo farmCrop;
    final FarmMath.Settings farm = new FarmMath.Settings();
    /** Index into {@link BiomeInfo#all()}, or -1 for the crop's best biome. */
    int farmBiome = -1;
    /** Index into {@link FarmMath#moduleTags()} plus one per environment module, 0 for none. */
    final int[] farmModules = new int[FarmMath.MAX_EEU];
    int farmAmps;
    boolean biomePicker;
    /** The biome picker lists every biome, grouped by bonus, instead of the crop's top five. */
    boolean farmAllBiomes;
    /** Farm Sim shows a Crop Manager field instead of the Industrial Farm. */
    boolean farmField;
    final FarmMath.Field field = new FarmMath.Field();

    void changed() {
        this.revision++;
    }

    /** A page to go back to: a tab, the crop page it showed (null for none) and how far it was scrolled. */
    static final class Place {

        final JournalScreen.Tab tab;
        final CropInfo detail;
        final int scroll;

        Place(JournalScreen.Tab tab, CropInfo detail, int scroll) {
            this.tab = tab;
            this.detail = detail;
            this.scroll = scroll;
        }
    }
}
