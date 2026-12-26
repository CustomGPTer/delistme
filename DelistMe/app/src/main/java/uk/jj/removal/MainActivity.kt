// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.removal

import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.removal.ui.Lang
import uk.jj.removal.ui.LanguageScreen
import uk.jj.removal.ui.Now
import uk.jj.removal.ui.opening.mark
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Business
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MarkEmailRead
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest
import androidx.compose.ui.res.stringResource
import uk.jj.removal.data.Repo
import uk.jj.removal.letters.Follow
import uk.jj.removal.mail.Net
import uk.jj.removal.mail.Provider
import uk.jj.removal.remind.Reminders
import uk.jj.removal.security.Lock
import uk.jj.removal.ui.backup.BackupScreen
import uk.jj.removal.ui.backup.RestoreScreen
import uk.jj.removal.ui.firms.AddFirmScreen
import uk.jj.removal.ui.firms.FirmScreen
import uk.jj.removal.ui.firms.FirmsTab
import uk.jj.removal.ui.follow.FollowScreen
import uk.jj.removal.ui.home.HomeTab
import uk.jj.removal.ui.home.OpenRegisterScreen
import uk.jj.removal.ui.lock.LockScreen
import uk.jj.removal.ui.lock.LockSettings
import uk.jj.removal.ui.lock.PasswordScreen
import uk.jj.removal.ui.mail.ConnectScreen
import uk.jj.removal.ui.mail.InternetScreen
import uk.jj.removal.ui.mail.Post
import uk.jj.removal.ui.opening.OpeningScreen
import uk.jj.removal.ui.optout.IdHelpScreen
import uk.jj.removal.ui.optout.OptOutScreen
import uk.jj.removal.ui.requests.ReplyScreen
import uk.jj.removal.ui.requests.RequestScreen
import uk.jj.removal.ui.requests.RequestsTab
import uk.jj.removal.ui.send.SendAllScreen
import uk.jj.removal.ui.send.SendScreen
import uk.jj.removal.ui.settings.AboutScreen
import uk.jj.removal.ui.settings.DetailsScreen
import uk.jj.removal.ui.settings.ProtectionScreen
import uk.jj.removal.ui.settings.SettingsTab
import uk.jj.removal.ui.settings.UnreadableScreen
import uk.jj.removal.ui.setup.Setup
import uk.jj.removal.ui.components.FitLabel
import uk.jj.removal.ui.components.InShape
import uk.jj.removal.ui.theme.Backdrop
import uk.jj.removal.ui.theme.P
import uk.jj.removal.ui.theme.RemovalTheme
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDateTime
import kotlin.concurrent.thread

class RemovalApp : Application() {
    // Opening the encrypted file takes a moment on some phones, so it happens behind the opening screen.
    override fun onCreate() { super.onCreate(); Net.on = { Repo.state.online }; Repo.onChange = { Reminders.schedule(this) }; thread(name = "load") { Repo.init(this); Reminders.schedule(this) } }
}

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(c: android.content.Context) = super.attachBaseContext(Lang.wrap(c))
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); Lang.settle(this)
        val fresh = savedInstanceState == null
        if (fresh) receive(intent)
        setContent {
            val dark = when (Repo.state.theme) { "dark" -> true; "light" -> false; else -> isSystemInDarkTheme() }
            LaunchedEffect(dark) {
                val none = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(none) else SystemBarStyle.light(none, none)
                enableEdgeToEdge(bars, bars); if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
            }
            val hide = Repo.hasLock
            // With a lock on, the app switcher shows a blank card instead of the user's details.
            LaunchedEffect(hide) { if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!hide) }
            RemovalTheme(dark) { QuietKeyboard { Root(fresh) } }
        }
    }

    override fun onStop() { super.onStop(); if (!isChangingConfigurations) Lock.left() }
    override fun onStart() { super.onStart(); Now.refresh(); Lock.back(); if (!Repo.locked && Repo.load == Repo.Load.READY) Post.check(false) }

    // Before Android 13 there is no way to hide just the app switcher's picture, so with a lock on, the window is marked private whenever the user turns away from it.
    override fun onPause() { super.onPause(); if (android.os.Build.VERSION.SDK_INT < 33 && Repo.hasLock) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    override fun onResume() { super.onResume(); window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); receive(intent) }

    /** Takes a reply shared or selected in another app. It's only shown to the user and read by [uk.jj.removal.letters.ReplyReader]. */
    private fun receive(i: Intent?) {
        val text = when (i?.action) { Intent.ACTION_SEND -> i.getCharSequenceExtra(Intent.EXTRA_TEXT); Intent.ACTION_PROCESS_TEXT -> i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT); else -> null }?.toString().orEmpty().take(40_000)
        if (text.isBlank()) return
        val subject = if (i?.action == Intent.ACTION_SEND) i.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty().take(300) else ""
        Repo.incoming = if (subject.isBlank() || subject in text) text else "$subject\n\n$text"; Repo.arrived = true
    }
}

/** Asks the keyboard not to learn from anything typed here. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun QuietKeyboard(content: @Composable () -> Unit) = InterceptPlatformTextInput({ request, next ->
    next.startInputMethod(PlatformTextInputMethodRequest { info -> request.createInputConnection(info).also { info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING } })
}, content)

@Composable
internal fun Root(fresh: Boolean) {
    var opening by rememberSaveable { mutableStateOf(fresh) }
    val ready = Repo.load != Repo.Load.LOADING; val place = rememberPlace()
    val screen = when {
        opening && !(ready && !Repo.state.opening) -> "opening"
        !ready -> "wait"
        Repo.locked -> "locked"
        Repo.load == Repo.Load.UNREADABLE -> "unreadable"
        !Repo.state.setUp -> "setup"
        else -> "app"
    }
    // Keeps half-finished pages while the app is locked, such as "Did you send it?" and the reference that went out with the letter.
    val kept = rememberSaveableStateHolder()
    // After erasing, a new set-up starts at the home page. When locking, the old page goes at once rather than fading.
    LaunchedEffect(screen) { if (screen == "setup") { place.stack.clear(); place.tab.value = Tab.HOME; kept.removeState("app") } }
    // An open app moves on to the new day at midnight.
    LaunchedEffect(Now.day) { delay(Duration.between(LocalDateTime.now(), Now.day.plusDays(1).atStartOfDay()).toMillis().coerceAtLeast(1_000)); Now.refresh() }
    if (Repo.unsaved) AlertDialog({ Repo.unsaved = false }, { TextButton({ Repo.unsaved = false }) { Text(stringResource(R.string.done), color = P.mint, style = MaterialTheme.typography.labelLarge) } }, title = { Text(stringResource(R.string.full_title), style = MaterialTheme.typography.headlineSmall) }, text = { Text(stringResource(R.string.full_body), style = MaterialTheme.typography.bodyMedium) }, containerColor = P.solid)
    AnimatedContent(screen, transitionSpec = { if (targetState == "locked" && initialState == "app") EnterTransition.None togetherWith ExitTransition.None else fadeIn(tween(420)) togetherWith fadeOut(tween(240)) }, label = "root") { s ->
        when (s) {
            "opening" -> OpeningScreen(ready) { opening = false }
            "wait" -> Backdrop {}
            "locked" -> Backdrop { LockScreen() }
            "unreadable" -> Backdrop { UnreadableScreen() }
            "setup" -> Backdrop { Setup() }
            else -> kept.SaveableStateProvider("app") { Shell(place) }
        }
    }
}

enum class Tab(val label: Int, val icon: ImageVector) {
    HOME(R.string.tab_home, Icons.Rounded.Home), FIRMS(R.string.tab_firms, Icons.Rounded.Business),
    REQUESTS(R.string.tab_requests, Icons.Rounded.MarkEmailRead), SETTINGS(R.string.tab_settings, Icons.Rounded.Settings),
}

/** Moves between screens. Routes only ever hold a screen name or a firm's ID, never personal details. */
class Nav(val stack: SnapshotStateList<String>, private val beside: Boolean = false, private val setTab: (Tab) -> Unit) {
    fun go(route: String) { if (stack.lastOrNull() == route) return; if (beside) stack.clear(); stack.add(route) }
    fun back() { stack.removeLastOrNull() }
    fun firm(id: String) = go("firm:$id")
    fun request(id: String) = go("req:$id")
    fun reply(id: String = "") { Repo.incoming = null; go("reply:$id") }
    fun follow(k: Follow, id: String) = go("follow:${k.name}:$id")
    /** Replaces the page on top, so Back skips it. */
    fun swap(route: String) { if (stack.isEmpty()) stack.add(route) else stack[stack.lastIndex] = route }
    fun send(ids: List<String>) = go((if (Repo.state.connected && ids.count { Repo.firm(it).method == uk.jj.removal.data.Method.EMAIL } > 1) "all:" else "send:") + ids.joinToString(","))
    fun tab(t: Tab) { stack.clear(); setTab(t) }
}

/** Where the user is. Kept above the lock screen, so unlocking brings them back to the same page. */
class Place(val tab: MutableState<Tab>, val stack: SnapshotStateList<String>)
@Composable
fun rememberPlace(startTab: Tab = Tab.HOME, start: List<String> = emptyList()) = Place(rememberSaveable { mutableStateOf(startTab) },
    rememberSaveable(saver = listSaver<SnapshotStateList<String>, String>({ it.toList() }, { mutableStateListOf<String>().apply { addAll(it) } })) { mutableStateListOf<String>().apply { addAll(start) } })

@Composable
fun Shell(startTab: Tab = Tab.HOME, start: List<String> = emptyList()) = Shell(rememberPlace(startTab, start))

@Composable
fun Shell(place: Place) {
    var tab by place.tab; val stack = place.stack
    LaunchedEffect(Unit) { Repo.after?.let { Repo.after = null; stack.clear(); stack.add(it) }; Post.check(false) }
    val nav = remember { Nav(stack) { tab = it } }
    // On a wide screen the list stays in view, so choosing something else there replaces the page beside it.
    val side = remember { Nav(stack, true) { tab = it } }
    // A page keeps its place and choices while another is open on top of it, and forgets them once it's closed.
    val pages = rememberSaveableStateHolder(); val open = remember { mutableSetOf<String>() }; val now = stack.toSet()
    SideEffect { (open - now).forEach(pages::removeState); open.clear(); open += now }
    BackHandler(stack.isNotEmpty()) { nav.back() }
    BackHandler(stack.isEmpty() && tab != Tab.HOME) { tab = Tab.HOME }
    LaunchedEffect(Repo.arrived) { if (Repo.arrived) { Repo.arrived = false; stack.clear(); stack.add("reply:") } }
    Backdrop {
        BoxWithConstraints {
            // One row for every size, so folding or turning the phone keeps whatever is open and half typed.
            val rail = maxWidth >= 600.dp; val pair = maxWidth >= 840.dp
            Row(Modifier.fillMaxSize()) {
                if (rail) Rail(tab) { t -> stack.clear(); tab = t }
                if (pair) { Box(Modifier.weight(0.46f).consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) { TabContent(tab, side) }; VerticalDivider(color = P.border) }
                Box(Modifier.weight(0.54f).then(if (rail) Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start)) else Modifier)) {
                    AnimatedContent(stack.lastOrNull(), transitionSpec = { (fadeIn(tween(240)) + slideInHorizontally(tween(260)) { if (targetState != null) it / 12 else -it / 14 }) togetherWith fadeOut(tween(150)) }, label = "nav") { route ->
                        pages.SaveableStateProvider(route ?: "") { when { route != null -> Screen(route, nav); !rail -> Tabs(tab, { tab = it }, nav); !pair -> TabContent(tab, nav); tab == Tab.HOME -> if (Repo.state.requests.isEmpty()) FirmsTab(side) else RequestsTab(side); else -> Nothing() } }
                    }
                }
            }
        }
    }
}

/** The page beside a list before anything has been chosen. */
@Composable
private fun Nothing() = Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
    val p = P; Canvas(Modifier.size(84.dp).alpha(0.55f)) { mark(p, Offset(size.width / 2, size.height / 2), size.width) }
    Text(stringResource(R.string.pane_empty), style = MaterialTheme.typography.bodyLarge, color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 40.dp, vertical = 18.dp))
}

@Composable
private fun Screen(route: String, nav: Nav) {
    val arg = route.substringAfter(':', "")
    when (route.substringBefore(':')) {
        "firm" -> Repo.firms.firstOrNull { it.id == arg }?.let { FirmScreen(it, nav) } ?: Gone(route, nav)
        "req" -> Repo.state.requests[arg]?.let { RequestScreen(it, true, nav) } ?: Gone(route, nav)
        "past" -> Repo.state.past.getOrNull(arg.toInt())?.let { RequestScreen(it, false, nav) } ?: Gone(route, nav)
        "reply" -> ReplyScreen(arg, nav)
        "follow" -> Repo.state.requests[arg.substringAfter(':')]?.let { FollowScreen(Follow.valueOf(arg.substringBefore(':')), it, nav) } ?: Gone(route, nav)
        "add" -> AddFirmScreen(arg, nav)
        "mail" -> { val x = remember(arg) { Repo.state.found.firstOrNull { it.id == arg } }; if (x == null) Gone(route, nav) else ReplyScreen(x.firm, nav, x) }
        "all" -> SendAllScreen(arg.split(','), nav)
        "internet" -> InternetScreen(nav)
        "connect" -> ConnectScreen(Provider.valueOf(arg), nav)
        "lock" -> LockSettings(nav)
        "password" -> PasswordScreen(nav)
        "backup" -> BackupScreen(nav)
        "restore" -> RestoreScreen(nav::back) { Repo.restore(it); nav.tab(Tab.HOME) }
        "optouts" -> OptOutScreen(nav)
        "idhelp" -> IdHelpScreen(nav)
        "send" -> SendScreen(arg.split(','), nav)
        "register" -> OpenRegisterScreen(nav)
        "details" -> DetailsScreen(nav)
        "protection" -> ProtectionScreen(nav)
        "language" -> LanguageScreen(nav)
        else -> AboutScreen(nav)
    }
}

/** For a page whose subject no longer exists. It steps back rather than showing an empty page, unless it's already on its way out. */
@Composable
private fun Gone(route: String, nav: Nav) = LaunchedEffect(Unit) { if (nav.stack.lastOrNull() == route) nav.back() }

@Composable
private fun Tabs(tab: Tab, onTab: (Tab) -> Unit, nav: Nav) {
    val p = P
    Scaffold(containerColor = Color.Transparent, contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0), bottomBar = {
        // Docked to the bottom edge, full width.
        NavigationBar(containerColor = p.bar, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
            Tab.entries.forEach { t ->
                NavigationBarItem(tab == t, { onTab(t) }, { Icon(t.icon, null) }, label = { InShape { FitLabel(stringResource(t.label), MaterialTheme.typography.labelMedium, if (tab == t) p.text else p.muted) } },
                    colors = NavigationBarItemDefaults.colors(selectedIconColor = p.mint, unselectedIconColor = p.muted, indicatorColor = p.mint.copy(alpha = 0.18f)))
            }
        }
    }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) { TabContent(tab, nav) }
    }
}

@Composable
private fun TabContent(tab: Tab, nav: Nav) = AnimatedContent(tab, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "tab") {
    when (it) { Tab.HOME -> HomeTab(nav); Tab.FIRMS -> FirmsTab(nav); Tab.REQUESTS -> RequestsTab(nav); Tab.SETTINGS -> SettingsTab(nav) }
}

/** On unfolded phones, tablets and phones held sideways, the bar sits down the side, full height, so pages keep their room. */
@Composable
private fun Rail(tab: Tab, onTab: (Tab) -> Unit) { val p = P
    NavigationRail(containerColor = p.bar, windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)) {
        Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            Tab.entries.forEach { t ->
                NavigationRailItem(tab == t, { onTab(t) }, { Icon(t.icon, null) }, label = { InShape { FitLabel(stringResource(t.label), MaterialTheme.typography.labelMedium, if (tab == t) p.text else p.muted) } },
                    colors = NavigationRailItemDefaults.colors(selectedIconColor = p.mint, unselectedIconColor = p.muted, indicatorColor = p.mint.copy(alpha = 0.18f)))
            }
        }
    }
}
