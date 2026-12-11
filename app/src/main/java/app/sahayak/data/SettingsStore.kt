package app.sahayak.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** User preferences. Versioned via [SettingsStore.SCHEMA]; unknown/missing keys fall back to safe defaults. */
data class AssistantSettings(
    val speakResponses: Boolean = true,
    val speechRate: Float = 0.95f,
    /** Voice pitch: 1.0 is the voice's natural pitch. */
    val voicePitch: Float = SettingsStore.DEFAULT_PITCH,
    /** बिल्लू's natural on-device voice (neural). Off = the phone's own text-to-speech voice. */
    val naturalVoice: Boolean = true,
    /** Exact TTS voice name chosen by the user; empty = pick the best offline Hindi voice automatically. */
    val voiceName: String = "",
    /** Off by default: on-device recognition only. When on, the phone's normal recogniser may use internet. */
    val allowOnlineRecognizer: Boolean = false,
    /** Off by default: calls open the dialer; when on, a confirmed call is placed directly. */
    val directCalling: Boolean = false,
    val keepHistory: Boolean = false,
    val homeAddress: String = "",
    val officeAddress: String = "",
    val onboardingDone: Boolean = false,
    /** Floating cat button over other apps (needs "display over other apps"). Off until the user turns it on. */
    val bubbleEnabled: Boolean = false,
    /** Spoken "tap here" guidance and pointing when the user seems stuck. */
    val tapGuidance: Boolean = true,
    /** Listen for "बिल्लू" while the screen is on and unlocked. Off until the user turns it on. */
    val wakeWordEnabled: Boolean = false,
    /** Selected 3D cat appearance: ginger, silver, tuxedo, brown-tabby. */
    val characterId: String = "ginger",
)

class SettingsStore(private val context: Context) {
    private object K {
        val SCHEMA = intPreferencesKey("schema")
        val SPEAK = booleanPreferencesKey("speak_responses")
        val RATE = floatPreferencesKey("speech_rate")
        val PITCH = floatPreferencesKey("voice_pitch")
        val VOICE = stringPreferencesKey("voice_name")
        val ONLINE_ASR = booleanPreferencesKey("allow_online_recognizer")
        val DIRECT_CALL = booleanPreferencesKey("direct_calling")
        val HISTORY = booleanPreferencesKey("keep_history")
        val HOME = stringPreferencesKey("home_address")
        val OFFICE = stringPreferencesKey("office_address")
        val ONBOARDED = booleanPreferencesKey("onboarding_done")
        val BUBBLE = booleanPreferencesKey("bubble_enabled")
        val GUIDE = booleanPreferencesKey("tap_guidance")
        val NATURAL = booleanPreferencesKey("natural_voice")
        val WAKE = booleanPreferencesKey("wake_word")
        val CHAR_ID = stringPreferencesKey("character_id")
    }

    private fun read(p: Preferences) = AssistantSettings(
        speakResponses = p[K.SPEAK] ?: true,
        speechRate = (p[K.RATE] ?: 0.95f).coerceIn(0.5f, 1.6f),
        // Schema 3 raised the default pitch (user asked for a cuter voice); an old untouched default moves up too.
        voicePitch = (p[K.PITCH]?.let { if ((p[K.SCHEMA] ?: 0) < 3 && it == 1.25f) DEFAULT_PITCH else it } ?: DEFAULT_PITCH).coerceIn(0.6f, 1.7f),
        naturalVoice = p[K.NATURAL] ?: true,
        voiceName = p[K.VOICE] ?: "",
        allowOnlineRecognizer = p[K.ONLINE_ASR] ?: false,
        directCalling = p[K.DIRECT_CALL] ?: false,
        keepHistory = p[K.HISTORY] ?: false,
        homeAddress = p[K.HOME] ?: "",
        officeAddress = p[K.OFFICE] ?: "",
        onboardingDone = p[K.ONBOARDED] ?: false,
        bubbleEnabled = p[K.BUBBLE] ?: false,
        tapGuidance = p[K.GUIDE] ?: true,
        wakeWordEnabled = p[K.WAKE] ?: false,
        characterId = p[K.CHAR_ID] ?: "ginger",
    )

    private fun write(p: MutablePreferences, n: AssistantSettings) {
        p[K.SCHEMA] = SCHEMA
        p[K.SPEAK] = n.speakResponses
        p[K.RATE] = n.speechRate.coerceIn(0.5f, 1.6f)
        p[K.PITCH] = n.voicePitch.coerceIn(0.6f, 1.7f)
        p[K.VOICE] = n.voiceName.take(200)
        p[K.ONLINE_ASR] = n.allowOnlineRecognizer
        p[K.DIRECT_CALL] = n.directCalling
        p[K.HISTORY] = n.keepHistory
        p[K.HOME] = n.homeAddress.take(300)
        p[K.OFFICE] = n.officeAddress.take(300)
        p[K.ONBOARDED] = n.onboardingDone
        p[K.BUBBLE] = n.bubbleEnabled
        p[K.GUIDE] = n.tapGuidance
        p[K.NATURAL] = n.naturalVoice
        p[K.WAKE] = n.wakeWordEnabled
        p[K.CHAR_ID] = n.characterId
    }

    val flow: Flow<AssistantSettings> = context.dataStore.data.map { read(it) }

    suspend fun current(): AssistantSettings = flow.first()

    suspend fun update(transform: (AssistantSettings) -> AssistantSettings) {
        context.dataStore.edit { p -> write(p, transform(read(p))) }
    }

    suspend fun reset() { context.dataStore.edit { it.clear() } }

    companion object {
        const val SCHEMA = 3
        /** Cute, childlike default for बिल्लू's natural voice (was 1.25 before schema 3). */
        const val DEFAULT_PITCH = 1.4f
    }
}
