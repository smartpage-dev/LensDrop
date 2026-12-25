# Synthetic JPEG fixtures for LensDrop Alpha 1.2 review (no camera data). Pillow only.
import io, struct, os, random, hashlib
from PIL import Image, ImageDraw
OUT = os.environ.get("PROBE_FIXTURES", os.path.join(os.path.dirname(__file__), "fixtures")); random.seed(7); os.makedirs(OUT, exist_ok=True)
def noisy(w, h):
    img = Image.effect_noise((w, h), 60).convert("RGB")
    d = ImageDraw.Draw(img)
    for i in range(0, w, 40): d.line([(i, 0), (w - i, h)], fill=(i % 255, 90, 200 - i % 200), width=3)
    return img
def jpeg(img, **kw):
    b = io.BytesIO(); img.save(b, "JPEG", **kw); return b.getvalue()
def exif_app1(thumb):
    # TIFF (II): IFD0 with Orientation; IFD1 with JPEGInterchangeFormat(0x201)/Length(0x202); thumbnail follows.
    ifd0_off = 8; ifd0 = struct.pack("<H", 1) + struct.pack("<HHII", 0x0112, 3, 1, 1)
    ifd1_off = ifd0_off + len(ifd0) + 4
    thumb_off = ifd1_off + 2 + 2 * 12 + 4
    ifd1 = struct.pack("<H", 2) + struct.pack("<HHII", 0x0201, 4, 1, thumb_off) + struct.pack("<HHII", 0x0202, 4, 1, len(thumb)) + struct.pack("<I", 0)
    tiff = b"II*\x00" + struct.pack("<I", ifd0_off) + ifd0 + struct.pack("<I", ifd1_off) + ifd1 + thumb
    payload = b"Exif\x00\x00" + tiff
    return b"\xff\xe1" + struct.pack(">H", len(payload) + 2) + payload, 2 + 2 + 6 + thumb_off  # offset of thumb from APP1 marker
def with_exif(main, thumb):
    app1, rel = exif_app1(thumb)
    out = main[:2] + app1 + main[2:]
    thumb_start = 2 + rel
    return out, thumb_start, thumb_start + len(thumb)
def put(name, data):
    with open(os.path.join(OUT, name), "wb") as f: f.write(data)
    print(f"{name:34s} {len(data):9d} bytes  last2={data[-2:].hex()}  sha256={hashlib.sha256(data).hexdigest()[:16]}")
main_img = noisy(2600, 1734); thumb = jpeg(main_img.resize((160, 106)), quality=80)
base = jpeg(main_img, quality=92)
complete, ts, te = with_exif(base, thumb)
put("complete_baseline_exif.jpg", complete)
pad = (-len(complete)) % 512 or 512
put("padded_zero_to_512.jpg", complete + b"\x00" * pad)
put("padded_ff_to_512.jpg", complete + b"\xff" * pad)
cut = 557568 if len(complete) > 557568 + 4096 else (len(complete) // 2) // 512 * 512
put("truncated_in_scan_at_%d.jpg" % cut, complete[:cut])
put("truncated_after_exif_thumb.jpg", complete[:te])
put("trailing_undeclared_jpeg.jpg", complete + thumb)
put("fill_ff_before_marker.jpg", complete[:2] + b"\xff\xff" + complete[2:])
bad = bytearray(complete); i = bad.find(b"\xff\xdb"); bad[i+2:i+4] = struct.pack(">H", 0xfff0); put("malformed_dqt_length.jpg", bytes(bad))
prog, _, _ = with_exif(jpeg(main_img, quality=90, progressive=True), thumb)
put("complete_progressive_exif.jpg", prog)
put("progressive_zero_padded.jpg", prog + b"\x00" * ((-len(prog)) % 512 or 512))
try:
    rst = jpeg(main_img, quality=90, restart_marker_rows=1)
    put("complete_restart_markers.jpg", with_exif(rst, thumb)[0])
except TypeError as e:
    print("restart markers unsupported by this Pillow:", e)
small = jpeg(noisy(900, 600), quality=85)
if len(small) < 557568: put("small_zero_padded_to_557568.jpg", small + b"\x00" * (557568 - len(small)))
print("thumbnail ends at offset", te, "of complete fixture")
# Audit step also executed: corrupt the PRIMARY DQT (after the APP1 that embeds the thumbnail):
#   app1_len=struct.unpack('>H',c[4:6])[0]; after=2+2+app1_len; i=c.find(b'\xff\xdb',after)
#   b[i+2:i+4]=struct.pack('>H',0xfff0) -> malformed_primary_dqt_length.jpg
#   (the first-found FFDB, inside the EXIF thumbnail, was kept as corrupt_exif_thumbnail_dqt.jpg)

# Two separately named corrupt DQT cases, inside thumbnail and primary frame.
put("corrupt_exif_thumbnail_dqt.jpg", bytes(bad))
primary=bytearray(complete); app1_len=struct.unpack(">H",complete[4:6])[0]; i=complete.find(b"\xff\xdb",4+app1_len); assert i>=0
primary[i+2:i+4]=struct.pack(">H",0xfff0); put("malformed_primary_dqt_length.jpg",bytes(primary))
