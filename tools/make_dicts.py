"""
Builds the keyboard's word lists from Hermit Dave's FrequencyWords (OpenSubtitles 2018),
https://github.com/hermitdave/FrequencyWords - content under CC BY-SA 4.0.

  python3 tools/make_dicts.py en_50k.txt pt_50k.txt keys/src/main/assets/dict

English: the source splits contractions ("don" + "'t"), so they are put back together here
with estimated frequencies, and the broken halves are dropped.
"""
import re
import sys

def read(path):
    out = []
    with open(path, encoding="utf-8") as f:
        for line in f:
            parts = line.strip().split(" ")
            if len(parts) == 2:
                out.append((parts[0].lower(), int(parts[1])))
    return out

def english(rows):
    freq = dict(rows)
    drop = set("""didn doesn isn wasn aren haven hasn couldn wouldn shouldn weren hadn mustn don
        im dont cant thats youre didnt ive doesnt isnt theyre wont ll ve re""".split())
    keep = {}
    for w, n in rows:
        if w in drop or w.startswith("'") or w.endswith("'"):
            continue
        if not re.fullmatch(r"[a-z]+(['-][a-z]+)*", w):
            continue
        if len(w) == 1 and w not in ("a", "i"):
            continue
        keep[w] = n
    def f(w):
        return freq.get(w, 0)
    nt = f("'t")
    contractions = {
        "don't": f("don"), "didn't": f("didn"), "doesn't": f("doesn"), "isn't": f("isn"),
        "wasn't": f("wasn"), "aren't": f("aren"), "haven't": f("haven"), "hasn't": f("hasn"),
        "couldn't": f("couldn"), "wouldn't": f("wouldn"), "shouldn't": f("shouldn"),
        "weren't": f("weren"), "hadn't": f("hadn"), "mustn't": f("mustn"),
        "can't": int(f("can") * 0.25), "won't": int(f("won") * 0.6), "ain't": int(nt * 0.01),
        "i'm": f("'m"),
        "you're": int(f("'re") * 0.5), "we're": int(f("'re") * 0.25), "they're": int(f("'re") * 0.25),
        "i'll": int(f("'ll") * 0.35), "you'll": int(f("'ll") * 0.2), "we'll": int(f("'ll") * 0.15),
        "they'll": int(f("'ll") * 0.1), "he'll": int(f("'ll") * 0.05), "she'll": int(f("'ll") * 0.05),
        "it'll": int(f("'ll") * 0.05), "that'll": int(f("'ll") * 0.05),
        "i've": int(f("'ve") * 0.45), "you've": int(f("'ve") * 0.2), "we've": int(f("'ve") * 0.15),
        "they've": int(f("'ve") * 0.1), "could've": int(f("'ve") * 0.03), "would've": int(f("'ve") * 0.03),
        "should've": int(f("'ve") * 0.02),
        "i'd": int(f("'d") * 0.4), "you'd": int(f("'d") * 0.2), "he'd": int(f("'d") * 0.1),
        "she'd": int(f("'d") * 0.08), "we'd": int(f("'d") * 0.08), "they'd": int(f("'d") * 0.08),
        "it's": int(f("'s") * 0.3), "that's": int(f("'s") * 0.2), "he's": int(f("'s") * 0.1),
        "what's": int(f("'s") * 0.08), "she's": int(f("'s") * 0.06), "there's": int(f("'s") * 0.06),
        "let's": int(f("'s") * 0.05), "here's": int(f("'s") * 0.03), "who's": int(f("'s") * 0.03),
        "where's": int(f("'s") * 0.02), "how's": int(f("'s") * 0.01),
        "o'clock": f("'clock"),
    }
    for w, n in contractions.items():
        if n > 0:
            keep[w] = max(keep.get(w, 0), n)
    # "I" is always a capital.
    out = []
    for w, n in keep.items():
        if w == "i" or w.startswith("i'"):
            w = "I" + w[1:]
        out.append((w, n))
    return out

def portuguese(rows):
    out = []
    for w, n in rows:
        if not re.fullmatch(r"[a-zà-ÿ]+(-[a-zà-ÿ]+)*", w):
            continue
        if len(w) == 1 and w not in ("a", "e", "o", "é", "à"):
            continue
        out.append((w, n))
    return out

def write(rows, path):
    rows = sorted(rows, key=lambda r: -r[1])
    with open(path, "w", encoding="utf-8") as f:
        for w, n in rows:
            f.write(f"{w}\t{n}\n")
    print(path, len(rows))

if __name__ == "__main__":
    en, pt, out = sys.argv[1], sys.argv[2], sys.argv[3]
    write(english(read(en)), f"{out}/en.txt")
    write(portuguese(read(pt)), f"{out}/pt.txt")
