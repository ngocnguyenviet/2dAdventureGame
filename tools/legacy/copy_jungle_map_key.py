# One-off legacy script (run from repository root). Modifying script: overwrites jungle_map_key.png.
# Original external source image is not included in the repository; pass an explicit source path.
import argparse
import os
import shutil
from PIL import Image


def main():
    parser = argparse.ArgumentParser(
        description="Copy a jungle_map_key PNG into assets_raw/objects/jungle_map_key and assets/maps/objects."
    )
    parser.add_argument("source", help="Path to the source PNG image.")
    args = parser.parse_args()

    src = args.source
    if not os.path.isfile(src):
        parser.error(f"Source file not found: {src}")

    dest_raw_dir = 'assets_raw/objects/jungle_map_key'
    dest_maps_dir = 'assets/maps/objects'

    os.makedirs(dest_raw_dir, exist_ok=True)
    os.makedirs(dest_maps_dir, exist_ok=True)

    shutil.copy(src, os.path.join(dest_raw_dir, 'jungle_map_key.png'))
    shutil.copy(src, os.path.join(dest_maps_dir, 'jungle_map_key.png'))

    print("Copied successfully.")
    with Image.open(os.path.join(dest_raw_dir, 'jungle_map_key.png')) as img:
        print(f"Size: {img.size}, Format: {img.format}")


if __name__ == '__main__':
    main()
