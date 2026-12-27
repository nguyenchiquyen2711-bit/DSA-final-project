#!/usr/bin/env python3
"""Merge the 100 official PUMA image sources and download all 162 product photos.

Run from this project folder:
    py download_product_images.py

The script is safe to run more than once. It keeps all 1,000 SMP sample products
without individual photos, and saves product photos as web/images/<SKU>.<ext>.
Only Python's standard library is required.
"""
from __future__ import annotations
import concurrent.futures
import json
import mimetypes
import os
import re
import shutil
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent
DATA = ROOT / "data"
WEB_IMAGES = ROOT / "web" / "images"
CATALOG = DATA / "puma_products.jsonl"
SOURCES = DATA / "PUMA_ADDITIONAL_100_IMAGE_SOURCES.jsonl"
BACKUP = DATA / "puma_products.jsonl.before_162_merge.bak"
USER_AGENT = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
              "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36")


def read_jsonl(path: Path):
    rows = []
    with path.open("r", encoding="utf-8-sig") as f:
        for line_no, line in enumerate(f, 1):
            if line.strip():
                try:
                    rows.append(json.loads(line))
                except json.JSONDecodeError as exc:
                    raise RuntimeError(f"JSON lỗi tại {path.name}, dòng {line_no}: {exc}")
    return rows


def category_for(name: str) -> str:
    n = name.lower()
    if any(k in n for k in ("mũ", "túi", "bóng chày", "balo", "ba lô", "ví")):
        return "Accessories"
    if any(k in n for k in ("giày", "dép", "xăng đan", "sandal", "boots")):
        return "Shoes"
    return "Clothing"


def gender_for(name: str) -> str:
    n = name.lower()
    if "nữ" in n:
        return "Women"
    if "nam" in n:
        return "Men"
    return "Unisex"


def sport_for(name: str) -> str:
    n = name.lower()
    if any(k in n for k in ("chạy bộ", "running", "velocity", "nitro", "magmax", "deviate",
                             "fast-r", "foreverrun", "skyrocket", "darter", "scend pro", "maxstride")):
        return "Running"
    if any(k in n for k in ("f1", "formula 1", "ferrari", "mclaren", "bmw m", "motorsport", "monza")):
        return "Motorsport"
    if "bóng đá" in n or "football" in n:
        return "Football"
    if "golf" in n:
        return "Golf"
    return "Lifestyle"


# Demo prices are intentionally marked in the product description because the
# 100-row source file contains SKU, name and image URL, but no price information.
DEMO_PRICE = {"Shoes": 2100000, "Clothing": 1200000, "Accessories": 650000}


def merge_catalog():
    if not CATALOG.exists() or not SOURCES.exists():
        raise FileNotFoundError("Không tìm thấy data/puma_products.jsonl hoặc data/PUMA_ADDITIONAL_100_IMAGE_SOURCES.jsonl. Hãy chạy script trong thư mục DSA-final-project.")
    products = read_jsonl(CATALOG)
    sources = read_jsonl(SOURCES)
    by_sku = {p.get("sku"): p for p in products}
    added = 0
    for src in sources:
        sku = src.get("sku", "").strip()
        if not sku or sku in by_sku:
            continue
        name = src.get("name", "").strip()
        cat = category_for(name)
        by_sku[sku] = {
            "sku": sku,
            "name": name,
            "category": cat,
            "gender": gender_for(name),
            "sport": sport_for(name),
            "description": "Sản phẩm tham khảo từ trang PUMA Vietnam. Giá trong bản demo là giá ước tính theo danh mục, không phải giá niêm yết đã xác minh.",
            "colors": [],
            "sizes": [],
            "price": DEMO_PRICE[cat],
            "sale": 0,
            "rating": 0,
            "reviews": 0,
            "isNew": False,
            "image": src.get("image", ""),
            "url": src.get("url", ""),
            "priceIsEstimate": True,
            "source": src.get("source", "")
        }
        added += 1
    merged = list(by_sku.values())
    if added:
        if not BACKUP.exists():
            shutil.copy2(CATALOG, BACKUP)
        tmp = CATALOG.with_suffix(CATALOG.suffix + ".tmp")
        with tmp.open("w", encoding="utf-8", newline="\n") as f:
            for row in merged:
                f.write(json.dumps(row, ensure_ascii=False, separators=(",", ":")) + "\n")
        os.replace(tmp, CATALOG)
    image_products = [p for p in merged if p.get("image", "").startswith(("http://", "https://")) and not str(p.get("sku", "")).startswith("SMP")]
    return merged, added, image_products


def detect_extension(data: bytes, content_type: str) -> str:
    if data.startswith(b"\xff\xd8\xff"):
        return ".jpg"
    if data.startswith(b"\x89PNG\r\n\x1a\n"):
        return ".png"
    if data.startswith((b"GIF87a", b"GIF89a")):
        return ".gif"
    if len(data) >= 12 and data[:4] == b"RIFF" and data[8:12] == b"WEBP":
        return ".webp"
    if len(data) >= 12 and data[4:8] == b"ftyp" and data[8:12] in (b"avif", b"avis"):
        return ".avif"
    ctype = (content_type or "").split(";", 1)[0].strip().lower()
    ext = mimetypes.guess_extension(ctype) if ctype else None
    if ext in (".jpe", ".jpeg"):
        return ".jpg"
    if ext in (".jpg", ".png", ".webp", ".avif", ".gif"):
        return ext
    raise ValueError("Phản hồi tải về không phải file ảnh hợp lệ")


def download_one(product):
    sku = product["sku"]
    url = product.get("image", "")
    if not url.startswith(("http://", "https://")):
        return (sku, "skip", "Không có URL ảnh")
    WEB_IMAGES.mkdir(parents=True, exist_ok=True)
    # Skip an existing image for this exact SKU if it is non-empty.
    existing = list(WEB_IMAGES.glob(sku + ".*"))
    for path in existing:
        if path.is_file() and path.stat().st_size > 2048:
            return (sku, "exists", path.name)
    request = urllib.request.Request(url, headers={
        "User-Agent": USER_AGENT,
        "Accept": "image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8",
        "Referer": "https://vn.puma.com/"
    })
    last_error = None
    for attempt in range(1, 4):
        try:
            with urllib.request.urlopen(request, timeout=35) as response:
                data = response.read()
                content_type = response.headers.get("Content-Type", "")
            if len(data) < 2048:
                raise ValueError(f"Ảnh quá nhỏ ({len(data)} bytes), có thể URL trả về trang lỗi")
            ext = detect_extension(data, content_type)
            destination = WEB_IMAGES / (sku + ext)
            temp = destination.with_suffix(destination.suffix + ".part")
            temp.write_bytes(data)
            os.replace(temp, destination)
            # Clean stale formats for the same SKU to keep exactly one local image.
            for old in WEB_IMAGES.glob(sku + ".*"):
                if old != destination and old.is_file():
                    try:
                        old.unlink()
                    except OSError:
                        pass
            return (sku, "downloaded", destination.name)
        except Exception as exc:
            last_error = exc
            if attempt < 3:
                time.sleep(attempt * 1.5)
    return (sku, "failed", str(last_error))


def main():
    products, added, image_products = merge_catalog()
    print(f"Đã ghép thêm: {added} sản phẩm mới từ file nguồn 100 ảnh.")
    print(f"Tổng sản phẩm trong danh mục: {len(products)}")
    print(f"Sản phẩm có URL ảnh riêng: {len(image_products)}")
    print("Đang tải ảnh vào web/images/ ...")
    results = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=6) as pool:
        futures = [pool.submit(download_one, p) for p in image_products]
        for future in concurrent.futures.as_completed(futures):
            results.append(future.result())
            sku, status, detail = results[-1]
            if status == "failed":
                print(f"[LOI] {sku}: {detail}")
    downloaded = sum(x[1] == "downloaded" for x in results)
    exists = sum(x[1] == "exists" for x in results)
    failed = [x for x in results if x[1] == "failed"]
    report = ROOT / "IMAGE_DOWNLOAD_REPORT.txt"
    with report.open("w", encoding="utf-8") as f:
        f.write("PUMA IMAGE DOWNLOAD REPORT\n")
        f.write(f"Catalogue products: {len(products)}\n")
        f.write(f"Products with individual image URL: {len(image_products)}\n")
        f.write(f"New products merged from additional source file: {added}\n")
        f.write(f"Downloaded in this run: {downloaded}\n")
        f.write(f"Already present: {exists}\n")
        f.write(f"Failed: {len(failed)}\n\n")
        for sku, status, detail in sorted(results):
            f.write(f"{sku}\t{status}\t{detail}\n")
    print("\nKET QUA:")
    print(f"  Tổng sản phẩm: {len(products)} (mục tiêu 1.162)")
    print(f"  Ảnh tải mới: {downloaded}")
    print(f"  Ảnh đã có sẵn: {exists}")
    print(f"  Tải lỗi: {len(failed)}")
    print(f"  Báo cáo: {report}")
    print("  1.000 sản phẩm SMP vẫn không có ảnh riêng; giao diện hiển thị ô PUMA trung tính.")
    if len(image_products) != 162:
        print("CANH BAO: số URL ảnh không bằng 162; hãy kiểm tra IMAGE_DOWNLOAD_REPORT.txt")
    if failed:
        print("Mot so anh chua tai duoc. Chay lai py download_product_images.py de thu lai cac anh loi.")
        return 2
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except Exception as exc:
        print(f"LOI: {exc}", file=sys.stderr)
        sys.exit(1)
