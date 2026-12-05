package app.wikitoons.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.matchParentSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.wikitoons.core.model.Series
import coil3.compose.AsyncImage

@Composable
fun ProviderCover(series: Series, modifier: Modifier) {
    var useFallback by remember(series.id) { mutableStateOf(false) }
    var failed by remember(series.id) { mutableStateOf(false) }
    val model = if (useFallback) series.coverFallbackUrl else series.coverUrl
    var loaded by remember(model) { mutableStateOf(false) }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (!loaded) CoverPlaceholder()
        if (model != null && !failed) {
            AsyncImage(
                model = model,
                contentDescription = series.title,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                onSuccess = { loaded = true },
                onError = {
                    if (!useFallback && series.coverFallbackUrl != null) {
                        useFallback = true
                    } else {
                        failed = true
                    }
                },
            )
        }
    }
}

@Composable
private fun CoverPlaceholder() {
    Box(
        modifier = Modifier.matchParentSize().background(
            Brush.linearGradient(listOf(Color(0xFFF4E4EA), Color(0xFFE1F1F4))),
        ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "WT",
            color = Color(0xFF736B73),
            fontSize = 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
        )
    }
}
