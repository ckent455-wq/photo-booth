from PIL import Image, ImageDraw

im = Image.new('RGBA', (32, 32), (0, 0, 0, 0))
d = ImageDraw.Draw(im)
def rect(box, color): d.rectangle(box, fill=color)

# A rounded lavender tile, drawn as hard-edged pixel steps.
rect((5, 1, 26, 30), '#e5d5ff'); rect((2, 4, 29, 27), '#e5d5ff')
rect((4, 2, 27, 29), '#e5d5ff'); rect((3, 3, 28, 28), '#e5d5ff')
rect((5, 4, 26, 27), '#f1e8ff'); rect((4, 5, 27, 26), '#f1e8ff')
# Sparkles above a cheerful compact camera.
rect((6, 6, 6, 8), '#f2aa73'); rect((5, 7, 7, 7), '#f2aa73')
rect((25, 7, 25, 9), '#b48ce6'); rect((24, 8, 26, 8), '#b48ce6')
ink = '#302449'; purple = '#7453c7'; light = '#a184e2'
rect((7, 12, 24, 25), ink); rect((6, 14, 25, 23), ink)
rect((9, 10, 15, 12), ink); rect((10, 9, 14, 10), ink)
rect((10, 11, 14, 12), light)
rect((7, 14, 24, 23), purple); rect((8, 13, 23, 24), purple)
rect((8, 14, 23, 16), light); rect((8, 23, 23, 23), '#5e3baf')
rect((9, 15, 11, 16), '#ffe1a8'); rect((21, 15, 23, 16), '#f7b79a')
# Chunky concentric lens in a limited pixel palette.
rect((13, 14, 19, 23), ink); rect((12, 15, 20, 22), ink)
rect((13, 16, 19, 21), '#ddd0ff'); rect((14, 15, 18, 22), '#ddd0ff')
rect((14, 17, 18, 20), '#464071'); rect((15, 16, 17, 21), '#464071')
rect((14, 17, 15, 18), '#ffffff'); rect((17, 20, 18, 20), '#9a88df')
im.save('icon-preview/camera-32.png')
im.resize((768,768), Image.Resampling.NEAREST).save('icon-preview/camera-preview.png')
