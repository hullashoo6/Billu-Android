package app.sahayak.capabilities

import android.content.Intent
import android.net.Uri
import app.sahayak.engine.ChoiceOption
import app.sahayak.engine.Command
import app.sahayak.engine.result.ExecutionResult

enum class PickKind { PHOTO, DOCUMENT_ANY, DOCUMENT_PDF, CONTACT_PHONE }

enum class UiDestination { SETTINGS, COMMANDS, ALIASES, NOTES }

/** What executing a command led to. Anything other than [Done] needs the UI to continue the flow. */
sealed interface Outcome {
    data class Done(val result: ExecutionResult) : Outcome
    /** A runtime permission is needed; the command is retried once if the user grants it. */
    data class NeedPermission(val permission: String, val rationale: String, val command: Command, val fallback: Outcome? = null) : Outcome
    /** A special-access screen must be opened in system settings; the user returns and asks again. */
    data class NeedSpecialAccess(val intent: Intent, val explanation: String) : Outcome
    data class NeedChoice(val command: Command, val slot: String, val options: List<ChoiceOption>, val question: String) : Outcome
    data class NeedConfirmation(val command: Command, val question: String) : Outcome
    data class NeedPicker(val kind: PickKind, val command: Command, val announce: String) : Outcome
    data class Navigate(val to: UiDestination, val message: String) : Outcome
}

/** Hooks the executor needs from the foreground UI. */
interface UiHost {
    fun stopSpeaking()
    fun speechRate(delta: Float): Float
    fun lastSpoken(): String?
}

data class PickedItem(val kind: PickKind, val uri: Uri?)
