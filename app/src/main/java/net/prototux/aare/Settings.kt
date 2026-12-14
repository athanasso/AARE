package net.prototux.aare

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import net.prototux.aare.aap.wireless.WirelessHandshake
import net.prototux.aare.audio.CaptureMethod
import net.prototux.aare.car.CarKeyMapCodec
import net.prototux.aare.transport.wireless.HandshakeChoice
import java.util.UUID

/** User settings, in one SharedPreferences file. */
class Settings(context: Context) {
    /** Not the Activity [Settings] may be made with, so an instance kept around does not leak it. */
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Serve the developer "head unit server" like Android Auto does, through adb (for DHU/openauto/headunit-revived). */
    var headUnitServer: Boolean
        get() = prefs.getBoolean("hu_server", false)
        set(v) = prefs.edit { putBoolean("hu_server", v) }

    /** Write the protocol frame trace to the in-app connection log too, to capture it without adb. */
    var verboseProtocolLog: Boolean
        get() = prefs.getBoolean("verbose_protocol_log", false)
        set(v) = prefs.edit { putBoolean("verbose_protocol_log", v) }

    /** Custom screen density / DPI override for head units (0 = auto/native; e.g. 140, 160, 200, 240). */
    var carDpi: Int
        get() = prefs.getInt("car_dpi", 0)
        set(v) = prefs.edit { putInt("car_dpi", v) }

    /** Also accept head units from the network (TCP 5277, no authentication). Switched off again after one session if [headUnitServerLanOnce]. */
    var headUnitServerLan: Boolean
        get() = prefs.getBoolean("hu_server_lan", false)
        set(v) = prefs.edit { putBoolean("hu_server_lan", v) }

    /** Switch [headUnitServerLan] off once a network session starts. Off keeps it on, for openauto/Headunit Revived. */
    var headUnitServerLanOnce: Boolean
        get() = prefs.getBoolean("hu_server_lan_once", true)
        set(v) = prefs.edit { putBoolean("hu_server_lan_once", v) }

    /** Offer "Phone screen" on head unit server sessions too: the server's peer is unauthenticated, so off by default. */
    var headUnitServerMirror: Boolean
        get() = prefs.getBoolean("head_unit_server_mirror", false)
        set(v) = prefs.edit { putBoolean("head_unit_server_mirror", v) }

    /**
     * Accept head-unit connections over loopback TCP ([TcpServer.PORT]) from an Android-Auto-in-the-
     * browser bridge on this phone (webaa, paath — for cars without Android Auto, like Tesla). Any app
     * on the phone can then reach the server, so it is off by default.
     */
    var headUnitServerLocalhost: Boolean
        get() = prefs.getBoolean("hu_server_localhost", false)
        set(v) = prefs.edit { putBoolean("hu_server_localhost", v) }

    /** Connect wirelessly to bonded head units that advertise wireless Android Auto. */
    var wireless: Boolean
        get() = prefs.getBoolean("wireless", true)
        set(v) = prefs.edit { putBoolean("wireless", v) }

    /** Associate car over CompanionDeviceManager and approve car Wi-Fi via Shizuku when possible. */
    var companionWifiShizuku: Boolean
        get() = prefs.getBoolean("companion_wifi_shizuku", false)
        set(v) = prefs.edit { putBoolean("companion_wifi_shizuku", v) }

    /**
     * The wireless bootstrap's order of answers (HandshakeChoice): [HandshakeChoice.AUTO],
     * [HandshakeChoice.BUILT_IN], or [HandshakeChoice.ADAPTER].
     */
    var wirelessCompatibility: String
        get() = prefs.getString("wireless_compatibility", null) ?: HandshakeChoice.AUTO
        set(v) = prefs.edit { putString("wireless_compatibility", v) }

    val wirelessHandshakes: Map<String, WirelessHandshake>
        get() = HandshakeChoice.parse(wirelessHandshakeEntries)

    fun rememberWirelessHandshake(address: String, handshake: WirelessHandshake) {
        val entries = HandshakeChoice.remember(wirelessHandshakeEntries, address, handshake)
        prefs.edit { putString("wireless_handshakes", entries.joinToString("\n")) }
    }

    private val wirelessHandshakeEntries: List<String>
        get() = prefs.getString("wireless_handshakes", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    /**
     * Fortuner fork: the bonded device name (substring, case-insensitive) the "Connect now" button
     * dials directly over RFCOMM, the way `D:\aa-phone-side` (stage1) does — skipping AARE's normal
     * check that Android has already cached the wireless-Android-Auto UUID for that device (SDP),
     * which some adapters never do while the system's own Android Auto is disabled.
     */
    var wirelessConnectNowTarget: String
        get() = prefs.getString("wireless_connect_now_target", "") ?: ""
        set(v) = prefs.edit { putString("wireless_connect_now_target", v) }

    /**
     * Some wireless adapters (cheap aftermarket dongles especially) only complete the handshake
     * when every message matches exactly what a genuine phone sends ([WIRELESS_COMPAT_ON]); most
     * don't need that and work with AARE's normal, slightly different sequence
     * ([WIRELESS_COMPAT_OFF]). [WIRELESS_COMPAT_AUTO] (the default) works it out per adapter: it
     * starts with whichever worked with that adapter before ([wirelessProfileFor]), else a guess
     * from its Bluetooth name, tries the other when the first gets no answer, and remembers the one
     * that reaches a working session. On and Off pin one sequence for every adapter.
     */
    var wirelessCompatMode: String
        get() = prefs.getString("wireless_compat_mode", WIRELESS_COMPAT_AUTO) ?: WIRELESS_COMPAT_AUTO
        set(v) = prefs.edit { putString("wireless_compat_mode", v) }

    /**
     * The handshake that reached a working session with the head unit or adapter at this Bluetooth
     * address: true the genuine-phone one, false AARE's normal one, null if it never connected.
     */
    fun wirelessProfileFor(address: String): Boolean? =
        prefs.getStringSet("wireless_profiles", emptySet()).orEmpty().firstOrNull { it.startsWith("$address\t") }?.endsWith("\t1")

    fun rememberWirelessProfile(address: String, official: Boolean) {
        val others = prefs.getStringSet("wireless_profiles", emptySet()).orEmpty().filterNot { it.startsWith("$address\t") }
        prefs.edit { putStringSet("wireless_profiles", (others + "$address\t${if (official) 1 else 0}").toSet()) }
    }

    /** Forgets every remembered handshake: the next connection to each adapter is worked out again. */
    fun forgetWirelessProfiles() = prefs.edit { remove("wireless_profiles") }

    /** Check GitHub for a newer release and warn on the home screen. Off never touches the network. */
    var checkUpdates: Boolean
        get() = prefs.getBoolean("check_updates", true)
        set(v) = prefs.edit { putBoolean("check_updates", v) }

    // Update-check cache (see UpdateChecker): the latest release seen and its page, when we last
    // asked, and the version the user dismissed. Versions are stored without a leading "v".
    var updateLatestVersion: String?
        get() = prefs.getString("update_latest_version", null)
        set(v) = prefs.edit { putString("update_latest_version", v) }
    var updateLatestUrl: String?
        get() = prefs.getString("update_latest_url", null)
        set(v) = prefs.edit { putString("update_latest_url", v) }
    var updateLastCheckMs: Long
        get() = prefs.getLong("update_last_check_ms", 0)
        set(v) = prefs.edit { putLong("update_last_check_ms", v) }
    var updateDismissedVersion: String?
        get() = prefs.getString("update_dismissed_version", null)
        set(v) = prefs.edit { putString("update_dismissed_version", v) }

    /** Largest video height we accept from the head unit's offers (480, 720, 1080, 1440, 2160). */
    var maxVideoHeight: Int
        get() = prefs.getInt("max_video_height", 1080)
        set(v) = prefs.edit { putInt("max_video_height", v) }

    /** Prefer 60 fps configurations when the head unit offers them. */
    var prefer60fps: Boolean
        get() = prefs.getBoolean("prefer_60fps", true)
        set(v) = prefs.edit { putBoolean("prefer_60fps", v) }

    /**
     * Force H.264 video even when the head unit and phone could both do a newer codec (H.265...).
     * The newer codec is used automatically otherwise; this is the escape hatch for head units that
     * advertise one but decode it poorly.
     */
    var forceH264: Boolean
        get() = prefs.getBoolean("force_h264", false)
        set(v) = prefs.edit { putBoolean("force_h264", v) }

    /** Use Android's software H.264 encoder when H.264 is forced (for head units that choke on HW encoder). */
    var softwareH264Encoder: Boolean
        get() = prefs.getBoolean("software_h264_encoder", false)
        set(v) = prefs.edit { putBoolean("software_h264_encoder", v) }

    /** Encode at constant bitrate (CBR) when supported by the encoder. */
    var constantBitrateVideo: Boolean
        get() = prefs.getBoolean("constant_bitrate_video", false)
        set(v) = prefs.edit { putBoolean("constant_bitrate_video", v) }

    /** Apply built-in vehicles.json optIn car fixes. */
    var builtInCarFixes: Boolean
        get() = prefs.getBoolean("builtin_car_fixes", false)
        set(v) = prefs.edit { putBoolean("builtin_car_fixes", v) }

    /** Custom video bitrate in Mbps: 0 = automatic default, or 4, 8, 12, 16, 20 Mbps. */
    var videoBitrateMbps: Int
        get() = prefs.getInt("video_bitrate_mbps", 0)
        set(v) = prefs.edit { putInt("video_bitrate_mbps", v) }

    /** Where the car screen's bar goes: next to the driver ([RAIL_AUTO]), [RAIL_LEFT], [RAIL_RIGHT] or [RAIL_BOTTOM]. */
    var railPosition: String
        get() = prefs.getString("rail_position", null)
            ?: if (prefs.contains("rail_right")) (if (prefs.getBoolean("rail_right", false)) RAIL_RIGHT else RAIL_LEFT) else RAIL_AUTO
        set(v) = prefs.edit { putString("rail_position", v); remove("rail_right") }

    /** The Dusk car screen's rail starts collapsed, for more map/media width ("Side bar: Auto-hide" / "Hide side bar"). */
    var railAutoHide: Boolean
        get() = prefs.getBoolean("rail_auto_hide", false)
        set(v) = prefs.edit { putBoolean("rail_auto_hide", v) }

    /** The Dusk car screen's Home starts in Map + Music focus instead of the Full widget view. */
    var homeMapMusicDefault: Boolean
        get() = prefs.getBoolean("home_map_music_default", false)
        set(v) = prefs.edit { putBoolean("home_map_music_default", v) }

    /** How much of Dusk Home's Map + Music row the music card takes, from 0 (smallest) to 1 (largest). */
    var musicWidgetSize: Float
        get() = prefs.getFloat("music_widget_size", 0.5f)
        set(v) = prefs.edit { putFloat("music_widget_size", v) }

    /** The car screen's color theme: [STYLE_MIDNIGHT] (the default), [STYLE_AURORA], [STYLE_FOREST], [STYLE_LIGHT] or [STYLE_SPORT]. */
    var carStyle: String
        get() = prefs.getString("car_style", STYLE_MIDNIGHT) ?: STYLE_MIDNIGHT
        set(v) = prefs.edit { putString("car_style", v) }

    /**
     * The car screen's layout — independent of [carStyle]'s colors: [LAYOUT_CLASSIC] (the default,
     * AARE's original rail/dashboard/bottom-bar arrangement) or [LAYOUT_DUSK] (the restructured
     * layout from `CarUI/dusk.html`).
     */
    var carLayout: String
        get() = prefs.getString("car_layout", LAYOUT_CLASSIC) ?: LAYOUT_CLASSIC
        set(v) = prefs.edit { putString("car_layout", v) }

    /**
     * Passenger mode: ignore the car's "driving" signal, so a passenger can type a destination or
     * browse long lists while moving. The driver must not use the screen then.
     */
    var ignoreDriving: Boolean
        get() = prefs.getBoolean("ignore_driving", false)
        set(v) = prefs.edit { putBoolean("ignore_driving", v) }

    /** The weather next to the clock (from Open-Meteo, with an approximate position). */
    var showWeather: Boolean
        get() = prefs.getBoolean("show_weather", true)
        set(v) = prefs.edit { putBoolean("show_weather", v) }

    /** The next calendar event on the dashboard. */
    var showCalendar: Boolean
        get() = prefs.getBoolean("show_calendar", true)
        set(v) = prefs.edit { putBoolean("show_calendar", v) }

    /** Behind the dashboard: none, one of the built-in gradients, or [WALLPAPER_CUSTOM] (filesDir/wallpaper.jpg). */
    var wallpaper: String
        get() = prefs.getString("wallpaper", "none") ?: "none"
        set(v) = prefs.edit { putString("wallpaper", v) }

    /** Keep the car screen's bar dark even with day colors. */
    var darkBar: Boolean
        get() = prefs.getBoolean("dark_bar", false)
        set(v) = prefs.edit { putBoolean("dark_bar", v) }

    /** Car screen colors: follow the car's day/night signal ([THEME_AUTO]), or always [THEME_DARK] / [THEME_LIGHT]. */
    var carTheme: String
        get() = prefs.getString("car_theme", THEME_DARK) ?: THEME_DARK
        set(v) = prefs.edit { putString("car_theme", v) }

    /** Source for auto day/night detection: [AUTO_NIGHT_HYBRID] (default), [AUTO_NIGHT_SENSOR], [AUTO_NIGHT_CAR], or [AUTO_NIGHT_SUNSET]. */
    var autoNightSource: String
        get() = prefs.getString("auto_night_source", AUTO_NIGHT_HYBRID) ?: AUTO_NIGHT_HYBRID
        set(v) = prefs.edit { putString("auto_night_source", v) }

    /** Cockpit palette: [THEME_STYLE_OBSIDIAN], [THEME_STYLE_PORSCHE], [THEME_STYLE_AMBER], [THEME_STYLE_RACING], [THEME_STYLE_CLASSIC]. */
    var themeStyle: String
        get() = prefs.getString("theme_style", THEME_STYLE_OBSIDIAN) ?: THEME_STYLE_OBSIDIAN
        set(v) = prefs.edit { putString("theme_style", v) }

    /** Keep standalone phone apps (e.g. Google Maps, Waze, YouTube) running while vehicle is in motion. */
    var allowMovingStandalone: Boolean
        get() = prefs.getBoolean("allow_moving_standalone", true)
        set(v) = prefs.edit { putBoolean("allow_moving_standalone", v) }

    /** Stream phone audio to the car (needs the screen-capture consent for audio). */
    var carAudio: Boolean
        get() = prefs.getBoolean("car_audio", true)
        set(v) = prefs.edit { putBoolean("car_audio", v) }

    /** Connect to paired ELM327 Bluetooth OBD-II adapter to stream live engine telemetry. */
    var obdEnabled: Boolean
        get() = prefs.getBoolean("obd_enabled", true)
        set(v) = prefs.edit { putBoolean("obd_enabled", v) }

    /** Specific Bluetooth MAC address of the OBD adapter, or empty to auto-detect. */
    var obdDeviceAddress: String
        get() = prefs.getString("obd_device_address", "") ?: ""
        set(v) = prefs.edit { putString("obd_device_address", v) }

    /**
     * Switch calls to speakerphone as soon as they connect, while the car screen is up. AARE only
     * controls calls through Android's telephony; it never carries their audio itself (unlike
     * media/navigation, which it streams over its own channel), so a call's audio still goes
     * wherever the phone's normal call routing sends it. Many wireless adapters advertise a
     * Bluetooth hands-free profile with no real microphone behind it, silently swallowing the
     * other side's ability to hear the driver until speakerphone is tapped by hand; this setting
     * does that automatically instead of leaving the driver to notice and fix it mid-call.
     */
    var autoSpeakerOnCall: Boolean
        get() = prefs.getBoolean("auto_speaker_on_call", true)
        set(v) = prefs.edit { putBoolean("auto_speaker_on_call", v) }

    /** Upstream alias for [autoSpeakerOnCall] so both existing and ported code share the preference. */
    var callsOnPhoneSpeaker: Boolean
        get() = autoSpeakerOnCall
        set(v) { autoSpeakerOnCall = v }

    /** Resume media after a phone call ends when Android 12+ reports the focus loss was from a call. */
    var resumeAfterCall: Boolean
        get() = prefs.getBoolean("resume_after_call", false)
        set(v) = prefs.edit { putBoolean("resume_after_call", v) }

    /** Move calls to the car's Bluetooth hands-free link while connected (Android 12+). */
    var callsToCar: Boolean
        get() = prefs.getBoolean("calls_to_car", false)
        set(v) = prefs.edit { putBoolean("calls_to_car", v) }

    /** Custom hardware / steering wheel key remapping. */
    fun keyRemapFor(code: Int): String? = prefs.getString("key_remap_$code", null)
    fun setKeyRemap(code: Int, action: String?) {
        prefs.edit { if (action == null || action == "default") remove("key_remap_$code") else putString("key_remap_$code", action) }
    }

    /**
     * The phone's own Bluetooth MAC, for the car's in-session pairing handshake. Android hides it
     * from apps on most devices, and some head units withhold the projected screen until they know
     * which phone is connected, so the user can set it (Settings > About phone > Status). Empty: try
     * to read it, else skip.
     */
    var phoneBluetoothAddress: String
        get() = prefs.getString("phone_bt_address", "") ?: ""
        set(v) = prefs.edit { putString("phone_bt_address", v) }

    /** Capture car audio through su (a rooted phone), once the user has allowed it in the audio settings. */
    var rootAudio: Boolean
        get() = prefs.getBoolean("root_audio", false)
        set(v) = prefs.edit { putBoolean("root_audio", v) }

    /** Unified root permission across audio, launcher, assistant, and location. */
    var rootAllowed: Boolean
        get() = prefs.getBoolean("root_allowed", prefs.getBoolean("root_audio", false))
        set(v) = prefs.edit { putBoolean("root_allowed", v); remove("root_audio") }

    var mutePhoneWhileCapturing: Boolean
        get() = prefs.getBoolean("mute_phone_capturing", false)
        set(v) = prefs.edit { putBoolean("mute_phone_capturing", v) }

    var keepNotificationsWhileCapturing: Boolean
        get() = prefs.getBoolean("keep_notifications_capturing", false)
        set(v) = prefs.edit { putBoolean("keep_notifications_capturing", v) }

    var carAudioFullVolume: Boolean
        get() = prefs.getBoolean("car_audio_full_volume", false)
        set(v) = prefs.edit { putBoolean("car_audio_full_volume", v) }

    var carAudioFullVolumeLeft: Boolean
        get() = prefs.getBoolean("car_audio_full_volume_left", false)
        set(v) = prefs.edit { putBoolean("car_audio_full_volume_left", v) }

    var carMicForPhoneApps: Boolean
        get() = prefs.getBoolean("car_mic_for_phone_apps", true)
        set(v) = prefs.edit { putBoolean("car_mic_for_phone_apps", v) }

    var autoPairCarBluetooth: Boolean
        get() = prefs.getBoolean("auto_pair_car_bluetooth", false)
        set(v) = prefs.edit { putBoolean("auto_pair_car_bluetooth", v) }

    fun settleDefaults() {
        if (prefs.contains("defaults_settled")) return
        val fresh = prefs.all.isEmpty()
        prefs.edit {
            if (!prefs.contains("car_audio_full_volume")) putBoolean("car_audio_full_volume", fresh)
            putBoolean("defaults_settled", true)
        }
    }

    var captureRefusals: Map<CaptureMethod, net.prototux.aare.audio.CaptureStatus.Refusal>
        get() = net.prototux.aare.audio.CaptureStatus.decode(prefs.getString("capture_refusals", null))
        set(v) = prefs.edit { if (v.isEmpty()) remove("capture_refusals") else putString("capture_refusals", net.prototux.aare.audio.CaptureStatus.encode(v)) }

    var forcedCaptureMethod: CaptureMethod?
        get() = prefs.getString(CAPTURE_METHOD_KEY, null)?.let { name -> CaptureMethod.entries.firstOrNull { it.name == name } }
        set(v) = prefs.edit { if (v == null) remove(CAPTURE_METHOD_KEY) else putString(CAPTURE_METHOD_KEY, v.name) }

    var assistantOnCarScreen: Boolean
        get() = prefs.getBoolean("assistant_on_car_screen", false)
        set(v) = prefs.edit { putBoolean("assistant_on_car_screen", v) }

    var assistantStopStyle: String
        get() = prefs.getString("assistant_stop", ASSISTANT_STOP_VOICE_BUTTON) ?: ASSISTANT_STOP_VOICE_BUTTON
        set(v) = prefs.edit { putString("assistant_stop", v) }

    var assistantLinks: Boolean
        get() = prefs.getBoolean("assistant_links", false)
        set(v) = prefs.edit { putBoolean("assistant_links", v) }

    /**
     * Package of the assistant the steering-wheel voice button opens (a car app such as Lapin, or a
     * phone assistant); null = follow the phone's default digital assistant.
     */
    var assistantPackage: String?
        get() = prefs.getString("assistant_pkg", null)
        set(v) = prefs.edit { if (v == null) remove("assistant_pkg") else putString("assistant_pkg", v) }

    /** Offer "Phone screen" in the car: the phone's own screen, for apps AARE can't host (Google Maps, Waze). */
    var phoneScreen: Boolean
        get() = prefs.getBoolean("phone_screen", false)
        set(v) = prefs.edit { putBoolean("phone_screen", v) }

    /**
     * Launch ordinary phone apps on the car screen (NewPipe, emulators, a browser…): a parked-only,
     * opt-in convenience that needs root or Shizuku. These apps are not Android Auto apps; AARE
     * mirrors their normal phone UI and injects the car's touches, so it is paused while driving.
     */
    var standaloneApps: Boolean
        get() = prefs.getBoolean("standalone_apps", false)
        set(v) = prefs.edit { putBoolean("standalone_apps", v) }

    /** The packages the user allows onto the car screen (see [standaloneApps]). */
    var standaloneAppPackages: Set<String>
        get() = prefs.getStringSet("standalone_app_pkgs", emptySet()) ?: emptySet()
        set(v) = prefs.edit { putStringSet("standalone_app_pkgs", HashSet(v)) }
    /** Show a web browser (a WebView) on the car screen. Off by default; paused while driving. */
    var browser: Boolean
        get() = prefs.getBoolean("browser", false)
        set(v) = prefs.edit { putBoolean("browser", v) }

    /** The page the car browser opens. */
    var browserUrl: String
        get() = prefs.getString("browser_url", BROWSER_DEFAULT_URL) ?: BROWSER_DEFAULT_URL
        set(v) = prefs.edit { putString("browser_url", v) }
    /** Also show the car data (speed, sensors…) as an app on the car screen, for diagnostics. */
    var carDataApp: Boolean
        get() = prefs.getBoolean("car_data_app", false)
        set(v) = prefs.edit { putBoolean("car_data_app", v) }
    /** Where the user dragged the in-call bar on the car screen (px offset from the top centre). */
    var callBarOffsetX: Float
        get() = prefs.getFloat("call_bar_x", 0f)
        set(v) = prefs.edit { putFloat("call_bar_x", v) }
    var callBarOffsetY: Float
        get() = prefs.getFloat("call_bar_y", 0f)
        set(v) = prefs.edit { putFloat("call_bar_y", v) }

    /** Keep standalone apps active when Android links their display to the phone display. */
    var standaloneKeepScreenAwake: Boolean
        get() = prefs.getBoolean("standalone_keep_screen_awake", false)
        set(v) = prefs.edit { putBoolean("standalone_keep_screen_awake", v) }

    /** While connected, the car's GPS becomes the phone's location (needs AARE as mock location app). */
    var carGpsForPhone: Boolean
        get() = prefs.getBoolean("car_gps", true)
        set(v) = prefs.edit { putBoolean("car_gps", v) }

    var locationForCarApps: Boolean
        get() = prefs.getBoolean("location_for_car_apps", true)
        set(v) = prefs.edit { putBoolean("location_for_car_apps", v) }

    var locationOnInCar: Boolean
        get() = prefs.getBoolean("location_on_in_car", false)
        set(v) = prefs.edit { putBoolean("location_on_in_car", v) }

    var locationOffAfterCar: Boolean
        get() = prefs.getBoolean("location_off_after_car", false)
        set(v) = prefs.edit { putBoolean("location_off_after_car", v) }

    var locationOffAlways: Boolean
        get() = prefs.getBoolean("location_off_always", false)
        set(v) = prefs.edit { putBoolean("location_off_always", v) }

    var pauseWhileRecording: Boolean
        get() = prefs.getBoolean("pause_while_recording", false)
        set(v) = prefs.edit { putBoolean("pause_while_recording", v) }

    var mutedMessageApps: Set<String>
        get() = prefs.getStringSet("muted_message_apps", emptySet()).orEmpty()
        set(v) = prefs.edit { putStringSet("muted_message_apps", HashSet(v)) }

    var voiceReply: Boolean
        get() = prefs.getBoolean("voice_reply", false)
        set(v) = prefs.edit { putBoolean("voice_reply", v) }

    var carKeysSeen: Map<Int, String>
        get() = CarKeyMapCodec.decode(prefs.getStringSet("car_keys_seen", emptySet()).orEmpty())
        set(v) = prefs.edit { putStringSet("car_keys_seen", CarKeyMapCodec.encode(v)) }

    fun rememberCarKey(code: Int, name: String) {
        val seen = carKeysSeen
        if (seen[code] == name) return
        carKeysSeen = seen + (code to name)
    }

    var carKeyMap: Map<Int, String>
        get() = CarKeyMapCodec.decode(prefs.getStringSet("car_key_map", emptySet()).orEmpty())
        set(v) = prefs.edit { putStringSet("car_key_map", CarKeyMapCodec.encode(v)) }

    var lastHeadUnit: String?
        get() = prefs.getString("last_head_unit", null)
        set(v) = prefs.edit { putString("last_head_unit", v) }

    var carChrome: String
        get() = prefs.getString("car_chrome", CHROME_AUTO) ?: CHROME_AUTO
        set(v) = prefs.edit { putString("car_chrome", v) }

    /** Start the last media app playing when the car connects. */
    var resumeMedia: Boolean
        get() = prefs.getBoolean("resume_media", false)
        set(v) = prefs.edit { putBoolean("resume_media", v) }

    /** Show incoming messages as banners on the car screen. */
    var messageBanners: Boolean
        get() = prefs.getBoolean("message_banners", true)
        set(v) = prefs.edit { putBoolean("message_banners", v) }

    /** Also show messages from group conversations. */
    var groupMessages: Boolean
        get() = prefs.getBoolean("group_messages", true)
        set(v) = prefs.edit { putBoolean("group_messages", v) }

    /** Do Not Disturb (priority only) while connected to the car. */
    var dndWhileDriving: Boolean
        get() = prefs.getBoolean("dnd_driving", false)
        set(v) = prefs.edit { putBoolean("dnd_driving", v) }

    /** Answer people who write while connected, once per conversation per drive. */
    var autoReply: Boolean
        get() = prefs.getBoolean("auto_reply", false)
        set(v) = prefs.edit { putBoolean("auto_reply", v) }

    /** The default is resolved on read and never stored, so it follows the phone's language. */
    var autoReplyText: String
        get() = prefs.getString("auto_reply_text", null)?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.msg_autoreply_default)
        set(v) = prefs.edit { putString("auto_reply_text", v) }

    /** Read incoming messages aloud as they arrive. */
    var readMessagesAloud: Boolean
        get() = prefs.getBoolean("read_messages", false)
        set(v) = prefs.edit { putBoolean("read_messages", v) }

    /** Cars AARE connected to: name to the last connection time (ms). */
    val knownCars: Map<String, Long>
        get() = prefs.getStringSet("known_cars", emptySet()).orEmpty().mapNotNull { e ->
            val i = e.lastIndexOf('\t')
            if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1).toLongOrNull() ?: 0L)
        }.toMap()

    fun rememberCar(name: String) {
        if (name.isBlank()) return
        val cars = knownCars + (name to System.currentTimeMillis())
        prefs.edit { putStringSet("known_cars", cars.map { (n, t) -> "$n\t$t" }.toSet()) }
    }

    fun forgetCar(name: String) {
        prefs.edit { putStringSet("known_cars", (knownCars - name).map { (n, t) -> "$n\t$t" }.toSet()) }
    }

    /** Last navigation and media apps used, restored on the next connection. */
    var lastNavApp: String?
        get() = prefs.getString("last_nav", null)
        set(v) = prefs.edit { putString("last_nav", v) }
    var lastMediaApp: String?
        get() = prefs.getString("last_media", null)
        set(v) = prefs.edit { putString("last_media", v) }

    /** The car launcher's order: app keys (package names, or the built-in apps' ids), first first. */
    var appOrder: List<String>
        get() = prefs.getString("app_order", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()
        set(v) = prefs.edit { putString("app_order", v.joinToString("\n")) }

    /** Runtime permissions setup has asked for at least once, to tell a dismissed dialog from a refusal for good. */
    var requestedPermissions: Set<String>
        get() = prefs.getStringSet("requested_permissions", emptySet()) ?: emptySet()
        set(v) = prefs.edit { putStringSet("requested_permissions", v) }

    /** Apps hidden from the car launcher. */
    var hiddenApps: Set<String>
        get() = prefs.getStringSet("hidden_apps", emptySet()) ?: emptySet()
        set(v) = prefs.edit { putStringSet("hidden_apps", v) }

    /** Stable random id sent to head units so they recognise this phone. */
    val instanceId: String
        get() = prefs.getString("instance_id", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("instance_id", it) } }

    /** Index of the certificate to offer first (rotates after a head unit rejects one). */
    var certificateIndex: Int
        get() = prefs.getInt("cert_index", 0)
        set(v) = prefs.edit { putInt("cert_index", v) }

    /**
     * Let [net.prototux.aare.cert.CertificateAutoUpdate] fetch and import a newer Android Auto
     * certificate on its own, once one is published, instead of waiting for a head unit to reject
     * the old one or for the user to tap Download in Advanced.
     */
    var autoUpdateCert: Boolean
        get() = prefs.getBoolean("auto_update_cert", true)
        set(v) = prefs.edit { putBoolean("auto_update_cert", v) }

    /** [net.prototux.aare.cert.CertificateAutoUpdate]'s check cache: when it last asked, at most once a day. */
    var certAutoCheckLastMs: Long
        get() = prefs.getLong("cert_auto_check_last_ms", 0)
        set(v) = prefs.edit { putLong("cert_auto_check_last_ms", v) }

    /**
     * The certificate entry name the user has already seen an "expires soon, no update found"
     * warning for (see [net.prototux.aare.cert.CertificateAutoUpdate]); the warning stays quiet for
     * that exact certificate and comes back only once a different one is the one running out.
     */
    var certExpiryWarningDismissedFor: String?
        get() = prefs.getString("cert_expiry_warning_dismissed_for", null)
        set(v) = prefs.edit { if (v == null) remove("cert_expiry_warning_dismissed_for") else putString("cert_expiry_warning_dismissed_for", v) }

    var mediaVideo: Boolean
        get() = prefs.getBoolean("media_video", false)
        set(v) = prefs.edit { putBoolean("media_video", v) }

    var nowPlayingVisual: String
        get() = prefs.getString("now_playing_visual", VISUAL_OFF) ?: VISUAL_OFF
        set(v) = prefs.edit { putString("now_playing_visual", v) }

    var visualizerFullScreen: Boolean
        get() = prefs.getBoolean("visualizer_full_screen", false)
        set(v) = prefs.edit { putBoolean("visualizer_full_screen", v) }

    var visualizerColors: String
        get() = prefs.getString("visualizer_colors", VISUAL_COLORS_SPECTRAL) ?: VISUAL_COLORS_SPECTRAL
        set(v) = prefs.edit { putString("visualizer_colors", v) }

    var visualizerBars: String
        get() = if (prefs.getString("visualizer_bars", null) == VISUAL_BARS_SQUARE) VISUAL_BARS_SQUARE else VISUAL_BARS_ROUNDED
        set(v) = prefs.edit { putString("visualizer_bars", v) }

    var visualizerOpacityPct: Int
        get() = prefs.getInt("visualizer_opacity_pct", 100).coerceIn(VISUAL_OPACITY_MIN, 100)
        set(v) = prefs.edit { putInt("visualizer_opacity_pct", v.coerceIn(VISUAL_OPACITY_MIN, 100)) }

    var visualizerOnCard: Boolean
        get() = prefs.getBoolean("visualizer_on_card", nowPlayingVisual != VISUAL_OFF)
        set(v) = prefs.edit { putBoolean("visualizer_on_card", v) }

    var visualizerPeaks: Boolean
        get() = prefs.getBoolean("visualizer_peaks", true)
        set(v) = prefs.edit { putBoolean("visualizer_peaks", v) }

    var visualizerFall: String
        get() = prefs.getString("visualizer_fall", VISUAL_FALL_NORMAL) ?: VISUAL_FALL_NORMAL
        set(v) = prefs.edit { putString("visualizer_fall", v) }

    var visualizerArtBackground: Boolean
        get() = prefs.getBoolean("visualizer_art_background", true)
        set(v) = prefs.edit { putBoolean("visualizer_art_background", v) }

    var visualizerDelayMs: Int
        get() = prefs.getInt("visualizer_delay_ms", 0).coerceIn(VISUAL_DELAY_MIN_MS, VISUAL_DELAY_MAX_MS)
        set(v) = prefs.edit { putInt("visualizer_delay_ms", v.coerceIn(VISUAL_DELAY_MIN_MS, VISUAL_DELAY_MAX_MS)) }

    companion object {
        const val BROWSER_DEFAULT_URL = "https://duckduckgo.com/"
        const val RAIL_AUTO = "auto"
        const val RAIL_LEFT = "left"
        const val RAIL_RIGHT = "right"
        const val RAIL_BOTTOM = "bottom"
        const val THEME_AUTO = "auto"
        const val THEME_DARK = "dark"
        const val THEME_LIGHT = "light"
        const val AUTO_NIGHT_HYBRID = "hybrid"
        const val AUTO_NIGHT_SENSOR = "sensor"
        const val AUTO_NIGHT_CAR = "car"
        const val AUTO_NIGHT_SUNSET = "sunset"
        const val THEME_STYLE_OBSIDIAN = "obsidian"
        const val THEME_STYLE_PORSCHE = "porsche"
        const val THEME_STYLE_AMBER = "amber"
        const val THEME_STYLE_RACING = "racing"
        const val THEME_STYLE_CLASSIC = "classic"
        const val STYLE_AUTO = "auto"
        const val STYLE_CARPLAY = "carplay"
        const val STYLE_MIDNIGHT = "midnight"
        const val STYLE_AURORA = "aurora"
        const val STYLE_FOREST = "forest"
        const val STYLE_LIGHT = "light"
        const val STYLE_SPORT = "sport"
        const val STYLE_DUSK = "dusk"
        /** [carLayout]: AARE's original rail/dashboard/bottom-bar arrangement (the default). */
        const val LAYOUT_CLASSIC = "classic"
        /** [carLayout]: the restructured layout from `CarUI/dusk.html`. */
        const val LAYOUT_DUSK = "dusk_layout"
        const val WALLPAPER_CUSTOM = "custom"
        /** The user's wallpaper photo, in the app's files. */
        const val WALLPAPER_FILE = "wallpaper.jpg"
        /** [wirelessCompatMode]: guess from the adapter's Bluetooth name (the default). */
        const val WIRELESS_COMPAT_AUTO = "auto"
        /** [wirelessCompatMode]: always send the exact message order/certificate/version echo a genuine phone uses. */
        const val WIRELESS_COMPAT_ON = "on"
        /** [wirelessCompatMode]: always use AARE's normal sequence. */
        const val WIRELESS_COMPAT_OFF = "off"
        const val WIRELESS_KEY = "wireless"
        const val CAR_AUDIO_KEY = "car_audio"
        const val CAPTURE_METHOD_KEY = "capture_method"
        const val ASSISTANT_STOP_VOICE_BUTTON = "voice_button"
        const val ASSISTANT_STOP_RED_RESTART = "red_restart"
        const val ASSISTANT_STOP_RED_STOP = "red_stop"
        const val CHROME_AUTO = "auto"
        const val CHROME_SHOW = "show"
        const val CHROME_HIDE = "hide"
        const val VISUAL_OFF = "off"
        const val VISUAL_SPECTRUM = "spectrum"
        const val VISUAL_COLORS_SPECTRAL = "spectral"
        const val VISUAL_COLORS_SYSTEM = "system"
        const val VISUAL_BARS_ROUNDED = "rounded"
        const val VISUAL_BARS_SQUARE = "square"
        const val VISUAL_OPACITY_MIN = 30
        const val VISUAL_FALL_SLOW = "slow"
        const val VISUAL_FALL_NORMAL = "normal"
        const val VISUAL_FALL_FAST = "fast"
        const val VISUAL_DELAY_MIN_MS = -50
        const val VISUAL_DELAY_MAX_MS = 200
        const val VISUAL_DELAY_STEP_MS = 10
    }

    fun registerListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.registerOnSharedPreferenceChangeListener(l)
    fun unregisterListener(l: SharedPreferences.OnSharedPreferenceChangeListener) = prefs.unregisterOnSharedPreferenceChangeListener(l)
}
