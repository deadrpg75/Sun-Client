#!/usr/bin/env python3
"""Builds a tiny v2 mapping official -> Legacy Fabric intermediary -> MCP (stable_22) names for 1.8.9.

The 1.8.9 Sun Client mod is written against MCP names; with this file as Loom's mappings the Legacy Fabric build
compiles the same sources and remaps them to Legacy Fabric's intermediary names.
Usage: merge.py <yarn mappings.tiny> <mcp mappings.tiny (official/x/named)> <out.tiny>
"""
import sys


def read(path):
    """{class_off: (cols, {('f'|'m', name_off, desc_off): cols})}; cols = names per namespace."""
    classes, cur = {}, None
    with open(path, encoding="utf-8") as f:
        header = f.readline().rstrip("\n").split("\t")
        for line in f:
            line = line.rstrip("\n")
            if line.startswith("c\t"):
                cols = line.split("\t")[1:]
                cur = classes.setdefault(cols[0], (cols, {}))[1]
            elif line.startswith("\tf\t") or line.startswith("\tm\t"):
                p = line.split("\t")
                kind, desc, names = p[1], p[2], p[3:]
                cur[(kind, names[0], desc)] = names
    return header, classes


def main():
    _, yarn = read(sys.argv[1])
    _, mcp = read(sys.argv[2])
    out = ["tiny\t2\t0\tofficial\tintermediary\tnamed"]
    named_cls = n_cls = n_mem = n_hit = 0
    for off, (ycols, ymembers) in sorted(yarn.items()):
        m = mcp.get(off)
        name = m[0][2] if m else ycols[1]
        named_cls += 1 if m else 0
        n_cls += 1
        out.append("c\t%s\t%s\t%s" % (off, ycols[1], name))
        mm = m[1] if m else {}
        for key, ynames in ymembers.items():
            kind, noff, desc = key
            hit = mm.get(key)
            n_mem += 1
            n_hit += 1 if hit else 0
            out.append("\t%s\t%s\t%s\t%s\t%s" % (kind, desc, noff, ynames[1], hit[2] if hit else ynames[1]))
    with open(sys.argv[3], "w", encoding="utf-8") as f:
        f.write("\n".join(out) + "\n")
    print("classes %d (%d with MCP names), members %d (%d with MCP names)" % (n_cls, named_cls, n_mem, n_hit))


if __name__ == "__main__":
    main()
