package com.cultivate.cropjournal.client.gui;

import static com.cultivate.cropjournal.client.gui.JournalScreen.STATE;
import static com.cultivate.cropjournal.client.gui.JournalScreen.percent;
import static com.cultivate.cropjournal.client.gui.JournalScreen.tr;

import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.util.IIcon;
import net.minecraft.world.biome.BiomeGenBase;
import net.minecraftforge.common.BiomeDictionary;

import org.lwjgl.input.Keyboard;

import com.cultivate.cropjournal.breeding.Breeder;
import com.cultivate.cropjournal.breeding.Planner;
import com.cultivate.cropjournal.client.JournalClient;
import com.cultivate.cropjournal.data.BiomeInfo;
import com.cultivate.cropjournal.data.Conditions;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.integration.NeiIntegration;
import com.cultivate.cropjournal.journal.Journal;
import com.gtnewhorizon.cropsnh.api.IBreedingRequirement;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.farming.requirements.SubSoilRequirement;

import gregtech.api.enums.GTValues;

/** One crop's page: where it grows, what it drops, how it is bred and how far the journal is from it. */
final class DetailPage {

    private static final int MAX_SUB_SOIL_ICONS = 8;
    private static final double CHANCE_SCALE = 10_000.0;

    private DetailPage() {}

    static void build(JournalScreen screen, Doc doc, CropInfo crop) {
        Journal journal = screen.journal();
        boolean has = journal.has(crop);

        doc.link(tr("detail.back"), () -> {
            STATE.detail = null;
            STATE.changed();
        })
            .tip(tr("detail.backTip"));
        doc.onKey((character, keyCode) -> {
            if (keyCode != Keyboard.KEY_BACK) return false;
            STATE.detail = null;
            STATE.changed();
            return true;
        });
        doc.newline();
        doc.crop(crop);
        doc.word(crop.name(), Style.HEADING);
        doc.word(tr("crop.tier", crop.tier), Style.DETAIL);
        doc.newline();
        if (has) {
            doc.chip(tr("detail.obtained"), true, button -> journal.remove(crop))
                .tip(tr("detail.removeTip"));
        } else {
            doc.accentButton(tr("detail.add"), () -> journal.add(crop));
            doc.button(tr("detail.findPath"), () -> screen.showPath(crop));
        }
        doc.button(tr("detail.farmSim"), () -> screen.showFarm(crop));
        doc.button(tr("detail.biomes"), () -> screen.showBiomes(crop));
        if (JournalClient.isNeiLoaded()) {
            doc.button(tr("detail.neiRecipes"), () -> NeiIntegration.showRecipes(crop.seed()));
            doc.button(tr("detail.neiUses"), () -> NeiIntegration.showUses(crop.seed()));
        }

        doc.section(tr("detail.growth"));
        for (IIcon stage : crop.stages()) doc.sprite(stage);
        doc.space(6);
        doc.word(tr("detail.seed"), Style.DETAIL);
        doc.item(crop.seed());
        doc.newline();

        grows(doc, crop);
        likes(doc, crop);
        drops(doc, crop);
        pools(screen, doc, crop);
        bredFrom(screen, doc, crop);
        fromJournal(screen, doc, crop, has);
        breedsInto(screen, doc, crop);
    }

    private static void grows(Doc doc, CropInfo crop) {
        doc.section(tr("detail.where"));
        doc.text(tr("detail.soil", crop.soilName()));
        doc.newline();
        for (SubSoilRequirement rule : crop.subSoils) subSoil(doc, rule, "detail.subsoil");
        if (crop.hasLightRule()) {
            doc.text(CropInfo.capitalize(crop.lightText()));
            doc.newline();
        }
        if (crop.machineOnlyHarvest) {
            doc.text(tr("detail.farmOnly"), Style.WARN);
            doc.newline();
        }
        doc.text(
            tr("detail.seedBed", GTValues.VN[Math.max(0, Math.min(GTValues.VN.length - 1, crop.seedBedTier))]),
            Style.DETAIL);
        doc.newline();
    }

    /** "Needs Iron block under it" and the blocks that count. */
    static void subSoil(Doc doc, SubSoilRequirement rule, String key) {
        doc.text(tr(key, CropInfo.subSoilName(rule)), Style.WARN);
        List<ItemStack> items = Conditions.commonFirst(rule.getItemsForNEI());
        for (int i = 0; i < Math.min(MAX_SUB_SOIL_ICONS, items.size()); i++) doc.item(items.get(i));
        if (items.size() > MAX_SUB_SOIL_ICONS) doc.word("+" + (items.size() - MAX_SUB_SOIL_ICONS), Style.DETAIL);
        doc.newline();
    }

    private static void likes(Doc doc, CropInfo crop) {
        doc.section(tr("detail.likes"));
        if (crop.likedTags.isEmpty()) {
            doc.text(tr("detail.likesNone"), Style.DETAIL);
        } else {
            StringBuilder tags = new StringBuilder();
            for (BiomeDictionary.Type tag : crop.likedTags) {
                if (tags.length() > 0) tags.append(", ");
                tags.append(BiomeInfo.tagName(tag));
            }
            doc.text(tags.toString());
        }
        doc.newline();
        BiomeGenBase here = BiomeInfo.current();
        if (here != null) {
            doc.text(tr("detail.here", here.biomeName, BiomeInfo.bonus(crop, here)), Style.DETAIL);
            doc.newline();
        }
    }

    private static void drops(Doc doc, CropInfo crop) {
        Map<ItemStack, Integer> drops = crop.drops();
        if (drops == null || drops.isEmpty()) return;
        doc.section(tr("detail.drops"));
        for (Map.Entry<ItemStack, Integer> drop : drops.entrySet()) {
            doc.item(drop.getKey());
            doc.word(percent(drop.getValue() / CHANCE_SCALE), Style.DETAIL);
            doc.space(6);
        }
        doc.newline();
    }

    private static void pools(JournalScreen screen, Doc doc, CropInfo crop) {
        if (crop.pools.isEmpty()) return;
        doc.section(tr("detail.pools"));
        for (IMutationPool pool : crop.pools) {
            int index = Crops.get()
                .pools()
                .indexOf(pool);
            doc.chip(Crops.poolName(pool), false, button -> {
                STATE.pool = index + 1;
                STATE.detail = null;
                screen.scrollToTop();
                STATE.changed();
            })
                .tip(
                    tr(
                        "detail.poolTip",
                        Crops.get()
                            .members(pool)
                            .size()));
        }
        doc.newline();
    }

    private static void bredFrom(JournalScreen screen, Doc doc, CropInfo crop) {
        doc.section(tr("detail.bredFrom"));
        if (crop.bredFrom.isEmpty()) {
            doc.text(tr(crop.pools.isEmpty() ? "detail.notBred" : "detail.onlyPools"), Style.DETAIL);
            doc.newline();
            return;
        }
        for (ICropMutation recipe : crop.bredFrom) {
            recipe(
                screen,
                doc,
                Crops.get()
                    .parents(recipe));
            if (Breeder.isMachineOnly(recipe)) {
                doc.word(tr("detail.cropBreeder", breederTier(crop)), Style.WARN);
            }
            doc.newline();
            for (IBreedingRequirement requirement : recipe.getRequirements()) {
                if (requirement instanceof SubSoilRequirement rule) {
                    doc.indent(12);
                    subSoil(doc, rule, "detail.recipeSubsoil");
                    doc.indent(0);
                }
            }
        }
    }

    /** The parents of a recipe as icons joined by "+". */
    static void recipe(JournalScreen screen, Doc doc, List<CropInfo> parents) {
        for (int i = 0; i < parents.size(); i++) {
            if (i > 0) doc.word("+", Style.DETAIL);
            screen.cropIcon(doc, parents.get(i));
        }
    }

    /** The Crop Breeder voltage its recipes need, as "LV". */
    static String breederTier(CropInfo crop) {
        int tier = crop.card.getMachineBreedingRecipeTier();
        return GTValues.VN[Math.max(1, Math.min(GTValues.VN.length - 1, tier))];
    }

    private static void fromJournal(JournalScreen screen, Doc doc, CropInfo crop, boolean has) {
        if (has) return;
        doc.section(tr("detail.fromJournal"));
        Planner.Plan plan = screen.plan();
        if (plan == null) {
            doc.text(tr("plan.working"), Style.DETAIL);
            doc.newline();
            return;
        }
        int wave = plan.wave(crop);
        if (wave < 0) {
            doc.text(tr("detail.outOfReach"), Style.DETAIL);
            doc.newline();
            return;
        }
        doc.text(wave == 1 ? tr("detail.oneStep") : tr("detail.steps", wave));
        doc.link(tr("detail.showPath"), () -> screen.showPath(crop));
        doc.newline();
        Planner.Method method = plan.method(crop);
        if (wave == 1 && method != null) {
            PathPage.tiles(doc, method);
            PathPage.method(screen, doc, method);
        }
    }

    private static void breedsInto(JournalScreen screen, Doc doc, CropInfo crop) {
        if (crop.breedsInto.isEmpty()) return;
        doc.section(tr("detail.breedsInto"));
        for (ICropMutation recipe : crop.breedsInto) {
            CropInfo output = Crops.get()
                .of(recipe.getOutput());
            if (output == null) continue;
            screen.cropIcon(doc, output)
                .tip(t -> {
                    StringBuilder parents = new StringBuilder();
                    for (CropInfo parent : Crops.get()
                        .parents(recipe)) {
                        if (parents.length() > 0) parents.append(" + ");
                        parents.append(parent.name());
                    }
                    t.addLine(Style.hint(tr("detail.recipeOf", parents)));
                });
        }
        doc.newline();
    }
}
