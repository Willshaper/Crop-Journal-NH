package com.cultivate.cropjournal.data;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.oredict.OreDictionary;

import com.cultivate.cropjournal.CropJournal;
import com.gtnewhorizon.cropsnh.api.IPotencyData;
import com.gtnewhorizon.cropsnh.farming.registries.FertilizerRegistry;
import com.gtnewhorizon.cropsnh.farming.registries.FluidPotencyRegistry;
import com.gtnewhorizon.cropsnh.farming.registries.ItemPotencyRegistry;

import gregtech.api.util.GTUtility;

/**
 * The fertilizers CropsNH registers, read from its registries so that any added by other mods show too: items that
 * Crop Managers and players put on crop sticks, fluids that Crop Managers and Industrial Farms take, and the one fluid
 * a farm with a Fertilization Unit takes.
 */
public final class Fertilizers {

    private static List<Kind> items;
    private static List<Kind> fluids;
    private static List<Kind> unitFluids;

    private Fertilizers() {}

    /** One fertilizer: the stack that shows it, whether it is a fluid, and what one use of it adds. */
    public static final class Kind {

        public final ItemStack icon;
        public final boolean fluid;
        public final IPotencyData potency;

        Kind(ItemStack icon, boolean fluid, IPotencyData potency) {
            this.icon = icon;
            this.fluid = fluid;
            this.potency = potency;
        }
    }

    public static List<Kind> items() {
        if (items == null) {
            items = new ArrayList<>();
            Object registry = registryField("itemRegistry");
            if (registry instanceof ItemPotencyRegistry itemRegistry) {
                itemRegistry.registry.getStream()
                    .forEach(entry -> {
                        if (entry.key == null || entry.value == null) return;
                        int meta = entry.meta == null || entry.meta == OreDictionary.WILDCARD_VALUE ? 0 : entry.meta;
                        items.add(new Kind(new ItemStack(entry.key, 1, meta), false, entry.value));
                    });
            }
            sort(items);
        }
        return items;
    }

    /** The fluids a Crop Manager, or an Industrial Farm without a Fertilization Unit, takes. */
    public static List<Kind> fluids() {
        if (fluids == null) {
            Object registry = registryField("fluidRegistry");
            fluids = registry instanceof FluidPotencyRegistry fluidRegistry ? fluidKinds(fluidRegistry.registry)
                : new ArrayList<>();
        }
        return fluids;
    }

    /** The fluids an Industrial Farm with a Fertilization Unit takes. */
    public static List<Kind> unitFluids() {
        if (unitFluids == null) unitFluids = fluidKinds(FertilizerRegistry.fertilizerUnitInstance.registry);
        return unitFluids;
    }

    private static List<Kind> fluidKinds(Map<Fluid, IPotencyData> registry) {
        List<Kind> kinds = new ArrayList<>();
        for (Map.Entry<Fluid, IPotencyData> entry : registry.entrySet()) {
            ItemStack icon = GTUtility.getFluidDisplayStack(entry.getKey());
            if (icon != null && entry.getValue() != null) kinds.add(new Kind(icon, true, entry.getValue()));
        }
        sort(kinds);
        return kinds;
    }

    /** Strongest first, so the list reads the same every time. */
    private static void sort(List<Kind> kinds) {
        kinds.sort(Comparator.comparing((Kind kind) -> kind.potency, Collections.reverseOrder()));
    }

    /** The item and fluid lists aren't public in {@link FertilizerRegistry}, only one lookup at a time. */
    private static Object registryField(String name) {
        try {
            Field field = FertilizerRegistry.class.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(FertilizerRegistry.instance);
        } catch (ReflectiveOperationException | RuntimeException e) {
            CropJournal.LOG.warn("could not read CropsNH's fertilizers", e);
            return null;
        }
    }
}
