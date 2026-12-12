package io.chalchitra

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.scaleIn
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Small RAM thumbnail cache (RGB_565, 12 MB) on top of the HTTP disk cache. */
object Thumbs {
    private val cache = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val gate = Semaphore(4)

    suspend fun get(url: String, target: Int = 360): Bitmap? {
        val key = "$url@$target"
        cache.get(key)?.let { return it }
        return gate.withPermit {
            cache.get(key) ?: withContext(Dispatchers.IO) {
                try {
                    val b = Net.bytes(url)
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(b, 0, b.size, bounds)
                    var s = 1
                    while (bounds.outWidth / (s * 2) >= target) s *= 2
                    val o = BitmapFactory.Options().apply {
                        inSampleSize = s
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    BitmapFactory.decodeByteArray(b, 0, b.size, o)?.also { cache.put(key, it) }
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
}

@Composable
fun Root() {
    val ctx = LocalContext.current
    val pr = remember { Prefs(ctx) }
    var detail by remember { mutableStateOf<Opened?>(null) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var showReddit by remember { mutableStateOf(pr.showReddit) }
    var pxKey by remember { mutableStateOf(pr.pixabayKey) }
    var favTick by remember { mutableStateOf(0) }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == 0, onClick = { tab = 0 },
                        icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                        label = { Text("Discover") },
                    )
                    NavigationBarItem(
                        selected = tab == 1, onClick = { tab = 1; favTick++ },
                        icon = { Icon(Icons.Filled.Favorite, contentDescription = null) },
                        label = { Text("Saved") },
                    )
                    NavigationBarItem(
                        selected = tab == 2, onClick = { tab = 2 },
                        icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        label = { Text("Settings") },
                    )
                }
            },
        ) { pad ->
            Box(Modifier.padding(bottom = pad.calculateBottomPadding())) {
                // Home stays composed underneath so scroll position and loaded pages survive tab switches.
                Home(showReddit, pxKey.isNotBlank(), onOpen = { detail = it })
                if (tab == 1) Saved(favTick, onOpen = { detail = it })
                if (tab == 2) {
                    Settings(
                        showReddit = showReddit,
                        onShowReddit = { showReddit = it; pr.showReddit = it },
                        pixabayKey = pxKey,
                        onPixabayKey = { pxKey = it; pr.pixabayKey = it; Feed.pixabayKey = it },
                        onBack = { tab = 0 },
                    )
                }
            }
        }
        detail?.let { o ->
            val vis = remember(o) { MutableTransitionState(false).apply { targetState = true } }
            AnimatedVisibility(
                visibleState = vis,
                enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.92f, animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)),
            ) { DetailPager(o, onClose = { detail = null; favTick++ }) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(showReddit: Boolean, hasPixabay: Boolean, onOpen: (Opened) -> Unit) {
    var srcId by rememberSaveable { mutableStateOf(Sources.all[0].id) }
    var sort by rememberSaveable { mutableStateOf(Sort.HOT) }
    val featured by produceState<List<HeroItem>?>(null) { value = Feed.featured() }
    val lastBy = remember { mutableMapOf<String, String>() }
    var input by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val searching = query.isNotBlank()
    val level0 = open == null && !searching
    val src = if (searching) Source("search", "Search", Kind.SEARCH, query.trim()) else Sources.byId(srcId)
    val visible = remember(showReddit, hasPixabay) {
        Sources.all.filter { (showReddit || it.kind != Kind.REDDIT) && (hasPixabay || it.kind != Kind.PIXABAY) }
    }
    LaunchedEffect(showReddit, hasPixabay) {
        val k = Sources.byId(srcId).kind
        if ((!showReddit && k == Kind.REDDIT) || (!hasPixabay && k == Kind.PIXABAY)) srcId = Sources.all[0].id
    }

    val items = remember { mutableStateListOf<Wall>() }
    var after by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var end by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val gen = remember { IntArray(1) }
    val scope = rememberCoroutineScope()

    fun more() {
        if (loading || end) return
        loading = true
        error = null
        val g = gen[0]
        val s = src
        val so = sort
        scope.launch {
            try {
                var cursor = after
                var tries = 0
                while (true) {
                    val p = withContext(Dispatchers.IO) { Feed.load(s, so, cursor) }
                    if (g != gen[0]) return@launch
                    items.addAll(p.items.filter { n -> items.none { it.id == n.id } })
                    cursor = p.after
                    after = cursor
                    if (cursor == null) end = true
                    tries++
                    if (items.isNotEmpty() || cursor == null || tries >= 4) break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (g == gen[0]) error = e.message ?: "The internet has left the chat"
            } finally {
                if (g == gen[0]) loading = false
            }
        }
    }

    LaunchedEffect(srcId, sort, query, open) {
        gen[0]++
        items.clear()
        after = null
        end = false
        error = null
        loading = false
        if (open != null || query.isNotBlank()) more()
    }

    BackHandler(enabled = open != null && !searching) { open = null }

    val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { LargeTopAppBar(title = { Text("Chalchitra") }, scrollBehavior = bar) },
    ) { pad ->
        Column(Modifier.padding(pad)) {
            val focus = androidx.compose.ui.platform.LocalFocusManager.current
            fun go(t: String) {
                input = t
                query = t.trim().removePrefix("#").trim()
                focus.clearFocus()
            }
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text("Search, or try #sunset") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (input.isNotEmpty() || searching) {
                        IconButton(onClick = { input = ""; query = "" }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { go(input) }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
            if (level0 || searching) LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Feed.hashtags, key = { "tag-$it" }) { t ->
                    FilterChip(
                        selected = searching && query.equals(t, ignoreCase = true),
                        onClick = { if (searching && query.equals(t, ignoreCase = true)) { input = ""; query = "" } else go("#$t") },
                        label = { Text("#$t") },
                    )
                }
            }
            val openG = open
            if (!searching && openG != null) {
                Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { open = null }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to categories")
                    }
                    Text(openG, style = MaterialTheme.typography.titleLarge)
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(visible.filter { Sources.groupOf(it) == openG }, key = { it.id }) { s ->
                        FilterChip(
                            selected = s.id == srcId,
                            onClick = { srcId = s.id; lastBy[openG] = s.id },
                            label = { Text(s.label) },
                        )
                    }
                }
            }
            if (src.kind == Kind.REDDIT) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(Sort.entries.toList(), key = { it.name }) { s ->
                        FilterChip(
                            selected = s == sort,
                            onClick = { sort = s },
                            label = { Text(s.label) },
                        )
                    }
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(6),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (level0) item(span = { GridItemSpan(maxLineSpan) }, key = "hero") {
                    Hero(featured) { w ->
                        val l = featured?.map { it.w } ?: listOf(w)
                        onOpen(Opened(l, l.indexOfFirst { it.id == w.id }.coerceAtLeast(0)))
                    }
                }
                if (level0) {
                    val groups = visible.map { Sources.groupOf(it) }.distinct()
                    items(groups, key = { "cat-$it" }, span = { GridItemSpan(3) }) { g ->
                        CategoryCard(g, visible.first { Sources.groupOf(it) == g }) {
                            srcId = lastBy[g] ?: visible.first { Sources.groupOf(it) == g }.id
                            open = g
                        }
                    }
                }
                itemsIndexed(items, key = { _, w -> w.id }, span = { _, _ -> GridItemSpan(2) }) { i, w ->
                    if (i >= items.size - 6) LaunchedEffect(items.size) { more() }
                    val press = remember { MutableInteractionSource() }
                    val pressed by press.collectIsPressedAsState()
                    val scale by animateFloatAsState(
                        if (pressed) 0.93f else 1f,
                        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                        label = "press",
                    )
                    Box(
                        Modifier
                            .graphicsLayer { scaleX = scale; scaleY = scale }
                            .aspectRatio(9f / 16f)
                            .clip(Arch.tile)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(interactionSource = press, indication = LocalIndication.current) { onOpen(Opened(items.toList(), i)) },
                    ) {
                        val bm by produceState<Bitmap?>(null, w.thumb) { value = Thumbs.get(w.thumb) }
                        val fade by animateFloatAsState(if (bm != null) 1f else 0f, tween(260), label = "fade")
                        bm?.let {
                            Image(
                                bitmap = it.asImageBitmap(),
                                contentDescription = w.title,
                                modifier = Modifier.fillMaxSize().graphicsLayer { alpha = fade },
                                contentScale = ContentScale.Crop,
                            )
                        }
                    }
                }
                if (!level0 && !loading && error == null && items.isEmpty() && (searching || end)) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            if (searching) "Nothing for \"${query}\". Try a shorter word, or a hashtag."
                            else if (src.kind == Kind.COMMUNITY) "No community wallpapers yet. Be the first (Settings, Share a wallpaper)."
                            else "Nothing here. Try another chip.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                if (loading) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }
                }
                error?.let { msg ->
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(msg, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { more() }) { Text("Try again, optimism is free") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(items: List<HeroItem>?, onOpen: (Wall) -> Unit) {
    if (items != null && items.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            "Featured",
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            "A mixed bag, picked by an algorithm with opinions",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
        if (items == null) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .clip(Arch.hero)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else {
            val pager = rememberPagerState { items.size }
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(end = 56.dp),
                pageSpacing = 12.dp,
                modifier = Modifier.fillMaxWidth(),
            ) { i -> HeroCard(items[i], onOpen) }
        }
    }
}

/** The chalchitra: an arched frame. Radius is a percentage so it stays a true arch at any width. */
object Arch {
    val tile = RoundedCornerShape(CornerSize(50), CornerSize(50), CornerSize(16.dp), CornerSize(16.dp))
    val hero = RoundedCornerShape(CornerSize(50), CornerSize(50), CornerSize(28.dp), CornerSize(28.dp))
}

@Composable
private fun HeroCard(item: HeroItem, onOpen: (Wall) -> Unit) {
    val w = item.w
    val big = item.img
    val bm by produceState<Bitmap?>(null, big) { value = Thumbs.get(big, 720) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(420.dp)
            .clip(Arch.hero)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f), Arch.hero)
            .clickable { onOpen(w) },
    ) {
        bm?.let {
            Image(
                bitmap = remember(it) { it.asImageBitmap() },
                contentDescription = w.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Text(item.tag, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
            Text(
                if (w.title.startsWith("Wallhaven ")) "Wallhaven pick" else w.title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A list of wallpapers plus the one that was tapped, so the preview can swipe sideways. */
class Opened(val list: List<Wall>, val index: Int)

private fun creditFor(w: Wall): Pair<String, String>? = when {
    w.id.startsWith("wh") -> "Wallhaven" to "https://wallhaven.cc/w/${w.id.removePrefix("wh")}"
    w.id.startsWith("px") -> "Pixabay" to "https://pixabay.com/images/id-${w.id.removePrefix("px")}/"
    w.id.startsWith("ns") -> "NASA" to "https://images.nasa.gov/details/${w.id.removePrefix("ns")}"
    w.id.startsWith("ar") -> "Art Institute of Chicago" to "https://www.artic.edu/artworks/${w.id.removePrefix("ar")}"
    w.id.startsWith("ms") && w.id.contains("|") -> "@${w.id.substringAfter('|')}" to "https://mastodon.social/@${w.id.substringAfter('|')}"
    w.id.startsWith("cm") -> "Wikimedia Commons" to "https://commons.wikimedia.org/?curid=${w.id.removePrefix("cm")}"
    else -> null
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailPager(o: Opened, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pr = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val pager = rememberPagerState(initialPage = o.index.coerceIn(0, o.list.size - 1)) { o.list.size }
    val w = o.list[pager.currentPage]
    var raw by remember { mutableStateOf<Bitmap?>(null) }
    var rawId by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var favs by remember { mutableStateOf(pr.favs().map { it.id }.toSet()) }
    var preview by remember { mutableStateOf(0) }
    var sheet by remember { mutableStateOf(false) }
    val lock = preview == 1
    var strength by remember { mutableStateOf(pr.dimStrength.toFloat()) }
    val clock = remember {
        val d = java.util.Date()
        java.text.SimpleDateFormat("h:mm", java.util.Locale.getDefault()).format(d) to
            java.text.SimpleDateFormat("EEEE, d MMMM", java.util.Locale.getDefault()).format(d)
    }

    BackHandler(onBack = onClose)

    // Only the page you are looking at gets the full-resolution render; the rest stay thumbnails.
    LaunchedEffect(pager.currentPage) {
        raw = null
        rawId = null
        failed = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        delay(250)
        try {
            val b = withContext(Dispatchers.IO) { Engine.render(ctx, w.full) }
            raw = b
            rawId = w.id
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = e.message ?: "Image didn't load. It's shy."
        }
    }

    fun set(target: Int) {
        val b = raw ?: return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                try {
                    Engine.apply(ctx, b, target, pr.dimOn, strength.toInt())
                    pr.markSeen(w.id)
                    Engine.clearCache(ctx)
                    true
                } catch (_: Exception) {
                    false
                }
            }
            busy = false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            Toast.makeText(ctx, if (ok) "Done. Your phone looks marginally less sad." else "Android refused. Shocking, I know.", Toast.LENGTH_SHORT).show()
            if (ok) onClose()
        }
    }

    val density = LocalDensity.current.density
    val dimHeight = (Engine.dimLengthPx(ctx) / density).dp
    val credit = creditFor(w)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (sheet) ModalBottomSheet(onDismissRequest = { sheet = false }) {
            Column(
                Modifier.padding(horizontal = 24.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text("Set as", style = MaterialTheme.typography.titleLarge)
                listOf(0 to "Home screen", 1 to "Lock screen", 2 to "Home and lock screen").forEach { (t, l) ->
                    TextButton(onClick = { sheet = false; set(t) }, modifier = Modifier.fillMaxWidth()) {
                        Text(l, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                if (pr.dimOn) {
                    Text("Status bar dim", style = MaterialTheme.typography.labelLarge)
                    Slider(
                        value = strength,
                        onValueChange = { strength = it },
                        onValueChangeFinished = { pr.dimStrength = strength.toInt() },
                        valueRange = 10f..90f,
                    )
                }
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 0) { i ->
            val pw = o.list[i]
            val thumb by produceState<Bitmap?>(null, pw.thumb) { value = Thumbs.get(pw.thumb) }
            val shown = if (rawId == pw.id) raw else thumb
            Box(Modifier.fillMaxSize()) {
                shown?.let {
                    Image(
                        bitmap = remember(it) { it.asImageBitmap() },
                        contentDescription = pw.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
        }
        if (pr.dimOn) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(dimHeight)
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = strength / 100f), Color.Transparent))),
            )
        }
        if (lock) {
            Column(
                Modifier.fillMaxWidth().statusBarsPadding().padding(top = 96.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(clock.first, color = Color.White, fontSize = 76.sp, fontWeight = FontWeight.Light)
                Text(clock.second, color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (preview == 2) {
            Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp, vertical = 64.dp)) {
                Box(Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.25f)))
                Spacer(Modifier.height(28.dp))
                repeat(4) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        repeat(4) { Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.28f))) }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(4.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        val isFav = w.id in favs
        IconButton(
            onClick = {
                pr.toggleFav(w)
                favs = pr.favs().map { it.id }.toSet()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            },
            modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(4.dp),
        ) {
            Icon(
                if (isFav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (isFav) "Remove from saved" else "Save",
                tint = if (isFav) Color(0xFFFFB4A8) else Color.White,
            )
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))))
                .navigationBarsPadding()
                .padding(16.dp),
        ) {
            Text(w.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (credit != null) {
                TextButton(
                    onClick = {
                        try {
                            ctx.startActivity(
                                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(credit.second))
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: Exception) {
                        }
                    },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("via ${credit.first}", color = Color.White.copy(alpha = 0.85f)) }
            }
            val swatches = remember(rawId) { raw?.takeIf { rawId == w.id }?.let { palette(it) } ?: emptyList() }
            if (swatches.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    swatches.forEach {
                        Box(Modifier.size(24.dp).clip(CircleShape).background(Color(it)).border(1.dp, Color.White.copy(alpha = 0.4f), CircleShape))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            when {
                failed != null -> Text(failed!!, color = Color.White)
                busy || rawId != w.id -> Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("Plain", "Lock", "Home").forEachIndexed { i, l ->
                            FilterChip(selected = preview == i, onClick = { preview = i }, label = { Text(l) })
                        }
                    }
                    Button(onClick = { sheet = true }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                        Text("Set wallpaper")
                    }
                }
            }
        }
    }
}

private val intervals = listOf(
    15 to "15 min", 60 to "1 h", 180 to "3 h", 360 to "6 h", 720 to "12 h", 1440 to "24 h",
)
private val targets = listOf(0 to "Home", 1 to "Lock", 2 to "Both")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun Settings(
    showReddit: Boolean,
    onShowReddit: (Boolean) -> Unit,
    pixabayKey: String,
    onPixabayKey: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val pr = remember { Prefs(ctx) }
    val scope = rememberCoroutineScope()
    var auto by remember { mutableStateOf(pr.autoOn) }
    var interval by remember { mutableStateOf(pr.interval) }
    var target by remember { mutableStateOf(pr.autoTarget) }
    var srcs by remember { mutableStateOf(pr.sources) }
    var random by remember { mutableStateOf(pr.autoRandom) }
    var dim by remember { mutableStateOf(pr.dimOn) }
    var themeMode by remember { mutableStateOf(pr.theme) }
    var strength by remember { mutableStateOf(pr.dimStrength.toFloat()) }
    var busy by remember { mutableStateOf(false) }
    var autoUp by remember { mutableStateOf(pr.autoUpdate) }
    var wifiOnly by remember { mutableStateOf(pr.updateWifiOnly) }
    var shz by remember { mutableStateOf(pr.useShizuku) }
    var updStatus by remember { mutableStateOf("Installed ${Upd.installed(ctx)}") }
    var updBusy by remember { mutableStateOf(false) }

    BackHandler(onBack = onBack)

    Surface(Modifier.fillMaxSize()) {
        val bar = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
        Scaffold(
            modifier = Modifier.nestedScroll(bar.nestedScrollConnection),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = { LargeTopAppBar(title = { Text("Settings") }, scrollBehavior = bar) },
        ) { pad ->
            Column(
                Modifier
                    .padding(pad)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                SwitchRow("Auto change", "Because tapping twice a day is exhausting. Runs only with network and battery not low", auto) {
                    if (it) {
                        if (AutoJob.schedule(ctx, interval)) {
                            auto = true
                            pr.autoOn = true
                        } else {
                            auto = false
                            pr.autoOn = false
                            Toast.makeText(ctx, "Android refused to schedule the job.", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        auto = false
                        pr.autoOn = false
                        AutoJob.cancel(ctx)
                    }
                }

                Text("Change every (commitment issues welcome)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    intervals.forEach { (m, label) ->
                        FilterChip(
                            selected = interval == m,
                            onClick = {
                                interval = m
                                pr.interval = m
                                if (auto) AutoJob.schedule(ctx, m)
                            },
                            label = { Text(label) },
                        )
                    }
                }

                Text("Apply to (pick wisely, or don't)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    targets.forEach { (t, label) ->
                        FilterChip(
                            selected = target == t,
                            onClick = {
                                target = t
                                pr.autoTarget = t
                            },
                            label = { Text(label) },
                        )
                    }
                }

                SwitchRow("Random mode", "Ignores the list below and picks from every source, a different kind each time", random) {
                    random = it
                    pr.autoRandom = it
                }
                Text(
                    if (random) "Where the pretty things come from (ignored while random mode is on)" else "Where the pretty things come from",
                    style = MaterialTheme.typography.titleSmall,
                )
                val eligible = Sources.all.filter {
                    (showReddit || it.kind != Kind.REDDIT) && (pixabayKey.isNotBlank() || it.kind != Kind.PIXABAY)
                }
                eligible.groupBy { Sources.groupOf(it) }.forEach { (group, list) ->
                    val ids = list.map { it.id }.toSet()
                    Text(group, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = ids.all { it in srcs },
                            onClick = {
                                val n = if (ids.all { it in srcs }) srcs - ids else srcs + ids
                                if (n.isNotEmpty()) {
                                    srcs = n
                                    pr.sources = n
                                }
                            },
                            label = { Text("All") },
                        )
                        list.forEach { s ->
                            FilterChip(
                                selected = s.id in srcs,
                                onClick = {
                                    val n = if (s.id in srcs) srcs - s.id else srcs + s.id
                                    if (n.isNotEmpty()) {
                                        srcs = n
                                        pr.sources = n
                                    }
                                },
                                label = { Text(s.label) },
                            )
                        }
                    }
                }

                SwitchRow(
                    "Show Reddit sources",
                    "Often blocked on phones. Enable at your own optimism",
                    showReddit,
                ) { onShowReddit(it) }

                OutlinedTextField(
                    value = pixabayKey,
                    onValueChange = onPixabayKey,
                    label = { Text("Pixabay API key (optional, free)") },
                    supportingText = { Text("Get one at pixabay.com/api/docs. Stays on this phone and unlocks the Pixabay chips.") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                SwitchRow("Dim status bar", "So your clock stays readable over that sunset you picked", dim) {
                    dim = it
                    pr.dimOn = it
                }
                if (dim) {
                    Slider(
                        value = strength,
                        onValueChange = { strength = it },
                        onValueChangeFinished = { pr.dimStrength = strength.toInt() },
                        valueRange = 10f..90f,
                    )
                }

                Text("Appearance", style = MaterialTheme.typography.titleLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Material You", 0 to "Puja", 2 to "AMOLED black").forEach { (m, label) ->
                        FilterChip(
                            selected = themeMode == m,
                            enabled = m != 1 || android.os.Build.VERSION.SDK_INT >= 31,
                            onClick = {
                                themeMode = m
                                pr.theme = m
                                ThemeState.mode = m
                            },
                            label = { Text(label) },
                        )
                    }
                }
                Text(
                    "Puja follows your system light or dark. Material You borrows your wallpaper's colours. AMOLED is black, always.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Text("Community", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Made a wallpaper you'd defend in public? Submit it. After a human approves it, " +
                        "it appears in everyone's Community tab. Needs a free GitHub account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FilledTonalButton(
                    onClick = {
                        try {
                            ctx.startActivity(
                                android.content.Intent(
                                    android.content.Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/stonecaper1-lab/chalchitra-community/issues/new?template=submit.yml"),
                                ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        } catch (_: Exception) {
                            Toast.makeText(ctx, "No browser found. Impressive.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Share a wallpaper") }

                Text("Updates", style = MaterialTheme.typography.titleLarge)
                SwitchRow("Auto update", "Checks GitHub daily, downloads the new APK, verifies it, installs it", autoUp) {
                    autoUp = it
                    pr.autoUpdate = it
                    Upd.ensureJob(ctx)
                }
                SwitchRow("Wi-Fi only", "Your mobile data has suffered enough", wifiOnly) {
                    wifiOnly = it
                    pr.updateWifiOnly = it
                    Upd.ensureJob(ctx)
                }
                SwitchRow("Silent install with Shizuku", "No prompts at all. Needs Shizuku running and permitted", shz) {
                    if (it) {
                        if (!Upd.shizukuRunning()) {
                            Toast.makeText(ctx, "Shizuku isn't running. Start it first.", Toast.LENGTH_SHORT).show()
                        } else {
                            Upd.shizukuAsk()
                            shz = true
                            pr.useShizuku = true
                        }
                    } else {
                        shz = false
                        pr.useShizuku = false
                    }
                }
                Text(updStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FilledTonalButton(
                    enabled = !updBusy,
                    onClick = {
                        if (!Upd.canInstall(ctx)) {
                            Upd.openInstallSettings(ctx)
                            return@FilledTonalButton
                        }
                        updBusy = true
                        updStatus = "Asking GitHub..."
                        scope.launch {
                            updStatus = withContext(Dispatchers.IO) {
                                try {
                                    Upd.run(ctx)
                                } catch (e: Exception) {
                                    e.message ?: "Update check failed."
                                }
                            }
                            updBusy = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (Upd.canInstall(ctx)) "Check for updates" else "Allow installs from Chalchitra") }

                Button(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        scope.launch {
                            val ok = withContext(Dispatchers.IO) {
                                try {
                                    Auto.runOnce(ctx)
                                } catch (_: Exception) {
                                    false
                                }
                            }
                            busy = false
                            Toast.makeText(
                                ctx,
                                if (ok) "Fresh wallpaper. Try to act surprised." else "Nothing found. The internet is being dramatic.",
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (busy) "Judging pixels..." else "Change it now, I guess") }

                Text(
                    "Images come from public Reddit and Bing feeds. Animated subreddits are skipped " +
                        "because this app is tiny, not magic. NSFW posts are always skipped. You're welcome.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Saved(tick: Int, onOpen: (Opened) -> Unit) {
    val ctx = LocalContext.current
    val list = remember(tick) { Prefs(ctx).favs() }
    Surface(Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = { TopAppBar(title = { Text("Saved", style = MaterialTheme.typography.headlineMedium) }) },
        ) { pad ->
            if (list.isEmpty()) {
                Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        "Nothing saved. Tap the heart on a wallpaper you'd defend in public.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.padding(pad).fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list.size, key = { list[it].id }) { i ->
                        val w = list[i]
                        Box(
                            Modifier
                                .aspectRatio(9f / 16f)
                                .clip(Arch.tile)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { onOpen(Opened(list, i)) },
                        ) {
                            val bm by produceState<Bitmap?>(null, w.thumb) { value = Thumbs.get(w.thumb) }
                            bm?.let {
                                Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = w.title,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private val coverCache = HashMap<String, List<Bitmap>>()

/** A big rounded category card with a live 2x2 collage, Pixel Wallpapers style. */
@Composable
private fun CategoryCard(group: String, cover: Source, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.95f else 1f,
        spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
        label = "cat",
    )
    val pics by produceState(coverCache[group] ?: emptyList<Bitmap>(), group) {
        if (value.isEmpty()) {
            value = try {
                val p = withContext(Dispatchers.IO) { Feed.load(cover, Sort.HOT, null) }
                p.items.take(4).mapNotNull { Thumbs.get(it.thumb) }.also { if (it.isNotEmpty()) coverCache[group] = it }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
    val fade by animateFloatAsState(if (pics.isNotEmpty()) 1f else 0f, tween(300), label = "cover")
    Box(
        Modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .aspectRatio(1f)
            .clip(RoundedCornerShape(28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = press, indication = LocalIndication.current, onClick = onClick),
    ) {
        Column(Modifier.fillMaxSize().graphicsLayer { alpha = fade }) {
            for (r in 0..1) {
                Row(Modifier.weight(1f)) {
                    for (c in 0..1) {
                        val b = pics.getOrNull(r * 2 + c)
                        Box(Modifier.weight(1f).fillMaxSize()) {
                            if (b != null) {
                                Image(
                                    bitmap = b.asImageBitmap(),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)), startY = 120f),
            ),
        )
        Text(
            group,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
        )
    }
}

/** Five dominant colours of a wallpaper, by counting 4-bit-per-channel buckets on a 24px copy. */
private fun palette(b: Bitmap): List<Int> {
    val s = Bitmap.createScaledBitmap(b, 24, 24, true)
    val px = IntArray(24 * 24)
    s.getPixels(px, 0, 24, 0, 0, 24, 24)
    val counts = HashMap<Int, Int>()
    for (p in px) {
        val k = (((p shr 20) and 0xF) shl 8) or (((p shr 12) and 0xF) shl 4) or ((p shr 4) and 0xF)
        counts[k] = (counts[k] ?: 0) + 1
    }
    val out = ArrayList<Int>()
    for (e in counts.entries.sortedByDescending { it.value }) {
        val r = ((e.key shr 8) and 0xF) * 17
        val g = ((e.key shr 4) and 0xF) * 17
        val bl = (e.key and 0xF) * 17
        val far = out.none { o ->
            kotlin.math.abs(((o shr 16) and 0xFF) - r) + kotlin.math.abs(((o shr 8) and 0xFF) - g) + kotlin.math.abs((o and 0xFF) - bl) < 90
        }
        if (far) out.add((0xFF shl 24) or (r shl 16) or (g shl 8) or bl)
        if (out.size == 5) break
    }
    return out
}
