"""Builds the imported part of the catalogue and all bundled demonstrations.

    python build_catalogue.py <everkinetic dir> <clips dir>

<everkinetic dir> holds `ex.json` (dist/exercises.json) and `img/` (dist/png) from
https://github.com/everkinetic/data; <clips dir> is the output of fetch_clips.py.
Needs pillow, numpy and imageio-ffmpeg. The hand-written exercises EX001-EX070 are
left exactly as they are; everything after them is regenerated from the text tables
next to this script. See docs/CREDITS.md for sources and licences.
"""
import concurrent.futures
import html
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile

import imageio_ffmpeg
import numpy as np
from PIL import Image

import add_animations

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets")
CATALOGUE = os.path.join(ASSETS, "exercises.json")
DEMOS = os.path.join(ASSETS, "demos")
VERSION = 4
HAND_WRITTEN = 70
DRAWING_SIZE = 512
THUMB_SIZE = 168

EQUIPMENT = {
    "db": ["dumbbells"], "bb": ["barbell", "weight_plates"], "be": ["bench"], "cb": ["cable_machine"], "sm": ["smith_machine"],
    "bd": ["resistance_bands"], "sb": ["stability_ball"], "bo": ["bosu_ball"], "ez": ["ez_bar", "weight_plates"], "pr": ["preacher_bench"],
    "tb": ["t_bar_row"], "cp": ["chest_press_machine"], "lp": ["lat_pulldown_machine"], "pu": ["pull_up_bar"], "di": ["dip_bars"],
    "rc": ["back_extension_bench"], "lc": ["leg_curl_machine"], "le": ["leg_extension_machine"], "hs": ["hack_squat_machine"],
    "hm": ["hip_machine"], "lg": ["leg_press_machine"], "cr": ["calf_raise_machine"], "tm": ["triceps_machine"],
    "cm": ["biceps_curl_machine"], "rw": ["row_machine"], "lr": ["lateral_raise_machine"], "pd": ["pec_deck_machine"],
    "wp": ["weight_plates"], "mb": ["medicine_ball"],
}
PATTERN = {
    "PS": "PUSH", "PL": "PULL", "SQ": "SQUAT", "HI": "HINGE", "LU": "LUNGE", "CA": "CARRY",
    "RO": "ROTATION", "AR": "ANTI_ROTATION", "CD": "CARDIO", "MO": "MOBILITY",
}
LEVEL = {"B": "BEGINNER", "I": "INTERMEDIATE", "A": "ADVANCED"}
MUSCLES = {
    "biceps brachii": "BICEPS", "bicpes": "BICEPS", "triceps brachii": "TRICEPS", "pectoralis major": "CHEST", "quadriceps": "QUADRICEPS",
    "deltoid": "SHOULDERS", "deltoideus (clavicula)": "SHOULDERS", "should": "SHOULDERS", "abdominals": "ABS", "latissimus dorsi": "BACK",
    "gastrocnemius": "CALVES", "soleus": "CALVES", "ischiocrural muscles": "HAMSTRINGS", "erector spinae": "BACK", "trapezius": "BACK",
    "upper back": "BACK", "back": "BACK", "glutaeus maximus": "GLUTES", "hip abductors": "GLUTES", "obliques": "CORE", "core": "CORE",
    "forearm": "FOREARMS", "forerm": "FOREARMS",
}
MUSCLE_TEXT = {
    "CHEST": "chest", "BACK": "back", "SHOULDERS": "shoulders", "BICEPS": "biceps", "TRICEPS": "triceps", "FOREARMS": "forearms",
    "ABS": "abs", "CORE": "core", "QUADRICEPS": "quads", "HAMSTRINGS": "hamstrings", "GLUTES": "glutes", "CALVES": "calves",
    "FULL_BODY": "whole body",
}
SAFETY = {
    "PUSH": "Choose a weight you can control, and stop if you feel sharp pain in a shoulder, elbow or wrist.",
    "PULL": "Keep your back steady, and stop if you feel sharp pain in a shoulder, elbow or your lower back.",
    "SQUAT": "Keep your knees in line with your toes, and stop if you feel sharp pain in a knee or your back.",
    "HINGE": "Keep your back flat and brace your core. Stop the set when you can no longer hold that position.",
    "LUNGE": "Make sure you have a stable footing, and keep your front knee in line with your toes.",
    "ROTATION": "Move slowly, without pulling on your neck. Stop if you feel pain in your lower back.",
    "ANTI_ROTATION": "Keep breathing and do not let your lower back sag. Stop if it starts to hurt.",
    "MOBILITY": "Move slowly within a comfortable range and never force the movement.",
}
BAR_SAFETY = "Use safety bars or a spotter for heavy sets."
# Source advice that is unsafe, garbled or contradicts the steps.
DROPPED_NOTES = re.compile(
    r"behind your head|Ensure not maintain|alternating to the other side|90 degree angle to your neck|Keep your arms straight throughout|never go past the toes"
    r"|Read the instructions|^Try to keep your forearms|same level of resistance|butt as high|Move your arms across|^Note:|remain in contact throughout the", re.I,
)
TYPOS = [
    (r"\bgluts?\b", "glutes"), (r"\bloose balance\b", "lose balance"), (r"\boder\b", "order"), (r"\bstager\b", "stagger"), (r"\bat he head\b", "at the head"),
    (r"\bexercies\b", "exercise"), (r"\bthe resided weights\b", "the desired weights"), (r"\bweigh stack\b", "weight stack"),
    (r"\bis you have\b", "if you have"), (r"\ban supinated \(overhand\)", "a neutral"), (r"\bwith and underhand\b", "with an underhand"),
    (r"\band your and your\b", "and your"), (r"\bset a 45\b", "set at a 45"), (r"\bLay\b", "Lie"), (r"\blay (down|face|flat|on)\b", r"lie \1"),
    (r"\bbungy\b", "band"), (r"\bdumbbells your hands\b", "dumbbells in your hands"), (r"\bcurl the slowly\b", "curl the plate slowly"),
    (r"\bRaise one off\b", "Raise one leg off"), (r"\bKick each back\b", "Kick each leg back"), (r"\bpulley at of a\b", "pulley of a"),
    (r"\bback wards\b", "backwards"), (r"\bif your were\b", "if you were"), (r"\bStand besides\b", "Stand beside"), (r"\bA pair of dumbbells in each hand\b", "a dumbbell in each hand"),
    (r"\bpair of dumbbells in each hand\b", "dumbbell in each hand"), (r"\babs drawn in\b", "abs braced"), (r"\bDrawing your abs in\b", "Bracing your abs"),
    (r"\bthrough out\b", "throughout"), (r"\bin and arc\b", "in an arc"), (r"\bback in arc\b", "back in an arc"), (r"\b[Kk]eeping your elbows? (straight|locked)\b,?", "Keeping your elbows still,"),
    (r"\band your elbows? (are |is )?locked\b", ""), (r"\bwith out\b", "without"), (r"\bchance legs\b", "change legs"),
    (r"\bhang dow\b", "hang down"), (r"\bEnsure you back\b", "Ensure your back"), (r"\bso you knees\b", "so your knees"), (r"\btoes point slightly\b", "toes pointed slightly"),
    (r"\bof of the\b", "off the"), (r"\bfor moment\b", "for a moment"), (r"\bat along\b", "along"), (r"\babs drawn (?!in)", "abs braced "), (r"\bfacing you\)and\b", "facing you and"),
    (r"\b(with )?an palms\b", r"\1palms"), (r"\bwith and (palms|sit)\b", r"and \1"), (r"\bstaring position\b", "starting position"), (r"\bStand with our\b", "Stand with your"),
    (r"\bWith you arms\b", "With your arms"), (r"\bleft arm elbow\b", "left elbow"), (r"\bposition straighten\b", "position, straightening"), (r"\bmoment than\b", "moment, then"),
    (r"\bStand of the side\b", "Stand to the side"), (r"\blegs and toes hang\b", "legs and toes to hang"), (r"\bin order, to\b", "in order to"), (r"\bRaise your shoulder as\b", "Raise your shoulders as"),
    (r"\bgrasp the bar a close\b", "Grasp the bar with a close"), (r"\bGrasp the bar a close\b", "Grasp the bar with a close"), (r"\bin front you\b", "in front of you"), (r"\bmovement,\.", "movement."),
]
INTRO = re.compile(
    r"^(this |these |the (front|one) |an? (exercise|great|preacher|version)|along with|don.t let|like the|using the rope|by using|with this exercise"
    r"|concentration exercises|you can use|exercises? )", re.I,
)
NOTE = re.compile(r"^(notes?|tips?|caution|warning)\s*:\s*", re.I)


def clean(text):
    text = re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", text)).replace("\xa0", " ")).strip()
    for pattern, new in TYPOS:
        text = re.sub(pattern, new, text)
    text = re.sub(r"\s+([.,;])", r"\1", text)
    text = re.sub(r",(?=[A-Za-z])", ", ", text)
    if text and text[-1] not in ".!?)":
        text += "."
    return text[:1].upper() + text[1:]


def split_steps(raw):
    steps, notes = [], []
    for item in raw:
        text = clean(item)
        if not text or re.fullmatch(r"(repeat|steps|name|tip)\W*", text, re.I) or text.lower().startswith("name:"):
            continue
        if NOTE.match(text):
            notes.append(clean(NOTE.sub("", text)))
        else:
            steps.append(text)
    while len(steps) > 3 and INTRO.match(steps[0]):
        steps.pop(0)
    if INTRO.match(steps[0]):  # Too short to drop a step: drop only the introductory sentence.
        rest = steps[0].split(". ", 1)
        if len(rest) == 2:
            steps[0] = rest[1]
    if len(steps) < 3:  # A few sources put several steps in one paragraph.
        steps = [s for step in steps for s in re.split(r"(?<=[.!?]) (?=[A-Z])", step)]
    return steps, notes


def rows(name):
    with open(os.path.join(HERE, name), encoding="utf-8") as file:
        return [line.rstrip("\n").split("|") for line in file if line.strip() and not line.startswith("#")]


def join(words):
    return words[0] if len(words) == 1 else ", ".join(words[:-1]) + " and " + words[-1]


def item(exercise_id, name, gear, pattern, level, primary, secondary, steps, mistakes, safety, seconds=False):
    equipment = []
    for code in gear.split():
        equipment += [e for e in EQUIPMENT[code] if e not in equipment]
    description = f"Works the {MUSCLE_TEXT[primary]}"
    if secondary:
        description += ", with help from the " + join([MUSCLE_TEXT[m] for m in secondary])
    if "barbell" in equipment and "bench" in equipment and PATTERN[pattern] == "PUSH":
        safety = safety + [BAR_SAFETY]
    result = {
        "id": exercise_id, "name": name, "description": description + ".",
        "primaryMuscles": [primary], "secondaryMuscles": secondary,
        "movementPattern": PATTERN[pattern], "difficulty": LEVEL[level], "equipment": equipment,
        "instructions": steps, "commonMistakes": mistakes, "safetyNotes": safety, "alternatives": [],
    }
    if seconds:
        result["measure"] = "SECONDS"
    return result


def imported(source):
    result = []
    corrections = {exercise_id: steps.split("/") for exercise_id, steps in rows("corrections.txt")}
    for row in rows("everkinetic.txt"):
        exercise_id, ek, name, gear, pattern, level, primary = row[:7]
        entry = source[ek]
        secondary = []
        for muscle in entry["primary"] + entry["secondary"]:
            mapped = MUSCLES[muscle]
            if mapped != primary and mapped not in secondary and primary != "FULL_BODY":
                secondary.append(mapped)
        steps, notes = split_steps(entry["steps"])
        steps = corrections.get(exercise_id, steps)
        notes = [n for n in notes + [clean(t) for t in entry["tips"]] if not DROPPED_NOTES.search(n)]
        safety = [SAFETY[PATTERN[pattern]]] + notes
        result.append(item(exercise_id, name, gear, pattern, level, primary, secondary, steps, [], safety, seconds=len(row) > 8 and row[8] == "S"))
    for exercise_id, _, name, gear, pattern, level, primary, secondary, steps, mistake, safety in rows("video_only.txt"):
        result.append(item(exercise_id, name, gear, pattern, level, primary, secondary.split(), steps.split("/"), [mistake], [safety]))
    return result


def add_alternatives(new, everything):
    """Same muscle first, then same movement; different equipment and easier options are more useful substitutes."""
    levels = list(LEVEL.values())
    for exercise in new:
        def score(other):
            return (
                other["movementPattern"] != exercise["movementPattern"],
                other["equipment"] == exercise["equipment"],
                abs(levels.index(other["difficulty"]) - levels.index(exercise["difficulty"])),
                other["id"],
            )
        same = [o for o in everything if o["id"] != exercise["id"] and set(o["primaryMuscles"]) & set(exercise["primaryMuscles"])]
        picked, gear_seen = [], set()
        for other in sorted(same, key=score):
            gear = tuple(other["equipment"])
            if gear not in gear_seen:
                picked.append(other["id"])
                gear_seen.add(gear)
            if len(picked) == 3:
                break
        exercise["alternatives"] = picked


def as_text(exercise):
    def d(value):
        return json.dumps(value, ensure_ascii=False)
    e = exercise
    lines = [
        f'      "id": {d(e["id"])}, "name": {d(e["name"])},',
        f'      "description": {d(e["description"])},',
        f'      "primaryMuscles": {d(e["primaryMuscles"])}, "secondaryMuscles": {d(e["secondaryMuscles"])},',
        f'      "movementPattern": {d(e["movementPattern"])}, "difficulty": {d(e["difficulty"])}, "equipment": {d(e["equipment"])},'
        + (f' "measure": {d(e["measure"])},' if "measure" in e else ""),
        f'      "instructions": {d(e["instructions"])},',
        f'      "commonMistakes": {d(e["commonMistakes"])},',
        f'      "safetyNotes": {d(e["safetyNotes"])},',
        f'      "alternatives": {d(e["alternatives"])}',
    ]
    return "    {\n" + "\n".join(lines) + "\n    }"


def write_catalogue(source):
    with open(CATALOGUE, encoding="utf-8") as file:
        text = file.read()
    marker = f'"id": "EX{HAND_WRITTEN:03d}"'
    end = text.index("\n    }", text.index(marker)) + len("\n    }")
    kept = re.sub(r'"version": \d+', f'"version": {VERSION}', text[:end], count=1)
    old = json.loads(kept + "\n  ]\n}")["exercises"]
    new = imported(source)
    add_alternatives(new, old + new)
    with open(CATALOGUE, "w", encoding="utf-8", newline="\n") as file:
        file.write(kept + ",\n" + ",\n".join(as_text(e) for e in new) + "\n  ]\n}\n")
    return old + new


# The bar stays put and the body moves, so these line up on the bar instead of the body.
FIXED_BAR = {"EX018", "EX024", "EX130", "EX131"}


def aligned(paths, fixed_bar=False):
    """The drawings of one exercise are cropped separately: put them back on one canvas so nothing jumps."""
    inks = [255 - np.asarray(Image.open(p).convert("L"), dtype=np.float32) for p in paths]
    step = 6
    base = inks[0]
    offsets = [(0, 0)]
    for ink in inks[1:]:
        # Blur by box-reducing, then find the shift with the largest overlap of ink.
        small = [i[: i.shape[0] // step * step, : i.shape[1] // step * step] for i in (base, ink)]
        small = [i.reshape(i.shape[0] // step, step, i.shape[1] // step, step).mean((1, 3)) for i in small]
        # A power of two that fits both keeps the transform fast.
        shape = [1 << (small[0].shape[k] + small[1].shape[k]).bit_length() for k in (0, 1)]
        overlap = np.fft.irfft2(np.fft.rfft2(small[0], shape) * np.conj(np.fft.rfft2(small[1], shape)), shape)
        dy, dx = np.unravel_index(np.argmax(overlap), overlap.shape)
        dy = dy - shape[0] if dy > small[0].shape[0] else dy
        dx = dx - shape[1] if dx > small[0].shape[1] else dx
        offsets.append((0, 0) if fixed_bar else (int(dy) * step, int(dx) * step))
    top, left = min(o[0] for o in offsets), min(o[1] for o in offsets)
    height = max(o[0] - top + i.shape[0] for o, i in zip(offsets, inks))
    width = max(o[1] - left + i.shape[1] for o, i in zip(offsets, inks))
    frames = []
    for (dy, dx), ink in zip(offsets, inks):
        canvas = np.zeros((height, width), dtype=np.uint8)
        canvas[dy - top: dy - top + ink.shape[0], dx - left: dx - left + ink.shape[1]] = ink.astype(np.uint8)
        frames.append(Image.fromarray(canvas))
    return frames


def save_ink(ink, path, size):
    """Ink as transparency over black, so the app can tint it for light and dark themes."""
    ink = ink.copy()
    ink.thumbnail((size, size), Image.LANCZOS)
    ink = ink.point(lambda v: 0 if v < 12 else (v // 17) * 17)  # 16 levels compress far better and look the same.
    black = Image.new("L", ink.size, 0)
    Image.merge("RGBA", (black, black, black, ink)).save(path, lossless=True, quality=80, method=4)


def write_demos(source, images, clips, exercises):
    links = {row[0]: (row[1], row[7] if len(row) > 7 else "") for row in rows("everkinetic.txt")}
    links.update({row[0]: (row[1], row[2]) for row in rows("existing_demos.txt")})
    links.update({row[0]: ("", row[1]) for row in rows("video_only.txt")})
    for folder in ("clips", "drawings", "thumbs"):
        shutil.rmtree(os.path.join(DEMOS, folder), ignore_errors=True)
        os.makedirs(os.path.join(DEMOS, folder))
    missing = []

    def write(exercise):
        exercise_id = exercise["id"]
        ek, wger = links.get(exercise_id, ("", ""))
        entry = {}
        thumb = os.path.join(DEMOS, "thumbs", exercise_id + ".webp")
        clip = os.path.join(clips, wger + ".mp4")
        if wger and os.path.exists(clip):
            shutil.copyfile(clip, os.path.join(DEMOS, "clips", exercise_id + ".mp4"))
            entry["clip"] = True
        elif wger:
            missing.append((exercise_id, wger))
        if ek:
            frames = aligned([os.path.join(images, os.path.basename(p)) for p in source[ek]["png"]], exercise_id in FIXED_BAR)
            for number, frame in enumerate(frames):
                save_ink(frame, os.path.join(DEMOS, "drawings", f"{exercise_id}_{number}.webp"), DRAWING_SIZE)
            entry["drawings"] = len(frames)
            save_ink(frames[-1].crop(frames[-1].getbbox()), thumb, THUMB_SIZE)
        elif entry.get("clip"):
            subprocess.run(
                [imageio_ffmpeg.get_ffmpeg_exe(), "-y", "-loglevel", "error", "-ss", "1", "-i", clip,
                 "-frames:v", "1", "-vf", f"scale={THUMB_SIZE}:-2", "-quality", "75", thumb], check=True,
            )
            entry["photoThumb"] = True
        return exercise_id, entry

    with concurrent.futures.ThreadPoolExecutor(6) as pool:
        index = {exercise_id: entry for exercise_id, entry in pool.map(write, exercises) if entry}
    with open(os.path.join(DEMOS, "index.json"), "w", encoding="utf-8", newline="\n") as file:
        file.write("{\n" + ",\n".join(f'  "{k}": {json.dumps(v)}' for k, v in index.items()) + "\n}\n")
    print("clips missing:", missing)
    print("no demo:", [e["id"] + " " + e["name"] for e in exercises if e["id"] not in index])


def main():
    everkinetic, clips = sys.argv[1], sys.argv[2]
    with open(os.path.join(everkinetic, "ex.json"), encoding="utf-8") as file:
        source = {e["id"]: e for e in json.load(file)}
    exercises = write_catalogue(source)
    with tempfile.TemporaryDirectory() as kept:  # Our own animations exist only in the app: put them back afterwards.
        own = {i: os.path.join(kept, i + ".mp4") for i in add_animations.done()}
        for exercise_id, copy in own.items():
            shutil.copyfile(os.path.join(DEMOS, "clips", exercise_id + ".mp4"), copy)
        write_demos(source, os.path.join(everkinetic, "img"), clips, exercises)
        add_animations.add(own)
    for folder in ("clips", "drawings", "thumbs"):
        path = os.path.join(DEMOS, folder)
        print(folder, len(os.listdir(path)), sum(os.path.getsize(os.path.join(path, f)) for f in os.listdir(path)) // 1000, "KB")
    print(len(exercises), "exercises")


if __name__ == "__main__":
    main()
