#!/usr/bin/env python3
"""Build the local Bedrock doll pack from the original Java Edition assets."""

import argparse
import io
import json
import math
import re
import subprocess
import zipfile
from pathlib import Path

from PIL import Image


ROOT = Path(__file__).resolve().parents[1]
UPSTREAM = "62303aa58bbd5ee52498f3ad0fbf4a0c7d04c183"
ASSETS = "src/main/resources/assets/kaleidoscope_doll"
TAG = "src/generated/resources/data/kaleidoscope_doll/tags/items/sponsored_dolls.json"
REGISTER = "src/main/java/com/github/ysbbbbbb/kaleidoscopedoll/event/ModRegisterEvent.java"
NAMESPACE = "kaleidoscope_doll:"
VERTICES = {
    "down": (4, 0, 1, 5), "up": (3, 7, 6, 2),
    "north": (2, 1, 0, 3), "south": (7, 4, 5, 6),
    "west": (3, 0, 4, 7), "east": (6, 5, 1, 2),
}
# Bedrock renderer vertex order, expressed in the original Java coordinates.
BEDROCK_VERTICES = {
    "down": (0, 1, 5, 4), "up": (7, 6, 2, 3),
    "north": (3, 2, 1, 0), "south": (6, 7, 4, 5),
    "west": (7, 3, 0, 4), "east": (2, 6, 5, 1),
}


def git(*args):
    return subprocess.check_output(["git", "-C", str(ROOT), *args])


def model_path(reference):
    return f"{ASSETS}/models/{reference.removeprefix(NAMESPACE)}.json"


def texture_path(reference):
    return f"{ASSETS}/textures/{reference.removeprefix(NAMESPACE)}.png"


def inherited_model(source, path):
    model = json.loads(source.read(path))
    parent = model.get("parent")
    if parent and parent.startswith(NAMESPACE):
        base = inherited_model(source, model_path(parent))
        for key in ("textures", "display"):
            if key in model:
                model[key] = base.get(key, {}) | model[key]
        return base | model
    return model


def texture_ref(model, ref):
    seen = set()
    while ref.startswith("#") and ref not in seen:
        seen.add(ref)
        ref = model["textures"][ref[1:]]
    if not ref.startswith(NAMESPACE):
        raise ValueError(f"Unsupported face texture: {ref}")
    return ref


def power_of_two(size):
    return 1 << (size - 1).bit_length()


def texture_tiles(source, refs):
    tiles = {}
    for ref in refs:
        path = texture_path(ref)
        with Image.open(io.BytesIO(source.read(path))) as image:
            sprite = image.convert("RGBA")
        metadata = path + ".mcmeta"
        if metadata not in source.NameToInfo:
            tiles[ref] = (sprite, None, [])
            continue
        animation = json.loads(source.read(metadata))["animation"]
        if animation.get("interpolate"):
            raise ValueError(f"Interpolated animation is not supported: {ref}")
        square = min(sprite.size)
        width = animation.get("width", sprite.width if "height" in animation else square)
        height = animation.get("height", sprite.height if "width" in animation else square)
        if sprite.width % width or sprite.height % height:
            raise ValueError(f"Invalid frame dimensions: {ref}")
        columns = sprite.width // width
        frame_count = columns * (sprite.height // height)
        frames = []
        for entry in animation.get("frames", range(frame_count)):
            number = entry if isinstance(entry, int) else entry["index"]
            delay = entry.get("time", animation.get("frametime", 1)) if isinstance(entry, dict) else animation.get("frametime", 1)
            if not 0 <= number < frame_count or delay < 1:
                raise ValueError(f"Invalid animation frame: {ref}")
            x, y = number % columns * width, number // columns * height
            frames.append((sprite.crop((x, y, x + width, y + height)), delay))
        tiles[ref] = (frames[0][0], (width, height), frames)
    return tiles


def atlas_for(tiles):
    width = power_of_two(sum(tile.width for tile, _, _ in tiles.values()))
    height = power_of_two(max(tile.height for tile, _, _ in tiles.values()))
    tracks = []
    offsets = {}
    placements = []
    x, frame_x, frame_y, row_height = 0, 0, height, 0
    for ref, (tile, size, frames) in tiles.items():
        offsets[ref] = (x, 0, tile.width, tile.height)
        placements.append((tile, x, 0))
        if size:
            track = {"x": x, "y": 0, "width": size[0], "height": size[1], "frames": []}
            tracks.append(track)
            for frame, time in frames:
                if frame_x + frame.width > width:
                    frame_x, frame_y, row_height = 0, frame_y + row_height, 0
                placements.append((frame, frame_x, frame_y))
                track["frames"].append({"x": frame_x, "y": frame_y, "time": time})
                frame_x += frame.width
                row_height = max(row_height, frame.height)
        x += tile.width
    atlas = Image.new("RGBA", (width, frame_y + row_height))
    for tile, x, y in placements:
        atlas.paste(tile, (x, y))
    return atlas, (width, height), offsets, tracks


def default_uv(direction, start, end):
    x0, y0, z0 = start
    x1, y1, z1 = end
    return {
        "down": (x0, 16 - z1, x1, 16 - z0), "up": (x0, z0, x1, z1),
        "north": (16 - x1, 16 - y1, 16 - x0, 16 - y0), "south": (x0, 16 - y1, x1, 16 - y0),
        "west": (z0, 16 - y1, z1, 16 - y0), "east": (16 - z1, 16 - y1, 16 - z0, 16 - y0),
    }[direction]


def face_uv(direction, rect, rotation, tile):
    u0, v0, u1, v1 = rect
    corners = ((u0, v0), (u0, v1), (u1, v1), (u1, v0))
    vertices = VERTICES[direction]
    wanted = tuple(corners[(vertices.index(p) + rotation // 90) % 4] for p in BEDROCK_VERTICES[direction])
    x, y, width, height = tile
    for u0, u1 in ((rect[0], rect[2]), (rect[2], rect[0])):
        for v0, v1 in ((rect[1], rect[3]), (rect[3], rect[1])):
            a, b, c, d = (u1, v0), (u0, v0), (u0, v1), (u1, v1)
            for index, pattern in enumerate(((a, b, c, d), (b, c, d, a), (c, d, a, b), (d, a, b, c))):
                if wanted == pattern:
                    out = {"uv": [x + u0 * width / 16, y + v0 * height / 16],
                           "uv_size": [(u1 - u0) * width / 16, (v1 - v0) * height / 16]}
                    if index:
                        out["uv_rotation"] = index * 90
                    return out
    raise ValueError(f"Cannot convert {direction} UV: {wanted}")


def convert_cube(model, element, offsets):
    low, high = element["from"], element["to"]
    cube = {"uv": {direction: face_uv(direction, face.get("uv", default_uv(direction, low, high)),
                                     face.get("rotation", 0), offsets[texture_ref(model, face["texture"])])
                   for direction, face in visible_faces(element)}}
    if rotation := element.get("rotation"):
        angle = rotation["angle"]
        if angle:
            pivot = rotation["origin"]
            axis = "xyz".index(rotation["axis"])
            cube["pivot"] = [8 - pivot[0], pivot[1], pivot[2] - 8]
            cube["rotation"] = [0, 0, 0]
            cube["rotation"][axis] = angle if axis == 2 else -angle
            if rotation.get("rescale"):
                scale = 1 / math.cos(math.radians(angle))
                low, high = ([v if i == axis else pivot[i] + (v - pivot[i]) * scale for i, v in enumerate(point)]
                             for point in (low, high))
    cube["origin"] = [8 - high[0], low[1], low[2] - 8]
    cube["size"] = [end - start for start, end in zip(low, high)]
    return cube


def visible_faces(element):
    for direction, face in element["faces"].items():
        # Blockbench uses this sentinel for faces without a texture assignment.
        if face["texture"] != "#missing":
            yield direction, face


def convert_model(source, original_id):
    model = inherited_model(source, model_path(f"{NAMESPACE}block/doll/{original_id}"))
    elements = model["elements"]
    refs = sorted({texture_ref(model, face["texture"]) for cube in elements for _, face in visible_faces(cube)})
    atlas, (width, height), offsets, tracks = atlas_for(texture_tiles(source, refs))
    data = {
        "format_version": "1.21.0",
        "minecraft:geometry": [{
            "description": {
                "identifier": f"geometry.{original_id}", "texture_width": width, "texture_height": height,
                "visible_bounds_width": 8, "visible_bounds_height": 8, "visible_bounds_offset": [0, 1, 0],
            },
            "bones": [{"name": "root", "pivot": [0, 0, 0],
                       "cubes": [convert_cube(model, cube, offsets) for cube in elements]}],
        }],
    }
    if "credit" in model:
        data["credit"] = model["credit"]
    if tracks:
        data["kaleidoscope_doll:texture_animation"] = {
            "width": width, "height": height, "tracks": tracks,
        }
    png = io.BytesIO()
    atlas.save(png, format="PNG", optimize=True)
    return data, png.getvalue(), atlas.width * atlas.height


def write_entry(archive, name, data):
    if not isinstance(data, bytes):
        data = json.dumps(data, ensure_ascii=False, separators=(",", ":"), allow_nan=False).encode("utf-8")
    entry = zipfile.ZipInfo(name, (2000, 1, 1, 0, 0, 0))
    archive.writestr(entry, data, compress_type=zipfile.ZIP_DEFLATED)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--ref", default=UPSTREAM, help="Git revision in the local upstream history")
    parser.add_argument("--output", type=Path, default=ROOT / "doll-packs" / "KaleidoscopeDoll-Sponsored-Dolls.zip")
    args = parser.parse_args()
    revision = git("rev-parse", args.ref).decode().strip()
    upstream = git("archive", "--format=zip", revision, TAG, REGISTER,
                   f"{ASSETS}/models/block/doll", f"{ASSETS}/textures/block/doll", f"{ASSETS}/lang")
    with zipfile.ZipFile(io.BytesIO(upstream)) as source:
        tagged = json.loads(source.read(TAG))["values"]
        ids = sorted({item.removeprefix(NAMESPACE) for item in tagged}, key=lambda name: int(name.removeprefix("doll_")))
        credits = dict(re.findall(r'registerSpecialTooltips\("(doll_\d+)", "([^"]+)"\)',
                                  source.read(REGISTER).decode("utf-8")))
        if set(ids) != set(credits) or len(ids) != len(tagged):
            raise ValueError("Upstream sponsor registration and item tag do not agree")
        assets = io.BytesIO()
        with zipfile.ZipFile(assets, "w") as output:
            write_entry(output, "doll_pack.json", {
                "name": "Kaleidoscope Doll: Sponsored Dolls",
                "description": f"All {len(ids)} upstream sponsored dolls with their original numbers and credits.",
                "source_commit": revision,
            })
            for locale in ("en_us", "zh_cn", "ja_jp"):
                local = json.loads(source.read(f"{ASSETS}/lang/{locale}.json"))
                entries = {}
                for original_id in ids:
                    key = "tooltip.kaleidoscope_doll.doll." + credits[original_id]
                    if key in local:
                        entries[f"geometry.{original_id}"] = local[key]
                    elif locale != "ja_jp":
                        raise ValueError(f"Missing {locale} credit for {original_id}")
                write_entry(output, f"lang/{locale}.json", entries)
            pixels = 0
            animated = []
            for original_id in ids:
                try:
                    model, texture, area = convert_model(source, original_id)
                except (KeyError, ValueError) as error:
                    raise ValueError(f"{original_id}: {error}") from error
                if "kaleidoscope_doll:texture_animation" in model:
                    animated.append(original_id)
                pixels += area
                write_entry(output, f"models/geometry.{original_id}.json", model)
                write_entry(output, f"textures/geometry.{original_id}.png", texture)
        if pixels > 16 * 1024 * 1024:
            raise ValueError("Sponsor texture atlases exceed the doll pack's pixel limit")
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open("xb") as target:
        target.write(assets.getbuffer())
    print(f"{len(ids)} sponsored dolls, {pixels:,} texture pixels, animated: {', '.join(animated)}")
    print(args.output.resolve())


if __name__ == "__main__":
    main()
