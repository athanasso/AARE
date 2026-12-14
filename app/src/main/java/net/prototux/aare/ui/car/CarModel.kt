package net.prototux.aare.ui.car

import android.graphics.Bitmap
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import net.prototux.aare.Settings
import net.prototux.aare.car.CarChrome
import net.prototux.aare.car.NextEvent
import net.prototux.aare.car.Weather
import net.prototux.aare.host.PhoneAssistantShown
import net.prototux.aare.notify.PhoneGuidance

/**
 * What kind of app an entry in the launcher is, which decides where its UI goes. [EXIT] has no UI:
 * it hands the screen back to the car's own.
 */
enum class CarAppKind { NAVIGATION, MEDIA, TEMPLATED, ASSISTANT, MESSAGING, PHONE_SCREEN, BROWSER, CAR_DATA, STANDALONE, PHONE, SETTINGS, NOTIFICATIONS, EXIT }

/** One launchable app on the car screen. */
@Stable
class CarAppEntry(
    val id: String,
    val packageName: String,
    val label: String,
    val icon: Bitmap?,
    val kind: CarAppKind,
    /**
     * A [CarAppKind.STANDALONE] phone app that is a navigation app (Google Maps, Waze…): it takes
     * the Maps tab and the dashboard's map card like a hosted navigation app, and keeps running
     * while driving, since directions are what it is for.
     */
    val navigation: Boolean = false,
) {
    /** A hosted navigation app, or a navigation phone app launched on the car screen. */
    val isNav: Boolean get() = kind == CarAppKind.NAVIGATION || navigation
    val isNavigation: Boolean get() = isNav
}

@Stable
class NowPlaying(
    val appId: String,
    val title: String,
    val subtitle: String,
    val art: Bitmap?,
    val playing: Boolean,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAtMs: Long,
)

/** The car UI's navigation: the dashboard, the app grid, or one app full screen. */
sealed interface CarScreen {
    data object Dashboard : CarScreen
    data object Launcher : CarScreen
    data class App(val appId: String) : CarScreen
}

/** A transient card, e.g. an incoming message or a toast from a car app. */
@Stable
class CarNotice(
    val key: String,
    val title: String,
    val text: String,
    val icon: Bitmap?,
    val actions: List<Pair<String, () -> Unit>> = emptyList(),
    val timeMs: Long = System.currentTimeMillis(),
    /** A message from a contact: its text is hidden while driving, like in the messaging screens. */
    val message: Boolean = false,
    val open: (() -> Unit)? = null,
    val source: String? = null,
)

internal const val HISTORY_MAX = 30

/** Head-unit geometry: the drawable area inside the video margins, and the rail side. */
data class CarGeometry(
    val widthPx: Int,
    val heightPx: Int,
    val dpi: Int,
    /** Rail on the left (left-hand drive) or right. */
    val railStart: Boolean = true,
)

/**
 * All state the car UI reads. The session and hosts write it from the main thread.
 */
@Stable
class CarUiState {
    var night by mutableStateOf(true)
    var screen by mutableStateOf<CarScreen>(CarScreen.Dashboard)
    val apps = mutableStateListOf<CarAppEntry>()
    var nowPlaying by mutableStateOf<NowPlaying?>(null)
    /** The navigation app whose map is shown on the dashboard. */
    var activeNavAppId by mutableStateOf<String?>(null)
    /** The navigation app the Maps tab and route pill open: the active one, else the first installed. */
    fun navApp(): CarAppEntry? = app(activeNavAppId) ?: apps.firstOrNull { it.isNav }
    /** The media app the dashboard's media card controls. */
    var activeMediaAppId by mutableStateOf<String?>(null)
    val notices = mutableStateListOf<CarNotice>()
    var drivingRestricted by mutableStateOf(false)
    var headUnitName by mutableStateOf("")
    var listening by mutableStateOf(false)
    /** Recent notifications (messages), newest first, for the notification centre. */
    val history = mutableStateListOf<CarNotice>()
    private var cleared: List<CarNotice> = emptyList()
    fun clearHistory() { if (history.isNotEmpty()) cleared = history.toList(); history.clear() }
    fun restoreHistory(): Boolean {
        if (cleared.isEmpty()) return false
        val back = cleared
        cleared = emptyList()
        history.addAll(back.filter { old -> history.none { it.key == old.key } })
        while (history.size > HISTORY_MAX) history.removeAt(history.lastIndex)
        return true
    }
    fun discardCleared() { cleared = emptyList() }
    /** Notifications not seen in the notification centre yet. */
    var unseen by mutableStateOf(0)
    /** The dashboard's wallpaper: a built-in name, or "custom" with [wallpaperImage]. */
    var wallpaper by mutableStateOf("none")
    var wallpaperImage by mutableStateOf<Bitmap?>(null)
    /** The hosted navigation app's trip (next step, distances), for the cluster's turn card. */
    var trip by mutableStateOf<androidx.car.app.navigation.model.Trip?>(null)
    /** The package that sent [trip]: its maneuver icons are opened on that app's behalf. */
    var tripPackage by mutableStateOf<String?>(null)
    /** The weather next to the clock, if known and wanted. */
    var weather by mutableStateOf<Weather?>(null)
    /** The next calendar event, for the dashboard. */
    var nextEvent by mutableStateOf<NextEvent?>(null)
    /** The phone call ringing or on, if any. */
    var call by mutableStateOf<CarCall?>(null)
    /** The apps opened last, newest first (ids): the rail shows the recent ones. */
    val recentAppIds = mutableStateListOf<String>()
    /** The voice assistant showing as a bar over the screen (an app entry id), or null. */
    var assistantAppId by mutableStateOf<String?>(null)
    var assistantStandalonePkg by mutableStateOf<String?>(null)
    var phoneAssistant by mutableStateOf<PhoneAssistantShown?>(null)
    var assistantStopStyle by mutableStateOf(Settings.ASSISTANT_STOP_VOICE_BUTTON)
    val voiceButtonIsStop: Boolean
        get() = assistantStopStyle == Settings.ASSISTANT_STOP_VOICE_BUTTON &&
            (listening || assistantAppId != null || assistantStandalonePkg != null || phoneAssistant != null)
    var screenWidthDp by mutableIntStateOf(0)
    var screenHeightDp by mutableIntStateOf(0)
    var phoneCardsShown by mutableIntStateOf(0)
    var chrome by mutableStateOf(CarChrome.ALL)
    /** Turn-by-turn from a navigation app running on the phone (Google Maps, Waze…). */
    var phoneGuidance by mutableStateOf<PhoneGuidance?>(null)
    /** Right-hand drive: the rail goes to the right, next to the driver. */
    var railOnRight by mutableStateOf(false)
    /** The driver sits on the right (right-hand drive): the voice button goes on that side. */
    var driverOnRight by mutableStateOf(false)
    /** The rail stays dark even with day colors (a setting). */
    var darkBar by mutableStateOf(false)
    /** The CarPlay-style layout (an easter egg, *Settings > Style*). */
    var carPlayStyle by mutableStateOf(false)
    /** The car screen's color theme, one of [net.prototux.aare.Settings]'s `STYLE_*` constants. */
    var shellStyle by mutableStateOf(net.prototux.aare.Settings.STYLE_MIDNIGHT)
    /** The car screen's layout, one of [net.prototux.aare.Settings]'s `LAYOUT_*` constants. */
    var shellLayout by mutableStateOf(net.prototux.aare.Settings.LAYOUT_CLASSIC)
    /** The rail runs along the bottom instead of a side. */
    var railBottom by mutableStateOf(false)
    /** Cockpit theme palette style. */
    var themeStyle by mutableStateOf(net.prototux.aare.Settings.THEME_STYLE_OBSIDIAN)
    /** Dusk's rail starts collapsed (a setting: "Side bar: Auto-hide" / "Hide side bar"). */
    var railAutoHide by mutableStateOf(false)
    /** Dusk's Home starts in Map + Music focus instead of the Full widget view (a setting). */
    var homeMapMusicDefault by mutableStateOf(false)
    /** How much of Dusk Home's Map + Music row the music card takes, 0..1 (a setting). */
    var musicWidgetSize by mutableStateOf(0.5f)

    fun app(id: String?): CarAppEntry? = apps.firstOrNull { it.id == id }
}

/** A phone call, ringing or on, for the car's call card. */
@Stable
data class CarCall(val ringing: Boolean, val name: String, val sinceMs: Long)

/** Actions the car UI asks for; implemented by the session. */
interface CarActions {
    fun openApp(app: CarAppEntry)
    fun goHome()
    fun openLauncher()
    fun assistant()
    fun mediaPlayPause()
    fun mediaNext()
    fun mediaPrevious()
    fun dismissNotice(notice: CarNotice)
    fun answerCall()
    fun endCall()
    /** Navigate to a place (an address or a name) in the car's navigation app. */
    fun navigateTo(place: String)
}

fun messageApp(apps: List<CarAppEntry>, packageName: String): CarAppEntry? =
    apps.filter { it.packageName == packageName }.let { own -> own.firstOrNull { it.kind == CarAppKind.MESSAGING } ?: own.firstOrNull() }

internal val CarUiState.barTucked: Boolean get() = railAutoHide && !drivingRestricted
