"""Tells light from dark in a screenshot, without the accessibility tree. Usage: python3 dark.py shot.png dark|light
Prints the share (in percent) of pixels that have the page background of that theme (dark #1B2A41, light #F6F4EF)."""
import sys

from chip import read_png


def main():
    w, h, bpp, rows = read_png(sys.argv[1])
    want = (27, 42, 65) if sys.argv[2] == "dark" else (246, 244, 239)
    n = 0
    for row in rows:
        for x in range(0, w, 2):
            px = row[x * bpp:x * bpp + 3]
            if all(abs(px[k] - want[k]) <= 6 for k in range(3)):
                n += 1
    print(100 * n * 2 // (w * h))


if __name__ == "__main__":
    main()
