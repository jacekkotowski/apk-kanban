"""Finds the timer chip in a screenshot, without the accessibility tree (a WebView's tree can lag behind the page).
Usage: python3 chip.py shot.png   -> prints "x y" of the centre of the chip-coloured pixels in the top part of the
screen, or nothing when there are too few of them. The chip is the accent colour of the page (light #2f6fb3, dark #7FB0E8)."""
import struct
import sys
import zlib


def read_png(path):
    data = open(path, "rb").read()
    assert data[:8] == b"\x89PNG\r\n\x1a\n"
    pos, idat, w, h, ctype = 8, b"", 0, 0, 2
    while pos < len(data):
        n, kind = struct.unpack(">I4s", data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + n]
        if kind == b"IHDR":
            w, h, depth, ctype = struct.unpack(">IIBB", body[:10])
            assert depth == 8 and ctype in (2, 6)
        elif kind == b"IDAT":
            idat += body
        pos += 12 + n
    bpp = 4 if ctype == 6 else 3
    raw = zlib.decompress(idat)
    stride = w * bpp
    rows, prev = [], bytearray(stride)
    i = 0
    for _ in range(h):
        f = raw[i]
        line = bytearray(raw[i + 1:i + 1 + stride])
        i += 1 + stride
        for x in range(stride):
            a = line[x - bpp] if x >= bpp else 0
            b = prev[x]
            c = prev[x - bpp] if x >= bpp else 0
            if f == 1:
                line[x] = (line[x] + a) & 255
            elif f == 2:
                line[x] = (line[x] + b) & 255
            elif f == 3:
                line[x] = (line[x] + ((a + b) >> 1)) & 255
            elif f == 4:
                p = a + b - c
                pa, pb, pc = abs(p - a), abs(p - b), abs(p - c)
                pr = a if pa <= pb and pa <= pc else (b if pb <= pc else c)
                line[x] = (line[x] + pr) & 255
        rows.append(line)
        prev = line
    return w, h, bpp, rows


def near(px, want):
    return all(abs(px[k] - want[k]) < 14 for k in range(3))


def main():
    w, h, bpp, rows = read_png(sys.argv[1])
    xs, ys = [], []
    for y in range(int(h * 0.04), int(h * 0.20)):
        row = rows[y]
        for x in range(w):
            px = row[x * bpp:x * bpp + 3]
            if near(px, (47, 111, 179)) or near(px, (127, 176, 232)):
                xs.append(x)
                ys.append(y)
    if len(xs) > 300:
        print("%d %d" % (sum(xs) // len(xs), sum(ys) // len(ys)))


if __name__ == "__main__":
    main()
