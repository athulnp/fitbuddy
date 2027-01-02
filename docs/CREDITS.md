# Exercise content: sources and licences

| Content | Source | Author | Licence |
|---|---|---|---|
| `assets/demos/drawings`, ink thumbnails, steps of EX071–EX306 | [everkinetic/data](https://github.com/everkinetic/data) | Everkinetic, started by Greg Priday | [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/) |
| Other `assets/demos/clips` and photo thumbnails (none at present: every exercise is in `animations.txt`) | [wger.de](https://wger.de) exercise videos | Goulart | CC BY-SA 4.0 |
| Clips and photo thumbnails of the exercises in `tools/exercises/animations.txt` | FitBuddy, rendered with Blender from [MakeHuman/MPFB](https://static.makehumancommunity.org/mpfb.html) bodies, skins, hair and shoes | Assets by the MakeHuman community | Assets are CC0 1.0; the renders are FitBuddy's own |
| Texts of EX001–EX070 and EX307–EX329, animated figure | FitBuddy | | |

**Changes made:** drawings resized, aligned and turned into tintable ink; videos cut to
about 6 seconds, scaled down and muted; steps edited, corrected or rewritten.

**What the licence asks for**

- Keep the credit lines under the demonstrations and Profile → About → Exercise credits.
- The adapted drawings, clips and texts stay under CC BY-SA 4.0. Others may reuse them.
- Do not add DRM or terms that stop people from doing so.

**Not used:** the photos in `yuhonas/free-exercise-db` and `wrkout/exercises.json`. The
first project's README warns not to assume they are public domain, and their origin is
disputed ([issue 13](https://github.com/yuhonas/free-exercise-db/issues/13)).

## Rebuilding

Scripts and text tables are in `tools/exercises`:

1. `fetch_clips.py` cuts the clips from wger's videos.
2. `build_catalogue.py` writes `exercises.json` from EX071 on, and `assets/demos`.
3. `add_animations.py` puts FitBuddy's own 3D animations in place of other clips. Step 2 keeps
   the ones already added.
4. After changing the catalogue, raise `VERSION` in the script and `ExerciseSeed.VERSION`.

Exercise IDs are permanent, because plans, history and backups refer to them. Watch a new
clip before adding it: source titles do not always match what the video shows.
