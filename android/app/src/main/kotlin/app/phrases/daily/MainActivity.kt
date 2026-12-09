package app.phrases.daily

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.google.android.gms.ads.MobileAds

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MobileAds.initialize(this)
        Push.createChannel(this)
        val gateway = FirebaseAuthGateway(applicationContext)
        val api = Api(BuildConfig.API_URL, gateway)
        val auth = AuthRepository(gateway, api)
        val quotes = QuotesRepository(api)
        val themes = ThemeStore(applicationContext)
        setContent {
            var theme by remember { mutableStateOf(themes.read()) }
            val dark = when (theme) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                Surface {
                    PhrasesApp(api, auth, quotes, theme) {
                        theme = it
                        themes.write(it)
                    }
                }
            }
        }
    }
}

enum class ThemeMode(val label: String) { SYSTEM("Automático"), LIGHT("Claro"), DARK("Escuro") }

/** Guarda a escolha de tema neste aparelho. */
class ThemeStore(context: android.content.Context) {
    private val preferences = context.getSharedPreferences("theme", android.content.Context.MODE_PRIVATE)

    fun read(): ThemeMode = runCatching { ThemeMode.valueOf(preferences.getString("mode", "") ?: "") }.getOrDefault(ThemeMode.SYSTEM)

    fun write(mode: ThemeMode) = preferences.edit().putString("mode", mode.name).apply()
}
