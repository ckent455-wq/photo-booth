from pathlib import Path
from PIL import Image

source = Image.open('icon-preview/camera-32.png').convert('RGBA')
for density, size in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)]:
    folder = Path('app/src/main/res') / ('mipmap-' + density)
    folder.mkdir(parents=True, exist_ok=True)
    source.resize((size, size), Image.Resampling.NEAREST).save(folder / 'ic_launcher.png')
