# Crop Journal

A client-side collection tracker and breeding planner for CropsNH in GT New Horizons.

Tick off the crops you have, and the journal shows what you can breed next, the steps to any crop you're missing, the
best biomes for a crop and what an Industrial Farm of it makes. Everything is read from CropsNH itself, so the journal
always matches the crops, recipes and soils of your pack version.

> **Beta.** The journal is feature-complete but new. Please report anything that looks wrong on the
> [issue tracker](https://github.com/Willshaper/Crop-Journal-NH/issues).

## The journal

Open it with the *Open Crop Journal* key (unbound at first: set it in Controls, under Crop Journal) or `/cropjournal`.
Looking at a planted crop, holding a scanned seed or hovering one in an inventory or NEI, the key opens that crop's
page.

### Crops

Every crop as an icon, with the ones in your journal outlined. Right-click a crop to add it or take it out. Filter by
tier, pool, soil, sub-soil block and growth needs; click a crop for its page: soil, sub-soil, light, drops, what it's
bred from and what it breeds into.

![The Crops page](docs/crops.png)

### Recommended

*Fixed recipes* lists every recipe you have all the parents of. *Pool breeding* lists the pairs of your crops on the
stick setup that plants the most new crops, sorted by fewest unwanted crops, fastest, or only new. The tiles on the
right of a card are the topsoil and the sub-soil block under it (empty when any block will do); a torch marks a light
rule, such as ≤9.

![Fixed recipes on the Recommended page](docs/recommended.png)

### Pathfinder

Pick a missing crop and get the breeding steps to it from your journal, each with its parents, the stick setup to use
and how likely it is. *Ready* marks the steps you have both parents for.

![The breeding steps to a crop on the Pathfinder page](docs/pathfinder.png)

### Biomes and Farm Sim

*Biomes* shows the biomes a crop grows best in, with the humidity bonus. *Farm Sim* works out what an Industrial Farm
of a crop makes, with the best setup for it.

### Settings

Recipe cards sit two per row when the journal is wide enough; *Two cards per row* in the settings (gear button)
switches that off. The settings page also has the color schemes and the auto-tick options.

## Adding crops

- By hand: right-click a crop on the Crops page, the *I have it* button on a Pathfinder step, or `/cropjournal add <crop>`.
- With the *Add Crop to Journal* key (unbound at first): the crop you look at, the scanned seed you hold, or the one
  under the mouse in an inventory or NEI. Breed a new plant, press the key, and it's in.
- With the seed button next to the sort buttons of chests and your inventory: it adds the crops of the scanned seeds
  there.
- Automatically (off by default): scanned seeds in your inventory, or in containers you open. Auto-tick only ever adds
  crops, and can require minimum stats.

There's one journal per world or server, kept on your computer in `config/cropjournal/`. *One journal for all worlds*
in the settings keeps a single one.

## With other mods

- **NEI** (optional): NEI's keys work on crop and block icons in the journal (R for recipes, U for uses, A to bookmark;
  Ctrl+C copies the crop's name). Hold Alt for the key hints, as in NEI.
- **[CropsNH Analyzer](https://github.com/Willshaper/CropsNH-Analyzer)** 1.1.2 or later (optional): the Waila tooltip
  of a crop marks the ones that aren't in your journal yet.

## Requirements

- GT New Horizons 2.9.2 (Minecraft 1.7.10) with CropsNH, GTNHLib and ModularUI2, which the pack has.
- Client only: servers don't need it, and you can join servers with or without it.

## Install

Download `cropjournal-<version>.jar` from the [releases](https://github.com/Willshaper/Crop-Journal-NH/releases) and
put it in your instance's `mods` folder.

## Credits

The features follow [Cropdex](https://cropdex.telokis.fr), the CropsNH web tracker, brought into the game.

## License

[LGPL-3.0](LICENSE)
