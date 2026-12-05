package app.wikitoons.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wikitoons.WikiToonsApplication
import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.Series
import app.wikitoons.core.model.SeriesKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class KindFilter(val label: String, val kind: SeriesKind?) {
    ALL("All", null),
    MANHWA("Manhwa", SeriesKind.MANHWA),
    MANHUA("Manhua", SeriesKind.MANHUA),
}

@Composable
fun FeedScreen(app: WikiToonsApplication, onOpen: (Series) -> Unit) {
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    var query by remember { mutableStateOf("") }
    var feed by remember { mutableStateOf<List<Series>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    var searching by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(KindFilter.ALL) }
    var message by remember { mutableStateOf<String?>(null) }
    var availabilityPending by remember { mutableStateOf<Set<String>>(emptySet()) }
    val preferences = remember { app.getSharedPreferences("reader", 0) }
    var adultMode by remember { mutableStateOf(preferences.getBoolean("adult_mode", false)) }

    fun load(search: Boolean) {
        if (search && query.isBlank()) return
        focusManager.clearFocus()
        busy = true
        message = null
        availabilityPending = emptySet()
        if (search) {
            searching = true
            feed = emptyList()
            availabilityPending = emptySet()
        }
        scope.launch {
            try {
                val results = (if (search) app.catalog.search(query.trim(), includeAdult = adultMode, adultOnly = adultMode)
                else app.catalog.popular(includeAdult = adultMode)).filterNot { app.availability.isHidden(it.id) }
                if (search) availabilityPending = results.mapTo(HashSet()) { it.id }
                feed = results
                searching = search
                filter = KindFilter.ALL
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.message ?: "Could not load the catalog"
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(adultMode) {
        preferences.edit().putBoolean("adult_mode", adultMode).apply()
        query = ""
        searching = false
        availabilityPending = emptySet()
        filter = KindFilter.ALL
        busy = true
        try {
            feed = app.catalog.popular(includeAdult = adultMode).filterNot { app.availability.isHidden(it.id) }
        } catch (error: Exception) {
            message = error.message ?: "Could not load the catalog"
        } finally {
            busy = false
        }
    }

    LaunchedEffect(query) {
        if (query.trim().length >= 2) {
            searching = true
            feed = emptyList()
            availabilityPending = emptySet()
            busy = true
        }
        delay(400)
        when {
            query.trim().length >= 2 -> {
                busy = true
                try {
                    val results = app.catalog.search(query.trim(), includeAdult = adultMode, adultOnly = adultMode)
                        .filterNot { app.availability.isHidden(it.id) }
                    availabilityPending = results.mapTo(HashSet()) { it.id }
                    feed = results
                    searching = true
                    filter = KindFilter.ALL
                    message = null
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    message = error.message ?: "Search failed"
                } finally {
                    busy = false
                }
            }
            query.trim().length == 1 -> {
                feed = emptyList()
                availabilityPending = emptySet()
                searching = true
                busy = false
            }
            query.isBlank() && searching -> {
                availabilityPending = emptySet()
                feed = app.catalog.popular(includeAdult = adultMode).filterNot { app.availability.isHidden(it.id) }
                searching = false
                filter = KindFilter.ALL
            }
        }
    }

    LaunchedEffect(feed.map { it.id }) {
        val batch = feed.take(8)
        val enriched = batch.map { item -> async { app.catalog.enrich(item) } }.awaitAll()
        val updated = withContext(Dispatchers.Default) {
            app.catalog.deduplicate(feed.map { current ->
                enriched.firstOrNull { it.id == current.id } ?: current
            })
        }
        feed = updated.map { candidate ->
            val locked = feed.firstOrNull { it.id == candidate.id && it.coverLocked }
            if (locked == null) candidate else candidate.copy(coverUrl = locked.coverUrl, coverLocked = true)
        }
    }

    LaunchedEffect(feed.map { it.id }) {
        feed.take(if (searching) 8 else 4).chunked(4).forEachIndexed { batchIndex, batch ->
            if (batch.isEmpty()) return@forEachIndexed
            val fullEdition = searching || batchIndex == 0
            if (!fullEdition) return@forEachIndexed
            val prefetched = batch.map { item ->
                async {
                    try {
                        val edition = app.editions.load(item)
                        val hide = edition.selection == null && edition.mappingsFound == 0 && edition.providerErrors.isEmpty()
                        item to hide
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        item to false
                    }
                }
            }.awaitAll()
            prefetched.filter { it.second }.forEach { app.availability.hide(it.first.id) }
            feed = feed.mapNotNull { current ->
                if (prefetched.any { it.first.id == current.id && it.second }) return@mapNotNull null
                prefetched.firstOrNull { it.first.id == current.id }?.first ?: current
            }
            availabilityPending = availabilityPending - batch.mapTo(HashSet()) { it.id }
        }
        availabilityPending = emptySet()
    }

    val visible = feed.filter { filter.kind == null || it.kind == filter.kind }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(Canvas).padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(modifier = Modifier.padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("WikiToons", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink)
                    Text(if (adultMode) "The 18+ catalog" else "Find something worth reading.", color = MutedInk, fontSize = 14.sp)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (adultMode) Ink else Color.White,
                    border = if (adultMode) null else androidx.compose.foundation.BorderStroke(1.dp, Rose),
                    modifier = Modifier.clickable { adultMode = !adultMode },
                ) {
                    Text(
                        "18+",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        color = if (adultMode) Color.White else Rose,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(if (adultMode) "Search adult titles" else "Title, genre or keyword", color = MutedInk) },
                leadingIcon = { Text("⌕", fontSize = 25.sp, color = MutedInk) },
                trailingIcon = {
                    when {
                        busy -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        query.isNotEmpty() -> Text(
                            "×",
                            fontSize = 24.sp,
                            color = MutedInk,
                            modifier = Modifier.clickable { query = "" },
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White,
                    focusedBorderColor = Rose,
                    unfocusedBorderColor = Line,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { load(true) }),
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KindFilter.entries.forEach { option ->
                    FilterPill(option.label, filter == option) { filter = option }
                }
            }
        }
        message?.let {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = SoftRose)) {
                    Text(it, modifier = Modifier.padding(14.dp), color = Ink)
                }
            }
        }
        if (busy && feed.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(70.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        if (!searching && visible.isNotEmpty()) {
            item {
                SectionTitle("Spotlight")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(visible.take(6), key = { it.id }) { series ->
                        HomeSeriesCard(series, Modifier.width(154.dp)) { onOpen(series) }
                    }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(if (searching) "Search results" else "Popular now")
                Spacer(modifier = Modifier.weight(1f))
                if (visible.isNotEmpty()) Text("${visible.size}", color = MutedInk, fontSize = 13.sp)
            }
        }
        if (searching) {
            items(visible, key = { it.id }) { series ->
                SearchResultCard(series, checking = series.id in availabilityPending) { onOpen(series) }
            }
        } else {
            items(visible.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { series ->
                        HomeSeriesCard(series, Modifier.weight(1f)) { onOpen(series) }
                    }
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
        if (availabilityPending.isNotEmpty()) {
            item {
                Row(modifier = Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Checking chapter availability…", modifier = Modifier.padding(start = 10.dp), color = MutedInk, fontSize = 13.sp)
                }
            }
        }
        if (!busy && visible.isEmpty() && availabilityPending.isEmpty()) {
            item {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No titles found", fontWeight = FontWeight.SemiBold, color = Ink)
                    Text("Try another title or filter.", color = MutedInk, modifier = Modifier.padding(top = 5.dp))
                }
            }
        }
        item { Spacer(modifier = Modifier.height(18.dp)) }
    }
}

@Composable
private fun FilterPill(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (selected) Ink else Color.White,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, Line),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
            color = if (selected) Color.White else MutedInk,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, fontSize = 21.sp, fontWeight = FontWeight.Bold, color = Ink, modifier = Modifier.padding(bottom = 2.dp))
}

@Composable
private fun HomeSeriesCard(series: Series, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box {
            Cover(series, Modifier.fillMaxWidth().aspectRatio(0.72f).clip(RoundedCornerShape(18.dp)))
            if (series.contentRating != ContentRating.ADULT) series.rank?.let {
                Surface(
                    modifier = Modifier.padding(8.dp),
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.72f),
                ) {
                    Text("#$it", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                }
            }
        }
        Text(
            series.title,
            modifier = Modifier.padding(top = 8.dp),
            color = Ink,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            buildString {
                series.score?.let { append("★ ${"%.1f".format(it.tenPoint)}  ") }
                append(series.genres.take(2).joinToString(" · ").ifEmpty { series.kind.name })
            },
            color = MutedInk,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SearchResultCard(series: Series, checking: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Row(modifier = Modifier.padding(10.dp)) {
            Cover(series, Modifier.width(88.dp).height(126.dp).clip(RoundedCornerShape(14.dp)))
            Column(modifier = Modifier.padding(start = 13.dp).weight(1f)) {
                Text(series.title, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    buildString {
                        series.score?.let { append("★ ${"%.1f".format(it.tenPoint)}   ") }
                        append(series.kind.name)
                        series.year?.let { append(" · $it") }
                    },
                    modifier = Modifier.padding(top = 7.dp),
                    color = Rose,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    series.genres.take(3).joinToString(" · "),
                    modifier = Modifier.padding(top = 7.dp),
                    color = MutedInk,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (checking) {
                    Text("Checking availability…", modifier = Modifier.padding(top = 7.dp), color = Rose, fontSize = 11.sp)
                } else {
                    if (series.contentRating != ContentRating.ADULT) series.rank?.let {
                        Text("#$it in popularity", modifier = Modifier.padding(top = 7.dp), color = MutedInk, fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun Cover(series: Series, modifier: Modifier) {
    ProviderCover(series, modifier)
}
