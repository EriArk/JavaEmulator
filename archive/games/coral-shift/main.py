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

# Slide rows sideways or columns vertically to form four solid reefs.
colors = [rose, mint, sun, sea]
cells = [box(i % 4 * 26 - 39, i // 4 * 26 - 39, 22, 22, sea, 3) for i in range(16)]
cursor = box(0, 0, 26, 26, Color(1, 1, 1), 2)
x = y = 0
board = []
level = 1

def rotate(row, offset):
    data = [board[i] for i in row]
    for i, j in enumerate(row):
        board[j] = data[(i - offset) % 4]

while True:
    if not engine.tick():
        continue
    if not board or pad.B.is_just_pressed:
        board = [i // 4 for i in range(16)]
        for k in range(level + 1):
            rotate(list(range((k * 3 + 1) % 4, 16, 4)), 1 + k % 3)
            rotate(list(range((k % 4) * 4, (k % 4) * 4 + 4)), -1)
    dx = int(pad.RIGHT.is_just_pressed) - int(pad.LEFT.is_just_pressed)
    dy = int(pad.DOWN.is_just_pressed) - int(pad.UP.is_just_pressed)
    if pad.A.is_pressed:
        if dx:
            rotate(list(range(y * 4, y * 4 + 4)), dx)
        if dy:
            rotate(list(range(x, 16, 4)), dy)
    x, y = (x + dx) % 4, (y + dy) % 4
    cursor.position.x, cursor.position.y = x * 26 - 39, y * 26 - 39
    for i, tile in enumerate(cells):
        tile.color = colors[board[i]]
    if all(board[i] == board[i // 4 * 4] for i in range(16)):
        level = level % 7 + 1
        board = []
