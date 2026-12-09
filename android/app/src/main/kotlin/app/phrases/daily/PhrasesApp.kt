package app.phrases.daily

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.launch

private enum class Tab(val label: String) { TODAY("Hoje"), FAVORITES("Favoritos"), SETTINGS("Ajustes") }

private enum class Overlay { NONE, SETUP, PREMIUM, CUSTOM }

@Composable
fun PhrasesApp(api: Api, auth: AuthRepository, quotes: QuotesRepository, theme: ThemeMode, onTheme: (ThemeMode) -> Unit) {
    var user by remember { mutableStateOf(auth.currentUser()) }
    val context = LocalContext.current.applicationContext

    DisposableEffect(api) {
        api.onSessionExpired = {
            auth.logout()
            user = null
        }
        onDispose { api.onSessionExpired = null }
    }

    val current = user
    if (current == null) {
        AuthScreen(auth) { user = it }
    } else {
        val scope = rememberCoroutineScope()
        SignedIn(current, auth, quotes, theme, onTheme) {
            // Para de receber os avisos desta conta neste aparelho antes de sair.
            scope.launch {
                Push.unregister(context, quotes)
                WidgetData.clear(context)
                auth.logout()
                user = null
            }
        }
    }
}

@Composable
private fun SignedIn(user: User, auth: AuthRepository, quotes: QuotesRepository, theme: ThemeMode, onTheme: (ThemeMode) -> Unit, onSignOut: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var home by remember { mutableStateOf<Home?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    var overlay by rememberSaveable { mutableStateOf(Overlay.NONE) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    suspend fun refresh() {
        val result = quotes.load()
        error = result.error
        result.home?.let {
            home = it
            WidgetData.save(context.applicationContext, it)
            if (it.preferences.configured) Push.register(context.applicationContext, quotes)
        }
    }

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    val billing = remember {
        Billing(context.applicationContext, scope, quotes) { failure ->
            if (failure != null) message(failure) else scope.launch { refresh() }
        }
    }
    DisposableEffect(Unit) { onDispose { billing.close() } }
    LaunchedEffect(Unit) { billing.restore() }

    // Ao voltar para o app: o dia pode ter virado e o plano de avisos precisa avançar.
    LifecycleResumeEffect(Unit) {
        scope.launch { refresh() }
        onPauseOrDispose { }
    }

    val data = home
    if (data == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val failure = error
            if (failure == null) CircularProgressIndicator()
            else ErrorRetry(failure, onRetry = { error = null; scope.launch { refresh() } }, onSignOut = onSignOut)
        }
        return
    }

    BackHandler(enabled = overlay != Overlay.NONE) { overlay = Overlay.NONE }

    val toggle: (Quote) -> Unit = { quote ->
        scope.launch {
            val favorite = data.favorites.none { it.id == quote.id }
            quotes.setFavorite(quote, favorite)?.let(::message) ?: refresh()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Column {
                if (!data.preferences.premium) BannerAd()
                if (data.preferences.configured && overlay == Overlay.NONE) {
                    NavigationBar {
                        Tab.entries.forEach { item ->
                            NavigationBarItem(
                                selected = tab == item,
                                onClick = { tab = item },
                                icon = {
                                    val icon = when (item) {
                                        Tab.TODAY -> Icons.Filled.Home
                                        Tab.FAVORITES -> Icons.Filled.Favorite
                                        Tab.SETTINGS -> Icons.Filled.Settings
                                    }
                                    Icon(icon, contentDescription = null)
                                },
                                label = { Text(item.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                overlay == Overlay.PREMIUM -> PremiumScreen(data.preferences.premium, billing, quotes, onMessage = ::message) {
                    overlay = Overlay.NONE
                    scope.launch { refresh() }
                }

                overlay == Overlay.CUSTOM -> CustomQuotesScreen(
                    preferences = data.preferences,
                    quotes = quotes,
                    onPremium = { overlay = Overlay.PREMIUM },
                    onChanged = { scope.launch { refresh() } },
                    onBack = { overlay = Overlay.NONE },
                )

                overlay == Overlay.SETUP || !data.preferences.configured -> SetupScreen(
                    preferences = data.preferences,
                    quotes = quotes,
                    onPremium = { overlay = Overlay.PREMIUM },
                    onSaved = {
                        overlay = Overlay.NONE
                        scope.launch { refresh() }
                        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )

                tab == Tab.TODAY -> TodayScreen(data, quotes, toggle)
                tab == Tab.FAVORITES -> FavoritesScreen(data, quotes, toggle)
                else -> SettingsScreen(
                    user = user,
                    premium = data.preferences.premium,
                    privacyUrl = quotes.privacyUrl,
                    theme = theme,
                    onTheme = onTheme,
                    onSetup = { overlay = Overlay.SETUP },
                    onCustom = { overlay = Overlay.CUSTOM },
                    onPremium = { overlay = Overlay.PREMIUM },
                    onSignOut = onSignOut,
                    onDelete = { scope.launch { auth.deleteAccount()?.let(::message) ?: onSignOut() } },
                )
            }
        }
    }
}
