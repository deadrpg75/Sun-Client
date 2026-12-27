#!/usr/bin/env python3
"""Turns a policy written in Markdown into plain text for the Windows installer and zip.

    policy-text.py <policy.md> <policy.txt>

Tables become one paragraph per row, links keep their address, "> " notes are left out. UTF-8 with a byte order mark and
Windows line ends, so Notepad and the installer read it correctly."""
import re, sys, textwrap

def plain(s):
    s = re.sub(r"\[([^\]]+)\]\(([^)]+)\)", lambda m: m[1] + " (" + m[2] + ")" if m[2].startswith("http") else m[1], s)
    return s.replace("**", "").replace("`", "")

def wrap(s, first="", rest=""):
    return textwrap.wrap(s, 88, initial_indent=first, subsequent_indent=rest, break_long_words=False, break_on_hyphens=False)

out, para, head = [], [], None

def flush():
    if para:
        text = plain(" ".join(para))
        out.extend(wrap(text[2:], "- ", "  ") if text.startswith("- ") else wrap(text))
        para.clear()

for line in open(sys.argv[1], encoding="utf-8").read().split("\n"):
    t = line.strip()
    if t.startswith("|"):
        flush()
        cells = [plain(c.strip()) for c in t.strip("|").split("|")]
        if head is None:
            head = cells
        elif not all(re.fullmatch(r":?-+:?", c) for c in cells):
            out.extend(wrap(cells[0], "- ", "  "))
            for h, c in zip(head[1:], cells[1:]):
                out.extend(wrap(h + ": " + c, "    ", "      "))
        continue
    head = None
    if t.startswith(">"):
        continue
    if not t or t.startswith("#") or t.startswith("- "):
        flush()
    if t.startswith("#"):
        title = plain(t.lstrip("# "))
        out.extend([title, ("=" if t.startswith("# ") else "-") * len(title)])
    elif t:
        para.append(t)
    elif out and out[-1]:
        out.append("")
flush()
open(sys.argv[2], "w", encoding="utf-8-sig", newline="\r\n").write("\n".join(out).strip() + "\n")
