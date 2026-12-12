# Crop Journal

A client-side collection tracker and breeding planner for CropsNH in GT New Horizons.

Tick off the crops you have, and the journal shows what you can breed next, the steps to any crop you're missing, the
best biomes for a crop and what an Industrial Farm of it makes. Everything is read from CropsNH itself, so the journal
always matches the crops, recipes and soils of your pack version.

## The journal

Open it with the *Open Crop Journal* key (unbound at first: set it in Controls, under Crop Journal) or `/cropjournal`.
Looking at a planted crop, holding a scanned seed or hovering one in an inventory or NEI, the key opens that crop's
page. Press it again at the same crop and the journal opens where you left it.

### Crops

Every crop as an icon, with the ones in your journal outlined. Right-click a crop to add it or take it out. Filter by
tier, pool, soil, sub-soil block and growth needs; click a crop for its page: soil, sub-soil, light, drops, what it's
bred from and what it breeds into.

![The Crops page](docs/crops.png)

### Breeding

Four buttons at the top pick what the Breeding page shows.

*Ready recipes* lists every fixed recipe you have all the parents of. *Pool breeding* lists the pairs of your crops
on the stick setup that plants the most new crops, sorted by fewest unwanted crops, fastest, or only new. The tiles on
the right of a card are the topsoil and the sub-soil block under it (empty when any block will do). When the light
matters, a glowstone block with the light rule on it, such as ≤9, sits beside them.

![Ready recipes on the Breeding page](docs/recommended.png)

*Notable crops* lists the crops worth having at each power tier, after the GTNH wiki's
[Notable Crops by Power Tier](https://wiki.gtnewhorizons.com/wiki/CropsNH#Notable_Crops_by_Power_Tier). Each tier is
one list of tiles: groups such as the bonsais or the stone lilies first, each in a frame, then single crops. Hover a
crop and the box under the list says what it makes and why it's worth having. Click one to open its page, or right-click
one you don't have for its breeding path. A small golden dot marks these crops on the other pages.

![Notable crops on the Breeding page](docs/notable.png)

*Pathfinder* lists the crops you're missing by how many breeding steps away they are. Right-click one, here or under
*Notable crops*, or press *Find a path* on its crop page, and get the breeding steps to it from your journal, each with
its parents, the stick setup to use and how likely it is. *Ready* marks the steps you have both parents for. With
FindIt, the magnifying glass button finds the step's parents in the chests near you. The link at the top goes back to
the page you came from.

Three buttons pick the route:

- *Fastest* (the default): the fewest attempts on cross crop sticks in all, so a chain of fixed recipes when it needs
  fewer attempts than pool breeding.
- *Fixed recipes*: a chain of fixed recipes wherever one leads to the crop, even when it takes many more steps. Pool
  breeding only where none does.
- *Fewest steps*: often pool breeding, which plants the crop in only a few attempts out of a hundred.

With *Prefer the Crop Breeder* set to your Crop Breeder's tier in the settings, every route breeds a fixed recipe in it
whenever your tier can run it, instead of on cross crop sticks. The step then shows the Crop Breeder's success chance at
your tier (40% at LV, 10% more per tier). Each run uses up one seed of each parent.

![The breeding steps to a crop in the Pathfinder](docs/pathfinder.png)

### Biomes and Farm Sim

*Biomes* shows the biomes a crop grows best in, with the humidity bonus. *Farm Sim* works out what an Industrial Farm
or a Crop Manager's field of one crop makes, with the best setup for it. It also shows how much of each fertilizer the
farm uses in an hour if that's the only kind you feed it: fluids for the Industrial Farm, which takes no items, and
fluids and items for a Crop Manager. The biome picker offers the crop's best biome, the one you're standing in and the
crop's top five, or every biome grouped by bonus.

### Settings

Recipe cards sit two per row when the journal is wide enough; *Two cards per row* in the settings (gear button)
switches that off, and *Mark notable crops* turns off the golden dots. The settings page also has the color schemes and the
auto-tick options.

### Backups

The journal backs itself up at most once an hour while it changes, and keeps the newest 50 backups, in
`config/cropjournal/backups/`. *Backups* in the settings lists them with how many crops each has and what restoring it
would bring back or take out. *Restore* puts one back after backing up the journal as it is, so a restore can be
undone too, and *Back up now* saves one any time.

## Adding crops

- By hand: right-click a crop on the Crops page, the *I have it* button on a Pathfinder step, or `/cropjournal add <crop>`.
  Turn off *Show the I have it button* in the settings to hide that button.
- With the *Add Crop to Journal* key (unbound at first): the crop you look at, the scanned seed you hold, or the one
  under the mouse in an inventory or NEI. Breed a new plant, press the key, and it's in.
- With the seed button by the sort buttons of chests, backpacks and your inventory: it adds the crops of the scanned
  seeds there. It stays out of screens that hold no seeds, such as Tinkers' Construct's, hoppers, dispensers and
  Forestry's backpacks (*Scan Button Hidden In* in the config file lists them). With *Only seeds with the minimum
  stats* on, it also names the crops it skipped because their seeds are below those stats.
- Automatically (off by default): scanned seeds in your inventory, or in containers you open. Auto-tick only ever adds
  crops, and can require minimum stats.

There's one journal per world or server, kept on your computer in `config/cropjournal/`. *One journal for all worlds*
in the settings keeps a single one.

## New crops on cross crops

When a cross crop near you grows a crop that isn't in your journal, a chat line says so: *[Crop Journal] New crop:
Fertilia at 120 64 -40*. Hover it for the seed's stats, or click it to open the crop's page. The sticks stay marked in
the world until the crop is in your journal or the sticks change. It works in single player and on servers.

A crop that grew while you were out of range gets its line when you come back, if you saw the cross crop earlier in
that session.

The settings page has three options for it:

- *Say so in chat*: *Any new seed*, *With the minimum stats* (the default) or *Off*. The minimums are the same as for
  the seed button and auto-tick, and they start at 31, so lower them or pick *Any new seed* to hear about weaker seeds.
- *Mark it in the world*: a glowing box, a short beam of light about a block above the crop (the default), both, or
  off.
- *Play a sound*: a ding (the default), a chime, a twinkle, the level-up sound or none. Click one to hear it. The sound
  plays once per crop, so another stick that grows the same crop gets its line and mark without it.

## With other mods

- **NEI** (optional): NEI's keys work on crop and block icons in the journal (R for recipes, U for uses, A to bookmark;
  Ctrl+C copies the crop's name). Hold Alt for the key hints, as in NEI.
- **FindIt** (optional, part of GTNH): its find key (T) works on the journal's icons. On a crop it finds every scanned
  seed of that crop in the chests near you, whatever the stats, and the crop sticks growing it. Its block key (Y) works
  on block tiles such as soils. The magnifying glass button on Pathfinder steps and Breeding cards finds the seeds of
  all the parents at once. FindIt searches on the server, so the server needs it too; GTNH servers have it.
- **[CropsNH Analyzer](https://github.com/Willshaper/CropsNH-Analyzer)** 1.1.2 or later (optional): its Waila tooltip
  marks crops that aren't in your journal yet, both planted crops and the ones a cross crop stick can grow.

## Requirements

- GT New Horizons 2.9.2 (Minecraft 1.7.10) with CropsNH, GTNHLib and ModularUI2, which the pack has.
- Client only: servers don't need it, and you can join servers with or without it.

## Install

Download `cropjournal-<version>.jar` from the [releases](https://github.com/Willshaper/Crop-Journal-NH/releases) and
put it in your instance's `mods` folder.

## Credits

The features follow [Cropdex](https://cropdex.telokis.fr), the CropsNH web tracker, brought into the game. The
notable crops follow the [GTNH wiki's list](https://wiki.gtnewhorizons.com/wiki/CropsNH#Notable_Crops_by_Power_Tier).

## License

[LGPL-3.0](LICENSE)
