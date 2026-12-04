package app.wikitoons

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wikitoons.core.chapter.ChapterCoordinator
import app.wikitoons.core.model.ChapterSelection
import app.wikitoons.core.model.MetadataSource
import app.wikitoons.core.model.ProviderChapters
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderPortfolio
import coil3.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF4B8C9),
    secondary = Color(0xFFBEEAF2),
    background = Color(0xFF0B0B0D),
    surface = Color(0xFF141418),
    surfaceVariant = Color(0xFF202027),
    onBackground = Color(0xFFF7F5F7),
    onSurface = Color(0xFFF7F5F7),
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WikiToonsApplication
        setContent {
            MaterialTheme(colorScheme = DarkColors) {
                var selected by remember { mutableStateOf<Series?>(null) }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val current = selected
                    if (current == null) {
                        FeedScreen(app) { selected = it }
                    } else {
                        DetailScreen(app, current) { selected = null }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeedScreen(app: WikiToonsApplication, onOpen: (Series) -> Unit) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var feed by remember { mutableStateOf<List<Series>>(emptyList()) }
    var busy by remember { mutableStateOf(true) }
    var searching by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun load(search: Boolean) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                feed = if (search) app.catalog.search(query.trim(), includeAdult = true)
                else app.catalog.popular(includeAdult = false)
                searching = search
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.message ?: "Could not load the catalog"
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(Unit) {
        try {
            feed = app.catalog.popular(includeAdult = false)
        } catch (error: Exception) {
            message = error.message ?: "Could not load the catalog"
        } finally {
            busy = false
        }
    }

    LaunchedEffect(feed.map { it.id }) {
        feed.take(12).forEach { item ->
            launch {
                val enriched = app.catalog.enrich(item)
                feed = feed.map { if (it.id == enriched.id) enriched else it }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Column(modifier = Modifier.padding(top = 22.dp)) {
                Text("WikiToons", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (searching) "Search the catalog" else "Find your next obsession",
                    color = Color(0xFFB8B3BA),
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Search manhwa and manhua") },
                    singleLine = true,
                )
                Button(enabled = !busy, onClick = { load(query.isNotBlank()) }) {
                    Text(if (query.isBlank()) "Home" else "Search")
                }
            }
        }
        message?.let {
            item { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        if (busy && feed.isEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth().padding(60.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
        }
        if (!searching && feed.isNotEmpty()) {
            item {
                Text("Featured", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(feed.take(6), key = { it.id }) { series ->
                        SeriesCard(series, modifier = Modifier.width(150.dp)) { onOpen(series) }
                    }
                }
            }
        }
        item {
            Text(
                if (searching) "Search results" else "Popular now",
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        items(feed.chunked(2)) { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { series ->
                    SeriesCard(series, modifier = Modifier.weight(1f)) { onOpen(series) }
                }
                if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
            }
        }
        if (!busy && feed.isEmpty()) {
            item { Text("No titles found. Try another search.", color = Color(0xFFB8B3BA)) }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun SeriesCard(series: Series, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier = modifier.clickable(onClick = onClick)) {
        AsyncImage(
            model = series.coverUrl,
            contentDescription = series.title,
            modifier = Modifier.fillMaxWidth().aspectRatio(0.72f).background(Color(0xFF24242B)),
            contentScale = ContentScale.Crop,
        )
        Text(
            series.title,
            modifier = Modifier.padding(top = 7.dp),
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            buildString {
                series.score?.let { append("★ ${"%.1f".format(it.value)}  ") }
                append(series.genres.take(2).joinToString(" · ").ifEmpty { series.kind.name })
            },
            color = Color(0xFFB8B3BA),
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun DetailScreen(app: WikiToonsApplication, original: Series, onBack: () -> Unit) {
    var series by remember(original.id) { mutableStateOf(original) }
    var selection by remember(original.id) { mutableStateOf<ChapterSelection?>(null) }
    var loading by remember(original.id) { mutableStateOf(true) }
    var attempt by remember(original.id) { mutableStateOf(0) }
    var error by remember(original.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(original.id, attempt) {
        loading = true
        error = null
        selection = null
        try {
            series = app.catalog.enrich(series)
            val resolution = app.resolver.resolve(series)
            resolution.providerErrors.forEach { (provider, reason) ->
                Log.w("WikiToons", "$provider: $reason")
            }
            val chapterLists = resolution.mappings.mapNotNull { mapping ->
                val gateway = app.gateways.firstOrNull { it.providerId == mapping.providerId }
                    ?: return@mapNotNull null
                try {
                    ProviderChapters(mapping.providerId, gateway.chapters(mapping), checkedAt = Instant.now())
                } catch (error: CancellationException) {
                    throw error
                } catch (chapterError: Exception) {
                    Log.w("WikiToons", "${mapping.providerId} chapters: ${chapterError.message}")
                    null
                }
            }
            val preferred = resolution.mappings.maxByOrNull {
                ProviderPortfolio.get(it.providerId)?.priority ?: 0
            }?.providerId
            selection = ChapterCoordinator().select(preferred, chapterLists)
            if (selection == null) error = "No chapters are available yet"
        } catch (error: CancellationException) {
            throw error
        } catch (failure: Exception) {
            error = failure.message ?: "Could not load this title"
        } finally {
            loading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        Text("← Back", color = MaterialTheme.colorScheme.primary, modifier = Modifier.clickable(onClick = onBack))
        AsyncImage(
            model = series.coverUrl,
            contentDescription = series.title,
            modifier = Modifier.padding(top = 14.dp).fillMaxWidth().height(390.dp).background(Color(0xFF24242B)),
            contentScale = ContentScale.Crop,
        )
        Text(series.title, modifier = Modifier.padding(top = 16.dp), fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(
            buildString {
                series.score?.let {
                    val source = if (it.source == MetadataSource.ANILIST) "AniList" else "MangaDex"
                    append("★ ${"%.1f".format(it.value)}/${it.maximum} · $source   ")
                }
                append(series.kind.name)
                series.year?.let { append(" · $it") }
            },
            color = Color(0xFFB8B3BA),
            modifier = Modifier.padding(top = 5.dp),
        )
        if (series.genres.isNotEmpty()) {
            Text(
                series.genres.joinToString(" · "),
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        series.synopsis?.let {
            Text("Synopsis", modifier = Modifier.padding(top = 22.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Text(it, modifier = Modifier.padding(top = 8.dp), color = Color(0xFFD1CCD3), lineHeight = 22.sp)
        }
        Text("Chapters", modifier = Modifier.padding(top = 24.dp), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
        if (loading) {
            Row(modifier = Modifier.padding(vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator()
                Text("Finding the best available edition…", modifier = Modifier.padding(top = 12.dp))
            }
        }
        error?.let {
            Text(it, modifier = Modifier.padding(top = 12.dp), color = Color(0xFFB8B3BA))
            if (!loading) {
                Text("Try again", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp).clickable { attempt++ })
            }
        }
        selection?.let { selected ->
            Text("${selected.chapters.size} chapters", modifier = Modifier.padding(top = 8.dp), color = Color(0xFFB8B3BA))
            selected.chapters.asReversed().forEach { chapter ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Text(chapter.title, modifier = Modifier.padding(14.dp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}
