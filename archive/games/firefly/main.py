# SPDX-License-Identifier: MIT
import engine_main
import engine
import engine_io as pad
from engine_draw import Color
from engine_math import Vector2
from engine_nodes import Rectangle2DNode, CameraNode

camera = CameraNode()
engine.fps_limit(30)
ink = Color(0.04, 0.09, 0.19)
sea = Color(0.08, 0.34, 0.53)
mint = Color(0.16, 0.92, 0.78)
rose = Color(1.0, 0.27, 0.39)
sun = Color(1.0, 0.81, 0.32)

def box(x, y, w, h, c, layer):
    return Rectangle2DNode(position=Vector2(x, y), width=w, height=h, color=c, layer=layer)

bg = box(0, 0, 128, 128, ink, 1)

# Reach the gold lantern through drifting clouds. A dashes through them.
player = box(0, 50, 8, 8, mint, 3)
goal = box(0, -54, 15, 9, sun, 2)
bugs = [box(i * 19 - 46, i * 16 - 38, 22, 6, rose, 2) for i in range(6)]
lights = [box(i * 12 - 54, 60, 8, 3, sea, 2) for i in range(10)]
score = cooldown = 0
while True:
    if not engine.tick():
        continue
    p = player.position
    if pad.A.is_just_pressed and cooldown == 0:
        cooldown = 30
        p.y -= 18
    cooldown = max(0, cooldown - 1)
    player.color = mint if not cooldown else sea
    p.x = min(60, max(-60, p.x + (int(pad.RIGHT.is_pressed) - int(pad.LEFT.is_pressed)) * 3))
    p.y = min(52, max(-55, p.y + (int(pad.DOWN.is_pressed) - int(pad.UP.is_pressed)) * 2))
    for i, bug in enumerate(bugs):
        b = bug.position
        b.x = (b.x + 75 + (1 + i % 3) * (1 if i % 2 else -1)) % 150 - 75
        if abs(p.x - b.x) < 15 and abs(p.y - b.y) < 7:
            p.y = 50
    if p.y < -46 and abs(p.x - goal.position.x) < 11:
        score = score % 10 + 1
        goal.position.x = (score * 43) % 104 - 52
        p.y = 50
        for i, light in enumerate(lights):
            light.color = sun if i < score else sea
