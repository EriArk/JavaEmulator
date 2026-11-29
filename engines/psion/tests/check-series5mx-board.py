"""Check visible 4Play rows captured by epoc32-replay in 5mx-16 mode."""
import sys
from PIL import Image

with Image.open(sys.argv[1]) as frame:
    assert frame.size == (640, 240), frame.size
    for y in (66, 136, 206):
        for x in range(110, 531, 70):
            hole = frame.getpixel((x, y))
            board = frame.getpixel((x - 32, y))
            assert sum(hole) < sum(board), (x, y, hole, board)
print("All seven columns are visible across three rows on the 5mx LCD.")
