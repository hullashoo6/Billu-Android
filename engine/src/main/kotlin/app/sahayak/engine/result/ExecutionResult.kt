package app.sahayak.engine.result

/**
 * Outcome of executing one command. The distinction between "done and verified",
 * "handed to another app" and "the user must finish it" is fundamental to product trust:
 * the assistant must never claim it did something it only started.
 */
enum class ExecutionStatus {
    COMPLETED_AND_VERIFIED,
    COMPLETED_UNVERIFIED,
    DELEGATED_TO_APPLICATION,
    AWAITING_USER_CONFIRMATION,
    AWAITING_PERMISSION,
    USER_ACTION_REQUIRED,
    PARTIALLY_COMPLETED,
    UNSUPPORTED_ON_DEVICE,
    APPLICATION_NOT_INSTALLED,
    AMBIGUOUS_COMMAND,
    FAILED,
    CANCELLED,
    TIMED_OUT;

    val isSuccess: Boolean get() = this == COMPLETED_AND_VERIFIED || this == COMPLETED_UNVERIFIED || this == DELEGATED_TO_APPLICATION
}

/** Stable error codes (never renumber; logs and tests refer to them). */
enum class ErrorCode {
    MICROPHONE_PERMISSION_DENIED, OFFLINE_RECOGNITION_UNAVAILABLE, HINDI_MODEL_UNAVAILABLE, SPEECH_RECOGNITION_TIMEOUT,
    SPEECH_NOT_UNDERSTOOD, TTS_UNAVAILABLE, UNKNOWN_INTENT, AMBIGUOUS_INTENT, MISSING_REQUIRED_ENTITY, AMBIGUOUS_CONTACT,
    APP_NOT_INSTALLED, NO_INTENT_HANDLER, CAPABILITY_UNAVAILABLE, ANDROID_VERSION_RESTRICTED, OEM_RESTRICTED,
    PERMISSION_DENIED, USER_CONFIRMATION_REQUIRED, EXECUTION_FAILED, VERIFICATION_UNAVAILABLE, VERIFICATION_FAILED,
    COMMAND_CANCELLED, COMMAND_TIMEOUT, CONTACT_NOT_FOUND, HARDWARE_UNAVAILABLE,
}

data class ExecutionResult(
    val status: ExecutionStatus,
    /** What the assistant says and shows, in simple Hindi. */
    val message: String,
    val error: ErrorCode? = null,
    /** Sanitised technical detail for diagnostics; never contains personal data. */
    val diagnostic: String? = null,
) {
    companion object {
        fun verified(msg: String) = ExecutionResult(ExecutionStatus.COMPLETED_AND_VERIFIED, msg)
        fun unverified(msg: String) = ExecutionResult(ExecutionStatus.COMPLETED_UNVERIFIED, msg)
        fun delegated(msg: String) = ExecutionResult(ExecutionStatus.DELEGATED_TO_APPLICATION, msg)
        fun userAction(msg: String) = ExecutionResult(ExecutionStatus.USER_ACTION_REQUIRED, msg)
        fun failed(msg: String, code: ErrorCode = ErrorCode.EXECUTION_FAILED, diag: String? = null) =
            ExecutionResult(ExecutionStatus.FAILED, msg, code, diag)
        fun unsupported(msg: String, code: ErrorCode = ErrorCode.CAPABILITY_UNAVAILABLE) =
            ExecutionResult(ExecutionStatus.UNSUPPORTED_ON_DEVICE, msg, code)
        fun notInstalled(msg: String) = ExecutionResult(ExecutionStatus.APPLICATION_NOT_INSTALLED, msg, ErrorCode.APP_NOT_INSTALLED)
        fun needsPermission(msg: String) = ExecutionResult(ExecutionStatus.AWAITING_PERMISSION, msg, ErrorCode.PERMISSION_DENIED)
    }
}
