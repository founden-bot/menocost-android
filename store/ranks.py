"""Where our app stands on US Google Play for the words women type there, and who stands first: python3 -I ranks.py [out.tsv]
   About 30 seconds, two requests at a time. The words are Google Play's own completions, read 24 Dec 2026. "-" is not among the
   results shown (up to 30). Baseline from before the app was there: ranks-2026-12-24.tsv."""
import concurrent.futures as cf, datetime, re, sys, urllib.parse, urllib.request
APP = "com.menocost.app"
SEARCHES = ["menopause tracker", "menopause tracker free", "menopause symptoms tracker", "period menopause tracker", "menopause app", "menopause",
            "perimenopause tracker", "perimenopause app", "hrt tracker", "hrt patch reminder", "hrt", "hormone tracker", "hormone replacement therapy",
            "hot flash tracker", "progesterone tracker", "estrogen", "estrogen patch", "estradiol", "birth control patch reminder"]
UA = {"User-Agent": "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0 Safari/537.36", "Accept-Language": "en-US"}
def read(search):
    url = "https://play.google.com/store/search?" + urllib.parse.urlencode({"q": search, "c": "apps", "hl": "en_US", "gl": "US"})
    try: page = urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=25).read().decode("utf8", "replace")
    except Exception as error: return search, f"not read ({type(error).__name__})", 0, ""
    apps = list(dict.fromkeys(re.findall(r"/store/apps/details\?id=([\w.]+)", page)))
    return search, str(apps.index(APP) + 1) if APP in apps else "-", len(apps), " ".join(apps[:5])
with cf.ThreadPoolExecutor(2) as pool: rows = list(pool.map(read, SEARCHES))
day = datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
text = "\n".join(["search\tposition\tresults\tread\tfirst five"] + [f"{s}\t{p}\t{n}\t{day}\t{first}" for s, p, n, first in rows])
print(text)
if len(sys.argv) > 1: open(sys.argv[1], "w").write(text + "\n")
