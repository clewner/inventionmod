"""Turns the letters of a texture into a real picture."""

import base64
import io

from PIL import Image, ImageOps

from inventionFormat import overlaySize, textureSize

screenWidth = 640
screenHeight = 360


def drawPicture(palette, rows, size):
    colors = {".": (0, 0, 0, 0)}
    for entry in palette:
        red = int(entry["color"][1:3], 16)
        green = int(entry["color"][3:5], 16)
        blue = int(entry["color"][5:7], 16)
        opacity = entry.get("opacity", 1)
        colors[entry["symbol"]] = (red, green, blue, round(opacity * 255))

    picture = Image.new("RGBA", (size, size))
    for y, row in enumerate(rows):
        for x, symbol in enumerate(row):
            picture.putpixel((x, y), colors[symbol])
    return picture


def drawTexture(texture):
    return drawPicture(texture["palette"], texture["rows"], textureSize)


def drawOverlay(overlay):
    """Draws an overlay as it looks on a wide screen, with grass and sky behind it."""
    quarter = drawPicture(overlay["palette"], overlay["rows"], overlaySize)
    picture = quarter
    if overlay["isMirrored"]:
        picture = Image.new("RGBA", (overlaySize * 2, overlaySize * 2))
        leftHalf = Image.new("RGBA", (overlaySize, overlaySize * 2))
        leftHalf.paste(quarter, (0, 0))
        leftHalf.paste(ImageOps.flip(quarter), (0, overlaySize))
        picture.paste(leftHalf, (0, 0))
        picture.paste(ImageOps.mirror(leftHalf), (overlaySize, 0))

    layer = Image.new("RGBA", (screenWidth, screenHeight), quarter.getpixel((0, 0)))
    if overlay["fillsScreen"]:
        layer = picture.resize((screenWidth, screenHeight), Image.NEAREST)
    else:
        square = picture.resize((screenHeight, screenHeight), Image.NEAREST)
        layer.paste(square, ((screenWidth - screenHeight) // 2, 0))

    screen = Image.new("RGBA", (screenWidth, screenHeight), (150, 190, 255, 255))
    screen.paste((110, 160, 75, 255), (0, screenHeight // 2, screenWidth, screenHeight))
    return Image.alpha_composite(screen, layer)


def drawOverlaySheet(overlays):
    """Draws all overlays below each other."""
    sheet = Image.new("RGBA", (screenWidth, len(overlays) * (screenHeight + 16)), (139, 139, 139, 255))
    for position, overlay in enumerate(overlays):
        sheet.paste(drawOverlay(overlay), (0, position * (screenHeight + 16)))
    return sheet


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


def encodePicture(picture):
    output = io.BytesIO()
    picture.convert("RGB").save(output, format="PNG")
    return base64.b64encode(output.getvalue()).decode("ascii")


def sheetAsBase64(textures):
    return encodePicture(drawSheet(textures))


def overlaysAsBase64(overlays):
    return encodePicture(drawOverlaySheet(overlays))
