"""Cuts short, silent demo clips from wger.de's CC BY-SA exercise videos.

Reads only the needed part of each source video, so a full run stays small and is
kind to wger's servers. Existing clips are kept; delete one to fetch it again.

    python fetch_clips.py <wger exerciseinfo json> <out dir> [wger id ...]

Needs imageio-ffmpeg. The json is https://wger.de/api/v2/exerciseinfo/?format=json&limit=1000
"""
import concurrent.futures
import json
import os
import subprocess
import sys

import imageio_ffmpeg

FFMPEG = imageio_ffmpeg.get_ffmpeg_exe()
CLIP_SECONDS = 6.0
# Seconds into the source where the clip starts, for sources whose middle is not a good loop.
START = {348: 2.0}
# Which of an exercise's videos to use when the main one is not the best view.
PICK = {}


def cut(exercise, out_dir):
    wger_id = exercise["id"]
    target = os.path.join(out_dir, f"{wger_id}.mp4")
    if os.path.exists(target):
        return wger_id, "kept"
    videos = [v for v in exercise["videos"] if float(v["duration"]) > 0]
    if not videos:
        return wger_id, "no usable video"
    main = next((v for v in videos if v["is_main"]), videos[0])
    video = videos[PICK[wger_id]] if wger_id in PICK else main
    duration = float(video["duration"])
    length = min(CLIP_SECONDS, duration * 0.8)
    start = START.get(wger_id, max(0.0, (duration - length) / 2))
    temp = target + ".part.mp4"
    result = subprocess.run(
        [FFMPEG, "-y", "-loglevel", "error", "-rw_timeout", "30000000", "-ss", f"{start:.2f}", "-t", f"{length:.2f}",
         "-i", video["video"], "-an", "-map_metadata", "-1", "-vf", "scale=512:-2,fps=24", "-c:v", "libx264", "-profile:v", "main",
         "-pix_fmt", "yuv420p", "-preset", "slow", "-crf", "29", "-threads", "2", "-movflags", "+faststart", temp],
        capture_output=True, text=True,
    )
    if result.returncode != 0:
        return wger_id, "failed: " + result.stderr.strip()[-200:]
    os.replace(temp, target)
    return wger_id, f"{os.path.getsize(target) // 1024} KB"


def main():
    source, out_dir, only = sys.argv[1], sys.argv[2], {int(a) for a in sys.argv[3:]}
    os.makedirs(out_dir, exist_ok=True)
    with open(source, encoding="utf-8") as file:
        exercises = [e for e in json.load(file)["results"] if e["videos"] and (not only or e["id"] in only)]
    with concurrent.futures.ThreadPoolExecutor(4) as pool:
        for wger_id, status in pool.map(lambda e: cut(e, out_dir), exercises):
            print(wger_id, status, flush=True)


if __name__ == "__main__":
    main()
