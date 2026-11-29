"""Check the sound-enabled 4Play replay and the menu opened after the third reply."""
from pathlib import Path
import sys

directory = Path(sys.argv[1])


def frame(name):
    header, size, maximum, rgb = (directory / (name + ".ppm")).read_bytes().split(b"\n", 3)
    if (header, size, maximum) != (b"P6", b"640 480", b"255") or len(rgb) != 640 * 480 * 3:
        raise ValueError(f"Invalid Series 7 frame: {name}")
    return rgb


def pixel(rgb, x, y):
    offset = (640 * y + x) * 3
    return tuple(rgb[offset:offset + 3])


for turn, name in enumerate(("board", "move", "second-move", "third-move")):
    rgb = frame(name)
    cells = [pixel(rgb, 111 + 70 * col, 65 + 70 * row) for row in range(6) for col in range(7)]
    pale = sum(r > 100 and b > 65 for r, g, b in cells)
    yellow = sum(r > 130 and g > 75 and b < 65 for r, g, b in cells)
    if (pale, yellow) != (turn, turn):
        sys.exit(f"{name}: expected {turn} pieces per player, found {pale} and {yellow}")
if pixel(frame("game-menu"), 30, 13) != (255, 255, 255):
    sys.exit("The guest did not open the File menu after the last reply")
pcm = (directory / "moves.pcm").read_bytes()
if len(pcm) < 16000 or not any(pcm):
    sys.exit("Expected at least one second of game audio including nonzero samples")
print("Three sound-enabled moves, three replies, guest menu and PCM passed.")
