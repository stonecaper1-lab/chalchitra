package io.chalchitra

enum class Kind { REDDIT, BING, WALLHAVEN, PICSUM, APOD, ARTIC, GITHUB, PIXABAY, NASA, CLEVELAND, COMMONS, SEARCH, COMMUNITY, MASTODON }

enum class Sort(val label: String) {
    HOT("Hot"),
    WEEK("Week"),
    MONTH("Month"),
    ALL("All time"),
}

/**
 * [portrait] = keep only tall images (Reddit only).
 * [extra] = raw query tail for Wallhaven, or "owner/repo" for GitHub ([sub] is then a path prefix).
 */
data class Source(
    val id: String,
    val label: String,
    val kind: Kind,
    val sub: String = "",
    val portrait: Boolean = true,
    val extra: String = "",
)

object Sources {
    const val WH = "purity=100&atleast=1080x1920&ratios=portrait"

    val all = listOf(
        Source("bing", "Bing daily", Kind.BING),
        Source("community", "Community", Kind.COMMUNITY, "walls/", extra = "stonecaper1-lab/chalchitra-community"),
        Source("wh", "Wallhaven", Kind.WALLHAVEN, extra = "$WH&categories=111&sorting=toplist&topRange=1M"),
        Source("wh-dark", "Pure black", Kind.WALLHAVEN, extra = "$WH&categories=111&colors=000000&sorting=toplist&topRange=1y"),
        Source("wh-anime", "Wallhaven anime", Kind.WALLHAVEN, extra = "$WH&categories=010&sorting=toplist&topRange=1M"),
        Source("picsum", "Photos", Kind.PICSUM),
        Source("apod", "NASA APOD", Kind.APOD),
        Source("artic", "Art", Kind.ARTIC),
        Source("nasa-neb", "NASA nebulae", Kind.NASA, "nebula"),
        Source("nasa-gal", "NASA galaxies", Kind.NASA, "galaxy"),
        Source("nasa-earth", "Earth from space", Kind.NASA, "earth from orbit"),
        Source("cma", "Museum paintings", Kind.CLEVELAND, extra = "&type=Painting"),
        Source("cma-jp", "Japanese prints", Kind.CLEVELAND, extra = "&q=ukiyo-e"),
        Source("cma-land", "Museum landscapes", Kind.CLEVELAND, extra = "&q=landscape"),
        Source("cm-fp", "Commons featured", Kind.COMMONS, ""),
        Source("cm-land", "Commons landscapes", Kind.COMMONS, "landscape"),
        Source("cm-sky", "Commons skies", Kind.COMMONS, "sky"),
        Source("pixabay", "Pixabay", Kind.PIXABAY),
        Source("pixabay-nature", "Pixabay nature", Kind.PIXABAY, extra = "&category=nature"),
        Source("pixabay-bg", "Pixabay backgrounds", Kind.PIXABAY, extra = "&category=backgrounds"),
        Source("bing-in", "Bing India", Kind.BING, extra = "en-IN"),
        Source("bing-jp", "Bing Japan", Kind.BING, extra = "ja-JP"),
        Source("bing-de", "Bing Germany", Kind.BING, extra = "de-DE"),
        Source("bing-br", "Bing Brazil", Kind.BING, extra = "pt-BR"),
        Source("bing-gb", "Bing UK", Kind.BING, extra = "en-GB"),
        Source("bing-au", "Bing Australia", Kind.BING, extra = "en-AU"),
        Source("wh-nature", "Wallhaven nature", Kind.WALLHAVEN, extra = "$WH&categories=100&q=nature&sorting=toplist&topRange=1y"),
        Source("wh-minimal", "Wallhaven minimal", Kind.WALLHAVEN, extra = "$WH&categories=111&q=minimal&sorting=toplist&topRange=1y"),
        Source("wh-city", "Wallhaven city", Kind.WALLHAVEN, extra = "$WH&categories=111&q=city&sorting=toplist&topRange=1y"),
        Source("wh-abstract", "Wallhaven abstract", Kind.WALLHAVEN, extra = "$WH&categories=111&q=abstract&sorting=toplist&topRange=1y"),
        Source("wh-space", "Wallhaven space", Kind.WALLHAVEN, extra = "$WH&categories=111&q=space&sorting=toplist&topRange=1y"),
        Source("wh-mount", "Wallhaven mountains", Kind.WALLHAVEN, extra = "$WH&categories=100&q=mountains&sorting=toplist&topRange=1y"),
        Source("pixabay-places", "Pixabay places", Kind.PIXABAY, extra = "&category=places"),
        Source("pixabay-build", "Pixabay buildings", Kind.PIXABAY, extra = "&category=buildings"),
        Source("pixabay-travel", "Pixabay travel", Kind.PIXABAY, extra = "&category=travel"),
        Source("nasa-webb", "James Webb", Kind.NASA, "james webb telescope"),
        Source("nasa-mars", "Mars", Kind.NASA, "mars surface"),
        Source("nasa-aurora", "Aurora", Kind.NASA, "aurora"),
        Source("nasa-moon", "Moon", Kind.NASA, "moon"),
        Source("cma-flower", "Museum flowers", Kind.CLEVELAND, extra = "&q=flowers"),
        Source("cma-impress", "Impressionism", Kind.CLEVELAND, extra = "&q=impressionism"),
        Source("cm-night", "Commons night", Kind.COMMONS, "night"),
        Source("cm-mount", "Commons mountains", Kind.COMMONS, "mountain"),
        Source("cm-ocean", "Commons ocean", Kind.COMMONS, "sea"),
        Source("cm-flower", "Commons flowers", Kind.COMMONS, "flower"),
        Source("cm-arch", "Commons architecture", Kind.COMMONS, "architecture"),
        Source("gh-mttomaz", "mttomaz", Kind.GITHUB, "", extra = "mttomaz/wallpapers"),
        Source("gh-cozy", "Cozy walls", Kind.GITHUB, "", extra = "leanghok120/cozywalls"),
        Source("gh-metafates", "Metafates", Kind.GITHUB, "", extra = "metafates/Wallpapers"),
        Source("gh-n5za", "n5za", Kind.GITHUB, "", extra = "n5za/wallpaper"),
        Source("gh-yukwalls", "Yukazakiri 4K", Kind.GITHUB, "", extra = "yukazakiri/wallpapers"),
        Source("amoled-tag", "AMOLED tag", Kind.WALLHAVEN, extra = "$WH&categories=111&q=amoled&sorting=toplist&topRange=1y"),
        Source("amoled-min", "Black minimal", Kind.WALLHAVEN, extra = "$WH&categories=111&q=minimal&colors=000000&sorting=toplist&topRange=1y"),
        Source("amoled-space", "Black space", Kind.WALLHAVEN, extra = "$WH&categories=111&q=space&colors=000000&sorting=toplist&topRange=1y"),
        Source("amoled-nature", "Black nature", Kind.WALLHAVEN, extra = "$WH&categories=111&q=nature&colors=000000&sorting=toplist&topRange=1y"),
        Source("amoled-abs", "Black abstract", Kind.WALLHAVEN, extra = "$WH&categories=111&q=abstract&colors=000000&sorting=toplist&topRange=1y"),
        Source("amoled-neon", "Black neon", Kind.WALLHAVEN, extra = "$WH&categories=111&q=neon&colors=000000&sorting=toplist&topRange=1y"),
        Source("amoled-anime", "Black anime", Kind.WALLHAVEN, extra = "$WH&categories=010&colors=000000&sorting=toplist&topRange=1y"),
        Source("ms-wall", "#wallpaper", Kind.MASTODON, "wallpaper"),
        Source("ms-phone", "#phonewallpaper", Kind.MASTODON, "phonewallpaper"),
        Source("ms-mobile", "#mobilewallpaper", Kind.MASTODON, "mobilewallpaper"),
        Source("ms-amoled", "#amoled", Kind.MASTODON, "amoled"),
        Source("ms-dark", "#darkwallpaper", Kind.MASTODON, "darkwallpaper"),
        Source("gh-aes", "Aesthetic", Kind.GITHUB, "images/", extra = "D3Ext/aesthetic-wallpapers"),
        Source("gh-sc", "Scopic all", Kind.GITHUB, "", extra = "michaelScopic/Wallpapers"),
        Source("gh-sc-nature", "Scopic nature", Kind.GITHUB, "nature/", extra = "michaelScopic/Wallpapers"),
        Source("gh-sc-space", "Scopic space", Kind.GITHUB, "space/", extra = "michaelScopic/Wallpapers"),
        Source("gh-sc-anime", "Scopic anime", Kind.GITHUB, "anime/", extra = "michaelScopic/Wallpapers"),
        Source("gh-sc-cyber", "Scopic cyberpunk", Kind.GITHUB, "cyberpunk/", extra = "michaelScopic/Wallpapers"),
        Source("gh-sc-mono", "Scopic mono", Kind.GITHUB, "monochrome/", extra = "michaelScopic/Wallpapers"),
        Source("gh-dharmx", "dharmx", Kind.GITHUB, "", extra = "dharmx/walls"),
        Source("gh-joydeep", "Joydeep", Kind.GITHUB, "", extra = "JoydeepMallick/Wallpapers"),
        Source("gh-ml4w", "ML4W", Kind.GITHUB, "", extra = "mylinuxforwork/wallpaper"),
        Source("gh-themed", "Themed", Kind.GITHUB, "", extra = "yukazakiri/themed-wallpapers"),
        Source("gh-mocha", "Catppuccin mocha", Kind.GITHUB, "", extra = "orangci/walls-catppuccin-mocha"),
        Source("gh-wallz", "Wallz", Kind.GITHUB, "", extra = "fr0st-xyz/wallz"),
        Source("gh-vyrx", "Vyrx", Kind.GITHUB, "", extra = "vyrx-dev/Wallpapers"),
        Source("gh-haril", "Haril", Kind.GITHUB, "", extra = "harilvfs/wallpapers"),
        Source("gh-catppuccin", "Catppuccin", Kind.GITHUB, "", extra = "catppuccin/wallpapers"),
        Source("gh-dracula", "Dracula", Kind.GITHUB, "", extra = "dracula/wallpaper"),
        Source("gh-rosepine", "Rose Pine", Kind.GITHUB, "", extra = "rose-pine/wallpapers"),
        Source("gh-nordic", "Nordic", Kind.GITHUB, "", extra = "linuxdotexe/nordic-wallpapers"),
        Source("gh-minimal", "Minimalistic", Kind.GITHUB, "images/", extra = "DenverCoder1/minimalistic-wallpaper-collection"),
        Source("gh-dynamic", "Dynamic", Kind.GITHUB, "Dynamic_Wallpapers/", extra = "saint-13/Linux_Dynamic_Wallpapers"),
        Source("gh-usman", "Usman", Kind.GITHUB, "static/", extra = "usman-369/wallpapers"),
        Source("MobileWallpaper", "Mobile", Kind.REDDIT, "MobileWallpaper"),
        Source("phonewallpapers", "Phone", Kind.REDDIT, "phonewallpapers"),
        Source("iWallpaper", "iWallpaper", Kind.REDDIT, "iWallpaper"),
        Source("Amoledbackgrounds", "AMOLED", Kind.REDDIT, "Amoledbackgrounds"),
        Source("Verticalwallpapers", "Vertical", Kind.REDDIT, "Verticalwallpapers"),
        Source("androidthemes", "Android themes", Kind.REDDIT, "androidthemes"),
        Source("Homescreens", "Homescreens", Kind.REDDIT, "Homescreens"),
        Source("AnimePhoneWallpapers", "Anime", Kind.REDDIT, "AnimePhoneWallpapers"),
        Source("MinimalWallpaper", "Minimal", Kind.REDDIT, "MinimalWallpaper", portrait = false),
        Source("EarthPorn", "Earth", Kind.REDDIT, "EarthPorn", portrait = false),
        Source("SpacePorn", "Space", Kind.REDDIT, "SpacePorn", portrait = false),
    )

    /** GitHub repo sources are grouped under one chip in the UI. */
    /** Chip groups on the home screen, so 80 sources don't become one endless scroll. */
    private val amoledIds = setOf("wh-dark", "ms-amoled", "ms-dark", "Amoledbackgrounds")

    /** AMOLED gets its own group so the black stuff is one tap away. */
    fun groupOf(s: Source): String =
        if (s.id.startsWith("amoled-") || s.id in amoledIds) "AMOLED" else groupOfKind(s.kind)

    fun groupOfKind(k: Kind): String = when (k) {
        Kind.BING, Kind.COMMUNITY -> "Daily"
        Kind.WALLHAVEN, Kind.PICSUM, Kind.PIXABAY, Kind.COMMONS -> "Photos"
        Kind.NASA, Kind.APOD -> "Space"
        Kind.ARTIC, Kind.CLEVELAND -> "Art"
        Kind.GITHUB -> "GitHub"
        Kind.MASTODON -> "Fediverse"
        Kind.REDDIT -> "Reddit"
        Kind.SEARCH -> "Search"
    }

    val github: List<Source> get() = all.filter { it.kind == Kind.GITHUB }

    fun byId(id: String): Source = all.firstOrNull { it.id == id } ?: all[0]
}
