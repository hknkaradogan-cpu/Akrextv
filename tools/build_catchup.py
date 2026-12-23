#!/usr/bin/env python3
"""
AKREX TV "Tekrar İzle" arşivi (30 günlük, birikimli).

Kaynaklar yalnızca kanalların KENDİ resmî yayınlarıdır:
  * Yayıncının doğrulanmış (mavi tikli) YouTube hesabı ve o hesabın video başlıklarında
    andığı, yine doğrulanmış resmî dizi hesapları (ör. @TeskilatTRT)
  * Yayıncının kendi web sitesindeki dizi arşivi sayfası
AKREX TV hiçbir videoyu kopyalamaz/yeniden yayınlamaz; videolar yayıncının kendi
kanalında (YouTube uygulamasında, reklamlarıyla) açılır.

Her çalışmada yeni videolar eklenir, 30 günden eski olanlar düşülür. Böylece arşiv
kendiliğinden 1 aylık geçmişe ulaşır.
"""
import json, os, re, sys, time, urllib.error, urllib.parse, urllib.request, xml.etree.ElementTree as ET
from datetime import datetime, timedelta, timezone

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SRC = os.path.join(ROOT, "channels", "catchup_sources.json")
OUT = os.path.join(ROOT, "channels", "catchup.json")
REPORT = os.path.join(ROOT, "channels", "catchup_report.md")
DATES = os.path.join(ROOT, "channels", "catchup_dates.json")
UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"
NS = {"a": "http://www.w3.org/2005/Atom", "yt": "http://www.youtube.com/xml/schemas/2015"}
NOW = datetime.now(timezone.utc)
SKIP_WORDS = ("fragman", "tanıtım", "#shorts", "kamera arkası", "ön izleme", "önizleme", "yakında", "teaser")
EP_RE = re.compile(r"(?:^|[|\-–:]\s*|\s)([^|\-–:@#\"“”]{2,60}?)\s+(\d{1,4})\.\s*B[öo]l[üu]m", re.I)


def get(url, timeout=25):
    url = urllib.parse.quote(url, safe=":/?&=%@.-_~")
    req = urllib.request.Request(url, headers={
        "User-Agent": UA, "Accept-Language": "en-US,en;q=0.8,tr;q=0.6",
        "Cookie": "CONSENT=YES+cb; SOCS=CAI"})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.status, r.read().decode("utf-8", "ignore")


def norm(s):
    return re.sub(r"[^a-z0-9]", "", s.lower().replace("ı", "i").replace("ş", "s").replace("ç", "c")
                  .replace("ğ", "g").replace("ö", "o").replace("ü", "u"))


def initial_data(html):
    m = re.search(r"var ytInitialData\s*=\s*(\{.*?\});\s*</script>", html, re.S)
    if not m:
        return {}
    try:
        return json.loads(m.group(1))
    except json.JSONDecodeError:
        return {}


def walk(o, key):
    if isinstance(o, dict):
        for k, v in o.items():
            if k == key:
                yield v
            yield from walk(v, key)
    elif isinstance(o, list):
        for v in o:
            yield from walk(v, key)


def channel_info(handle):
    """@hesap -> (UC kimliği, ad, doğrulanmış mı) ya da None"""
    _, html = get(f"https://www.youtube.com/{handle}?hl=en")
    m = re.search(r'<link rel="canonical" href="https://www\.youtube\.com/channel/(UC[\w-]{22})"', html) \
        or re.search(r'"externalId":"(UC[\w-]{22})"', html)
    if not m:
        return None
    t = re.search(r'<meta property="og:title" content="([^"]+)"', html)
    verified = "BADGE_STYLE_TYPE_VERIFIED" in html or "CHECK_CIRCLE_THICK" in html or '"Verified"' in html
    return m.group(1), (t.group(1) if t else handle), verified


def parse_ago(text):
    """'3 days ago' -> datetime (yaklaşık)"""
    m = re.search(r"(\d+)\s+(second|minute|hour|day|week|month|year)", text or "")
    if not m:
        return None
    n, unit = int(m.group(1)), m.group(2)
    delta = {"second": timedelta(seconds=n), "minute": timedelta(minutes=n), "hour": timedelta(hours=n),
             "day": timedelta(days=n), "week": timedelta(weeks=n), "month": timedelta(days=30 * n),
             "year": timedelta(days=365 * n)}[unit]
    return NOW - delta


def parse_len(text):
    if not text:
        return 0
    parts = [int(x) for x in re.findall(r"\d+", text)]
    sec = 0
    for p in parts:
        sec = sec * 60 + p
    return sec


def videos_page(handle):
    """Kanalın 'Videolar' sekmesi: süre + yaklaşık tarih ile ~30 video"""
    _, html = get(f"https://www.youtube.com/{handle}/videos?hl=en&gl=TR")
    data = initial_data(html)
    out = []
    for lv in walk(data, "lockupViewModel"):
        vid = lv.get("contentId")
        if not vid or lv.get("contentType") not in (None, "LOCKUP_CONTENT_TYPE_VIDEO"):
            continue
        blob = json.dumps(lv, ensure_ascii=False)
        title = next((t.get("content") for t in walk(lv, "title") if isinstance(t, dict) and t.get("content")), None)
        dur = next((x for x in re.findall(r'"text":\s*"(\d{1,2}:\d{2}(?::\d{2})?)"', blob)), None)
        ago = next((x for x in re.findall(r'"content":\s*"([^"]*\bago)"', blob)), None)
        if title:
            out.append({"id": vid, "title": title, "duration": parse_len(dur), "published": parse_ago(ago)})
    for vr in walk(data, "videoRenderer"):
        vid = vr.get("videoId")
        title = "".join(r.get("text", "") for r in (vr.get("title", {}).get("runs") or []))
        length = vr.get("lengthText", {}).get("simpleText")
        ago = vr.get("publishedTimeText", {}).get("simpleText")
        if vid and title:
            out.append({"id": vid, "title": title, "duration": parse_len(length), "published": parse_ago(ago)})
    return out


def search_long(query):
    """YouTube araması, yalnızca 20 dk+ videolar. Kanal adı ve mavi tik bilgisiyle döner."""
    _, html = get("https://www.youtube.com/results?hl=en&gl=TR&sp=EgIYAg%253D%253D&search_query=" + urllib.parse.quote(query))
    out = []
    for vr in walk(initial_data(html), "videoRenderer"):
        vid = vr.get("videoId")
        title = "".join(r.get("text", "") for r in (vr.get("title", {}).get("runs") or []))
        owner = "".join(r.get("text", "") for r in (vr.get("ownerText", {}).get("runs") or []))
        blob = json.dumps({k: vr.get(k) for k in ("ownerBadges", "ownerText", "longBylineText")}, ensure_ascii=False)
        verified = "VERIFIED" in blob or "CHECK_CIRCLE_FILLED" in blob or "CHECK_CIRCLE_THICK" in blob
        if vid and title:
            out.append({"id": vid, "title": title, "owner": owner, "verified": verified,
                        "duration": parse_len(vr.get("lengthText", {}).get("simpleText")),
                        "published": parse_ago(vr.get("publishedTimeText", {}).get("simpleText"))})
    return out


def embed_playable(vid):
    body = json.dumps({
        "context": {"client": {"clientName": "WEB_EMBEDDED_PLAYER", "clientVersion": "1.20241201.01.00", "hl": "tr", "gl": "TR"},
                    "thirdParty": {"embedUrl": "https://app.akrex.tv/"}},
        "videoId": vid, "contentCheckOk": True, "racyCheckOk": True,
    }).encode()
    req = urllib.request.Request("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", data=body, headers={
        "User-Agent": UA, "Content-Type": "application/json", "Origin": "https://www.youtube.com",
        "Referer": f"https://www.youtube.com/embed/{vid}"})
    try:
        with urllib.request.urlopen(req, timeout=20) as r:
            st = json.load(r).get("playabilityStatus", {})
        return st.get("status") == "OK"
    except Exception:  # noqa: BLE001
        return None


_DATE_CACHE = {}
try:
    for _k, _v in json.load(open(DATES, encoding="utf-8")).items():
        _DATE_CACHE[_k] = datetime.fromisoformat(_v)
except Exception:  # noqa: BLE001
    pass


def upload_date(vid):
    """Arama sonucunda tarih yoksa video sayfasındaki yayın tarihini okur (kalıcı önbellekli)."""
    if _DATE_CACHE.get(vid):
        return _DATE_CACHE[vid]
    d = None
    try:
        _, html = get(f"https://www.youtube.com/watch?v={vid}&hl=en")
        h = re.search(r'"(?:publishDate|dateText)":\{"simpleText":"(?:Premiered |Streamed live on |Started streaming on )?([A-Z][a-z]{2} \d{1,2}, \d{4})"', html)
        if h:
            d = datetime.strptime(h.group(1), "%b %d, %Y").replace(tzinfo=timezone.utc, hour=20)
            _DATE_CACHE[vid] = d
            return d
        m = re.search(r'"(?:publishDate|uploadDate)":\s*"([0-9T:+\-.]{10,30})"', html) \
            or re.search(r'itemprop="(?:datePublished|uploadDate)" content="([^"]+)"', html)
        if m:
            raw = m.group(1)
            d = datetime.fromisoformat(raw if "T" in raw else raw + "T00:00:00+00:00")
            if d.tzinfo is None:
                d = d.replace(tzinfo=timezone.utc)
    except Exception:  # noqa: BLE001
        pass
    _DATE_CACHE[vid] = d
    return d


def archive_series(url):
    """Kanalın kendi dizi arşivi sayfasındaki dizi adları (bağlantı metni/başlığı veya adres kısmından)."""
    try:
        _, html = get(url)
    except Exception:  # noqa: BLE001
        return []
    path = urllib.parse.urlparse(url).path.rstrip("/") or "/dizi"
    names = set()
    for href, inner in re.findall(r'<a[^>]+href="([^"]+)"[^>]*>(.*?)</a>', html, re.S):
        hp = urllib.parse.urlparse(href).path.rstrip("/")
        if not hp.startswith(path + "/") or hp.count("/") != path.count("/") + 1:
            continue
        slug = hp.rsplit("/", 1)[-1]
        if not slug or slug.isdigit() or slug in ("tum-diziler", "eski-diziler", "yeni-diziler", "fragman", "izle", "arsiv", "arsivdeki-diziler",
                                                  "aile", "aksiyon", "dram", "fantastik", "genclik", "gerilim", "komedi", "macera",
                                                  "polisiye-suc", "romantik", "romantik-komedi", "tarihi-donem", "tumunu-gor"):
            continue
        text = re.sub(r"<[^>]+>", " ", inner)
        text = re.sub(r"\s+", " ", text).strip()
        t = re.search(r'title="([^"]{2,50})"', inner)
        name = (t.group(1) if t else text) if 1 < len(t.group(1) if t else text) <= 40 else slug.replace("-", " ").title()
        names.add(name.strip())
    return sorted(names)[:60]


def rss(cid):
    _, xml = get(f"https://www.youtube.com/feeds/videos.xml?channel_id={cid}")
    root = ET.fromstring(xml)
    out = []
    for e in root.findall("a:entry", NS):
        out.append({
            "id": e.findtext("yt:videoId", namespaces=NS),
            "title": (e.findtext("a:title", namespaces=NS) or "").strip(),
            "published": datetime.fromisoformat(e.findtext("a:published", namespaces=NS).replace("Z", "+00:00")),
            "duration": 0,
        })
    return out


def clean_series(name):
    n = name.strip(" |-–:'’\"“”")
    n = n.split(",")[-1].strip()
    n = re.sub(r"(?i)['’](n[ıiuü]n|[ıiuü]n|n[ıiuü]|[ıiuü]|d[ae]|t[ae])$", "", n).strip()            # Gelinim Mutfakta'nın -> Gelinim Mutfakta
    n = re.sub(r"(?i)\s+\d+\.?\s*(ve|sezon).*$", "", n).strip()          # Asiye Dizisi 11. ve / Gelin Dizisi 4. Sezon
    n = re.sub(r"(?i)\s*(hint\s+)?dizisi\b.*$", "", n).strip()            # ... Hint Dizisi (Imlie)
    n = re.sub(r"(?i)^(yeni|son|full|tek parça)\s+", "", n).strip()
    n = re.sub(r"\s+(hint)$", "", n, flags=re.I).strip()
    return n


def episode_of(title):
    matches = list(EP_RE.finditer(title))
    if not matches:
        return None, None
    m = matches[-1]
    series = clean_series(m.group(1))
    if len(series) < 2 or len(series) > 50:
        return None, int(m.group(2))
    return series, int(m.group(2))


FILM_SKIP = ("fragman", "trailer", "teaser", "kamera arkası", "sahne", "#shorts", "dizi", "bölüm", "bolum", "canlı", "live")


def oembed_ok(url):
    try:
        urllib.request.urlopen(urllib.request.Request(
            "https://www.youtube.com/oembed?format=json&url=" + urllib.parse.quote(url, safe=""),
            headers={"User-Agent": UA}), timeout=15).read()
        return True
    except urllib.error.HTTPError as e:
        return e.code not in (401, 403, 404)
    except Exception:  # noqa: BLE001
        return True


def collect_films(fcfg, report):
    if not fcfg:
        return []
    prev = []
    if os.path.exists(OUT):
        try:
            prev = json.load(open(OUT, encoding="utf-8")).get("films", [])
        except Exception:  # noqa: BLE001
            prev = []
    min_sec = fcfg.get("min_minutes", 70) * 60
    keys = [norm(k) for k in fcfg.get("owner_keywords", [])]
    allow = {norm(x) for x in fcfg.get("owner_allow", [])}
    found = {f["id"]: f for f in prev if not allow or norm(f.get("owner", "")) in allow}
    owners_ok = {}
    for q in fcfg.get("queries", []):
        try:
            results = search_long(q)
            time.sleep(0.7)
        except Exception as e:  # noqa: BLE001
            report.append(f"  - ⚠ film araması hatası ({q}): {type(e).__name__}")
            continue
        for r in results:
            no = norm(r["owner"])
            low = r["title"].lower()
            if not r["verified"] or r["duration"] < min_sec:
                continue
            if allow and no not in allow:
                continue  # yalnızca filmin yapımcısı / hak sahibi şirketlerin kanalları
            if not allow and not any(k and k in no for k in keys):
                continue
            if any(w in low for w in FILM_SKIP):
                continue
            title = re.split(r"\s*[|│]\s*|\s+-\s+(?=tek parça|full|türk filmi)", r["title"], flags=re.I)[0].strip() or r["title"]
            found.setdefault(r["id"], {
                "id": r["id"], "title": title, "full_title": r["title"], "owner": r["owner"],
                "duration": r["duration"],
                "thumbnail": f"https://i.ytimg.com/vi/{r['id']}/hqdefault.jpg",
                "url": f"https://www.youtube.com/watch?v={r['id']}",
            })
            owners_ok[r["owner"]] = owners_ok.get(r["owner"], 0) + 1
    films = list(found.values())
    for f in films:
        if "embeddable" not in f:
            f["embeddable"] = oembed_ok(f["url"])
    # Aynı şirketten en fazla 6 film; gömülebilenler önce
    films.sort(key=lambda f: (not f.get("embeddable", True), -f["duration"]))
    per, out, seen_t = {}, [], set()
    for f in films:
        tk = norm(re.sub(r"\(.*?\)|\b(19|20)\d\d\b|tek par[cç]a|full hd|hd|türk filmi|komedi filmi|yerli film", "", f["title"], flags=re.I))[:24]
        if tk in seen_t:
            continue
        seen_t.add(tk)
        t = re.split(r"\s*[|│]\s*|\s+I\s+", f.get("full_title") or f["title"])[0]
        t = re.sub(r"\s*\((19|20)\d\d\)?\s*$", "", t)
        t = re.sub(r"(?i)\s*-?\s*(hd\s*)?tek par[cç]a.*$|\s*-?\s*full (hd|movie|film).*$", "", t).strip(" -")
        t = re.sub(r"\s*\(\s*(19|20)\d\d[^)]*$", "", t).strip(" -")
        f["title"] = t or f["title"]
        if per.get(f["owner"], 0) >= 6:
            continue
        per[f["owner"]] = per.get(f["owner"], 0) + 1
        out.append(f)
        if len(out) >= fcfg.get("max_films", 20):
            break
    report.append(f"- 🎬 Ücretsiz filmler: {len(out)} film; kaynak kanallar: " + ", ".join(f"{k} ({v})" for k, v in owners_ok.items()))
    report.extend(f"  - {f['title']} — {f['owner']} ({f['duration'] // 60} dk)" for f in out)
    return out


def main():
    cfg = json.load(open(SRC, encoding="utf-8"))
    if os.environ.get("FILMS_ONLY"):
        data = json.load(open(OUT, encoding="utf-8")) if os.path.exists(OUT) else {"version": 2, "items": [], "platforms": []}
        rep = []
        data["films"] = collect_films(cfg.get("films") or {}, rep)
        json.dump(data, open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
        open(REPORT, "a", encoding="utf-8").write("\n" + "\n".join(rep) + "\n")
        print("\n".join(rep))
        return
    days = cfg.get("days", 30)
    cutoff = NOW - timedelta(days=days)
    full_min = cfg.get("full_episode_minutes", 30) * 60

    old = {}
    if os.path.exists(OUT):
        try:
            prev = json.load(open(OUT, encoding="utf-8"))
            if prev.get("version") == 2:  # eski biçimdeki kayıtlar doğrulanmadığı için alınmaz
                for it in prev.get("items", []):
                    if all(k in it for k in ("id", "series", "published")):
                        old[it["id"]] = it
        except Exception:  # noqa: BLE001
            pass

    fresh, platforms, report = {}, [], []
    for ch in cfg["channels"]:
        try:
            st, _ = get(ch["archive"])
            if st == 200:
                platforms.append({"name": ch["name"], "channel_id": ch["channel_id"], "url": ch["archive"]})
                report.append(f"- ✅ {ch['name']}: resmî arşiv sayfası açılıyor ({ch['archive']})")
        except Exception as e:  # noqa: BLE001
            report.append(f"- ❌ {ch['name']}: arşiv sayfası açılmadı ({type(e).__name__})")

        expect = [norm(x) for x in ch.get("expect_titles", [ch["name"]])]
        queue = list(ch.get("youtube", []))
        visited, accepted = set(), []
        while queue and len(visited) < cfg.get("max_accounts_per_channel", 14):
            handle = queue.pop(0)
            if handle.lower() in visited:
                continue
            visited.add(handle.lower())
            is_main = handle in ch.get("youtube", [])
            try:
                info = channel_info(handle)
            except Exception as e:  # noqa: BLE001
                report.append(f"  - ❌ {handle}: {type(e).__name__}")
                continue
            if not info:
                report.append(f"  - ❌ {handle}: YouTube hesabı bulunamadı")
                continue
            cid, title, verified = info
            if not verified and not (is_main and norm(title) in expect):
                report.append(f"  - ⛔ {handle} ({title}): doğrulanmış hesap değil, atlandı")
                continue
            if is_main and norm(title) not in expect:
                report.append(f"  - ⛔ {handle} ({title}): hesap adı '{ch['name']}' ile eşleşmiyor, atlandı")
                continue
            vids = {}
            try:
                for v in rss(cid):
                    vids[v["id"]] = v
            except Exception as e:  # noqa: BLE001
                report.append(f"  - ⚠ {handle}: RSS okunamadı ({type(e).__name__})")
            try:
                for v in videos_page(handle):
                    base = vids.get(v["id"])
                    if base:
                        base["duration"] = v["duration"]
                    else:
                        vids[v["id"]] = v
            except Exception as e:  # noqa: BLE001
                report.append(f"  - ⚠ {handle}: video sayfası okunamadı ({type(e).__name__})")
            n = 0
            for v in vids.values():
                t, low = v["title"], v["title"].lower()
                # Ana kanal başlıklarında anılan resmî dizi hesaplarını keşfet
                if is_main:
                    for h in re.findall(r"@([\w.\-çğıöşüÇĞİÖŞÜ]{3,40})", t):
                        if h.lower() not in visited and f"@{h}" not in queue:
                            queue.append(f"@{h}")
                if not v.get("published") or v["published"] < cutoff:
                    continue
                if any(w in low for w in SKIP_WORDS):
                    continue
                series, ep = episode_of(t)
                if ep is None:
                    continue
                fresh[v["id"]] = {
                    "id": v["id"], "title": t, "series": series or (clean_series(title) if not is_main else ch["name"]), "episode": ep,
                    "channel": ch["name"], "channel_id": ch["channel_id"], "source": title,
                    "duration": v.get("duration", 0),
                    "full": v.get("duration", 0) >= full_min,
                    "published": v["published"].replace(microsecond=0).isoformat(),
                    "thumbnail": f"https://i.ytimg.com/vi/{v['id']}/hqdefault.jpg",
                    "url": f"https://www.youtube.com/watch?v={v['id']}",
                }
                n += 1
            accepted.append(f"{handle} ({title}): {n} video")
        report.append(f"- 📺 {ch['name']} YouTube: " + ("; ".join(accepted) if accepted else "doğrulanmış resmî hesap yok"))

    # 2. aşama: her dizi için resmî hesaplardaki TAM bölümleri ara
    for ch in cfg["channels"]:
        series = {it["series"] for it in fresh.values() if it["channel"] == ch["name"] and it["series"] != ch["name"]}
        expect0 = {norm(x) for x in ch.get("expect_titles", [ch["name"]])}
        discovered = set()
        for q in (f"{ch['name']} yeni bölüm", f"{ch['name']} dizi bölüm full", f"{ch['name']} son bölüm tek parça", f"{ch['name']} dizileri"):
            try:
                for r in search_long(q):
                    owners = {norm(x) for x in re.split(r"\s+(?:and|ve|&)\s+|,", r["owner"]) if x.strip()} | {norm(r["owner"])}
                    if r["verified"] and r["duration"] >= full_min and owners & expect0:
                        sn, ep = episode_of(r["title"])
                        if sn and ep:
                            discovered.add(sn)
                time.sleep(0.6)
            except Exception:  # noqa: BLE001
                pass
        series |= discovered
        from_site = archive_series(ch["archive"]) if cfg.get("scrape_archives", True) else []
        series |= set(from_site)
        series |= set(ch.get("series", []))
        expect = {norm(x) for x in ch.get("expect_titles", [ch["name"]])}
        got = 0
        why = {}
        undated = {}
        def rej(k):
            why[k] = why.get(k, 0) + 1
        for sname in sorted(series):
            if not sname or len(sname) < 2:
                continue
            try:
                results = search_long(f"{sname} {ch['name']} bölüm")
                time.sleep(0.6)
            except Exception as e:  # noqa: BLE001
                report.append(f"  - ⚠ arama hatası {sname}: {type(e).__name__}")
                continue
            ns = norm(sname)
            for r in results:
                no = norm(r["owner"])
                if not r["verified"]:
                    rej("mavi tik yok"); continue
                if r["duration"] < full_min:
                    rej("kısa"); continue
                owners = {norm(x) for x in re.split(r"\s+(?:and|ve|&)\s+|,", r["owner"]) if x.strip()} | {no}
                if not (owners & expect or (len(ns) >= 4 and any(ns[:12] in o or (o and o[:12] in ns) for o in owners))):
                    rej("hesap eşleşmedi"); continue  # yalnızca kanalın kendisi veya dizinin resmî hesabı
                if ns[:10] not in norm(r["title"]):
                    rej("başlık eşleşmedi"); continue
                low = r["title"].lower()
                if any(w in low for w in SKIP_WORDS):
                    continue
                _, ep = episode_of(r["title"])
                if ep is None:
                    rej("bölüm no yok"); continue
                if r["id"] in old and old[r["id"]].get("published"):
                    r["published"] = datetime.fromisoformat(old[r["id"]]["published"])
                if not r.get("published"):
                    r["published"] = upload_date(r["id"])
                    time.sleep(0.3)
                if not r.get("published"):
                    undated.setdefault(sname, []).append((ep, r))
                    rej("tarih yok"); continue
                if r["published"] < cutoff:
                    rej("30 günden eski"); continue
                fresh[r["id"]] = {
                    "id": r["id"], "title": r["title"], "series": sname, "episode": ep,
                    "channel": ch["name"], "channel_id": ch["channel_id"], "source": r["owner"],
                    "duration": r["duration"], "full": True,
                    "published": r["published"].replace(microsecond=0).isoformat(),
                    "thumbnail": f"https://i.ytimg.com/vi/{r['id']}/hqdefault.jpg",
                    "url": f"https://www.youtube.com/watch?v={r['id']}",
                }
                got += 1
        # Tarihi okunamayanlar: dizinin bilinen en yeni bölümlerinin yakınındaki numaralar alınır
        for sname, lst in undated.items():
            known = [it["episode"] for it in fresh.values() if it["channel"] == ch["name"] and norm(it["series"]) == norm(sname)]
            top = max([e for e, _ in lst] + known)
            window = 20 if top >= 500 else 4
            for ep, r in lst:
                if ep < top - window or r["id"] in fresh:
                    continue
                est = NOW - timedelta(days=(top - ep) * (1 if top >= 500 else 7))
                fresh[r["id"]] = {
                    "id": r["id"], "title": r["title"], "series": sname, "episode": ep,
                    "channel": ch["name"], "channel_id": ch["channel_id"], "source": r["owner"],
                    "duration": r["duration"], "full": True, "approx_date": True,
                    "published": est.replace(microsecond=0).isoformat(),
                    "thumbnail": f"https://i.ytimg.com/vi/{r['id']}/hqdefault.jpg",
                    "url": f"https://www.youtube.com/watch?v={r['id']}",
                }
                got += 1
        report.append(f"- 🔎 {ch['name']}: {len(series)} dizi/program arandı (sitesinden {len(from_site)}, aramayla keşfedilen {len(discovered)}), {got} tam bölüm bulundu; elenen: {why}; diziler: {', '.join(sorted(series))[:300]}")

    # 3. aşama: ücretsiz tam filmler (resmî film şirketi kanalları)
    films = collect_films(cfg.get("films") or {}, report)

    merged = {**old, **fresh}
    for k, v in list(merged.items()):
        if old.get(k) and not fresh.get(k):
            # süresi daha önce bilinmiyorsa eskisini koru
            pass
        if datetime.fromisoformat(v["published"]) < cutoff:
            merged.pop(k)
    best = {}
    for v in merged.values():
        if not v.get("full"):
            continue  # kesit / fragman / sahne alınmaz
        v["series"] = clean_series(v["series"]) or v["series"]
        k = (v["channel"], norm(v["series"]), v["episode"])
        if k not in best or v.get("duration", 0) > best[k].get("duration", 0):
            best[k] = v
    # Uygulama içinde (gömülü oynatıcıda) gerçekten oynatılabilir mi?
    # YouTube'un gömülü oynatıcısının kendi oynatılabilirlik sorgusu kullanılır (hata 150/101'i önceden yakalar).
    blocked = 0
    for v in list(best.values()):
        if "embeddable" not in v:
            try:
                urllib.request.urlopen(urllib.request.Request(
                    "https://www.youtube.com/oembed?format=json&url=" + urllib.parse.quote(v["url"], safe=""),
                    headers={"User-Agent": UA}), timeout=15).read()
                v["embeddable"] = True
            except urllib.error.HTTPError as e:
                v["embeddable"] = e.code not in (401, 403, 404)
            except Exception:  # noqa: BLE001
                continue
        if v.get("embeddable") is False:
            blocked += 1  # listede kalır; uygulama bunları YouTube mobil sayfasıyla uygulama içinde açar
    report.append(f"- ℹ️ Gömülü oynatıcısı kapalı {blocked} bölüm uygulama içinde mobil oynatıcıyla açılır")
    items = sorted(best.values(), key=lambda x: x["published"], reverse=True)

    now = NOW.replace(microsecond=0).isoformat()
    series_count = len({(i["channel"], i["series"]) for i in items})
    header = ["# Tekrar İzle raporu", "", f"Son çalışma: {now}",
              f"**{len(items)} tam bölüm**, {series_count} dizi/program, "
              f"{len(platforms)} resmî arşiv sayfası, son {days} gün", ""]
    if not items and not platforms:
        open(REPORT, "w", encoding="utf-8").write("\n".join(header + report))
        sys.exit(2)
    try:
        store = {k: v.isoformat() for k, v in _DATE_CACHE.items() if v}
        for it in items:
            if not it.get("approx_date"):
                store.setdefault(it["id"], it["published"])
        json.dump(store, open(DATES, "w", encoding="utf-8"), indent=0)
    except Exception:  # noqa: BLE001
        pass
    json.dump({"version": 2, "updated": now, "days": days, "items": items, "platforms": platforms, "films": films},
              open(OUT, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    open(REPORT, "w", encoding="utf-8").write("\n".join(header + report))
    print("\n".join(header[3:4]))


if __name__ == "__main__":
    main()
