package com.cultivate.cropjournal.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.StatCollector;

import com.cultivate.cropjournal.client.gui.JournalScreen;
import com.cultivate.cropjournal.data.CropInfo;
import com.cultivate.cropjournal.data.Crops;
import com.cultivate.cropjournal.journal.Journal;

/**
 * {@code /cropjournal} opens the journal, {@code /cropjournal <crop>} a crop's page, and
 * {@code /cropjournal add|remove <crop>} ticks a crop on or off. Crops go by id or name.
 */
final class JournalCommand extends CommandBase {

    private static final String ADD = "add";
    private static final String REMOVE = "remove";

    @Override
    public String getCommandName() {
        return "cropjournal";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "cropjournal.command.usage";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 0;
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0) {
            JournalScreen.open(null);
            return;
        }
        boolean add = ADD.equalsIgnoreCase(args[0]);
        boolean remove = REMOVE.equalsIgnoreCase(args[0]);
        String name = join(args, add || remove ? 1 : 0);
        if (name.isEmpty()) {
            JournalActions.chat(StatCollector.translateToLocal(getCommandUsage(sender)));
            return;
        }
        CropInfo crop = find(name);
        if (crop == null) {
            JournalActions.chat(StatCollector.translateToLocalFormatted("cropjournal.command.unknown", name));
        } else if (add) {
            JournalActions.add(crop, true);
        } else if (remove) {
            boolean removed = Journal.get()
                .remove(crop);
            JournalActions.chat(
                StatCollector.translateToLocalFormatted(
                    removed ? "cropjournal.command.removed" : "cropjournal.command.notThere",
                    crop.name()));
        } else {
            JournalScreen.open(crop);
        }
    }

    @Override
    @SuppressWarnings("rawtypes")
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.add(ADD);
            options.add(REMOVE);
        }
        if (args.length == 1
            || args.length == 2 && (ADD.equalsIgnoreCase(args[0]) || REMOVE.equalsIgnoreCase(args[0]))) {
            for (CropInfo crop : Crops.get()
                .all()) options.add(crop.id);
        }
        return getListOfStringsMatchingLastWord(args, options.toArray(new String[0]));
    }

    private static String join(String[] args, int from) {
        StringBuilder text = new StringBuilder();
        for (int i = from; i < args.length; i++) {
            if (text.length() > 0) text.append(' ');
            text.append(args[i]);
        }
        return text.toString();
    }

    /** The crop with this id or name, or the only one whose name contains it. */
    private static CropInfo find(String text) {
        if (text.isEmpty()) return null;
        CropInfo byId = Crops.get()
            .byId(text);
        if (byId != null) return byId;
        String wanted = text.toLowerCase(Locale.ROOT);
        CropInfo partial = null;
        int partials = 0;
        for (CropInfo crop : Crops.get()
            .all()) {
            String name = crop.name()
                .toLowerCase(Locale.ROOT);
            if (name.equals(wanted)) return crop;
            if (name.contains(wanted)) {
                partial = crop;
                partials++;
            }
        }
        return partials == 1 ? partial : null;
    }
}
