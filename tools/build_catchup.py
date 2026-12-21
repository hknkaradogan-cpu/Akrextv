#!/usr/bin/env python3
"""
AKREX TV "Tekrar İzle" toplayıcı.
Kanalların resmî YouTube hesaplarının herkese açık RSS akışından son N saatte yüklenen
tam bölümleri toplar ve channels/catchup.json'a yazar. Video yayıncının kendi kanalında
açılır (YouTube uygulaması); AKREX TV hiçbir içeriği kopyalamaz veya yeniden yayınlamaz.
Resmî arşiv sayfaları da erişilebilir olduğu doğrulanarak eklenir.
"""
import json, os, re, sys, urllib.request, xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "channels", "catchup_sources.json")
OUT = os.path.join(ROOT, "channels", "catchup.json")
REPORT = os.path.join(ROOT, "channels", "catchup_report.md")
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
NS = {"a": "http://www.w3.org/2005/Atom", "yt": "http://www.youtube.com/xml/schemas/2015", "m": "http://search.yahoo.com/mrss/"}


def get(url, timeout=20):
    req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept-Language": "tr-TR,tr;q=0.9",
                                               "Cookie": "CONSENT=YES+cb; SOCS=CAI"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.read().decode("utf-8", "ignore"), r.geturl()


def resolve_channel(handle):
    """@kullanıcıadı -> (UC kanal kimliği, resmî kanal adı)"""
    _, html, _ = get(f"https://www.youtube.com/{handle}")
    m = re.search(r'<link rel="canonical" href="https://www\.youtube\.com/channel/(UC[\w-]{22})"', html) \
        or re.search(r'"externalId":"(UC[\w-]{22})"', html) or re.search(r'"channelId":"(UC[\w-]{22})"', html)
    if not m:
        return None, None
    t = re.search(r'<meta property="og:title" content="([^"]+)"', html)
    return m.group(1), (t.group(1) if t else handle)


def main():
    cfg = json.load(open(SRC, encoding="utf-8"))
    since = datetime.now(timezone.utc) - timedelta(hours=cfg.get("hours", 48))
    keys = [k.lower() for k in cfg.get("title_keywords", [])]
    items, platforms, report = [], [], []
    for ch in cfg["channels"]:
        # Resmî arşiv sayfası
        try:
            st, _, final = get(ch["archive"])
            if st == 200:
                platforms.append({"name": ch["name"], "channel_id": ch["channel_id"], "url": ch["archive"]})
                report.append(f"- ✅ {ch['name']} arşiv sayfası açılıyor: {ch['archive']}")
        except Exception as e:  # noqa: BLE001
            report.append(f"- ❌ {ch['name']} arşiv sayfası açılmadı ({type(e).__name__}): {ch['archive']}")
        # Resmî YouTube kanalı
        found = 0
        for handle in ch.get("youtube", []):
            try:
                cid, title = resolve_channel(handle)
                if not cid:
                    report.append(f"- ❌ {ch['name']} {handle}: YouTube kanalı bulunamadı")
                    continue
                _, xml, _ = get(f"https://www.youtube.com/feeds/videos.xml?channel_id={cid}")
                root = ET.fromstring(xml)
                for e in root.findall("a:entry", NS):
                    vid = e.findtext("yt:videoId", namespaces=NS)
                    vt = e.findtext("a:title", namespaces=NS) or ""
                    pub = datetime.fromisoformat(e.findtext("a:published", namespaces=NS).replace("Z", "+00:00"))
                    if pub < since or not vid:
                        continue
                    low = vt.lower()
                    if keys and not any(k in low for k in keys):
                        continue
                    if any(x in low for x in ("fragman", "tanıtım", "#shorts", "kamera arkası")):
                        continue
                    items.append({
                        "id": vid, "title": vt.strip(), "channel": ch["name"], "channel_id": ch["channel_id"],
                        "source": title, "published": pub.isoformat(),
                        "thumbnail": f"https://i.ytimg.com/vi/{vid}/hqdefault.jpg",
                        "url": f"https://www.youtube.com/watch?v={vid}",
                    })
                    found += 1
                report.append(f"- ✅ {ch['name']} {handle} → {title} ({cid}): son {cfg.get('hours', 48)} saatte {found} bölüm")
                break
            except Exception as e:  # noqa: BLE001
                report.append(f"- ❌ {ch['name']} {handle}: {type(e).__name__}: {str(e)[:80]}")
    seen = set()
    items = [i for i in sorted(items, key=lambda x: x["published"], reverse=True) if not (i["id"] in seen or seen.add(i["id"]))]
    now = datetime.now(timezone.utc).replace(microsecond=0).isoformat()
    if not items and not platforms:
        print("Hiç kaynak doğrulanamadı; catchup.json güncellenmedi.", file=sys.stderr)
        open(REPORT, "w", encoding="utf-8").write("\n".join(["# Tekrar İzle raporu", "", f"{now}", ""] + report))
        sys.exit(2)
    json.dump({"version": 1, "updated": now, "hours": cfg.get("hours", 48), "items": items, "platforms": platforms},
              open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    open(REPORT, "w", encoding="utf-8").write("\n".join(
        ["# Tekrar İzle raporu", "", f"Son çalışma: {now}", f"**{len(items)} bölüm**, {len(platforms)} resmî arşiv", ""] + report))
    print(f"{len(items)} bölüm, {len(platforms)} arşiv sayfası")


if __name__ == "__main__":
    main()
