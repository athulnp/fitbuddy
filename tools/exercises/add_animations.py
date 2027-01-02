"""Puts FitBuddy's own rendered demonstrations in the app, in place of any other clip of the exercise.

    python add_animations.py <folder with files named "EXnnn ....mp4">

Copies each clip, takes its list picture from the end of the movement and updates
`index.json`. The exercises' drawings stay as the fallback. `animations.txt` lists
every exercise done so far; build_catalogue.py keeps those when it rebuilds the rest.
Needs pillow, numpy and imageio-ffmpeg. See docs/CREDITS.md for sources and licences.
"""
import io
import json
import os
import re
import shutil
import subprocess
import sys

import imageio_ffmpeg
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
DEMOS = os.path.join(HERE, "..", "..", "app", "src", "main", "assets", "demos")
INDEX = os.path.join(DEMOS, "index.json")
DONE = os.path.join(HERE, "animations.txt")
CREDIT = "FitBuddy (3D animation)"
THUMB_SIZE = (216, 192)  # The shape of the picture in lists.
THUMB_FRAMES = {"EX040": 20, "EX062": 24, "EX063": 2, "EX064": 13, "EX066": 4, "EX082": 12, "EX178": 41, "EX264": 26, "EX282": 6, "EX287": 24, "EX313": 20}  # Clips that run forwards only: the frame to take the list picture from.


def done():
    if not os.path.exists(DONE):
        return []
    with open(DONE, encoding="utf-8") as file:
        return file.read().split()


def lighter(line):
    """The lighter end of an edge row or column: the backdrop is light, and a dark machine may stand at the other end."""
    return max(line[0], line[-1], key=lambda colour: colour.sum())


def is_backdrop(line, corner):
    """Which pixels of an edge row or column show the plain backdrop: close in colour to a corner of the picture that shows it."""
    return np.abs(line - corner).max(1) < 24


def backdrop(line, corner):
    """One edge row or column without whatever stands in front of the backdrop there, smoothed so that it leaves no streaks."""
    plain = is_backdrop(line, corner)
    where = np.arange(len(line))
    if not plain.any():
        return np.tile(np.asarray(corner, float), (len(line), 1))
    filled = np.stack([np.interp(where, where[plain], line[plain, c]) for c in range(3)], 1)
    reach = len(line) // 8
    kernel = np.hanning(2 * reach + 1)
    padded = np.pad(filled, ((reach, reach), (0, 0)), mode="edge")
    return np.stack([np.convolve(padded[:, c], kernel / kernel.sum(), "valid") for c in range(3)], 1)


def thumb(clip, path):
    """The whole movement's end position, however wide: crops to the subject and continues the plain backdrop if needed."""
    frames, _ = imageio_ffmpeg.count_frames_and_secs(clip)
    # A clip is twice: 4 frames of rest, n of movement, 5 of holding the end, n - 2 of going back.
    end = THUMB_FRAMES.get(os.path.basename(clip)[:5], (frames / 2 - 7) / 2 + 4 + 2)
    raw = subprocess.run(
        [imageio_ffmpeg.get_ffmpeg_exe(), "-loglevel", "error", "-ss", f"{end / 24:.3f}", "-i", clip, "-frames:v", "1", "-f", "image2pipe", "-c:v", "png", "-"],
        check=True, capture_output=True,
    ).stdout
    image = np.asarray(Image.open(io.BytesIO(raw)).convert("RGB")).astype(int)
    # The backdrop changes slowly, so sharp steps in brightness belong to the person or the equipment.
    edges = (np.abs(np.diff(image, axis=0)).max(2)[:, 1:] > 14) | (np.abs(np.diff(image, axis=1)).max(2)[1:] > 14)
    top, bottom = np.flatnonzero(edges.sum(1) > 1)[[0, -1]]
    left, right = np.flatnonzero(edges.sum(0) > 1)[[0, -1]]
    ratio = THUMB_SIZE[0] / THUMB_SIZE[1]
    width = max(right - left, (bottom - top) * ratio) * 1.1
    if right - left <= image.shape[1] < width and (bottom - top) * ratio <= image.shape[1]:
        width = image.shape[1]  # No margin beyond the sides of the clip.
    height = width / ratio
    x, y = round((left + right - width) / 2), round((top + bottom - height) / 2)
    if width <= image.shape[1]:
        x = min(max(x, 0), int(image.shape[1] - width))
    if height > image.shape[0] and is_backdrop(image[-1], lighter(image[-1])).mean() < 0.8:
        y = round(image.shape[0] - height)  # A mat reaches the lower edge: keep it there instead of cutting it off mid-picture.
    pad = max(0, -x, -y, round(x + width) - image.shape[1], round(y + height) - image.shape[0]) + 1
    inner = image
    image = np.pad(image, ((pad, pad), (pad, pad), (0, 0)))
    image[:pad, pad:-pad], image[-pad:, pad:-pad] = backdrop(inner[0], lighter(inner[0])), backdrop(inner[-1], lighter(inner[-1]))
    left_edge, right_edge = image[:, pad].copy(), image[:, -pad - 1].copy()
    image[:, :pad], image[:, -pad:] = backdrop(left_edge, lighter(left_edge))[:, None], backdrop(right_edge, lighter(right_edge))[:, None]
    image[pad:-pad, pad:-pad] = inner
    image = image.astype(np.uint8)
    box = (x + pad, y + pad, round(x + width) + pad, round(y + height) + pad)
    Image.fromarray(image).crop(box).resize(THUMB_SIZE, Image.LANCZOS).save(path, quality=80, method=6)


def add(clips):
    """clips: exercise ID to file."""
    with open(INDEX, encoding="utf-8") as file:
        index = json.load(file)
    for exercise_id, clip in sorted(clips.items()):
        target = os.path.join(DEMOS, "clips", exercise_id + ".mp4")
        shutil.copyfile(clip, target)
        thumb(target, os.path.join(DEMOS, "thumbs", exercise_id + ".webp"))
        drawings = index.get(exercise_id, {}).get("drawings")
        index[exercise_id] = {"clip": True, "clipCredit": CREDIT, **({"drawings": drawings} if drawings else {}), "photoThumb": True}
    with open(INDEX, "w", encoding="utf-8", newline="\n") as file:
        file.write("{\n" + ",\n".join(f'  "{k}": {json.dumps(index[k])}' for k in sorted(index)) + "\n}\n")
    ids = sorted({*done(), *clips})  # Read before opening: "w" empties the file.
    with open(DONE, "w", encoding="utf-8", newline="\n") as file:
        file.write("\n".join(ids) + "\n")


def main():
    folder = sys.argv[1]
    clips = {name[:5]: os.path.join(folder, name) for name in os.listdir(folder) if re.match(r"EX\d{3}\b.*\.mp4$", name)}
    add(clips)
    print(len(clips), "added,", len(done()), "in all")


if __name__ == "__main__":
    main()
