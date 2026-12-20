#!/usr/bin/env python3
"""
AKREX TV kanal listesi üretici + canlı yayın test aracı.

1. channels/sources.json içindeki seçili kanalları iptv-org açık veritabanında bulur
   (yalnızca herkese açık, ücretsiz yayınlar; ücretli platform kanalları engellenir).
2. Her kanalın tüm yayın adreslerini GERÇEKTEN test eder:
   ana playlist -> varyant playlist -> ilk video segmenti indirilebiliyor mu?
3. Sadece çalışan adresleri channels/channels.json'a yazar (yedek adreslerle birlikte).
4. channels/report.md içine hangi kanalın neden elendiğini yazar.

GitHub Actions'ta her gün otomatik çalışır; uygulama listeyi uzaktan okur.
Yalnızca Python standart kütüphanesi kullanır.
"""
from __future__ import annotations

import json
import os
import re
import sys
import time
import unicodedata
import urllib.error
import urllib.parse
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from datetime import datetime, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SOURCES = os.path.join(ROOT, "channels", "sources.json")
OUT = os.path.join(ROOT, "channels", "channels.json")
ASSET_OUT = os.path.join(ROOT, "app", "src", "main", "assets", "channels.json")
REPORT = os.path.join(ROOT, "channels", "report.md")
API = "https://iptv-org.github.io/api"
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36 AkrexTV"
TIMEOUT = 12

CATEGORY_MAP = {
    "news": "news", "business": "news", "weather": "news", "legislative": "news",
    "sports": "sports", "outdoor": "sports", "auto": "sports",
    "documentary": "documentary", "science": "documentary", "travel": "documentary", "education": "documentary",
    "music": "music",
    "movies": "movies", "series": "movies", "classic": "movies",
    "kids": "kids", "animation": "kids", "family": "kids",
    "entertainment": "entertainment", "comedy": "entertainment", "lifestyle": "entertainment",
    "cooking": "entertainment", "culture": "entertainment", "shop": "entertainment",
    "general": "general", "religious": "general", "public": "general", "relax": "general",
}


def norm(s: str) -> str:
    s = s.lower().replace("ı", "i").replace("&", "and")
    s = unicodedata.normalize("NFKD", s)
    s = "".join(c for c in s if not unicodedata.combining(c))
    s = re.sub(r"\b(hd|fhd|uhd|4k|sd)\b", "", s)
    return re.sub(r"[^a-z0-9а-яё]+", "", s)


def fetch_json(name: str):
    for attempt in range(3):
        try:
            req = urllib.request.Request(f"{API}/{name}.json", headers={"User-Agent": UA})
            with urllib.request.urlopen(req, timeout=60) as r:
                return json.load(r)
        except Exception as e:  # noqa: BLE001
            print(f"  {name}.json alınamadı ({e}), tekrar deneniyor…", file=sys.stderr)
            time.sleep(3)
    raise SystemExit(f"{name}.json indirilemedi")


def http_get(url: str, referrer: str | None, ua: str | None, rng: str | None = None) -> tuple[int, bytes, str]:
    headers = {"User-Agent": ua or UA, "Accept": "*/*"}
    if referrer:
        headers["Referer"] = referrer
        p = urllib.parse.urlparse(referrer)
        if p.scheme and p.netloc:
            headers["Origin"] = f"{p.scheme}://{p.netloc}"
    if rng:
        headers["Range"] = rng
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=TIMEOUT) as r:
        data = r.read(400_000 if rng is None else 140_000)
        return r.status, data, r.geturl()


def parse_playlist(text: str, base: str):
    variants, segments, init = [], [], None
    lines = [l.strip() for l in text.splitlines()]
    for i, line in enumerate(lines):
        if line.startswith("#EXT-X-STREAM-INF"):
            bw = re.search(r"BANDWIDTH=(\d+)", line)
            res = re.search(r"RESOLUTION=\d+x(\d+)", line)
            for nxt in lines[i + 1:]:
                if nxt and not nxt.startswith("#"):
                    variants.append((int(bw.group(1)) if bw else 0, int(res.group(1)) if res else 0, urllib.parse.urljoin(base, nxt)))
                    break
        elif line.startswith("#EXT-X-MAP"):
            m = re.search(r'URI="([^"]+)"', line)
            if m:
                init = urllib.parse.urljoin(base, m.group(1))
        elif line and not line.startswith("#"):
            segments.append(urllib.parse.urljoin(base, line))
    return variants, segments, init


def test_stream(url: str, referrer: str | None, ua: str | None) -> tuple[bool, str, int]:
    """Yayın gerçekten oynatılabiliyor mu? (ok, açıklama, çözünürlük)"""
    try:
        status, data, final = http_get(url, referrer, ua)
        text = data.decode("utf-8", "ignore")
        if "#EXTM3U" not in text[:2048]:
            return False, f"playlist değil (HTTP {status})", 0
        variants, segments, init = parse_playlist(text, final)
        height = 0
        if variants:
            # En yüksek çözünürlüğü kaydet, test için orta varyantı kullan (hızlı)
            variants.sort()
            height = max(v[1] for v in variants)
            _, _, vurl = variants[len(variants) // 2]
            status, data, final = http_get(vurl, referrer, ua)
            text = data.decode("utf-8", "ignore")
            if "#EXTM3U" not in text[:2048]:
                return False, "varyant playlist bozuk", 0
            _, segments, init = parse_playlist(text, final)
        if not segments:
            return False, "segment yok", 0
        target = init or segments[-1 if len(segments) < 3 else -3]
        status, chunk, _ = http_get(target, referrer, ua, rng="bytes=0-131071")
        if status not in (200, 206) or len(chunk) < 512:
            return False, f"segment indirilemedi (HTTP {status}, {len(chunk)} bayt)", 0
        if init:  # fMP4: bir medya segmentini de dene
            status, chunk, _ = http_get(segments[-1], referrer, ua, rng="bytes=0-65535")
            if status not in (200, 206):
                return False, "fMP4 segment indirilemedi", 0
        return True, "ok", height
    except urllib.error.HTTPError as e:
        return False, f"HTTP {e.code}", 0
    except Exception as e:  # noqa: BLE001
        return False, type(e).__name__ + (f": {e}"[:80] if str(e) else ""), 0


def test_with_retry(s: dict) -> tuple[bool, str, int]:
    ok, why, h = test_stream(s["url"], s.get("referrer"), s.get("user_agent"))
    if not ok and ("timed out" in why or "Timeout" in why or "URLError" in why or "HTTP 5" in why):
        time.sleep(2)
        ok, why, h = test_stream(s["url"], s.get("referrer"), s.get("user_agent"))
    return ok, why, h


def list_country(codes: list[str]):
    """Yardımcı: verilen ülkelerde yayın adresi olan kanalları listeler (sources.json düzenlemek için)."""
    channels = fetch_json("channels")
    streams = fetch_json("streams")
    counts: dict[str, int] = {}
    for st in streams:
        if st.get("channel") and ".m3u8" in (st.get("url") or "").lower():
            counts[st["channel"]] = counts.get(st["channel"], 0) + 1
    for c in sorted(channels, key=lambda c: (c.get("country", ""), c["name"])):
        if c.get("country") in codes and counts.get(c["id"]) and not c.get("is_nsfw") and not c.get("closed"):
            print(f"{c['country']}\t{c['name']}\t{','.join(c.get('categories') or [])}\t{counts[c['id']]}")


def main():
    if len(sys.argv) > 2 and sys.argv[1] == "--list":
        list_country(sys.argv[2].split(","))
        return
    cfg = json.load(open(SOURCES, encoding="utf-8"))
    print("iptv-org veritabanı indiriliyor…")
    channels = fetch_json("channels")
    streams = fetch_json("streams")
    try:
        logos = fetch_json("logos")
    except SystemExit:
        logos = []
    blocked = [norm(k) for k in cfg.get("blocked_keywords", [])]

    by_country: dict[str, list[dict]] = {}
    for c in channels:
        if c.get("is_nsfw") or c.get("closed"):
            continue
        by_country.setdefault(c.get("country", ""), []).append(c)

    streams_by_channel: dict[str, list[dict]] = {}
    for s in streams:
        cid = s.get("channel")
        url = (s.get("url") or "").strip()
        if not cid or not url or ".m3u8" not in url.lower():
            continue
        streams_by_channel.setdefault(cid, []).append(s)

    logo_by_channel: dict[str, str] = {}
    for lg in logos:
        cid, url = lg.get("channel"), lg.get("url")
        if not cid or not url or (lg.get("format") or "").upper() == "SVG" or url.lower().endswith(".svg"):
            continue
        if cid not in logo_by_channel or not lg.get("feed"):
            logo_by_channel[cid] = url
    for c in channels:  # eski API biçimi
        if c.get("logo") and c["id"] not in logo_by_channel and not str(c["logo"]).lower().endswith(".svg"):
            logo_by_channel[c["id"]] = c["logo"]

    featured = {norm(n) for n in cfg.get("featured", [])}
    selected: list[dict] = []
    not_found: list[str] = []
    seen_ids: set[str] = set()

    for group, gcfg in cfg["groups"].items():
        countries = gcfg["countries"]
        pool = channels if countries == ["*"] else [c for code in countries for c in by_country.get(code, [])]
        index: dict[str, list[dict]] = {}
        for c in pool:
            for n in [c["name"], *(c.get("alt_names") or [])]:
                index.setdefault(norm(n), []).append(c)
        for order, entry in enumerate(gcfg["channels"]):
            name = entry if isinstance(entry, str) else entry["name"]
            override = None if isinstance(entry, str) else entry.get("category")
            key = norm(name)
            cands = index.get(key) or index.get(norm(name + " TV")) or index.get(norm(re.sub(r"\s*tv$", "", name, flags=re.I)))
            if not cands:
                if name in cfg.get("extra_streams", {}):
                    # Veritabanında yok ama resmî adresi verilmiş: kendi kaydını oluştur (yine test edilir)
                    slug = re.sub(r"[^A-Za-z0-9]+", "", unicodedata.normalize("NFKD", name).encode("ascii", "ignore").decode()) or "Kanal"
                    sid = f"{slug}.{group.lower()}.akrex"
                    if sid not in seen_ids and not any(norm(x["name"]) == key for x in selected):
                        seen_ids.add(sid)
                        selected.append({
                            "iptv_id": sid, "name": name, "country": gcfg["countries"][0].replace("UK", "GB"),
                            "group": group, "category": override or "general", "logo": None, "order": order,
                            "featured": key in featured,
                            "candidates": [{"url": u} for u in cfg["extra_streams"][name]],
                        })
                    continue
                not_found.append(f"{group}: {name}")
                continue
            # aynı ada sahip birden fazla kanal varsa yayını olanı tercih et
            cands = sorted(cands, key=lambda c: -len(streams_by_channel.get(c["id"], [])))
            c = cands[0]
            if c["id"] in seen_ids or any(b and b in norm(c["name"]) for b in blocked):
                continue
            if group == "WORLD" and c.get("country") in ("TR", "US", "UK", "DE", "FR", "IT", "ES", "RU", "AZ"):
                continue
            seen_ids.add(c["id"])
            extra_urls = cfg.get("extra_streams", {}).get(name, [])
            cand = list(streams_by_channel.get(c["id"], []))
            known = {x["url"] for x in cand}
            cand = [{"url": u} for u in extra_urls if u not in known] + cand
            cats = c.get("categories") or []
            category = override or next((CATEGORY_MAP[x] for x in cats if x in CATEGORY_MAP), "general")
            country = "GB" if c.get("country") == "UK" else (c.get("country") or "INT")
            real_group = group
            if group == "WORLD":
                real_group = "ARAB" if country in cfg["groups"]["ARAB"]["countries"] else "WORLD"
            selected.append({
                "iptv_id": c["id"], "name": name, "country": country, "group": real_group,
                "category": category, "logo": logo_by_channel.get(c["id"]), "order": order,
                "featured": key in featured or norm(c["name"]) in featured,
                "candidates": cand,
            })

    for extra in cfg.get("extra", []):
        selected.append({**extra, "iptv_id": extra["id"], "candidates": extra.get("streams", []), "order": 999})

    # Tüm aday yayınları paralel test et
    jobs = [(i, j, s) for i, ch in enumerate(selected) for j, s in enumerate(ch["candidates"])]
    print(f"{len(selected)} kanal seçildi, {len(jobs)} yayın adresi test ediliyor…")
    results: dict[tuple[int, int], tuple[bool, str, int]] = {}
    with ThreadPoolExecutor(max_workers=40) as ex:
        futs = {ex.submit(test_with_retry, s): (i, j) for i, j, s in jobs}
        for f, key in futs.items():
            try:
                results[key] = f.result()
            except Exception as e:  # noqa: BLE001
                results[key] = (False, str(e), 0)

    now = datetime.now(timezone.utc).replace(microsecond=0).isoformat()
    out_channels, failed, no_stream, geo_kept = [], [], [], []
    for i, ch in enumerate(selected):
        working = []
        reasons = []
        for j, s in enumerate(ch["candidates"]):
            ok, why, h = results.get((i, j), (False, "test edilmedi", 0))
            if ok:
                working.append((h, s))
            else:
                reasons.append(why)
        if not ch["candidates"]:
            no_stream.append(f"{ch['group']}: {ch['name']}")
            continue
        geo = None
        if not working:
            # ABD'deki test sunucusundan 403 alan ev ülkesi kanalları büyük olasılıkla bölge kısıtlıdır:
            # kendi ülkesinde çalışır. Bunları "bölgesel" işaretiyle tutarız.
            geo_codes = cfg.get("geo_restricted_groups", {})
            extra_set = set(cfg.get("extra_streams", {}).get(ch["name"], []))
            # Resmî yayıncı alan adından elle verilmiş adres: ABD'den 403 / erişilemez / zaman aşımı => bölge kısıtlı olabilir
            geo_like = [s for j, s in enumerate(ch["candidates"]) if s["url"] in extra_set and any(
                x in results.get((i, j), (False, "", 0))[1] for x in ("HTTP 403", "No route to host", "timed out"))]
            if ch["group"] in geo_codes and reasons and all(r == "HTTP 403" for r in reasons):
                geo = geo_codes[ch["group"]]
                working = [(0, s) for s in ch["candidates"]]
                geo_kept.append(f"{ch['group']}: {ch['name']}")
            elif ch["group"] in geo_codes and geo_like:
                geo = geo_codes[ch["group"]]
                working = [(0, s) for s in geo_like]
                geo_kept.append(f"{ch['group']}: {ch['name']} (resmî adres, ABD'den erişilemedi)")
            else:
                failed.append(f"{ch['group']}: {ch['name']} — {', '.join(sorted(set(reasons)))[:160]}")
                continue
        working.sort(key=lambda x: -x[0])
        best_h = working[0][0]
        out_channels.append({
            "id": ch["iptv_id"],
            "name": ch["name"],
            "country": ch["country"],
            "group": ch["group"],
            "category": ch["category"],
            "logo": ch.get("logo"),
            "quality": f"{best_h}p" if best_h else None,
            "featured": ch.get("featured", False),
            "verified_at": None if geo else now,
            "geo": geo,
            "order": ch["order"],
            "streams": [
                {k: v for k, v in {"url": s["url"], "referrer": s.get("referrer"), "user_agent": s.get("user_agent")}.items() if v}
                for _, s in working
            ],
        })

    group_order = list(cfg["groups"].keys())
    # Resmî web oynatıcısı olan kanallar: uygulama bunları varsayılan tarayıcıda açar.
    # Bu kayıtlar hiçbir zaman üçüncü taraf/izinsiz HLS akışı olarak değerlendirilmez.
    for web in cfg.get("web_only", []):
        if any(norm(ch["name"]) == norm(web["name"]) for ch in out_channels):
            continue
        out_channels.append({
            "id": web["id"], "name": web["name"], "country": web.get("country", "TR"),
            "group": web.get("group", "TR"), "category": web.get("category", "general"),
            "logo": web.get("logo"), "featured": web.get("featured", False),
            "web_url": web["web_url"], "order": web.get("order", 9999),
        })

    # Ücretli kanallar: yayın adresi YOK, oynatılabilir gösterilmez; resmî abonelik platformuna yönlendirilir.
    tr_index: dict[str, dict] = {}
    for c in by_country.get("TR", []):
        for n in [c["name"], *(c.get("alt_names") or [])]:
            tr_index.setdefault(norm(n), c)
    paid_out = []
    for k, item in enumerate(cfg.get("paid", [])):
        if any(norm(ch["name"]) == norm(item["name"]) for ch in out_channels):
            continue
        match = tr_index.get(norm(item["name"])) or tr_index.get(norm(item["name"] + " HD"))
        pid = (match["id"] if match else re.sub(r"[^A-Za-z0-9]+", "", item["name"]) + ".tr") + ".paid"
        platforms = item.get("platforms", [])
        entry = {
            "id": pid, "name": item["name"], "country": "TR", "group": "TR",
            "category": item.get("category", "general"),
            "logo": logo_by_channel.get(match["id"]) if match else None,
            "paid": True, "description": item.get("description"),
            "platforms": platforms,
            "web_url": platforms[0]["url"] if platforms else None,
            "featured": False, "order": 5000 + k,
        }
        out_channels.append(entry)
        paid_out.append(entry["name"])

    out_channels.sort(key=lambda c: (group_order.index(c["group"]) if c["group"] in group_order else 99, c["order"]))
    for c in out_channels:
        c.pop("order", None)
        if not c.get("geo"):
            c.pop("geo", None)
        for k in ("verified_at", "quality", "logo", "description", "web_url"):
            if not c.get(k):
                c.pop(k, None)

    url_results = []
    for i, ch in enumerate(selected):
        extra = set(cfg.get("extra_streams", {}).get(ch["name"], []))
        for j, st in enumerate(ch["candidates"]):
            if st["url"] in extra:
                ok, why, h = results.get((i, j), (False, "test edilmedi", 0))
                url_results.append(f"- {'✅ ÇALIŞIYOR' if ok else '❌ ' + why} — {ch['name']}: `{st['url']}`" + (f" ({h}p)" if ok and h else ""))
    for r in cfg.get("rejected_sources", []):
        url_results.append(f"- ⛔ EKLENMEDİ — {r['name']}: `{r['url']}` — {r['reason']}")
    globals()["_EXTRA_REPORT"] = {"urls": url_results, "paid": paid_out}

    stream_count = sum(1 for c in out_channels if c.get("streams"))
    payload = {"version": 1, "updated": now, "generator": "AKREX TV stream checker", "count": len(out_channels), "playable": stream_count, "channels": out_channels}

    # Güvenlik: test ortamı çökerse çalışan listeyi boşaltma
    if len(out_channels) < 20:
        print(f"UYARI: sadece {len(out_channels)} çalışan kanal bulundu; liste güncellenmedi.", file=sys.stderr)
        write_report(out_channels, failed, no_stream, not_found, now, geo_kept)
        sys.exit(2)

    text = json.dumps(payload, ensure_ascii=False, indent=1)
    for path in (OUT, ASSET_OUT):
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write(text)
    write_report(out_channels, failed, no_stream, not_found, now, geo_kept)
    print(f"Tamam: {len(out_channels)} çalışan kanal yazıldı, {len(failed)} kanal testte başarısız.")


def write_report(ok, failed, no_stream, not_found, now, geo_kept=()):
    from collections import Counter
    per_group = Counter(c["group"] for c in ok)
    lines = [
        "# AKREX TV yayın test raporu", "",
        f"Son test: {now} (GitHub Actions, ABD sunucusu)", "",
        f"**Listelenen kanal: {len(ok)}** (ABD'den doğrulanan: {len(ok) - len(geo_kept)}, bölge kısıtlı: {len(geo_kept)}) | Testte başarısız: {len(failed)} | Yayın adresi yok: {len(no_stream)} | Veritabanında bulunamadı: {len(not_found)}", "",
        "## Elle verilen yayın adreslerinin test sonucu", "",
        *globals().get("_EXTRA_REPORT", {}).get("urls", []), "",
        "## Ücretli kanallar (oynatılabilir DEĞİL — resmî platforma yönlendirilir)", "",
        *[f"- {x}" for x in globals().get("_EXTRA_REPORT", {}).get("paid", [])], "",
        "## Ülke grubuna göre çalışan kanallar", "",
        *[f"- {g}: {n}" for g, n in sorted(per_group.items())], "",
        "## Çalışan kanallar", "",
        *[f"- [{c['group']}] {c['name']} ({c.get('quality') or '?'}, {len(c['streams'])} adres)" for c in ok if not c.get("geo") and c.get("streams")], "",
        "## Bölge kısıtlı (ABD'den 403, kendi ülkesinde açık olması beklenir)", "",
        *[f"- {x}" for x in geo_kept], "",
        "## Testte başarısız (listeden çıkarıldı)", "",
        *[f"- {x}" for x in failed], "",
        "## Yayın adresi olmayan kanallar", "",
        *[f"- {x}" for x in no_stream], "",
        "## Veritabanında bulunamayan adlar", "",
        *[f"- {x}" for x in not_found], "",
    ]
    with open(REPORT, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))


if __name__ == "__main__":
    main()
