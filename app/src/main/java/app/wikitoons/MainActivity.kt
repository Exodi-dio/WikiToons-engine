package app.wikitoons

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.wikitoons.core.chapter.ChapterCoordinator
import app.wikitoons.core.model.ProviderChapters
import app.wikitoons.core.model.Series
import app.wikitoons.core.provider.ProviderPortfolio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.time.Instant

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WikiToonsApplication
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    EngineCheck(app)
                }
            }
        }
    }
}

@Composable
private fun EngineCheck(app: WikiToonsApplication) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Series>>(emptyList()) }
    var report by remember { mutableStateOf("Search MangaDex, then resolve a title against all five providers.") }
    var busy by remember { mutableStateOf(false) }

    fun runTask(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                report = error.message ?: "Request failed"
            } finally {
                busy = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Text("WikiToons Engine Check", style = MaterialTheme.typography.headlineSmall)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f),
                    label = { Text("Title") },
                    singleLine = true,
                )
                Button(
                    enabled = !busy && query.isNotBlank(),
                    onClick = {
                        runTask {
                            report = "Searching metadata…"
                            results = app.catalog.search(query.trim(), includeAdult = true)
                            report = "Found ${results.size} canonical titles. Resolve one to check providers."
                        }
                    },
                ) { Text("Search") }
            }
        }
        item {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    if (busy) CircularProgressIndicator()
                    Text(report, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
        items(results, key = { it.id }) { series ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(series.title, style = MaterialTheme.typography.titleMedium)
                    Text(listOfNotNull(series.kind.name, series.year?.toString()).joinToString(" · "))
                    Button(
                        enabled = !busy,
                        modifier = Modifier.padding(top = 8.dp),
                        onClick = {
                            runTask {
                                report = "Enriching and resolving ${series.title}…"
                                report = checkSeries(app, series)
                            }
                        },
                    ) { Text("Check engine") }
                }
            }
        }
    }
}

private suspend fun checkSeries(app: WikiToonsApplication, original: Series): String {
    val series = app.catalog.enrich(original)
    val resolution = app.resolver.resolve(series)
    val chapters = resolution.mappings.mapNotNull { mapping ->
        val gateway = app.gateways.firstOrNull { it.providerId == mapping.providerId } ?: return@mapNotNull null
        try {
            ProviderChapters(
                providerId = mapping.providerId,
                chapters = gateway.chapters(mapping),
                checkedAt = Instant.now(),
            )
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
    }
    val preferred = resolution.mappings.maxByOrNull {
        ProviderPortfolio.get(it.providerId)?.priority ?: 0
    }?.providerId
    val selection = ChapterCoordinator().select(preferred, chapters)
    return buildString {
        append(series.title)
        series.score?.let { append("\nAniList score: ${it.value}/${it.maximum}") }
        append("\n\nAutomatic mappings: ")
        append(resolution.mappings.joinToString { it.providerId }.ifEmpty { "none" })
        append("\nReview required: ")
        append(resolution.review.joinToString { "${it.candidate.providerId} (${it.candidate.title})" }.ifEmpty { "none" })
        if (resolution.failedProviders.isNotEmpty()) {
            append("\nProvider failures: ${resolution.failedProviders.joinToString()}")
        }
        append("\nChapter lists loaded: ${chapters.size}")
        if (selection != null) {
            append("\nSelected ${selection.providerId}: ${selection.chapters.size} ordered chapters")
        } else if (resolution.mappings.isNotEmpty()) {
            append("\nNo chapter list could be loaded")
        }
        if (resolution.mappings.isEmpty() && resolution.review.isNotEmpty()) {
            append("\n\nNo title was silently guessed. Similar matches stayed in review as intended.")
        }
    }
}
