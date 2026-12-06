package com.cultivate.cropjournal.data;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.util.StatCollector;

import com.gtnewhorizon.cropsnh.api.ICropCard;
import com.gtnewhorizon.cropsnh.api.ICropMutation;
import com.gtnewhorizon.cropsnh.api.IMutationPool;
import com.gtnewhorizon.cropsnh.farming.registries.CropRegistry;
import com.gtnewhorizon.cropsnh.farming.registries.MutationRegistry;

/**
 * Every CropsNH crop with its pools and fixed recipes, read from CropsNH's registries the first time the journal
 * needs them. CropsNH registers crops and mutations on both sides, so the client has all of them.
 */
public final class Crops {

    private static Crops instance;

    private final List<CropInfo> all = new ArrayList<>();
    private final Map<ICropCard, CropInfo> byCard = new IdentityHashMap<>();
    private final Map<String, CropInfo> byId = new HashMap<>();
    private final List<IMutationPool> pools = new ArrayList<>();
    private final Map<IMutationPool, List<CropInfo>> poolMembers = new IdentityHashMap<>();
    private final List<ICropMutation> mutations = new ArrayList<>();
    private Conditions conditions;

    private Crops() {
        List<ICropCard> cards = new ArrayList<>(CropRegistry.instance.getAllInRegistrationOrder());
        cards.removeIf(ICropCard::hideFromNEI);
        cards.sort(Comparator.comparing(c -> StatCollector.translateToLocal(c.getUnlocalizedName())));
        for (ICropCard card : cards) {
            CropInfo info = new CropInfo(card, this.all.size());
            this.all.add(info);
            this.byCard.put(card, info);
            this.byId.put(info.id, info);
        }
        for (IMutationPool pool : MutationRegistry.instance.getMutationPools()) {
            List<CropInfo> members = new ArrayList<>();
            for (ICropCard card : pool.getMembers()) {
                CropInfo info = this.byCard.get(card);
                if (info != null) {
                    members.add(info);
                    info.pools.add(pool);
                }
            }
            members.sort(Comparator.comparing(CropInfo::name));
            this.pools.add(pool);
            this.poolMembers.put(pool, Collections.unmodifiableList(members));
        }
        this.pools.sort(Comparator.comparing(Crops::poolName));
        for (CropInfo info : this.all) {
            info.pools.sort(Comparator.comparing(Crops::poolName));
        }
        for (ICropMutation mutation : MutationRegistry.instance.getDeterministicMutations()) {
            CropInfo output = this.byCard.get(mutation.getOutput());
            if (output == null) continue;
            this.mutations.add(mutation);
            output.bredFrom.add(mutation);
            for (ICropCard parent : mutation.getParents()) {
                CropInfo info = this.byCard.get(parent);
                if (info != null && !info.breedsInto.contains(mutation)) info.breedsInto.add(mutation);
            }
        }
    }

    /** The catalog, built on first use (after CropsNH has finished loading). */
    public static Crops get() {
        if (instance == null) instance = new Crops();
        return instance;
    }

    /** Every crop, sorted by name. */
    public List<CropInfo> all() {
        return Collections.unmodifiableList(this.all);
    }

    public CropInfo of(ICropCard card) {
        return card == null ? null : this.byCard.get(card);
    }

    public CropInfo byId(String id) {
        return this.byId.get(id);
    }

    public List<IMutationPool> pools() {
        return Collections.unmodifiableList(this.pools);
    }

    public List<CropInfo> members(IMutationPool pool) {
        List<CropInfo> members = this.poolMembers.get(pool);
        return members == null ? Collections.emptyList() : members;
    }

    public Collection<ICropMutation> mutations() {
        return Collections.unmodifiableList(this.mutations);
    }

    public List<CropInfo> parents(ICropMutation mutation) {
        List<CropInfo> parents = new ArrayList<>();
        for (ICropCard card : mutation.getParents()) {
            CropInfo info = this.byCard.get(card);
            if (info != null) parents.add(info);
        }
        return parents;
    }

    /** The topsoil, sub-soil and light choices for a cross crop stick, built on first use. */
    public Conditions conditions() {
        if (this.conditions == null) this.conditions = new Conditions(this);
        return this.conditions;
    }

    public static String poolName(IMutationPool pool) {
        return StatCollector.translateToLocal(pool.getUnlocalisedName());
    }
}
