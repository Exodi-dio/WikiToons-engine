package app.wikitoons.ui

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.wikitoons.WikiToonsApplication
import app.wikitoons.core.model.ChapterSelection
import app.wikitoons.core.model.ContentRating
import app.wikitoons.core.model.Series
import kotlinx.coroutines.CancellationException

@Composable
fun DetailScreen(app: WikiToonsApplication, original: Series, onBack: () -> Unit) {
    var series by remember(original.id) { mutableStateOf(original) }
    var selection by remember(original.id) { mutableStateOf<ChapterSelection?>(null) }
    var loading by remember(original.id) { mutableStateOf(true) }
    var attempt by remember(original.id) { mutableStateOf(0) }
    var error by remember(original.id) { mutableStateOf<String?>(null) }
    var visibleChapters by remember(original.id) { mutableStateOf(40) }

    LaunchedEffect(original.id, attempt) {
        loading = true
        error = null
        selection = null
        visibleChapters = 40
        try {
            series = app.catalog.enrich(series)
            val edition = app.editions.load(series)
            edition.providerErrors.forEach { (provider, reason) -> Log.w("WikiToons", "$provider: $reason") }
            selection = edition.selection
            if (selection != null) {
                app.availability.restore(series.id)
            } else {
                if (edition.mappingsFound == 0 && edition.providerErrors.isEmpty()) app.availability.hide(series.id)
                error = "No chapters are available yet"
            }
        } catch (error: CancellationException) {
            throw error
        } catch (failure: Exception) {
            error = failure.message ?: "Could not load this title"
        } finally {
            loading = false
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Canvas).verticalScroll(rememberScrollState()).padding(18.dp),
    ) {
        Surface(shape = RoundedCornerShape(50), color = Color.White) {
            Text(
                "← Back",
                color = Ink,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable(onClick = onBack).padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        Row(modifier = Modifier.padding(top = 18.dp)) {
            ProviderCover(
                series = series,
                modifier = Modifier.width(126.dp).height(184.dp).clip(RoundedCornerShape(20.dp)),
            )
            Column(modifier = Modifier.padding(start = 16.dp).weight(1f)) {
                Text(series.title, color = Ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Row(modifier = Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    series.score?.let { score ->
                        Text("★ ${"%.1f".format(score.tenPoint)}", color = Rose, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    InfoPill(series.kind.name, SoftCyan, MutedInk)
                }
                if (series.contentRating != ContentRating.ADULT) series.rank?.let {
                    Box(modifier = Modifier.padding(top = 8.dp)) {
                        InfoPill("#$it Popular", Ink, Color.White)
                    }
                }
                val creators = series.artists.ifEmpty { series.authors }
                if (creators.isNotEmpty()) {
                    Text(
                        creators.take(2).joinToString(" · "),
                        modifier = Modifier.padding(top = 8.dp),
                        color = Ink.copy(alpha = 0.8f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (series.status != null || series.year != null) {
                    Text(
                        listOfNotNull(series.status, series.year?.toString()).joinToString(" · "),
                        modifier = Modifier.padding(top = 6.dp),
                        color = Ink.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        if (series.genres.isNotEmpty()) {
            Text(
                series.genres.joinToString(" · "),
                modifier = Modifier.padding(top = 16.dp),
                color = MutedInk,
                fontSize = 13.sp,
                lineHeight = 19.sp,
            )
        }
        SectionHeading("Description")
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(1.dp),
        ) {
            Text(
                series.synopsis?.takeIf { it.isNotBlank() } ?: "No description available.",
                modifier = Modifier.padding(16.dp),
                color = if (series.synopsis == null) MutedInk else Ink,
                fontSize = 14.sp,
                lineHeight = 22.sp,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionHeading("Chapters")
            Spacer(modifier = Modifier.weight(1f))
            selection?.let { Text("${it.chapters.size}", color = MutedInk, fontSize = 13.sp) }
        }
        if (loading) {
            Row(modifier = Modifier.padding(vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                Text("Finding the best edition…", modifier = Modifier.padding(start = 12.dp), color = MutedInk)
            }
        }
        error?.let {
            Card(colors = CardDefaults.cardColors(containerColor = SoftRose)) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(it, color = Ink)
                    if (!loading) {
                        Text(
                            "Try again",
                            color = Rose,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 8.dp).clickable { attempt++ },
                        )
                    }
                }
            }
        }
        selection?.let { selected ->
            selected.chapters.asReversed().take(visibleChapters).forEach { chapter ->
                Card(
                    modifier = Modifier.fillMaxWidth().padding(top = 7.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    elevation = CardDefaults.cardElevation(0.dp),
                ) {
                    Text(
                        chapter.title,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        color = Ink,
                        fontSize = 14.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (visibleChapters < selected.chapters.size) {
                Button(
                    onClick = { visibleChapters += 40 },
                    modifier = Modifier.padding(top = 12.dp).align(Alignment.CenterHorizontally),
                    colors = ButtonDefaults.buttonColors(containerColor = Ink, contentColor = Color.White),
                    shape = RoundedCornerShape(50),
                ) {
                    Text("Show more (${selected.chapters.size - visibleChapters} left)")
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun InfoPill(text: String, background: Color, foreground: Color) {
    Surface(shape = RoundedCornerShape(50), color = background) {
        Text(text, modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp), color = foreground, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(text, modifier = Modifier.padding(top = 22.dp, bottom = 10.dp), color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
}
