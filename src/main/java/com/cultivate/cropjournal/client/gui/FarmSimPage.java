package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.cycle;
import static com.cultivate.cropjournal.client.gui.JournalScreen.duration;
import static com.cultivate.cropjournal.client.gui.JournalScreen.percent;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.IntConsumer;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import org.lwjgl.input.Keyboard;

import com.cultivate.cropjournal.breeding.FarmMath;
import com.cultivate.cropjournal.data.BiomeInfo;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.gtnewhorizon.cropsnh.tileentity.multi.MTEIndustrialFarm;

import gregtech.api.enums.GTValues;
import gregtech.api.enums.VoltageIndex;

/** The Farm Sim tab: an Industrial Farm full of one crop, with the player's choice of tier, upgrades and biome. */
final class FarmSimPage {

    private static final int MAX_DIGITS = 4;
    private static final int[] AMPS = { 1, 2, 4, 16, 64, 256, 1024, 4096, 16384 };
    private static final int SHIFT_STEP = 10;
    private static final int LABEL_WIDTH = 90;
    private static final double TICKS_PER_SECOND = 20.0;
    /** The amperage of the energy hatch in the wiki's optimal setups from ZPM up. */
    private static final int OPTIMAL_AMPS = 64;
    private static final int OPTIMAL_MAX_GAU = 3;
    /** The biome picker: how far in from the edge, how many columns, and how many biomes before "Show all". */
    private static final int BIOME_INDENT = 12;
    private static final int BIOME_COLUMNS = 3;
    private static final int BIOME_TOP = 5;
    private static final int FERTILIZER_GAP = 8;
    /** Amounts under this show a decimal. */
    private static final double SMALL_AMOUNT = 10.0;

    private FarmSimPage() {}

    /** Back to Farm Sim's crop list, to pick another crop. */
    private static void pickAnother() {
        STATE.farmCrop = null;
        STATE.farmFrom = null;
        STATE.changed();
    }

    static void build(JournalScreen screen, Doc doc) {
        CropInfo crop = STATE.farmCrop;
        if (crop == null) {
            chooser(screen, doc);
            return;
        }
        FarmMath.Settings s = STATE.farm;
        clamp(s);
        s.biome = STATE.farmBiome >= 0 && STATE.farmBiome < BiomeInfo.all()
            .size() ? BiomeInfo.all()
                .get(STATE.farmBiome) : bestBiome(crop);
        for (int i = 0; i < FarmMath.MAX_EEU; i++) {
            int index = STATE.farmModules[i];
            s.modules[i] = index > 0 && index <= FarmMath.moduleTags()
                .size() ? FarmMath.moduleTags()
                    .get(index - 1) : null;
        }
        s.amps = AMPS[Math.floorMod(STATE.farmAmps, AMPS.length)];

        State.Place from = STATE.farmFrom;
        if (from == null) {
            doc.link(tr("farm.change"), FarmSimPage::pickAnother);
        } else {
            doc.link(JournalScreen.backLabel(from), () -> {
                STATE.farmFrom = null;
                screen.returnTo(from);
            });
            doc.word("·", Style.DETAIL);
            doc.link(tr("pickAnother"), FarmSimPage::pickAnother);
        }
        doc.newline();
        screen.cropIcon(doc, crop);
        doc.word(crop.name(), Style.HEADING);
        doc.newline();
        doc.text(tr("farm.explain"), Style.DETAIL);
        doc.newline();

        doc.chip(tr("farm.modeFarm"), !STATE.farmField, button -> setField(false));
        doc.chip(tr("farm.modeField"), STATE.farmField, button -> setField(true))
            .tip(tr("farm.modeFieldTip"));
        doc.newline();
        if (STATE.farmField) {
            field(doc, crop, s);
            return;
        }

        doc.section(tr("farm.settings"));
        doc.label(tr("farm.tier"), Style.DETAIL, LABEL_WIDTH);
        doc.button("-", () -> step(d -> s.tier += d >= 0 ? 1 : -1, -1));
        doc.word(GTValues.VN[s.tier], Style.TEXT);
        doc.button("+", () -> step(d -> s.tier += d >= 0 ? 1 : -1, 1));
        doc.space(6);
        doc.accentButton(tr("farm.optimal"), () -> optimal(crop, s))
            .tip(tr("farm.optimalTip"));
        doc.newline();
        typed(
            doc,
            "seeds",
            tr("farm.seeds"),
            s.seeds,
            "/ " + FarmMath.capacity(s.tier),
            d -> s.seeds += d,
            v -> s.seeds = v);
        typed(doc, "growth", tr("farm.growth"), s.growth, "", d -> s.growth += d, v -> s.growth = v);
        typed(doc, "gain", tr("farm.gain"), s.gain, "", d -> s.gain += d, v -> s.gain = v);
        doc.word(
            tr("farm.slots", s.upgrades(), FarmMath.slots(s.tier)),
            s.upgrades() > FarmMath.slots(s.tier) ? Style.BAD : Style.DETAIL);
        doc.newline();
        stepper(doc, tr("farm.gau"), String.valueOf(s.gau), d -> s.gau += d >= 0 ? 1 : -1);
        stepper(doc, tr("farm.fu"), s.fu + " / " + FarmMath.MAX_FU, d -> s.fu += d >= 0 ? 1 : -1);
        stepper(doc, tr("farm.ahu"), s.ahu + " / " + FarmMath.MAX_AHU, d -> s.ahu += d >= 0 ? 1 : -1);
        stepper(doc, tr("farm.eeu"), s.eeu + " / " + FarmMath.MAX_EEU, d -> s.eeu += d >= 0 ? 1 : -1);
        if (s.tier >= FarmMath.OC_MIN_TIER || s.ocgau > 0) {
            stepper(doc, tr("farm.ocgau"), s.ocgau + " / " + FarmMath.MAX_OCGAU, d -> s.ocgau += d >= 0 ? 1 : -1);
        }
        for (int i = 0; i < s.eeu; i++) {
            int slot = i;
            BiomeDictionary.Type tag = s.modules[i];
            doc.word(tr("farm.module", i + 1), Style.DETAIL);
            doc.chip(tag == null ? tr("farm.moduleNone") : BiomeInfo.tagName(tag), tag != null, button -> {
                STATE.farmModules[slot] = cycle(
                    STATE.farmModules[slot],
                    FarmMath.moduleTags()
                        .size() + 1,
                    button);
                STATE.changed();
            })
                .tip(tr("filter.tip"));
            doc.newline();
        }
        if (s.ocgau > 0) {
            stepper(doc, tr("farm.hatch"), GTValues.VN[s.hatchTier], d -> s.hatchTier += d >= 0 ? 1 : -1);
            doc.word(tr("farm.amps"), Style.DETAIL);
            doc.chip(s.amps + "A", true, button -> {
                STATE.farmAmps = cycle(STATE.farmAmps, AMPS.length, button);
                STATE.changed();
            });
            doc.newline();
        }
        doc.word(tr("farm.fertilizer"), Style.DETAIL);
        doc.chip(tr(s.fertilizer || s.fu > 0 ? "farm.on" : "farm.off"), s.fertilizer || s.fu > 0, button -> {
            s.fertilizer = !s.fertilizer;
            STATE.changed();
        });
        doc.newline();
        biome(doc, crop, s);

        results(doc, crop, FarmMath.simulate(crop, s), s.fu > 0);
    }

    private static void setField(boolean field) {
        STATE.farmField = field;
        STATE.editField = null;
        STATE.changed();
    }

    /**
     * The GTNH wiki's optimal Industrial Farm setup for the seed bed tier (Industrial Farm, Optimal Configurations):
     * a full bed of 31/31 seeds and fertilizer; a Fertilizer Unit, up to three Growth Acceleration Units below ZPM
     * and an Environmental Enhancement Unit at LuV; from ZPM on two Environmental Enhancement Units, two Advanced
     * Harvesting Units and an Overclocked Growth Acceleration Unit with a 64A hatch of the bed's tier. The
     * environment modules get tags the crop likes.
     */
    private static void optimal(CropInfo crop, FarmMath.Settings s) {
        int tier = s.tier;
        s.seeds = FarmMath.capacity(tier);
        s.growth = FarmMath.MAX_STAT;
        s.gain = FarmMath.MAX_STAT;
        s.fertilizer = true;
        s.fu = 1;
        if (tier >= VoltageIndex.ZPM) {
            s.gau = 0;
            s.eeu = 2;
            s.ahu = 2;
            s.ocgau = 1;
            s.hatchTier = tier;
            for (int i = 0; i < AMPS.length; i++) if (AMPS[i] == OPTIMAL_AMPS) STATE.farmAmps = i;
        } else {
            s.gau = Math.max(0, Math.min(OPTIMAL_MAX_GAU, tier - VoltageIndex.MV));
            s.eeu = tier >= VoltageIndex.LuV ? 1 : 0;
            s.ahu = 0;
            s.ocgau = 0;
        }
        List<BiomeDictionary.Type> moduleTags = FarmMath.moduleTags();
        int module = 0;
        Arrays.fill(STATE.farmModules, 0);
        for (BiomeDictionary.Type tag : moduleTags) {
            if (module < s.eeu && crop.likedTags.contains(tag))
                STATE.farmModules[module++] = moduleTags.indexOf(tag) + 1;
        }
        STATE.editField = null;
        STATE.changed();
    }

    /** A field of crop sticks harvested by a Crop Manager. */
    private static void field(Doc doc, CropInfo crop, FarmMath.Settings s) {
        FarmMath.Field f = STATE.field;
        f.tier = Math.max(FarmMath.MANAGER_MIN_TIER, Math.min(FarmMath.MANAGER_MAX_TIER, f.tier));
        int side = 2 * FarmMath.managerRadius(f.tier) + 1;
        int maxSticks = side * side * FarmMath.MANAGER_HEIGHT - 1;
        if (f.sticks > maxSticks) f.sticks = maxSticks;

        doc.section(tr("field.settings"));
        stepper(doc, tr("field.tier"), GTValues.VN[f.tier], d -> f.tier += d >= 0 ? 1 : -1);
        doc.indent(LABEL_WIDTH);
        doc.text(tr("field.range", side, side, FarmMath.MANAGER_HEIGHT), Style.HINT);
        doc.indent(0);
        doc.newline();
        typed(
            doc,
            "sticks",
            tr("field.sticks"),
            f.sticks(),
            "",
            d -> f.sticks = Math.max(0, f.sticks() + d),
            v -> f.sticks = v);
        if (f.sticks >= 0) {
            doc.indent(LABEL_WIDTH);
            doc.link(tr("field.fullLayer", FarmMath.fullLayer(f.tier)), () -> {
                f.sticks = -1;
                STATE.changed();
            });
            doc.indent(0);
            doc.newline();
        }
        typed(doc, "growth", tr("farm.growth"), s.growth, "", d -> s.growth += d, v -> s.growth = v);
        typed(doc, "gain", tr("farm.gain"), s.gain, "", d -> s.gain += d, v -> s.gain = v);
        onOff(doc, tr("field.water"), f.water, () -> f.water = !f.water);
        onOff(doc, tr("field.fertilizer"), f.fertilizer, () -> f.fertilizer = !f.fertilizer);
        onOff(doc, tr("field.sky"), f.sky, () -> f.sky = !f.sky);
        biome(doc, crop, s);

        FarmMath.FieldResult result = FarmMath.simulateField(crop, s, f);
        doc.section(tr("farm.results"));
        for (String problem : result.problems) {
            if ("field.problem.subSoil".equals(problem)) {
                for (var rule : crop.subSoils) DetailPage.subSoil(doc, rule, "field.problem.subSoil");
            } else {
                doc.text(tr(problem, crop.lightText()), "field.problem.light".equals(problem) ? Style.WARN : Style.BAD);
                doc.newline();
            }
        }
        doc.text(tr("field.nutrients", result.nutrients, result.progressPerTick));
        doc.newline();
        if (result.grows()) {
            doc.text(tr("field.harvest", duration(result.secondsPerHarvest)));
            doc.newline();
            if (!result.drops.isEmpty()) {
                doc.word(tr("field.drops", f.sticks()), Style.DETAIL);
                doc.newline();
                for (FarmMath.Drop drop : result.drops) {
                    doc.item(drop.stack);
                    doc.word(String.format(Locale.ROOT, "%,.1f", drop.perHour), Style.TEXT);
                    doc.space(8);
                }
                doc.newline();
            }
        }
        doc.text(tr("field.power", String.format(Locale.ROOT, "%,.1f", result.eut), GTValues.VN[f.tier]), Style.DETAIL);
        doc.newline();
        if (result.waterLitersPerHour > 0) {
            doc.text(
                tr("field.waterUse", String.format(Locale.ROOT, "%,.0f", result.waterLitersPerHour)),
                Style.DETAIL);
            doc.newline();
        }
        if (result.fertilizerPotencyPerHour > 0) {
            fertilizers(
                doc,
                result.fertilizers,
                tr("field.fertilizerPotency", String.format(Locale.ROOT, "%,.0f", result.fertilizerPotencyPerHour)));
        }
        doc.text(tr("field.weeds"), Style.HINT);
        doc.newline();
    }

    /** "Label: [Yes]" that flips a setting. */
    private static void onOff(Doc doc, String label, boolean value, Runnable flip) {
        doc.label(label, Style.DETAIL, LABEL_WIDTH);
        doc.chip(tr(value ? "farm.on" : "farm.off"), value, button -> {
            flip.run();
            STATE.changed();
        });
        doc.newline();
    }

    private static void chooser(JournalScreen screen, Doc doc) {
        String search = screen.search();
        doc.text(tr("farm.pick"), Style.DETAIL);
        doc.newline();
        for (CropInfo crop : Crops.get()
            .all()) {
            if (!search.isEmpty() && !crop.searchText()
                .contains(search)) continue;
            screen.cropBadge(doc, crop)
                .onClick(() -> {
                    STATE.farmCrop = crop;
                    STATE.changed();
                });
        }
    }

    /**
     * "Biome: Jungle (+28) change"; opened, chips for the crop's best biome and the one the player stands in, then the
     * crop's top five biomes, or every biome grouped by bonus.
     */
    private static void biome(Doc doc, CropInfo crop, FarmMath.Settings s) {
        BiomeGenBase here = BiomeInfo.current();
        doc.word(tr("farm.biome"), Style.DETAIL);
        String name = s.biome == null ? tr("farm.biomeNone") : s.biome.biomeName;
        if (STATE.farmBiome < 0) name = tr("farm.biomeBest", name);
        doc.word(name, Style.TEXT);
        if (s.biome != null) doc.word("(+" + BiomeInfo.bonus(crop, s.biome) + ")", Style.GOOD);
        if (s.biome != null && s.biome == here) doc.word(tr("farm.biomeHereNote"), Style.HINT);
        doc.link(tr(STATE.biomePicker ? "farm.biomeDone" : "farm.biomeChange"), () -> {
            STATE.biomePicker = !STATE.biomePicker;
            STATE.changed();
        });
        doc.newline();
        if (!STATE.biomePicker) return;

        doc.indent(BIOME_INDENT);
        BiomeGenBase best = bestBiome(crop);
        if (best != null) {
            doc.chip(
                tr("farm.biomeBestChip", best.biomeName, BiomeInfo.bonus(crop, best)),
                STATE.farmBiome < 0,
                button -> pickBiome(-1));
        }
        int hereIndex = here == null ? -1
            : BiomeInfo.all()
                .indexOf(here);
        if (hereIndex >= 0) {
            doc.chip(
                tr("farm.biomeHere", here.biomeName, BiomeInfo.bonus(crop, here)),
                STATE.farmBiome == hereIndex,
                button -> pickBiome(hereIndex));
        }
        doc.newline();

        List<BiomeChoice> choices = biomeChoices(crop);
        int column = (doc.lineWidth() - BIOME_INDENT) / BIOME_COLUMNS;
        if (STATE.farmAllBiomes) {
            int start = 0;
            while (start < choices.size()) {
                int bonus = choices.get(start).bonus;
                int end = start;
                while (end < choices.size() && choices.get(end).bonus == bonus) end++;
                doc.word("+" + bonus, Style.GOOD);
                doc.word(tr(end - start == 1 ? "farm.biomeCountOne" : "farm.biomeCount", end - start), Style.DETAIL);
                doc.newline();
                for (int i = start; i < end; i++) {
                    biomeCell(doc, crop, s, choices.get(i), (i - start) % BIOME_COLUMNS, column, false);
                }
                doc.newline();
                start = end;
            }
            doc.link(tr("farm.biomeShowTop", BIOME_TOP), () -> showAllBiomes(false));
        } else {
            doc.word(tr("farm.biomeTop", BIOME_TOP), Style.DETAIL);
            doc.newline();
            for (int i = 0; i < Math.min(BIOME_TOP, choices.size()); i++) {
                biomeCell(doc, crop, s, choices.get(i), i % BIOME_COLUMNS, column, true);
            }
            doc.newline();
            if (choices.size() > BIOME_TOP) {
                doc.link(tr("farm.biomeShowAll", choices.size()), () -> showAllBiomes(true));
            }
        }
        doc.indent(0);
        doc.newline();
    }

    /** A biome in the picker, with its bonus for the crop and its place in {@link BiomeInfo#all()}. */
    private static final class BiomeChoice {

        final BiomeGenBase biome;
        final int bonus;
        final int index;

        BiomeChoice(BiomeGenBase biome, int bonus, int index) {
            this.biome = biome;
            this.bonus = bonus;
            this.index = index;
        }
    }

    /** Every biome, the best for the crop first, with same-named biomes of the same bonus listed once. */
    private static List<BiomeChoice> biomeChoices(CropInfo crop) {
        List<BiomeChoice> choices = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        List<BiomeGenBase> all = BiomeInfo.all();
        for (int i = 0; i < all.size(); i++) {
            BiomeGenBase biome = all.get(i);
            int bonus = BiomeInfo.bonus(crop, biome);
            if (seen.add(biome.biomeName + '\n' + bonus)) choices.add(new BiomeChoice(biome, bonus, i));
        }
        choices.sort(Comparator.comparingInt((BiomeChoice choice) -> -choice.bonus));
        return choices;
    }

    /** One biome in the picker's columns: its name, which picks it, and its bonus when asked for. */
    private static void biomeCell(Doc doc, CropInfo crop, FarmMath.Settings s, BiomeChoice choice, int col, int column,
        boolean showBonus) {
        if (col == 0) doc.newline();
        int left = BIOME_INDENT + col * column;
        int nameWidth = column - (showBonus ? doc.textWidth("+00") + Doc.SPACING : 0) - 2 * Doc.SPACING;
        doc.at(left);
        boolean chosen = s.biome != null && s.biome.biomeName.equals(choice.biome.biomeName)
            && BiomeInfo.bonus(crop, s.biome) == choice.bonus;
        if (chosen) {
            doc.fitted(choice.biome.biomeName, Style.HEADING, nameWidth);
        } else {
            doc.fittedLink(choice.biome.biomeName, nameWidth, () -> pickBiome(choice.index));
        }
        if (showBonus) {
            doc.at(left + nameWidth + Doc.SPACING);
            doc.word("+" + choice.bonus, Style.GOOD);
        }
    }

    private static void showAllBiomes(boolean all) {
        STATE.farmAllBiomes = all;
        STATE.changed();
    }

    private static void pickBiome(int index) {
        STATE.farmBiome = index;
        STATE.biomePicker = false;
        STATE.changed();
    }

    private static void results(Doc doc, CropInfo crop, FarmMath.Result result, boolean fertilizerUnit) {
        doc.section(tr("farm.results"));
        for (String problem : result.problems) {
            if ("farm.problem.subSoil".equals(problem)) {
                for (var rule : crop.subSoils) DetailPage.subSoil(doc, rule, "farm.problem.subSoil");
            } else {
                doc.text(
                    tr(problem, GTValues.VN[Math.max(0, Math.min(GTValues.VN.length - 1, crop.seedBedTier))]),
                    Style.BAD);
                doc.newline();
            }
        }
        doc.text(tr("farm.nutrients", result.nutrients, result.growthRate));
        doc.newline();
        if (result.grows()) {
            double secondsPerHarvest = MTEIndustrialFarm.CYCLE_DURATION / TICKS_PER_SECOND / result.progressPerCycle;
            doc.text(tr("farm.progress", percent(result.progressPerCycle), duration(secondsPerHarvest)));
            doc.newline();
            doc.word(tr("farm.drops"), Style.DETAIL);
            doc.newline();
            for (FarmMath.Drop drop : result.drops) {
                doc.item(drop.stack);
                doc.word(String.format(Locale.ROOT, "%,.1f", drop.perHour), Style.TEXT);
                doc.space(8);
            }
            doc.newline();
        }
        doc.text(
            tr("farm.power", String.format(Locale.ROOT, "%,d", result.eut), tierOf(result.eut), result.overclocks),
            Style.DETAIL);
        doc.newline();
        if (result.waterLiters > 0) {
            doc.text(
                tr(
                    "farm.water",
                    String.format(Locale.ROOT, "%,d", result.waterLiters),
                    String.format(Locale.ROOT, "%,.0f", result.waterLiters * FarmMath.CYCLES_PER_HOUR)),
                Style.DETAIL);
            doc.newline();
        }
        if (result.fertilizerPotency > 0) {
            fertilizers(
                doc,
                result.fertilizers,
                tr("farm.fertilizerPotency", String.format(Locale.ROOT, "%,d", result.fertilizerPotency)));
            doc.text(tr(fertilizerUnit ? "farm.fertilizerUnit" : "farm.fertilizerFluid"), Style.HINT);
            doc.newline();
        }
    }

    /**
     * Each fertilizer's icon and how much of it goes in an hour when it is the only kind fed, under a label that
     * gives the potency needed as tooltip.
     */
    private static void fertilizers(Doc doc, List<FarmMath.FertilizerUse> uses, String potency) {
        if (uses.isEmpty()) {
            doc.text(potency, Style.DETAIL);
            doc.newline();
            return;
        }
        doc.word(tr("farm.fertilizerUse"), Style.DETAIL)
            .tip(potency);
        doc.newline();
        for (FarmMath.FertilizerUse use : uses) {
            String amount = amount(use.perHour) + (use.kind.fluid ? " L" : "");
            if (!doc.fits(Doc.ICON + Doc.SPACING + doc.textWidth(amount))) doc.newline();
            Doc.Element icon = doc.item(use.kind.icon);
            Doc.Element word = doc.word(amount, use.nutrientsLost > 0 ? Style.WARN : Style.TEXT);
            if (use.nutrientsLost > 0) {
                String warning = tr("field.fertilizerLow", use.low, use.high, use.nutrientsLost);
                icon.tip(warning);
                word.tip(warning);
            }
            doc.space(FERTILIZER_GAP);
        }
        doc.newline();
    }

    /** "1,234" for big amounts, "2.5" for small ones. */
    private static String amount(double value) {
        return String.format(Locale.ROOT, value < SMALL_AMOUNT ? "%,.1f" : "%,.0f", value);
    }

    /** "IV": the lowest voltage tier that carries this much. */
    private static String tierOf(long eut) {
        for (int tier = 0; tier < GTValues.V.length; tier++) {
            if (GTValues.V[tier] >= eut) return GTValues.VN[tier];
        }
        return GTValues.VN[GTValues.VN.length - 1];
    }

    private static BiomeGenBase bestBiome(CropInfo crop) {
        BiomeGenBase best = null;
        int bestBonus = -1;
        for (BiomeGenBase biome : BiomeInfo.all()) {
            int bonus = BiomeInfo.bonus(crop, biome);
            if (bonus > bestBonus) {
                best = biome;
                bestBonus = bonus;
            }
        }
        return best;
    }

    /** "Label: [-] value [+]"; shift-click steps by ten where that makes sense. */
    private static void stepper(Doc doc, String label, String value, IntConsumer change) {
        doc.label(label, Style.DETAIL, LABEL_WIDTH);
        doc.button("-", () -> step(change, -1));
        doc.word(value, Style.TEXT);
        doc.button("+", () -> step(change, 1));
        doc.newline();
    }

    /** A stepper whose number can be clicked and typed, for values with many steps. */
    static void typed(Doc doc, String key, String label, int value, String suffix, IntConsumer change,
        IntConsumer set) {
        boolean editing = key.equals(STATE.editField);
        doc.label(label, Style.DETAIL, LABEL_WIDTH);
        doc.button("-", () -> step(change, -1));
        doc.field(editing ? STATE.editText + "_" : String.valueOf(value), editing)
            .onClick(() -> {
                STATE.editField = key;
                STATE.editText = "";
                STATE.changed();
            })
            .tip(tr("farm.typeTip"));
        if (!suffix.isEmpty()) doc.word(suffix, Style.TEXT);
        doc.button("+", () -> step(change, 1));
        doc.newline();
        if (editing) doc.onKey((character, keyCode) -> type(character, keyCode, set));
    }

    /** Typing into a number: digits, Backspace, Enter to set it, Escape to leave it. Takes every key meanwhile. */
    private static boolean type(char character, int keyCode, IntConsumer set) {
        if (keyCode == Keyboard.KEY_RETURN || keyCode == Keyboard.KEY_NUMPADENTER) {
            if (!STATE.editText.isEmpty()) set.accept(Integer.parseInt(STATE.editText));
            STATE.editField = null;
        } else if (keyCode == Keyboard.KEY_ESCAPE) {
            STATE.editField = null;
        } else if (keyCode == Keyboard.KEY_BACK) {
            if (!STATE.editText.isEmpty()) {
                STATE.editText = STATE.editText.substring(0, STATE.editText.length() - 1);
            }
        } else if (character >= '0' && character <= '9' && STATE.editText.length() < MAX_DIGITS) {
            STATE.editText += character;
        } else {
            return true;
        }
        STATE.changed();
        return true;
    }

    private static void step(IntConsumer change, int direction) {
        change.accept(GuiScreen.isShiftKeyDown() ? direction * SHIFT_STEP : direction);
        STATE.changed();
    }

    private static void clamp(FarmMath.Settings s) {
        s.tier = Math.max(FarmMath.MIN_TIER, Math.min(FarmMath.MAX_TIER, s.tier));
        s.seeds = Math.max(1, Math.min(FarmMath.capacity(s.tier), s.seeds));
        s.growth = Math.max(0, Math.min(FarmMath.MAX_STAT, s.growth));
        s.gain = Math.max(0, Math.min(FarmMath.MAX_STAT, s.gain));
        s.fu = Math.max(0, Math.min(FarmMath.MAX_FU, s.fu));
        s.ahu = Math.max(0, Math.min(FarmMath.MAX_AHU, s.ahu));
        s.eeu = Math.max(0, Math.min(FarmMath.MAX_EEU, s.eeu));
        s.ocgau = Math.max(0, Math.min(FarmMath.MAX_OCGAU, s.ocgau));
        s.gau = Math.max(0, Math.min(FarmMath.slots(s.tier), s.gau));
        s.hatchTier = Math.max(FarmMath.MIN_TIER, Math.min(GTValues.V.length - 1, s.hatchTier));
    }
}
