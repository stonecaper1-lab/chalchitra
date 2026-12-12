package io.chalchitra

import android.net.Uri
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.net.URLEncoder
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class Wall(
    val id: String,
    val title: String,
    val thumb: String,
    val full: String,
)

data class Page(val items: List<Wall>, val after: String?)

/** One card in the Home hero carousel. [img] is a larger, already-resized preview URL. */
data class HeroItem(val w: Wall, val tag: String, val img: String)

object Feed {
    /** Free NASA demo key (rate limited). Get your own at api.nasa.gov and paste it here. */
    private const val NASA_KEY = "DEMO_KEY"

    private val direct = Regex("\\.(jpe?g|png|webp)(\\?.*)?$", RegexOption.IGNORE_CASE)

    private const val GH_PAGE = 30
    private val ghTrees = HashMap<String, List<String>>()
    private val ghSeed = java.util.Random().nextLong()
    private val ghImg = Regex("\\.(jpe?g|png|webp)$", RegexOption.IGNORE_CASE)
    /** Repo furniture that is not wallpaper. */
    private val ghJunk = Regex(
        "(^|/)(\\.[^/]*|assets|screenshots?|previews?|docs?|icons?|logos?|banners?)(/|$)|screenshot|preview|thumb",
        RegexOption.IGNORE_CASE,
    )

    fun load(src: Source, sort: Sort, after: String?): Page = try {
        when (src.kind) {
            Kind.BING -> bing(src)
            Kind.REDDIT -> reddit(src, sort, after)
            Kind.WALLHAVEN -> wallhaven(src, after)
            Kind.PICSUM -> picsum(after)
            Kind.APOD -> apod()
            Kind.ARTIC -> artic(after)
            Kind.GITHUB, Kind.COMMUNITY -> github(src, after)
            Kind.PIXABAY -> pixabay(src, after)
            Kind.NASA -> nasa(src, after)
            Kind.CLEVELAND -> cleveland(src, after)
            Kind.COMMONS -> commons(src, after)
            Kind.SEARCH -> search(src.sub, after)
            Kind.MASTODON -> mastodon(src, after)
        }
    } catch (e: JSONException) {
        throw IOException("${src.label} sent something unreadable. Try another source.")
    }

    private fun tagFor(s: Source) = when (s.kind) {
        Kind.BING -> "Bing daily"
        Kind.WALLHAVEN -> "Wallhaven, top of the month"
        Kind.APOD -> "NASA, astronomy picture"
        Kind.COMMUNITY -> "Community"
        Kind.ARTIC -> "Art Institute of Chicago"
        Kind.PICSUM -> "Photography"
        else -> s.label
    }

    private fun heroImg(s: Source, w: Wall): String = when (s.kind) {
        Kind.BING -> w.thumb.replace("_480x800", "_720x1280")
        Kind.ARTIC -> w.thumb.replace("/full/400,", "/full/720,")
        Kind.PICSUM -> w.thumb.replace("/360/640", "/720/1100")
        Kind.WALLHAVEN -> wsrv(w.full)
        Kind.APOD -> wsrv(w.thumb)
        else -> w.thumb
    }

    private fun wsrv(url: String) =
        "https://wsrv.nl/?w=720&h=1100&fit=cover&a=attention&output=jpg&q=75&url=" + URLEncoder.encode(url, "UTF-8")

    /**
     * Mixed hero content: Bing, Wallhaven, NASA, Art Institute and Picsum, fetched in parallel.
     * Any source that fails is silently skipped. Bing's first image leads, tagged "Today".
     */
    suspend fun featured(): List<HeroItem> = coroutineScope {
        val lists = listOf("bing" to 4, "wh" to 3, "apod" to 2, "artic" to 2, "picsum" to 2).map { (id, n) ->
            async(Dispatchers.IO) {
                try {
                    val s = Sources.byId(id)
                    val items = load(s, Sort.WEEK, startCursor(s)).items
                    (if (s.kind == Kind.BING) items else items.shuffled())
                        .take(n).map { w -> HeroItem(w, tagFor(s), heroImg(s, w)) }
                } catch (_: Exception) {
                    emptyList()
                }
            }
        }.awaitAll()
        val out = ArrayList<HeroItem>()
        var i = 0
        while (out.size < 12) {
            var added = false
            for (l in lists) if (i < l.size) {
                out += l[i]
                added = true
            }
            if (!added) break
            i++
        }
        if (out.isNotEmpty() && lists[0].isNotEmpty() && out[0].w.id == lists[0][0].w.id) {
            out[0] = out[0].copy(tag = "Today, Bing daily")
        }
        out
    }

    /** Random starting page so auto-change doesn't keep drawing from page one. */
    fun startCursor(src: Source): String? = when (src.kind) {
        Kind.WALLHAVEN, Kind.ARTIC, Kind.PICSUM, Kind.PIXABAY, Kind.NASA -> (1..8).random().toString()
        Kind.CLEVELAND, Kind.COMMONS -> ((0..10).random() * 40).toString()
        Kind.GITHUB, Kind.COMMUNITY -> {
            val pages = (ghPaths(src).size + GH_PAGE - 1) / GH_PAGE
            (1..maxOf(pages, 1)).random().toString()
        }
        else -> null
    }

    @Synchronized
    private fun ghPaths(src: Source): List<String> {
        val key = src.extra + "|" + src.sub
        ghTrees[key]?.let { return it }
        val j = JSONObject(Net.text("https://api.github.com/repos/${src.extra}/git/trees/HEAD?recursive=1"))
        val arr = j.getJSONArray("tree")
        val list = ArrayList<String>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("type") != "blob") continue
            val p = o.getString("path")
            if (!p.startsWith(src.sub) || p.startsWith("animated/")) continue
            if (!ghImg.containsMatchIn(p) || ghJunk.containsMatchIn(p)) continue
            if (o.optLong("size", 0) > 15_000_000) continue
            list += p
        }
        if (list.isEmpty()) throw IOException("No images found in ${src.extra}")
        val out = list.shuffled(java.util.Random(ghSeed))
        ghTrees[key] = out
        return out
    }

    private fun github(src: Source, after: String?): Page {
        val page = (after?.toIntOrNull() ?: 1).coerceAtLeast(1)
        val all = ghPaths(src)
        val from = (page - 1) * GH_PAGE
        if (from >= all.size) return Page(emptyList(), null)
        val slice = all.subList(from, minOf(all.size, from + GH_PAGE))
        val out = slice.map { p ->
            val raw = "https://raw.githubusercontent.com/${src.extra}/HEAD/" + Uri.encode(p, "/")
            // Small server-side resize so the grid doesn't download multi-MB originals.
            val thumb = "https://wsrv.nl/?w=360&h=640&fit=cover&output=jpg&q=70&url=" +
                URLEncoder.encode(raw, "UTF-8")
            Wall(
                "gh" + Integer.toHexString("${src.extra}/$p".hashCode()),
                p.substringAfterLast('/').substringBeforeLast('.'),
                thumb,
                raw,
            )
        }
        return Page(out, if (from + GH_PAGE < all.size) (page + 1).toString() else null)
    }

    /** Set from Settings (and Auto) before any Pixabay call. */
    @Volatile
    var pixabayKey: String = ""

    private fun pixabay(src: Source, after: String?): Page {
        val key = pixabayKey.trim()
        if (key.isEmpty()) throw IOException("Add your free Pixabay API key in Settings first.")
        val page = after?.toIntOrNull() ?: 1
        val url = "https://pixabay.com/api/?key=" + URLEncoder.encode(key, "UTF-8") +
            "&image_type=photo&orientation=vertical&min_height=1280&safesearch=true&order=popular" +
            "&per_page=40&page=$page" + src.extra
        val j = JSONObject(Net.text(url))
        val hits = j.getJSONArray("hits")
        val out = ArrayList<Wall>(hits.length())
        for (i in 0 until hits.length()) {
            val o = hits.getJSONObject(i)
            val full = o.optString("largeImageURL")
            val thumb = o.optString("webformatURL")
            if (full.isEmpty() || thumb.isEmpty()) continue
            out += Wall("px" + o.getLong("id"), o.optString("tags").replace(",", " ·"), thumb, full)
        }
        val total = j.optInt("totalHits", 0)
        return Page(out, if (page * 40 < total) (page + 1).toString() else null)
    }

    private fun bing(src: Source): Page {
        val mkt = src.extra.ifEmpty { "en-US" }
        val arr = JSONObject(
            Net.text("https://www.bing.com/HPImageArchive.aspx?format=js&idx=0&n=8&mkt=$mkt")
        ).getJSONArray("images")
        val out = ArrayList<Wall>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val base = "https://www.bing.com" + o.getString("urlbase")
            val title = o.optString("title").ifEmpty { o.optString("copyright").substringBefore(" (") }
            out += Wall(o.getString("hsh"), title, base + "_480x800.jpg", base + "_1080x1920.jpg")
        }
        return Page(out, null)
    }

    private fun wallhaven(src: Source, after: String?): Page {
        val page = after?.toIntOrNull() ?: 1
        val j = JSONObject(Net.text("https://wallhaven.cc/api/v1/search?${src.extra}&page=$page"))
        val arr = j.getJSONArray("data")
        val out = ArrayList<Wall>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val th = o.getJSONObject("thumbs")
            val id = o.getString("id")
            out += Wall("wh$id", "Wallhaven $id", th.optString("large", th.optString("small")), o.getString("path"))
        }
        val last = j.optJSONObject("meta")?.optInt("last_page", page) ?: page
        return Page(out, if (page < last) (page + 1).toString() else null)
    }

    private fun picsum(after: String?): Page {
        val page = after?.toIntOrNull() ?: 1
        val arr = JSONArray(Net.text("https://picsum.photos/v2/list?page=$page&limit=30"))
        val (sw, sh) = 1080 to 2400
        val out = ArrayList<Wall>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.getString("id")
            out += Wall(
                "ps$id", "Photo by ${o.optString("author")}",
                "https://picsum.photos/id/$id/360/640",
                "https://picsum.photos/id/$id/$sw/$sh",
            )
        }
        return Page(out, if (arr.length() == 30 && page < 30) (page + 1).toString() else null)
    }

    private fun apod(): Page {
        val arr = JSONArray(Net.text("https://api.nasa.gov/planetary/apod?api_key=$NASA_KEY&count=24"))
        val out = ArrayList<Wall>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.optString("media_type") != "image") continue
            val url = o.optString("url")
            if (url.isEmpty()) continue
            val hd = o.optString("hdurl").ifEmpty { url }
            out += Wall("ap" + o.optString("date"), o.optString("title"), url, hd)
        }
        // Random sample every call, so there is always "more".
        return Page(out, "more")
    }

    private val htmlTag = Regex("<[^>]*>")

    /**
     * Public hashtag timeline on mastodon.social. No key, no account. It is the open-web cousin of
     * "wallpaper accounts on Twitter": same kind of posts, none of the paywall. Cursor is the last status id.
     */
    private fun mastodon(src: Source, after: String?): Page {
        val tag = URLEncoder.encode(src.sub, "UTF-8")
        val url = "https://mastodon.social/api/v1/timelines/tag/$tag?only_media=true&limit=40" +
            (if (after != null) "&max_id=$after" else "")
        val arr = org.json.JSONArray(Net.text(url))
        val out = ArrayList<Wall>()
        var last: String? = null
        for (i in 0 until arr.length()) {
            val st = arr.getJSONObject(i)
            last = st.getString("id")
            if (st.optBoolean("sensitive", false)) continue
            val acct = st.optJSONObject("account")?.optString("acct").orEmpty()
            val media = st.optJSONArray("media_attachments") ?: continue
            for (m in 0 until media.length()) {
                val a = media.getJSONObject(m)
                if (a.optString("type") != "image") continue
                val o = a.optJSONObject("meta")?.optJSONObject("original")
                val w = o?.optInt("width", 0) ?: 0
                val h = o?.optInt("height", 0) ?: 0
                if (w > 0 && h > 0 && h < w * 0.75) continue
                val full = a.optString("url")
                val thumb = a.optString("preview_url").ifEmpty { full }
                if (full.isEmpty()) continue
                val text = htmlTag.replace(st.optString("content"), " ").replace(Regex("\\s+"), " ").trim().take(60)
                out += Wall("ms${a.getString("id")}|$acct", if (text.isEmpty()) "@$acct" else text, thumb, full)
                break
            }
        }
        return Page(out, if (arr.length() > 0 && (last?.length ?: 0) > 0) last else null)
    }

    /** Words people can tap instead of typing. */
    val hashtags = listOf(
        "amoled", "nature", "dark", "minimal", "space", "mountains", "ocean", "sunset", "city",
        "flowers", "abstract", "anime", "forest", "neon", "architecture", "texture", "sky",
    )

    /** Searches every source that has a search box, in parallel, and interleaves the results. */
    private fun search(raw: String, after: String?): Page {
        val q = raw.trim().removePrefix("#").trim()
        if (q.isEmpty()) return Page(emptyList(), null)
        val page = after?.toIntOrNull() ?: 1
        val e = URLEncoder.encode(q, "UTF-8")
        val jobs = ArrayList<Pair<Source, String>>()
        jobs += Source("s-wh", "Wallhaven", Kind.WALLHAVEN, extra = "${Sources.WH}&categories=111&sorting=relevance&q=$e") to page.toString()
        jobs += Source("s-ns", "NASA", Kind.NASA, q) to page.toString()
        jobs += Source("s-cl", "Museum", Kind.CLEVELAND, extra = "&q=$e") to ((page - 1) * 40).toString()
        jobs += Source("s-cm", "Commons", Kind.COMMONS, q) to ((page - 1) * 40).toString()
        if (pixabayKey.isNotBlank()) jobs += Source("s-px", "Pixabay", Kind.PIXABAY, extra = "&q=$e") to page.toString()

        val results = arrayOfNulls<Page>(jobs.size)
        val threads = jobs.mapIndexed { i, (s, cur) ->
            Thread { results[i] = try { load(s, Sort.HOT, cur) } catch (_: Exception) { null } }.also { it.start() }
        }
        threads.forEach { it.join() }
        if (results.all { it == null }) throw IOException("Every source said no. Check your connection.")

        val lists = results.filterNotNull().map { it.items }
        val out = ArrayList<Wall>()
        var i = 0
        while (lists.any { i < it.size }) {
            for (l in lists) if (i < l.size) out += l[i]
            i++
        }
        val more = results.any { it?.after != null }
        return Page(out.distinctBy { it.id }, if (more && page < 10) (page + 1).toString() else null)
    }

    /** NASA Image and Video Library. No key. Public domain in most cases; credits live on images.nasa.gov. */
    private fun nasa(src: Source, after: String?): Page {
        val page = after?.toIntOrNull() ?: 1
        val q = java.net.URLEncoder.encode(src.sub, "UTF-8")
        val c = JSONObject(Net.text("https://images-api.nasa.gov/search?q=$q&media_type=image&page_size=40&page=$page"))
            .getJSONObject("collection")
        val items = c.getJSONArray("items")
        val out = ArrayList<Wall>(items.length())
        for (i in 0 until items.length()) {
            val it = items.getJSONObject(i)
            val d = it.getJSONArray("data").getJSONObject(0)
            val href = it.optJSONArray("links")?.optJSONObject(0)?.optString("href").orEmpty().replace("http://", "https://")
            if (href.isEmpty() || !href.contains("~")) continue
            val base = href.substringBeforeLast("~")
            out += Wall("ns${d.getString("nasa_id")}", d.optString("title"), href, "$base~large.jpg")
        }
        var more = false
        val links = c.optJSONArray("links")
        if (links != null) for (i in 0 until links.length()) if (links.getJSONObject(i).optString("rel") == "next") more = true
        return Page(out, if (more && page < 100) (page + 1).toString() else null)
    }

    /** Cleveland Museum of Art Open Access (CC0). No key. Portrait-ish works only, so the centre crop isn't brutal. */
    private fun cleveland(src: Source, after: String?): Page {
        val skip = after?.toIntOrNull() ?: 0
        val j = JSONObject(Net.text("https://openaccess-api.clevelandart.org/api/artworks/?cc0=1&has_image=1&limit=40&skip=$skip${src.extra}"))
        val arr = j.getJSONArray("data")
        val out = ArrayList<Wall>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val im = o.optJSONObject("images") ?: continue
            val web = im.optJSONObject("web") ?: continue
            val print = im.optJSONObject("print") ?: web
            val w = web.optString("width").toIntOrNull() ?: continue
            val h = web.optString("height").toIntOrNull() ?: continue
            if (h < w * 0.9) continue
            out += Wall("cl${o.getInt("id")}", o.optString("title"), web.getString("url"), print.getString("url"))
        }
        val total = j.optJSONObject("info")?.optInt("total", 0) ?: 0
        return Page(out, if (skip + 40 < total && skip < 2000) (skip + 40).toString() else null)
    }

    /** Wikimedia Commons featured pictures via the MediaWiki search API. No key; needs a real User-Agent. */
    private fun commons(src: Source, after: String?): Page {
        val off = after?.toIntOrNull() ?: 0
        val term = ("incategory:\"Featured pictures on Wikimedia Commons\" filetype:bitmap " + src.sub).trim()
        val q = java.net.URLEncoder.encode(term, "UTF-8")
        val j = JSONObject(
            Net.text(
                "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$q" +
                    "&gsrnamespace=6&gsrlimit=40&gsroffset=$off&prop=imageinfo&iiprop=url|size&iiurlwidth=480&format=json",
            ),
        )
        val pages = j.optJSONObject("query")?.optJSONObject("pages")
        val out = ArrayList<Wall>()
        if (pages != null) {
            val list = pages.keys().asSequence().map { pages.getJSONObject(it) }.sortedBy { it.optInt("index") }
            for (p in list) {
                val ii = p.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val thumb = ii.optString("thumburl")
                val title = p.optString("title").removePrefix("File:")
                if (thumb.isEmpty() || title.isEmpty()) continue
                val full = "https://commons.wikimedia.org/wiki/Special:FilePath/" +
                    java.net.URLEncoder.encode(title.replace(' ', '_'), "UTF-8").replace("+", "%20") + "?width=1600"
                out += Wall("cm${p.optLong("pageid")}", title.substringBeforeLast('.'), thumb, full)
            }
        }
        val next = j.optJSONObject("continue")?.optInt("gsroffset", -1) ?: -1
        return Page(out, if (next > 0 && next < 1000) next.toString() else null)
    }

    private fun artic(after: String?): Page {
        val page = after?.toIntOrNull() ?: 1
        val q = "https://api.artic.edu/api/v1/artworks/search?" +
            "query%5Bterm%5D%5Bis_public_domain%5D=true&fields=id,title,image_id&limit=40&page=$page"
        val j = JSONObject(Net.text(q))
        val iiif = j.optJSONObject("config")?.optString("iiif_url", "https://www.artic.edu/iiif/2")
            ?: "https://www.artic.edu/iiif/2"
        val arr = j.getJSONArray("data")
        val out = ArrayList<Wall>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val img = o.optString("image_id")
            if (img.isEmpty() || img == "null") continue
            out += Wall(
                "ar${o.getInt("id")}", o.optString("title"),
                "$iiif/$img/full/400,/0/default.jpg",
                "$iiif/$img/full/1686,/0/default.jpg",
            )
        }
        val total = j.optJSONObject("pagination")?.optInt("total_pages", page) ?: page
        return Page(out, if (page < total && page < 200) (page + 1).toString() else null)
    }

    /** Reddit blocks plain API clients, so try a browser UA across several hosts. */
    private fun redditText(sub: String, kind: String, query: String): String {
        var err: IOException? = null
        for ((host, ext) in listOf(
            "https://www.reddit.com" to ".json",
            "https://old.reddit.com" to ".json",
            "https://api.reddit.com" to "",
        )) {
            try {
                val t = Net.text("$host/r/$sub/$kind$ext?$query&raw_json=1", Net.BROWSER_UA)
                if (!t.trimStart().startsWith("{")) throw IOException("Reddit is showing a bot check")
                return t
            } catch (e: IOException) {
                err = e
            }
        }
        throw IOException("Reddit is blocking this device right now. Use another source, there are plenty.")
    }

    private fun reddit(src: Source, sort: Sort, after: String?): Page {
        val (kind, query) = when (sort) {
            Sort.HOT -> "hot" to "limit=50"
            Sort.WEEK -> "top" to "t=week&limit=50"
            Sort.MONTH -> "top" to "t=month&limit=50"
            Sort.ALL -> "top" to "t=all&limit=50"
        }
        val q = query + (if (after != null) "&after=$after" else "")
        val data = JSONObject(redditText(src.sub, kind, q)).getJSONObject("data")
        val kids = data.getJSONArray("children")
        val out = ArrayList<Wall>()
        for (i in 0 until kids.length()) {
            val d = kids.getJSONObject(i).getJSONObject("data")
            if (d.optBoolean("over_18")) continue
            if (d.optString("post_hint") != "image") continue
            val img = d.optJSONObject("preview")?.optJSONArray("images")?.optJSONObject(0) ?: continue
            val s = img.getJSONObject("source")
            val w = s.getInt("width")
            val h = s.getInt("height")
            if (src.portrait && h < w * 1.2) continue
            val link = d.optString("url_overridden_by_dest", d.optString("url"))
            val full = if (direct.containsMatchIn(link)) link else s.getString("url")
            val res = img.optJSONArray("resolutions")
            var thumb = s.getString("url")
            if (res != null) {
                for (j in 0 until res.length()) {
                    val r = res.getJSONObject(j)
                    if (r.getInt("width") >= 300) {
                        thumb = r.getString("url")
                        break
                    }
                }
            }
            out += Wall(d.getString("name"), d.optString("title"), thumb, full)
        }
        val next = data.optString("after", "")
        return Page(out, if (next.isEmpty() || next == "null") null else next)
    }
}
