package app.sahayak.data

import android.content.Context
import androidx.datastore.core.DataStore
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

/** User preferences. Versioned via [SCHEMA]; unknown/missing keys fall back to safe defaults. */
data class AssistantSettings(
    val speakResponses: Boolean = true,
    val speechRate: Float = 0.9f,
    /** Off by default: on-device recognition only. When on, the phone's normal recogniser may use internet. */
    val allowOnlineRecognizer: Boolean = false,
    /** Off by default: calls open the dialer; when on, a confirmed call is placed directly. */
    val directCalling: Boolean = false,
    val keepHistory: Boolean = false,
    val homeAddress: String = "",
    val officeAddress: String = "",
    val onboardingDone: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private object K {
        val SCHEMA = intPreferencesKey("schema")
        val SPEAK = booleanPreferencesKey("speak_responses")
        val RATE = floatPreferencesKey("speech_rate")
        val ONLINE_ASR = booleanPreferencesKey("allow_online_recognizer")
        val DIRECT_CALL = booleanPreferencesKey("direct_calling")
        val HISTORY = booleanPreferencesKey("keep_history")
        val HOME = stringPreferencesKey("home_address")
        val OFFICE = stringPreferencesKey("office_address")
        val ONBOARDED = booleanPreferencesKey("onboarding_done")
    }

    val flow: Flow<AssistantSettings> = context.dataStore.data.map { p ->
        AssistantSettings(
            speakResponses = p[K.SPEAK] ?: true,
            speechRate = (p[K.RATE] ?: 0.9f).coerceIn(0.5f, 1.6f),
            allowOnlineRecognizer = p[K.ONLINE_ASR] ?: false,
            directCalling = p[K.DIRECT_CALL] ?: false,
            keepHistory = p[K.HISTORY] ?: false,
            homeAddress = p[K.HOME] ?: "",
            officeAddress = p[K.OFFICE] ?: "",
            onboardingDone = p[K.ONBOARDED] ?: false,
        )
    }

    suspend fun current(): AssistantSettings = flow.first()

    suspend fun update(transform: (AssistantSettings) -> AssistantSettings) {
        context.dataStore.edit { p ->
            val cur = AssistantSettings(
                speakResponses = p[K.SPEAK] ?: true, speechRate = p[K.RATE] ?: 0.9f,
                allowOnlineRecognizer = p[K.ONLINE_ASR] ?: false, directCalling = p[K.DIRECT_CALL] ?: false,
                keepHistory = p[K.HISTORY] ?: false, homeAddress = p[K.HOME] ?: "", officeAddress = p[K.OFFICE] ?: "",
                onboardingDone = p[K.ONBOARDED] ?: false,
            )
            val n = transform(cur)
            p[K.SCHEMA] = SCHEMA
            p[K.SPEAK] = n.speakResponses
            p[K.RATE] = n.speechRate.coerceIn(0.5f, 1.6f)
            p[K.ONLINE_ASR] = n.allowOnlineRecognizer
            p[K.DIRECT_CALL] = n.directCalling
            p[K.HISTORY] = n.keepHistory
            p[K.HOME] = n.homeAddress.take(300)
            p[K.OFFICE] = n.officeAddress.take(300)
            p[K.ONBOARDED] = n.onboardingDone
        }
    }

    suspend fun reset() { context.dataStore.edit { it.clear() } }

    companion object { const val SCHEMA = 1 }
}
