#!/usr/bin/env python3
"""Draw SVG charts from results.csv using only the standard library."""
import csv
import math
from pathlib import Path

HERE = Path(__file__).resolve().parent / "results"
SURFACE, INK, MUTED, GRID = "#fcfcfb", "#0b0b0b", "#52514e", "#e4e3df"
BLUE, AQUA, YELLOW = "#2a78d6", "#1baf7a", "#eda100"
W, H, LEFT, RIGHT, TOP, BOTTOM = 720, 380, 70, 150, 70, 56


def rows():
    with open(HERE / "results.csv", newline="") as handle:
        return list(csv.DictReader(handle))


def pick(data, experiment, column):
    return {r["config"]: float(r[column]) for r in data
            if r["experiment"] == experiment and r[column]}


def nice_top(value):
    step = 10 ** math.floor(math.log10(value))
    for factor in (1, 2, 2.5, 5, 10):
        if value <= factor * step:
            return factor * step


def text(x, y, content, size=12, anchor="middle", colour=MUTED, weight=400):
    return (f'<text x="{x:.1f}" y="{y:.1f}" font-size="{size}" font-weight="{weight}" '
            f'text-anchor="{anchor}" fill="{colour}">{content}</text>')


def line_chart(file, title, subtitle, x_label, y_label, categories, series):
    top = nice_top(max(max(values) for _, values, _, _ in series) * 1.08)
    plot_w, plot_h = W - LEFT - RIGHT, H - TOP - BOTTOM

    def x(i):
        return LEFT + plot_w * (i + 0.5) / len(categories)

    def y(value):
        return TOP + plot_h * (1 - value / top)

    out = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {W} {H}" width="{W}" '
           f'height="{H}" font-family="system-ui, sans-serif">',
           f'<rect width="{W}" height="{H}" fill="{SURFACE}"/>',
           text(LEFT, 24, title, 16, "start", INK, 600),
           text(LEFT, 42, subtitle, 12, "start")]
    for tick in range(5):
        value = top * tick / 4
        out.append(f'<line x1="{LEFT}" x2="{W - RIGHT}" y1="{y(value):.1f}" '
                   f'y2="{y(value):.1f}" stroke="{GRID}"/>')
        out.append(text(LEFT - 8, y(value) + 4, f"{value:g}", 11, "end"))
    for i, name in enumerate(categories):
        out.append(text(x(i), H - BOTTOM + 18, name))
    out.append(text(LEFT + plot_w / 2, H - 14, x_label))
    out.append(f'<text transform="translate(16 {TOP + plot_h / 2}) rotate(-90)" '
               f'font-size="12" text-anchor="middle" fill="{MUTED}">{y_label}</text>')

    for index, (name, values, colour, dash) in enumerate(series):
        points = " ".join(f"{x(i):.1f},{y(v):.1f}" for i, v in enumerate(values))
        out.append(f'<polyline points="{points}" fill="none" stroke="{colour}" '
                   f'stroke-width="2" stroke-dasharray="{dash}"/>')
        for i, value in enumerate(values):
            out.append(f'<circle cx="{x(i):.1f}" cy="{y(value):.1f}" r="4" fill="{colour}" '
                       f'stroke="{SURFACE}" stroke-width="2">'
                       f'<title>{name}, {categories[i]}: {value:g}</title></circle>')
        key_y = TOP + 8 + index * 22
        out.append(f'<line x1="{W - RIGHT + 14}" x2="{W - RIGHT + 38}" y1="{key_y}" '
                   f'y2="{key_y}" stroke="{colour}" stroke-width="2" '
                   f'stroke-dasharray="{dash}"/>')
        out.append(text(W - RIGHT + 44, key_y + 4, name, 12, "start", INK))
    out.append("</svg>")
    (HERE / file).write_text("\n".join(out))


def main():
    data = rows()
    workers = ["1", "2", "4", "8", "16"]
    local = pick(data, "workers-local", "throughput_per_s")
    remote = pick(data, "workers-remote", "throughput_per_s")
    # 4.3: one core, 4 ms CPU + 6 ms wait.
    predicted = [min(int(n) * 1000 / 10, 1000 / 4) for n in workers]

    line_chart("throughput-vs-workers.svg", "Throughput by worker threads",
               "One CPU core; each request is 4 ms CPU + 6 ms wait; 32 clients",
               "Worker threads", "Requests per second", workers,
               [("Predicted (4.3)", predicted, YELLOW, "6 4"),
                ("Local call", [local[n] for n in workers], BLUE, ""),
                ("Remote (RMI)", [remote[n] for n in workers], AQUA, "")])

    local_ms = pick(data, "workers-local", "mean_ms")
    remote_ms = pick(data, "workers-remote", "mean_ms")
    line_chart("latency-vs-workers.svg", "Mean latency by worker threads",
               "Same load; latency includes time queued for a worker",
               "Worker threads", "Mean latency (ms)", workers,
               [("Local call", [local_ms[n] for n in workers], BLUE, ""),
                ("Remote (RMI)", [remote_ms[n] for n in workers], AQUA, "")])

    clients = ["1", "5", "10", "25", "50"]
    rate = pick(data, "concurrent-getMark-memory", "throughput_per_s")
    line_chart("concurrent-getmark-memory.svg", "getMark throughput by concurrent clients",
               "Server in its own process, loopback RMI",
               "Concurrent client threads", "Requests per second", clients,
               [("getMark", [rate[n] for n in clients], BLUE, "")])


if __name__ == "__main__":
    main()
