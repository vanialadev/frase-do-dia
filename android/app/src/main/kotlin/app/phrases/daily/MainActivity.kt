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
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : ComponentActivity() {
    private val adsStarted = AtomicBoolean(false)

    /** Pede o consentimento (LGPD/GDPR) antes de iniciar os anúncios. */
    private fun requestAdConsent() {
        val consent = UserMessagingPlatform.getConsentInformation(this)
        fun startAds() {
            if (consent.canRequestAds() && adsStarted.compareAndSet(false, true)) MobileAds.initialize(this)
        }
        consent.requestConsentInfoUpdate(
            this,
            ConsentRequestParameters.Builder().build(),
            { UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) { startAds() } },
            { startAds() },
        )
        // Quem já deu o consentimento antes não espera a rede.
        startAds()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestAdConsent()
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
                        PhraseWidget.refreshAll(applicationContext)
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
