"""Turns the letters of a texture into a real picture."""

import base64
import io

from PIL import Image

from inventionFormat import textureSize


def drawTexture(texture):
    colors = {".": (0, 0, 0, 0)}
    for entry in texture["palette"]:
        red = int(entry["color"][1:3], 16)
        green = int(entry["color"][3:5], 16)
        blue = int(entry["color"][5:7], 16)
        colors[entry["symbol"]] = (red, green, blue, 255)

    picture = Image.new("RGBA", (textureSize, textureSize))
    for y, row in enumerate(texture["rows"]):
        for x, symbol in enumerate(row):
            picture.putpixel((x, y), colors[symbol])
    return picture


def drawSheet(textures):
    """Draws all textures side by side, enlarged, on the grey of an inventory slot."""
    pictureSize = 256
    gap = 16
    sheetWidth = gap + len(textures) * (pictureSize + gap)
    sheet = Image.new("RGBA", (sheetWidth, pictureSize + 2 * gap), (139, 139, 139, 255))

    for position, texture in enumerate(textures):
        picture = drawTexture(texture).resize((pictureSize, pictureSize), Image.NEAREST)
        left = gap + position * (pictureSize + gap)
        sheet.paste(picture, (left, gap), picture)
    return sheet


def sheetAsBase64(textures):
    output = io.BytesIO()
    drawSheet(textures).convert("RGB").save(output, format="PNG")
    return base64.b64encode(output.getvalue()).decode("ascii")
