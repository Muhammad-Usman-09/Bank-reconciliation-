"""
OCR Engine - converts scanned PDF pages into text using Tesseract.
Handles both true scanned-image PDFs (this system's target) and
text-layer PDFs (fast path, no OCR needed).
"""
import fitz  # PyMuPDF
import pytesseract
from PIL import Image, ImageOps, ImageFilter
import io
import os
import shutil

Image.MAX_IMAGE_PIXELS = None

OCR_DPI = 200
TESS_CONFIG = "--psm 6"
# Cap the longer image edge before handing it to Tesseract. Some Tesseract/
# Leptonica builds (notably the Windows installer build) fail with
# "pixdata_malloc fail" on very large images (some of these scans embed
# 100+ megapixel source images). Downscaling keeps OCR both reliable and
# fast without a meaningful accuracy loss - text is still sharp well past
# this size.
MAX_IMAGE_EDGE = 3500

_TESSERACT_STATUS = {"ok": None, "error": None}


def _find_tessdata_dir(exe_path: str | None = None):
    """Find Tesseract's language-data directory on Windows, Linux/Streamlit,
    and macOS.  Streamlit Cloud installs Tesseract through packages.txt, so
    there is no Windows path to select in the frontend."""
    candidates = []

    # Explicit environment setting wins if it points to a real directory.
    env_dir = os.environ.get("TESSDATA_PREFIX")
    if env_dir:
        candidates.append(env_dir)

    if exe_path:
        install_dir = os.path.dirname(os.path.abspath(exe_path))
        candidates.extend([
            os.path.join(install_dir, "tessdata"),
            os.path.join(os.path.dirname(install_dir), "share", "tesseract-ocr", "5", "tessdata"),
            os.path.join(os.path.dirname(install_dir), "share", "tesseract-ocr", "4.00", "tessdata"),
        ])

    # Standard locations used by Streamlit Community Cloud / Debian /
    # Ubuntu, plus common Windows and macOS locations.
    candidates.extend([
        "/usr/share/tesseract-ocr/5/tessdata",
        "/usr/share/tesseract-ocr/4.00/tessdata",
        "/usr/share/tesseract-ocr/tessdata",
        "/usr/local/share/tessdata",
        r"C:\Program Files\Tesseract-OCR\tessdata",
        r"C:\Program Files (x86)\Tesseract-OCR\tessdata",
        os.path.expanduser(r"~\AppData\Local\Programs\Tesseract-OCR\tessdata"),
        "/opt/homebrew/share/tessdata",
        "/usr/local/share/tessdata",
    ])

    for candidate in candidates:
        if candidate and os.path.isfile(os.path.join(candidate, "eng.traineddata")):
            return candidate
    return None


def _set_tessdata_prefix_from_exe(exe_path: str):
    """Set TESSDATA_PREFIX only when a valid eng.traineddata is found."""
    tessdata_dir = _find_tessdata_dir(exe_path)
    if tessdata_dir:
        os.environ["TESSDATA_PREFIX"] = tessdata_dir


def set_tesseract_path(path: str):
    """Programmatic override retained for local development/backward
    compatibility. The deployed Streamlit UI does not expose this setting."""
    if path:
        pytesseract.pytesseract.tesseract_cmd = path
        _set_tessdata_prefix_from_exe(path)
    _TESSERACT_STATUS["ok"] = None
    _TESSERACT_STATUS["error"] = None


def _autodetect_tesseract():
    """Find Tesseract automatically on the host OS.

    On Streamlit Community Cloud, Tesseract is installed by packages.txt and
    normally resolves to /usr/bin/tesseract. On Windows, the common installer
    locations are also supported for local use.
    """
    found = shutil.which("tesseract")
    if found:
        pytesseract.pytesseract.tesseract_cmd = found
        _set_tessdata_prefix_from_exe(found)
        return found

    candidates = [
        r"C:\Program Files\Tesseract-OCR\tesseract.exe",
        r"C:\Program Files (x86)\Tesseract-OCR\tesseract.exe",
        os.path.expanduser(r"~\AppData\Local\Programs\Tesseract-OCR\tesseract.exe"),
        "/usr/bin/tesseract",
        "/usr/local/bin/tesseract",
        "/opt/homebrew/bin/tesseract",
    ]
    for candidate in candidates:
        if os.path.isfile(candidate):
            pytesseract.pytesseract.tesseract_cmd = candidate
            _set_tessdata_prefix_from_exe(candidate)
            return candidate
    return None


def check_tesseract():
    """Verify that Tesseract and English language data are usable."""
    if _TESSERACT_STATUS["ok"] is not None:
        return _TESSERACT_STATUS["ok"], _TESSERACT_STATUS["error"]

    exe = _autodetect_tesseract()
    try:
        if not exe:
            raise RuntimeError(
                "Tesseract OCR is not installed on this server. "
                "For Streamlit Cloud, add 'tesseract-ocr' and "
                "'tesseract-ocr-eng' to packages.txt and redeploy."
            )

        tessdata = _find_tessdata_dir(exe)
        if tessdata:
            os.environ["TESSDATA_PREFIX"] = tessdata

        pytesseract.get_tesseract_version()
        blank = Image.new("L", (100, 30), color=255)
        pytesseract.image_to_string(blank, config=TESS_CONFIG)

        _TESSERACT_STATUS["ok"] = True
        _TESSERACT_STATUS["error"] = None
    except Exception as e:
        _TESSERACT_STATUS["ok"] = False
        _TESSERACT_STATUS["error"] = str(e)

    return _TESSERACT_STATUS["ok"], _TESSERACT_STATUS["error"]

def pdf_to_page_texts(pdf_bytes: bytes, dpi: int = OCR_DPI, progress_cb=None):
    """
    Returns (page_texts, page_errors):
      page_texts  - list of raw OCR text strings, one per page
      page_errors - list of (page_number, error_message) for pages where
                    OCR genuinely failed, so the caller can warn the user
                    instead of silently showing zero parsed entries.
    progress_cb(current_page, total_pages) optional callback for UI progress bars.
    """
    _autodetect_tesseract()
    doc = fitz.open(stream=pdf_bytes, filetype="pdf")
    page_texts = []
    page_errors = []
    total = len(doc)

    for i, page in enumerate(doc):
        # Fast path: if the PDF already has a text layer, use it directly.
        native_text = page.get_text("text").strip()
        if len(native_text) > 200:  # heuristic: real text layer present
            page_texts.append(native_text)
        else:
            txt = ""
            last_err = None
            try:
                img = _render_page_image(page, dpi)
                img = _prepare_for_ocr(img)
                txt = pytesseract.image_to_string(img, config=TESS_CONFIG)
            except Exception as e:
                last_err = e
                # Retry once at a smaller size before giving up on this page.
                try:
                    img = _render_page_image(page, dpi)
                    img = _prepare_for_ocr(img, max_edge=2000)
                    txt = pytesseract.image_to_string(img, config=TESS_CONFIG)
                    last_err = None
                except Exception as e2:
                    last_err = e2
                    txt = ""
            if last_err is not None:
                page_errors.append((i + 1, str(last_err)))
            page_texts.append(txt)

        if progress_cb:
            progress_cb(i + 1, total)

    doc.close()
    return page_texts, page_errors


def _prepare_for_ocr(img: Image.Image, max_edge: int = MAX_IMAGE_EDGE) -> Image.Image:
    """Normalize color mode and cap resolution so Tesseract gets a clean,
    reasonably-sized RGB image regardless of what the PDF embedded."""
    if img.mode not in ("RGB", "L"):
        img = img.convert("RGB")
    longer = max(img.width, img.height)
    if longer > max_edge:
        scale = max_edge / longer
        new_size = (max(1, int(img.width * scale)), max(1, int(img.height * scale)))
        img = img.resize(new_size, Image.LANCZOS)
    # Round-trip through a fresh PNG buffer so Tesseract always receives
    # a clean, standard-encoded image rather than whatever quirky buffer
    # PyMuPDF produced.
    buf = io.BytesIO()
    img.save(buf, format="PNG")
    buf.seek(0)
    return Image.open(buf)


def _render_page_image(page, dpi: int):
    """Rasterize a page to a PIL image for OCR. get_pixmap() has been
    observed to silently render some malformed scanned pages as blank/
    noise, so when a page is dominated by a single embedded scan image
    (the normal case for these documents) we pull that image out directly
    instead - it's both more reliable and usually higher resolution."""
    doc = page.parent
    imgs = page.get_images(full=True)
    if imgs:
        best_xref, best_area = None, 0
        for im in imgs:
            xref, w, h = im[0], im[2], im[3]
            if w * h > best_area:
                best_area, best_xref = w * h, xref
        if best_xref is not None:
            try:
                epix = fitz.Pixmap(doc, best_xref)
                if epix.n - epix.alpha >= 4:  # CMYK or similar -> convert to RGB
                    epix = fitz.Pixmap(fitz.csRGB, epix)
                img = Image.open(io.BytesIO(epix.tobytes("png")))
                img.load()
                if _looks_blank(img):
                    raise ValueError("embedded image also blank")
                return img
            except Exception:
                pass

    pix = page.get_pixmap(dpi=dpi)
    img = Image.open(io.BytesIO(pix.tobytes("png")))
    img.load()
    return img


def _looks_blank(img, sample_size=400):
    """Cheap heuristic: downsample and check pixel variance to detect a
    near-white/blank render that indicates get_pixmap() failed to draw
    the page's embedded image."""
    small = img.convert("L").resize((sample_size, sample_size))
    hist = small.histogram()
    total = sum(hist)
    white_ish = sum(hist[240:])
    return total > 0 and (white_ish / total) > 0.99


def pdf_path_to_page_texts(path: str, dpi: int = OCR_DPI, progress_cb=None):
    with open(path, "rb") as f:
        return pdf_to_page_texts(f.read(), dpi=dpi, progress_cb=progress_cb)
