"""Draws a 3D body from two sides, so that the inventor can look at its own work."""

import base64
import io
import math

from PIL import Image, ImageDraw

from artRenderer import drawTexture
from inventionFormat import textureSize

viewSize = 420
background = (150, 178, 205)
# How bright each side is, as in Minecraft: light from above.
brightness = {"top": 1.0, "front": 0.85, "back": 0.85, "left": 0.7, "right": 0.7, "bottom": 0.5}


def rotate(point, angles):
    """Turns a point around x, then y, then z. The angles are in degrees."""
    x, y, z = point
    angleX, angleY, angleZ = [math.radians(angle) for angle in angles]
    y, z = y * math.cos(angleX) - z * math.sin(angleX), y * math.sin(angleX) + z * math.cos(angleX)
    x, z = x * math.cos(angleY) + z * math.sin(angleY), z * math.cos(angleY) - x * math.sin(angleY)
    x, y = x * math.cos(angleZ) - y * math.sin(angleZ), x * math.sin(angleZ) + y * math.cos(angleZ)
    return x, y, z


def placeOnBody(point, part, partsById):
    """Applies the tilt of the part, and then of every part it hangs on."""
    while part is not None:
        pivot = part["pivot"]
        tilt = part["tilt"]
        moved = (point[0] - pivot["x"], point[1] - pivot["y"], point[2] - pivot["z"])
        turned = rotate(moved, (tilt["x"], tilt["y"], tilt["z"]))
        point = (turned[0] + pivot["x"], turned[1] + pivot["y"], turned[2] + pivot["z"])
        part = partsById.get(part["parent"])
    return point


def findSide(part, side):
    """Returns the top left corner of a side, the steps to the right and down, and its width and height."""
    x, y, z = part["from"]["x"], part["from"]["y"], part["from"]["z"]
    width, height, depth = int(part["size"]["x"]), int(part["size"]["y"]), int(part["size"]["z"])
    if side == "front":
        return (x, y + height, z + depth), (1, 0, 0), (0, -1, 0), width, height
    if side == "back":
        return (x + width, y + height, z), (-1, 0, 0), (0, -1, 0), width, height
    if side == "left":
        return (x + width, y + height, z + depth), (0, 0, -1), (0, -1, 0), depth, height
    if side == "right":
        return (x, y + height, z), (0, 0, 1), (0, -1, 0), depth, height
    if side == "top":
        return (x, y + height, z), (1, 0, 0), (0, 0, 1), width, depth
    return (x, y, z + depth), (1, 0, 0), (0, 0, -1), width, depth


def step(start, right, down, rightCount, downCount):
    return tuple(start[axis] + right[axis] * rightCount + down[axis] * downCount for axis in range(3))


def collectPixels(model, pictures):
    """Returns every visible pixel of the body as four corners in space and a color."""
    partsById = {part["id"]: part for part in model["parts"]}
    pixels = []
    for part in model["parts"]:
        sideTextures = {faceTexture["side"]: faceTexture["texture"] for faceTexture in part["faceTextures"]}
        for side in brightness:
            picture = pictures[sideTextures.get(side, part["texture"])]
            start, right, down, width, height = findSide(part, side)
            for row in range(height):
                for column in range(width):
                    red, green, blue, alpha = picture.getpixel((column % textureSize, row % textureSize))
                    if alpha == 0:
                        continue
                    corners = []
                    for rightCount, downCount in [(0, 0), (1, 0), (1, 1), (0, 1)]:
                        corner = step(start, right, down, column + rightCount, row + downCount)
                        corners.append(placeOnBody(corner, part, partsById))
                    light = brightness[side]
                    pixels.append((corners, (int(red * light), int(green * light), int(blue * light))))
    return pixels


def drawView(pixels, turn):
    seen = []
    for corners, color in pixels:
        seenCorners = [rotate(rotate(corner, (0, turn, 0)), (22, 0, 0)) for corner in corners]
        distance = sum(corner[2] for corner in seenCorners) / 4
        seen.append((distance, seenCorners, color))
    # The farthest pixels are drawn first, so that nearer ones cover them.
    seen.sort(key=lambda entry: entry[0])

    allCorners = [corner for entry in seen for corner in entry[1]]
    left = min(corner[0] for corner in allCorners)
    right = max(corner[0] for corner in allCorners)
    bottom = min(corner[1] for corner in allCorners)
    top = max(corner[1] for corner in allCorners)
    scale = (viewSize - 40) / max(right - left, top - bottom)

    view = Image.new("RGB", (viewSize, viewSize), background)
    pen = ImageDraw.Draw(view)
    for distance, corners, color in seen:
        points = []
        for corner in corners:
            across = viewSize / 2 + (corner[0] - (left + right) / 2) * scale
            down = viewSize / 2 - (corner[1] - (bottom + top) / 2) * scale
            points.append((across, down))
        pen.polygon(points, fill=color)
    return view


def drawBodies(invention):
    """One row for each body: from the front and its left, from its left side, and from behind."""
    pictures = {texture["id"]: drawTexture(texture) for texture in invention["textures"]}
    bodies = [entity for entity in invention["entities"] if entity.get("model") is not None]
    sheet = Image.new("RGB", (viewSize * 3, viewSize * len(bodies)), background)
    for row, entity in enumerate(bodies):
        pixels = collectPixels(entity["model"], pictures)
        for column, turn in enumerate([-35, -90, 145]):
            sheet.paste(drawView(pixels, turn), (column * viewSize, row * viewSize))
    return sheet


def hasBodies(invention):
    return any(entity.get("model") is not None for entity in invention["entities"])


def bodiesAsBase64(invention):
    output = io.BytesIO()
    drawBodies(invention).save(output, format="PNG")
    return base64.b64encode(output.getvalue()).decode("ascii")
