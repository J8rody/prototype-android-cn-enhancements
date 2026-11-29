from pathlib import Path
import base64
root=Path(__file__).resolve().parents[1]
for encoded in root.rglob("*.png.base64"):
    target=encoded.with_suffix("")
    target.write_bytes(base64.b64decode(encoded.read_text("ascii")))
    print(target.relative_to(root))
