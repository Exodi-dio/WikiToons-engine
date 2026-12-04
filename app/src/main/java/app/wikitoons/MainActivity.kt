package app.wikitoons

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowInsetsControllerCompat
import app.wikitoons.core.model.Series
import app.wikitoons.ui.DetailScreen
import app.wikitoons.ui.FeedScreen
import app.wikitoons.ui.WikiToonsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(247, 247, 250)
        window.navigationBarColor = android.graphics.Color.rgb(247, 247, 250)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        val app = application as WikiToonsApplication
        setContent {
            WikiToonsTheme {
                var selected by remember { mutableStateOf<Series?>(null) }
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val current = selected
                    if (current == null) FeedScreen(app) { selected = it }
                    else DetailScreen(app, current) { selected = null }
                }
            }
        }
    }
}
