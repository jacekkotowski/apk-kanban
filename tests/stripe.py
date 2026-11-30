"""Counts the family-colour pixels in a screenshot, without the accessibility tree (a WebView's tree can lag behind the page).
Usage: python3 stripe.py shot.png   -> prints how many pixels have the first family colour (light #1F6FB5, dark #6EB0F0).
A card of a family has a thick stripe and an initial badge in that colour; a few hundred pixels mean they are on the screen."""
import sys

from chip import read_png


def main():
    w, h, bpp, rows = read_png(sys.argv[1])
    n = 0
    for row in rows:
        for x in range(w):
            px = row[x * bpp:x * bpp + 3]
            if any(all(abs(px[k] - want[k]) <= 5 for k in range(3)) for want in ((31, 111, 181), (110, 176, 240))):
                n += 1
    print(n)


if __name__ == "__main__":
    main()
