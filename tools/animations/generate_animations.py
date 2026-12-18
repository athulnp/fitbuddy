"""
Generates app/src/main/assets/exercise_animations.json: a looping stick-figure
animation for every catalogue exercise, drawn by the app as vectors (no images).

Each exercise is a few key poses for a simple 2D rig (hip position, torso angle,
and targets for hands and feet that a two-bone solver reaches), plus props such as
dumbbells, a bench or a cable. The script samples each loop into frames, so the app
only interpolates numbers and draws lines.

Run from the repository root:
    python tools/animations/generate_animations.py            # writes the asset
    python tools/animations/generate_animations.py --preview DIR   # also PNG contact sheets (needs Pillow)

The figure faces right; the box is 120 x 100 units with the floor at y = 92.
"""
import json
import math
import os
import sys

FLOOR = 92.0
TORSO, NECK_HEAD, UPPER_ARM, FOREARM, THIGH, SHIN, FOOT = 30.0, 9.0, 15.0, 14.0, 19.0, 19.0, 6.0
FRAMES = 12
JOINTS = ["head", "neck", "hip", "elbowF", "handF", "elbowB", "handB", "kneeF", "footF", "kneeB", "footB", "toeF", "toeB", "spine"]

ARM_POLE = (-0.4, 1.0)   # elbows bend down and back unless a key says otherwise
LEG_POLE = (1.0, 0.0)    # knees bend forward


# ---------------------------------------------------------------- geometry

def add(a, b):
    return (a[0] + b[0], a[1] + b[1])


def sub(a, b):
    return (a[0] - b[0], a[1] - b[1])


def mul(a, k):
    return (a[0] * k, a[1] * k)


def lerp(a, b, t):
    if isinstance(a, tuple):
        return tuple(lerp(x, y, t) for x, y in zip(a, b))
    return a + (b - a) * t


def direction(deg):
    """Torso direction: 0 = straight up, 90 = facing right, 180 = down."""
    r = math.radians(deg)
    return (math.sin(r), -math.cos(r))


def solve(root, target, a, b, pole):
    """Two-bone IK: returns (middle joint, end). The bend goes to the side of `pole`."""
    v = sub(target, root)
    dist = math.hypot(*v) or 1e-6
    u = mul(v, 1 / dist)
    d = min(max(dist, abs(a - b) + 0.01), a + b - 0.001)
    cos_a = max(-1.0, min(1.0, (a * a + d * d - b * b) / (2 * a * d)))
    ang = math.acos(cos_a)
    candidates = []
    for s in (1, -1):
        c, sn = math.cos(s * ang), math.sin(s * ang)
        candidates.append((u[0] * c - u[1] * sn, u[0] * sn + u[1] * c))
    best = max(candidates, key=lambda w: w[0] * pole[0] + w[1] * pole[1])
    return add(root, mul(best, a)), add(root, mul(u, d))


# ---------------------------------------------------------------- key poses

def W(x, y, pole=None):
    """Target in world coordinates."""
    return ("w", (x, y), pole)


def S(dx, dy, pole=None):
    """Target relative to the shoulder (neck point)."""
    return ("s", (dx, dy), pole)


def H(dx, dy, pole=None):
    """Target relative to the hip."""
    return ("h", (dx, dy), pole)


def key(hip, torso, hf, hb=None, ff=None, fb=None, head=0.0, bend=0.0, toe=None):
    """One pose. `bend` curves the spine (positive arches the back up), `head` tilts the head."""
    return dict(hip=hip, torso=torso, hf=hf, hb=hb or hf, ff=ff, fb=fb or ff, head=head, bend=bend, toe=toe)


def to_world(target, k):
    kind, p, _ = target
    if kind == "w":
        return p
    if kind == "s":
        return add(add(k["hip"], mul(direction(k["torso"]), TORSO)), p)
    return add(k["hip"], p)


def blend(k0, k1, t):
    out = {}
    for name in ("hip", "torso", "head", "bend"):
        out[name] = lerp(k0[name], k1[name], t)
    for name in ("hf", "hb", "ff", "fb"):
        a, b = k0[name], k1[name]
        pole = a[2] if t < 0.5 else b[2]
        if a[2] and b[2]:
            pole = lerp(a[2], b[2], t)
        if a[0] == b[0]:
            out[name] = (a[0], lerp(a[1], b[1], t), pole)
        else:
            # Different reference frames (say, a foot on the floor that lifts behind): blend in world space.
            out[name] = ("w", lerp(to_world(a, k0), to_world(b, k1), t), pole)
    out["toe"] = k0["toe"] if t < 0.5 else k1["toe"]
    return out


def pose(k):
    hip = k["hip"]
    d = direction(k["torso"])
    neck = add(hip, mul(d, TORSO))
    head = add(neck, mul(direction(k["torso"] + k["head"]), NECK_HEAD))
    normal = (-d[1], d[0])  # left of the torso direction; "up" for a figure lying face up
    spine = add(mul(add(hip, neck), 0.5), mul(normal, -k["bend"]))

    def resolve(target, base_root_kind):
        kind, p, pole = target
        if kind == "w":
            return p, pole
        if kind == "s":
            return add(neck, p), pole
        return add(hip, p), pole

    joints = {"head": head, "neck": neck, "hip": hip, "spine": spine}
    for side in ("F", "B"):
        t, pole = resolve(k["h" + side.lower()], "s")
        joints["elbow" + side], joints["hand" + side] = solve(neck, t, UPPER_ARM, FOREARM, pole or ARM_POLE)
        t, pole = resolve(k["f" + side.lower()], "h")
        joints["knee" + side], joints["foot" + side] = solve(hip, t, THIGH, SHIN, pole or LEG_POLE)
        toe = k["toe"]
        foot = joints["foot" + side]
        if toe == "down":
            joints["toe" + side] = add(foot, (2, 5))
        elif toe == "floor":
            joints["toe" + side] = (foot[0] + 5, FLOOR)
        elif toe == "back" and side == "B":
            # Rear foot resting on its instep (lunges, split squats); the front foot stays flat.
            joints["toe" + side] = add(foot, (-1, 6))
        else:
            joints["toe" + side] = add(foot, (FOOT, 0))
    # Contact points (knees, toes, an elbow on the mat) may land a little below the floor; rest them on it.
    return {name: (x, min(y, FLOOR)) for name, (x, y) in joints.items()}


# ---------------------------------------------------------------- props

def dumbbell(p):
    return [("L", (p[0] - 5, p[1], p[0] + 5, p[1])), ("C", (p[0] - 5, p[1], 2.8)), ("C", (p[0] + 5, p[1], 2.8))]


def plate(p, r=8.0):
    return [("C", (p[0], p[1], r)), ("D", (p[0], p[1], 1.8))]


def ball(p, r=5.0):
    return [("D", (p[0], p[1], r))]


def kettlebell(p):
    return [("D", (p[0], p[1] + 5, 4.5)), ("L", (p[0], p[1], p[0], p[1] + 2))]


def cable(anchor, p):
    return [("L", (anchor[0], anchor[1], p[0], p[1]))]


def wave(a, b, phase, points=8, amp=4.0):
    pts = []
    for i in range(points):
        t = i / (points - 1)
        x, y = lerp(a, b, t)
        pts += [x, y + amp * math.sin(phase + t * 2.5 * math.pi) * (1 - t * 0.5)]
    return [("P", tuple(pts))]


def rope_loop(center, phase, points=10):
    pts = []
    for i in range(points):
        a = phase + i / (points - 1) * math.radians(290)
        pts += [center[0] + 20 * math.cos(a), center[1] + 41 * math.sin(a)]
    return [("P", tuple(pts))]


def bench(x0, x1, top, legs=True):
    out = [("L", (x0, top, x1, top))]
    if legs:
        out += [("L", (x0 + 4, top, x0 + 4, FLOOR)), ("L", (x1 - 4, top, x1 - 4, FLOOR))]
    return out


def line(x0, y0, x1, y1):
    return [("L", (x0, y0, x1, y1))]


def circle(x, y, r):
    return [("C", (x, y, r))]


# ---------------------------------------------------------------- motions

STAND_Y = 55.0
FEET = dict(ff=W(60, FLOOR), fb=W(57, FLOOR))
SIDES = S(2, 27)

M = {}


def motion(ex_id, keys, ms=2400, mode="pingpong", props=None, static=None):
    M[ex_id] = dict(keys=keys, ms=ms, mode=mode, props=props or (lambda j, u: []), static=static or [])


def stand(torso=2.0, hip=(57, STAND_Y), **kw):
    args = dict(FEET)
    args.update(kw)
    hf = args.pop("hf", SIDES)
    return key(hip, torso, hf, args.pop("hb", None), args.pop("ff"), args.pop("fb"), **args)


both_dumbbells = lambda j, u: dumbbell(j["handF"]) + dumbbell(j["handB"])
one_dumbbell = lambda j, u: dumbbell(j["handF"])
bar_at_hand = lambda j, u: plate(j["handF"])

# Push-ups: feet and hands fixed, the straight body lowers and rises.
PUSH_ARMS = (-1.0, -1.0)
up = key((52.9, 75.8), 64.8, W(80, FLOOR, PUSH_ARMS), W(78, FLOOR, PUSH_ARMS), W(18.5, FLOOR, (0, 1)), W(17, FLOOR, (0, 1)), toe="floor")
down = key((56.1, 86.4), 81.5, W(80, FLOOR, PUSH_ARMS), W(78, FLOOR, PUSH_ARMS), W(18.5, FLOOR, (0, 1)), W(17, FLOOR, (0, 1)), toe="floor")
motion("EX001", [up, down], 2200)
motion("EX033", [dict(up, hf=W(76, FLOOR, (-1, -0.2)), hb=W(74, FLOOR, (-1, -0.2))),
                 dict(down, hf=W(76, FLOOR, (-1, -0.2)), hb=W(74, FLOOR, (-1, -0.2)))], 2200)
kp_feet = dict(ff=W(26, 79, (0, 1)), fb=W(24, 79, (0, 1)))
motion("EX002", [key((55.8, 80.8), 53.7, W(80, FLOOR, PUSH_ARMS), W(78, FLOOR, PUSH_ARMS), **kp_feet, toe="back"),
                 key((58.9, 87.3), 75.8, W(80, FLOOR, PUSH_ARMS), W(78, FLOOR, PUSH_ARMS), **kp_feet, toe="back")], 2200)
motion("EX015", [key((44, 57), 122, W(88, FLOOR, PUSH_ARMS), W(86, FLOOR, PUSH_ARMS), W(30, FLOOR, (1, 0)), W(28, FLOOR, (1, 0)), toe="floor", head=-30),
                 key((46, 59), 132, W(88, FLOOR, PUSH_ARMS), W(86, FLOOR, PUSH_ARMS), W(30, FLOOR, (1, 0)), W(28, FLOOR, (1, 0)), toe="floor", head=-55)], 2400)

# Lying on a flat bench, head to the right, feet on the floor.
FLAT_BENCH = bench(30, 88, 72)
lying_legs = dict(ff=W(16, FLOOR, (-0.6, -1)), fb=W(13, FLOOR, (-0.6, -1)))
press_up = key((40, 68), 90, S(0, -28, (0, 1)), S(-2, -28, (0, 1)), **lying_legs)
press_down = key((40, 68), 90, S(0, -11, (0, 1)), S(-2, -11, (0, 1)), **lying_legs)
motion("EX003", [press_up, press_down], 2400, props=both_dumbbells, static=FLAT_BENCH)
motion("EX004", [press_up, press_down], 2600, props=bar_at_hand, static=FLAT_BENCH)
motion("EX008", [press_up, key((40, 68), 90, S(3, 3, (0, 1)), S(1, 3, (0, 1)), **lying_legs)], 2600,
       props=both_dumbbells, static=FLAT_BENCH)
INCLINE = line(52, 72, 70, 72) + line(52, 72, 30, 50) + line(64, 72, 64, FLOOR) + line(42, 62, 38, FLOOR)
motion("EX005", [key((54, 68), -45, S(4, -27, (0, 1)), S(2, -27, (0, 1)), W(80, FLOOR, (1, -1)), W(78, FLOOR, (1, -1))),
                 key((54, 68), -45, S(-4, -9, (0, 1)), S(-6, -9, (0, 1)), W(80, FLOOR, (1, -1)), W(78, FLOOR, (1, -1)))],
       2400, props=both_dumbbells, static=INCLINE)

# Seated machines: seat, back pad, handles on a lever arm.
SEAT = line(26, 64, 48, 64) + line(34, 64, 29, 26) + line(38, 64, 38, FLOOR)
seated_legs = dict(ff=W(60, FLOOR, (1, -0.3)), fb=W(58, FLOOR, (1, -0.3)))
motion("EX006", [key((40, 61), -8, S(29, 4, (-1, 0.5)), S(27, 4, (-1, 0.5)), **seated_legs),
                 key((40, 61), -8, S(11, 4, (-1, 0.5)), S(9, 4, (-1, 0.5)), **seated_legs)], 2400,
       props=lambda j, u: line(j["handF"][0], j["handF"][1], 74, 14) + circle(j["handF"][0], j["handF"][1], 2.5), static=SEAT)
motion("EX013", [key((40, 61), -8, S(3, -2, (0, 1)), S(1, -2, (0, 1)), **seated_legs),
                 key((40, 61), -8, S(4, -27, (0, 1)), S(2, -27, (0, 1)), **seated_legs)], 2400,
       props=lambda j, u: line(j["handF"][0], j["handF"][1], 16, 6) + circle(j["handF"][0], j["handF"][1], 2.5), static=SEAT)

# Standing presses, raises and curls.
motion("EX011", [stand(hf=S(4, -3, (0, 1)), hb=S(2, -3, (0, 1))), stand(hf=S(3, -28, (0, 1)), hb=S(1, -28, (0, 1)))], 2400, props=both_dumbbells)
motion("EX012", [stand(hf=S(6, -2, (0, 1)), hb=S(4, -2, (0, 1))), stand(hf=S(3, -28, (0, 1)), hb=S(1, -28, (0, 1)))], 2600, props=bar_at_hand)
front_feet = dict(ff=W(66, FLOOR, (1, 0)), fb=W(54, FLOOR, (-1, 0)))
motion("EX014", [key((60, STAND_Y), 0, S(6, 26, (1, 0.5)), S(-6, 26, (-1, 0.5)), **front_feet),
                 key((60, STAND_Y), 0, S(27, 1, (0, 1)), S(-27, 1, (0, 1)), **front_feet)], 2400, props=both_dumbbells)
curl_down, curl_up = S(3, 27, (0, 1)), S(8, 4, (-0.3, 1))
motion("EX027", [stand(hf=curl_down, hb=S(1, 27, (0, 1))), stand(hf=curl_up, hb=S(6, 4, (-0.3, 1)))], 2200, props=both_dumbbells)
motion("EX028", [stand(hf=curl_down, hb=S(1, 27, (0, 1))), stand(hf=curl_up, hb=S(6, 4, (-0.3, 1)))], 2200,
       props=lambda j, u: [("L", (j["handF"][0], j["handF"][1] - 5, j["handF"][0], j["handF"][1] + 5))] +
       [("L", (j["handB"][0], j["handB"][1] - 5, j["handB"][0], j["handB"][1] + 5))])
motion("EX029", [stand(hf=S(5, 27, (0, 1)), hb=S(3, 27, (0, 1))), stand(hf=S(9, 4, (-0.3, 1)), hb=S(7, 4, (-0.3, 1)))], 2400, props=bar_at_hand)
motion("EX030", [stand(hf=curl_down, hb=S(1, 27, (0, 1))), stand(hf=curl_up, hb=S(6, 4, (-0.3, 1)))], 2200,
       props=lambda j, u: cable(j["footF"], j["handF"]))
motion("EX031", [stand(torso=10, hf=S(11, 9, (-1, 0.2)), hb=S(9, 9, (-1, 0.2))), stand(torso=10, hf=S(5, 26, (-1, 0.2)), hb=S(3, 26, (-1, 0.2)))],
       2200, props=lambda j, u: cable((86, 6), j["handF"]), static=circle(86, 6, 2.5) + line(92, 2, 92, FLOOR))
motion("EX032", [stand(hf=S(-7, -6, (0.3, -1)), hb=S(-8, -6, (0.3, -1))), stand(hf=S(2, -28, (0.3, -1)), hb=S(1, -28, (0.3, -1)))],
       2400, props=one_dumbbell)

# Cables and bands while standing.
stagger = dict(ff=W(72, FLOOR), fb=W(46, FLOOR))
motion("EX007", [stand(torso=14, hip=(58, 56), hf=S(-14, 8, (0, 1)), hb=S(-12, 8, (0, 1)), **stagger),
                 stand(torso=14, hip=(58, 56), hf=S(25, 8, (0, 1)), hb=S(23, 8, (0, 1)), **stagger)], 2600,
       props=lambda j, u: cable((16, 12), j["handF"]), static=line(12, 2, 12, FLOOR) + circle(16, 12, 2.5))
motion("EX016", [key((60, STAND_Y), 0, S(4, 6, (0, 1)), S(-4, 6, (0, 1)), **front_feet),
                 key((60, STAND_Y), 0, S(26, 5, (0, 1)), S(-26, 5, (0, 1)), **front_feet)], 2000,
       props=lambda j, u: cable(j["handB"], j["handF"]))
motion("EX017", [stand(torso=-4, hf=S(26, 0, (0, 1)), hb=S(24, 0, (0, 1))), stand(torso=-4, hf=S(7, -5, (-1, -1)), hb=S(5, -5, (-1, -1)))],
       2200, props=lambda j, u: cable((104, 24), j["handF"]), static=line(108, 2, 108, FLOOR) + circle(104, 24, 2.5))
motion("EX025", [stand(hf=S(26, 14, (0, 1)), hb=S(24, 14, (0, 1))), stand(hf=S(3, 18, (-1, 0)), hb=S(1, 18, (-1, 0)))],
       2200, props=lambda j, u: cable((104, 62), j["handF"]), static=line(108, 40, 108, FLOOR) + circle(104, 62, 2.5))
motion("EX056", [stand(hf=S(7, 10, (0, 1)), hb=S(5, 10, (0, 1))), stand(hf=S(27, 9, (0, 1)), hb=S(25, 9, (0, 1)))],
       2400, props=lambda j, u: cable((14, 50), j["handF"]), static=line(10, 30, 10, FLOOR) + circle(14, 50, 2.5))
motion("EX070", [stand(hf=S(18, 21, (0, 1)), hb=S(16, 21, (0, 1))), stand(hf=S(1, -28, (0, 1)), hb=S(-1, -28, (0, 1))),
                 stand(hf=S(-17, 21, (0, 1)), hb=S(-19, 21, (0, 1)))], 3000,
       props=lambda j, u: line(j["handF"][0], j["handF"][1] - 3, j["handF"][0], j["handF"][1] + 3))

# Hanging and dips.
BAR = line(36, 8, 84, 8)
hang_legs = dict(ff=H(-18, 22, (1, 0)), fb=H(-20, 21, (1, 0)))
for ex in ("EX018", "EX019"):
    pole = (0.8, 0.6) if ex == "EX018" else (1, 0.3)
    motion(ex, [key((60, 67), 0, W(62, 8, pole), W(58, 8, pole), **hang_legs),
                key((58, 50), 4, W(62, 8, pole), W(58, 8, pole), **hang_legs)], 2600, static=BAR)
DIP_BARS = line(56, 50, 74, 50) + line(66, 50, 66, FLOOR)
dip_legs = dict(ff=H(-16, 22, (1, 0)), fb=H(-18, 21, (1, 0)))
motion("EX009", [key((58.9, 50.8), 6, W(64, 50, (-1, 0)), W(62, 50, (-1, 0)), **dip_legs),
                 key((52.7, 65.1), 14, W(64, 50, (-1, 0)), W(62, 50, (-1, 0)), **dip_legs)], 2400, static=DIP_BARS)
LOW_BENCH = bench(18, 44, 66)
motion("EX010", [key((48, 68), 2, W(40, 66, (-1, 0)), W(38, 66, (-1, 0)), W(78, FLOOR, (0, -1)), W(76, FLOOR, (0, -1))),
                 key((48, 81), -4, W(40, 66, (-1, 0)), W(38, 66, (-1, 0)), W(78, FLOOR, (0, -1)), W(76, FLOOR, (0, -1)))],
       2400, static=LOW_BENCH)

# Pulls.
pulldown_seat = line(30, 64, 50, 64) + line(40, 64, 40, FLOOR) + line(56, 56, 66, 56)
motion("EX020", [key((40, 62), -10, S(7, -27, (0, 1)), S(5, -27, (0, 1)), W(64, FLOOR), W(62, FLOOR)),
                 key((40, 62), -10, S(5, 3, (0, 1)), S(3, 3, (0, 1)), W(64, FLOOR), W(62, FLOOR))], 2400,
       props=lambda j, u: cable((46, 2), j["handF"]) + line(j["handF"][0] - 8, j["handF"][1], j["handF"][0] + 8, j["handF"][1]),
       static=pulldown_seat)
row_static = bench(18, 52, 74) + line(86, 68, 86, 90)
row_legs = dict(ff=W(83, 80, (0, -1)), fb=W(81, 80, (0, -1)))
motion("EX021", [key((34, 70), 26, S(23, 8, (0, 1)), S(21, 8, (0, 1)), **row_legs),
                 key((34, 70), -6, S(0, 11, (-1, 0)), S(-2, 11, (-1, 0)), **row_legs)], 2400,
       props=lambda j, u: cable((96, 76), j["handF"]), static=row_static + circle(96, 76, 2.5))
row_bench = bench(26, 80, 66)
motion("EX022", [key((42, 55), 70, S(1, 27, (0, 1)), W(72, 66, (0, 1)), W(36, FLOOR), W(28, 64, (0.5, 1))),
                 key((42, 55), 70, S(-7, 11, (-1, -1)), W(72, 66, (0, 1)), W(36, FLOOR), W(28, 64, (0.5, 1)))], 2200,
       props=one_dumbbell, static=row_bench)
hinge_feet = dict(ff=W(62, FLOOR), fb=W(60, FLOOR))
motion("EX023", [key((48, 57), 62, S(4, 27, (0, 1)), S(2, 27, (0, 1)), **hinge_feet),
                 key((48, 57), 62, S(-4, 13, (-1, -1)), S(-6, 13, (-1, -1)), **hinge_feet)], 2200, props=bar_at_hand)
SMITH_BAR = line(78, 46, 94, 46) + line(92, 46, 92, FLOOR)
motion("EX024", [key((56.7, 81.9), 74.6, W(85, 46, (0, 1)), W(83, 46, (0, 1)), W(20, FLOOR, (0, -1)), W(18, FLOOR, (0, -1)), toe="floor"),
                 key((50.7, 69.6), 54.0, W(85, 46, (0, 1)), W(83, 46, (0, 1)), W(20, FLOOR, (0, -1)), W(18, FLOOR, (0, -1)), toe="floor")],
       2400, static=SMITH_BAR)

# Floor work.
prone = dict(toe="down")
motion("EX026", [key((50, 85), 90, S(28, 0, (0, -1)), S(27, 1, (0, -1)), W(14, 89, (0, 1)), W(15, 90, (0, 1)), **prone),
                 key((50, 84), 82, S(28, -8, (0, -1)), S(27, -7, (0, -1)), W(14, 81, (0, 1)), W(15, 82, (0, 1)), **prone)], 3200)
motion("EX045", [key((52, 86), 92, W(60, 91, (0, -1)), W(58, 91, (0, -1)), W(30, FLOOR, (0.4, -1)), W(28, FLOOR, (0.4, -1))),
                 key((50, 72), 118, W(60, 91, (0, -1)), W(58, 91, (0, -1)), W(30, FLOOR, (0.4, -1)), W(28, FLOOR, (0.4, -1)))], 2400)
THRUST_BENCH = bench(62, 92, 70)
motion("EX046", [key((44, 86), 50.7, H(2, -6, (0, -1)), H(0, -6, (0, -1)), W(24, FLOOR, (0.3, -1)), W(22, FLOOR, (0.3, -1))),
                 key((38, 66), 90, H(2, -6, (0, -1)), H(0, -6, (0, -1)), W(24, FLOOR, (0.3, -1)), W(22, FLOOR, (0.3, -1)))], 2400,
       props=lambda j, u: plate(add(j["hip"], (0, -7))), static=THRUST_BENCH)
plank_arms = dict(hf=W(88, 91, (0, 1)), hb=W(86, 91, (0, 1)))
motion("EX051", [key((45, 83.1), 76.4, ff=W(8, FLOOR, (0, 1)), fb=W(6, FLOOR, (0, 1)), toe="floor", **plank_arms),
                 key((45, 82.3), 76.4, ff=W(8, FLOOR, (0, 1)), fb=W(6, FLOOR, (0, 1)), toe="floor", **plank_arms)], 3000)
motion("EX052", [key((45, 83.1), 76.4, S(0, -27, (0, 1)), W(86, 91, (0, 1)), W(8, FLOOR, (0, 1)), W(6, 91, (0, 1)), toe="floor"),
                 key((45, 85.0), 78.0, S(0, -27, (0, 1)), W(86, 91, (0, 1)), W(8, FLOOR, (0, 1)), W(6, 91, (0, 1)), toe="floor")], 3000)
tab_leg, ext_leg = H(-18, -19, (1, -1)), H(-37, -3, (1, -1))
arm_up, arm_over = S(0, -27, (0, 1)), S(27, -3, (0, 1))
db = lambda hf, hb, ff, fb: key((46, 86), 90, hf, hb, ff, fb)
motion("EX053", [db(arm_up, arm_up, tab_leg, tab_leg), db(arm_over, arm_up, tab_leg, ext_leg),
                 db(arm_up, arm_up, tab_leg, tab_leg), db(arm_up, arm_over, ext_leg, tab_leg)], 4000, mode="loop")
quad_hands = W(74, FLOOR, (-1, 0))
quad_leg = W(26, 90, (0, 1))
bd = lambda hf, hb, ff, fb: key((44, 66), 90, hf, hb, ff, fb, toe="down")
motion("EX057", [bd(quad_hands, W(72, FLOOR, (-1, 0)), quad_leg, W(24, 90, (0, 1))),
                 bd(S(27, -2, (0, -1)), W(72, FLOOR, (-1, 0)), quad_leg, H(-37, -2, (0, 1))),
                 bd(quad_hands, W(72, FLOOR, (-1, 0)), quad_leg, W(24, 90, (0, 1))),
                 bd(quad_hands, S(27, -2, (0, -1)), H(-37, -2, (0, 1)), W(24, 90, (0, 1)))], 4400, mode="loop")
motion("EX067", [bd(quad_hands, W(72, FLOOR, (-1, 0)), quad_leg, W(24, 90, (0, 1))) | dict(bend=6, head=40),
                 bd(quad_hands, W(72, FLOOR, (-1, 0)), quad_leg, W(24, 90, (0, 1))) | dict(bend=-6, head=-25)], 3600)
mc = lambda ff, fb: key((52.9, 75.8), 64.8, W(80, FLOOR, PUSH_ARMS), W(78, FLOOR, PUSH_ARMS), ff, fb, toe="floor")
motion("EX054", [mc(W(58, 86, (1, 0)), W(17, FLOOR, (0, 1))), mc(W(18.5, FLOOR, (0, 1)), W(56, 86, (1, 0)))], 900, mode="loop")
seated_v = dict(ff=W(72, 82, (0, -1)), fb=W(50, 82, (0, -1)))
motion("EX055", [key((60, 86), 8, S(16, 14, (0, 1)), S(13, 15, (0, 1)), **seated_v),
                 key((60, 86), -8, S(-16, 14, (0, 1)), S(-13, 15, (0, 1)), **seated_v)], 1800,
       props=lambda j, u: ball(mul(add(j["handF"], j["handB"]), 0.5)))

# Squats, lunges and hinges.
sq_top = dict(hip=(56, STAND_Y), torso=2)
motion("EX034", [stand(hf=S(3, 26), hb=S(1, 26)), stand(hip=(44, 74), torso=38, hf=S(27, 2, (0, 1)), hb=S(25, 2, (0, 1)))], 2400)
goblet = dict(hf=S(9, 8, (0, 1)), hb=S(8, 8, (0, 1)))
motion("EX035", [stand(**goblet), stand(hip=(44, 74), torso=32, **goblet)], 2400,
       props=lambda j, u: [("L", (j["handF"][0], j["handF"][1] - 5, j["handF"][0], j["handF"][1] + 5)),
                           ("C", (j["handF"][0], j["handF"][1] - 5, 2.8)), ("C", (j["handF"][0], j["handF"][1] + 5, 2.8))])
back_bar = dict(hf=S(-3, 3, (-1, 1)), hb=S(-5, 3, (-1, 1)))
motion("EX036", [stand(**back_bar), stand(hip=(44, 73), torso=44, **back_bar)], 2600,
       props=lambda j, u: plate(add(j["neck"], (-2, 0))))
motion("EX038", [stand(**back_bar), stand(hip=(46, 73), torso=24, **back_bar)], 2600,
       props=lambda j, u: plate(add(j["neck"], (-2, 0))), static=line(46, 2, 46, FLOOR) + line(78, 2, 78, FLOOR))
LEG_PRESS = line(28, 74, 50, 74) + line(34, 74, 16, 50) + line(40, 74, 40, FLOOR) + line(62, 66, 100, 28)
motion("EX037", [key((40, 72), -48, H(6, 4, (0, 1)), H(4, 4, (0, 1)), W(66, 50, (0, -1)), W(64, 50, (0, -1))),
                 key((40, 72), -48, H(6, 4, (0, 1)), H(4, 4, (0, 1)), W(80, 38, (0, -1)), W(78, 38, (0, -1)))], 2400,
       props=lambda j, u: line(j["footF"][0] - 6, j["footF"][1] - 7, j["footF"][0] + 6, j["footF"][1] + 7), static=LEG_PRESS)
motion("EX039", [stand(), stand(hip=(48, 70), torso=4, ff=W(60, FLOOR), fb=W(28, 90, (0, 1)))], 2600)
motion("EX040", [stand(), stand(hip=(58, 70), torso=4, ff=W(74, FLOOR), fb=W(40, 90, (0, 1)))], 2600, props=both_dumbbells)
BULGARIAN_BENCH = bench(12, 34, 70)
motion("EX041", [stand(hip=(52, 58), torso=4, ff=W(66, FLOOR), fb=W(26, 68, (0, 1)), toe="back"),
                 stand(hip=(50, 72), torso=12, ff=W(66, FLOOR), fb=W(26, 68, (0, 1)), toe="back")], 2600, static=BULGARIAN_BENCH)
BOX = line(60, 72, 86, 72) + line(60, 72, 60, FLOOR) + line(86, 72, 86, FLOOR)
motion("EX042", [stand(hip=(52, 64), torso=15, ff=W(70, 72), fb=W(46, FLOOR)),
                 stand(hip=(68, 36), torso=2, ff=W(70, 72), fb=W(64, 66, (1, 0)))], 2600, static=BOX)
motion("EX043", [stand(hf=S(3, 27, (0, 1)), hb=S(1, 27, (0, 1))), stand(hip=(48, 57), torso=75, hf=S(2, 27, (0, 1)), hb=S(0, 27, (0, 1)))],
       2600, props=both_dumbbells)
motion("EX044", [stand(hip=(54, 55), hf=S(2, 27, (0, 1)), hb=S(0, 27, (0, 1))), stand(hip=(44, 72), torso=55, hf=S(-6, 27, (0, 1)), hb=S(-8, 27, (0, 1)))],
       2800, props=bar_at_hand)
motion("EX047", [stand(hip=(48, 60), torso=60, hf=S(-12, 22, (0, 1)), hb=S(-14, 22, (0, 1))),
                 stand(hip=(56, 55), torso=-4, hf=S(27, 2, (0, 1)), hb=S(25, 2, (0, 1)))], 1400,
       props=lambda j, u: kettlebell(j["handF"]))
motion("EX048", [stand(), stand(hip=(57, 51), ff=W(60, 88), fb=W(57, 88), toe="floor")], 1800)
WALL = line(33, 10, 33, FLOOR)
wall_sit = dict(hf=H(16, -2, (0, 1)), hb=H(14, -2, (0, 1)), ff=W(62, FLOOR, (1, -1)), fb=W(60, FLOOR, (1, -1)))
motion("EX049", [key((40, 70), -2, **wall_sit), key((40, 71), -2, **wall_sit)], 3000, static=WALL)
motion("EX050", [stand(hip=(56, 55), fb=W(53, FLOOR)), stand(hip=(52, 57), torso=80, hf=S(2, 27, (0, 1)), hb=S(0, 27, (0, 1)), fb=H(-36, -6, (0, 1)))],
       3000)
motion("EX059", [stand(hip=(56, 54), torso=-6, hf=S(2, -25, (0, 1)), hb=S(0, -25, (0, 1))),
                 stand(hip=(48, 64), torso=58, hf=S(6, 26, (0, 1)), hb=S(4, 26, (0, 1)))], 1600,
       props=lambda j, u: ball(mul(add(j["handF"], j["handB"]), 0.5), 6))

# Conditioning.
motion("EX058", [stand(hip=(57, 54), ff=W(68, FLOOR), fb=W(48, FLOOR), hf=S(2, 27, (0, 1)), hb=S(0, 27, (0, 1))),
                 stand(hip=(57, 55.5), ff=W(48, FLOOR), fb=W(68, FLOOR), hf=S(2, 27, (0, 1)), hb=S(0, 27, (0, 1)))], 1200,
       mode="loop", props=both_dumbbells)
motion("EX060", [key((60, STAND_Y), 0, S(5, 26, (1, 0.5)), S(-5, 26, (-1, 0.5)), W(63, FLOOR, (1, 0)), W(57, FLOOR, (-1, 0))),
                 key((60, 52), 0, S(19, -20, (1, 0)), S(-19, -20, (-1, 0)), W(74, FLOOR, (1, 0)), W(46, FLOOR, (-1, 0)))], 900)
burpee_squat = stand(hip=(52, 74), torso=50, hf=W(74, FLOOR, (-1, -1)), hb=W(72, FLOOR, (-1, -1)))
burpee_plank = key((52.9, 75.8), 64.8, W(80, FLOOR, PUSH_ARMS), W(78, FLOOR, PUSH_ARMS), W(18.5, FLOOR, (0, 1)), W(17, FLOOR, (0, 1)))
burpee_jump = stand(hip=(57, 50), hf=S(4, -25, (0, 1)), hb=S(2, -25, (0, 1)), ff=W(60, 87), fb=W(57, 87))
burpee_plank_w = dict(burpee_plank, hf=W(80, FLOOR, PUSH_ARMS), hb=W(78, FLOOR, PUSH_ARMS), toe=None)
motion("EX061", [stand(hf=W(74, FLOOR, (-1, -1)), hb=W(72, FLOOR, (-1, -1)), hip=(52, 74), torso=50),
                 dict(burpee_plank_w), burpee_squat, burpee_jump], 2800, mode="loop")
motion("EX062", [stand(hip=(57, 54), hf=S(9, 24, (0, 1)), hb=S(7, 24, (0, 1)), ff=W(60, FLOOR), fb=W(57, FLOOR), toe="floor"),
                 stand(hip=(57, 51), hf=S(9, 24, (0, 1)), hb=S(7, 24, (0, 1)), ff=W(60, 89), fb=W(57, 89), toe="floor")], 700,
       props=lambda j, u: rope_loop((60, 52), u * 2 * math.pi))
TREADMILL = line(18, 88, 100, 88) + line(96, 88, 90, 40) + line(84, 40, 96, 40)
run = lambda ff, fb, hf, hb: key((58, 50), 10, hf, hb, ff, fb)
motion("EX063", [run(W(74, 86), H(-18, 28, (1, 0)), S(-8, 22, (0, 1)), S(10, 20, (-1, 1))),
                 run(H(-18, 28, (1, 0)), W(74, 86), S(10, 20, (-1, 1)), S(-8, 22, (0, 1)))], 800, mode="loop", static=TREADMILL)
BIKE = line(34, 50, 46, 50) + line(40, 50, 60, 78) + line(60, 78, 78, 42) + line(74, 42, 82, 42) + circle(84, 80, 10) + line(60, 78, 52, FLOOR) + line(60, 78, 70, FLOOR)
crank = lambda a: W(60 + 9 * math.cos(math.radians(a)), 78 + 9 * math.sin(math.radians(a)), (1, -0.4))
bike = lambda a: key((40, 48), 28, W(80, 42, (0, 1)), W(78, 42, (0, 1)), crank(a), crank(a + 180))
motion("EX064", [bike(0), bike(90), bike(180), bike(270)], 1200, mode="loop", static=BIKE)
ROWER = line(14, 86, 106, 86) + circle(100, 76, 6)
motion("EX065", [key((52, 82), 28, S(24, 4, (0, 1)), S(22, 4, (0, 1)), W(86, 84, (0, -1)), W(84, 84, (0, -1))),
                 key((36, 82), -16, S(-1, 11, (-1, 0)), S(-3, 11, (-1, 0)), W(86, 84, (0, -1)), W(84, 84, (0, -1)))], 2400,
       props=lambda j, u: cable((96, 76), j["handF"]), static=ROWER)
br = lambda hf, hb: stand(hip=(50, 64), torso=25, hf=hf, hb=hb, ff=W(62, FLOOR), fb=W(46, FLOOR))
motion("EX066", [br(S(22, 6, (0, 1)), S(22, 16, (0, 1))), br(S(22, 16, (0, 1)), S(22, 6, (0, 1)))], 700, mode="loop",
       props=lambda j, u: wave(j["handF"], (108, 88), u * 2 * math.pi) + wave(j["handB"], (108, 90), u * 2 * math.pi + math.pi),
       static=circle(108, 89, 2.5))

# Mobility.
motion("EX068", [stand(hip=(52, 74), torso=60, hf=S(4, 22, (0, 1)), hb=W(70, FLOOR, (-1, 0)), ff=W(76, FLOOR), fb=W(26, 90, (0, 1)), toe="back"),
                 stand(hip=(52, 74), torso=48, hf=S(0, -28, (0, 1)), hb=W(70, FLOOR, (-1, 0)), ff=W(76, FLOOR), fb=W(26, 90, (0, 1)), toe="back")], 3200)
kneel = dict(hf=H(4, -2, (-1, 0)), hb=H(2, -2, (-1, 0)), ff=W(74, FLOOR), fb=W(26, 90, (0, 1)), toe="back")
motion("EX069", [key((50, 66), 0, **kneel), key((55, 67), -5, **kneel)], 3400)


# ---------------------------------------------------------------- sampling

def ease(t):
    return (1 - math.cos(math.pi * t)) / 2


def sample(m, u):
    keys = m["keys"]
    n = len(keys)
    if m["mode"] == "loop":
        p = u * n
        i = int(p) % n
        return blend(keys[i], keys[(i + 1) % n], ease(p - int(p)))
    p = (1 - math.cos(2 * math.pi * u)) / 2 * (n - 1)  # 0 -> last -> 0
    i = min(int(p), n - 2)
    return blend(keys[i], keys[i + 1], p - i)


def flatten(prims):
    types, nums = [], []
    for t, values in prims:
        types.append(t if t != "P" else f"P{len(values) // 2}")
        nums += values
    return types, nums


def r1(values):
    return [round(v, 1) for v in values]


def build():
    out = {}
    for ex_id in sorted(M):
        m = M[ex_id]
        frames, prop_types = [], None
        for f in range(FRAMES):
            u = f / FRAMES
            joints = pose(sample(m, u))
            props = m["props"](joints, u)
            types, nums = flatten(props)
            assert prop_types in (None, types), f"{ex_id}: props change shape between frames"
            prop_types = types
            frames.append(r1([c for name in JOINTS for c in joints[name]] + nums))
        s_types, s_nums = flatten(m["static"])
        out[ex_id] = {"ms": m["ms"], "props": prop_types, "frames": frames, "static": {"types": s_types, "values": r1(s_nums)}}
    # The view starts above y = 0 so arms raised overhead stay inside it.
    return {"version": 1, "joints": JOINTS, "floor": FLOOR, "top": -10, "width": 120, "height": 104, "animations": out}


def preview(data, folder):
    from PIL import Image, ImageDraw
    os.makedirs(folder, exist_ok=True)
    ids = sorted(data["animations"])
    scale, cols, per_page = 2, 6, 3
    for page in range(0, len(ids), per_page * 2):
        chunk = ids[page:page + per_page * 2]
        img = Image.new("RGB", (120 * scale * cols, 100 * scale * len(chunk) + 14 * len(chunk)), (24, 26, 31))
        d = ImageDraw.Draw(img)
        for row, ex_id in enumerate(chunk):
            anim = data["animations"][ex_id]
            for c in range(cols):
                frame = anim["frames"][c * FRAMES // cols]
                ox, oy = c * 120 * scale, row * (100 * scale + 14)
                P = lambda x, y: (ox + x * scale, oy + 14 + y * scale)
                d.text((ox + 4, oy), ex_id if c == 0 else "", fill=(200, 200, 200))
                d.line([P(4, FLOOR), P(116, FLOOR)], fill=(70, 74, 80), width=2)
                draw_prims(d, P, anim["static"]["types"], anim["static"]["values"], scale)
                j = {name: (frame[2 * i], frame[2 * i + 1]) for i, name in enumerate(JOINTS)}
                dim, bright = (60, 110, 70), (120, 220, 140)
                for side, col in (("B", dim), ("F", bright)):
                    d.line([P(*j["neck"]), P(*j["elbow" + side]), P(*j["hand" + side])], fill=col, width=4 * scale // 2 + 2)
                    d.line([P(*j["hip"]), P(*j["knee" + side]), P(*j["foot" + side]), P(*j["toe" + side])], fill=col, width=4 * scale // 2 + 2)
                d.line([P(*j["hip"]), P(*j["spine"]), P(*j["neck"])], fill=bright, width=5)
                hx, hy = P(*j["head"])
                d.ellipse([hx - 6 * scale, hy - 6 * scale, hx + 6 * scale, hy + 6 * scale], outline=bright, width=3)
                draw_prims(d, P, anim["props"], frame[2 * len(JOINTS):], scale)
        img.save(os.path.join(folder, f"sheet_{page // (per_page * 2):02d}.png"))


def draw_prims(d, P, types, values, scale):
    i = 0
    for t in types:
        if t == "L":
            x0, y0, x1, y1 = values[i:i + 4]
            d.line([P(x0, y0), P(x1, y1)], fill=(170, 175, 185), width=3)
            i += 4
        elif t in ("C", "D"):
            x, y, r = values[i:i + 3]
            cx, cy = P(x, y)
            box = [cx - r * scale, cy - r * scale, cx + r * scale, cy + r * scale]
            if t == "C":
                d.ellipse(box, outline=(170, 175, 185), width=3)
            else:
                d.ellipse(box, fill=(170, 175, 185))
            i += 3
        else:
            n = int(t[1:])
            pts = values[i:i + 2 * n]
            d.line([P(pts[k], pts[k + 1]) for k in range(0, 2 * n, 2)], fill=(170, 175, 185), width=3)
            i += 2 * n


if __name__ == "__main__":
    root = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
    data = build()
    target = os.path.join(root, "app", "src", "main", "assets", "exercise_animations.json")
    with open(target, "w", encoding="utf-8", newline="\n") as f:
        json.dump(data, f, separators=(",", ":"))
    print(f"{len(data['animations'])} animations, {os.path.getsize(target) // 1024} KB -> {target}")
    if "--preview" in sys.argv:
        preview(data, sys.argv[sys.argv.index("--preview") + 1])
