package app.sahayak.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.sahayak.capabilities.PickKind
import kotlinx.coroutines.launch

/**
 * Shared host for the full app and the quick sheet: owns the permission and picker launchers
 * and forwards their results to the ViewModel.
 */
abstract class AssistantHostActivity : ComponentActivity() {
    protected val vm: AssistantViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionResult(it) }
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onMicPermissionResult(it) }
    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(it) }
    private val docPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { vm.onPicked(it) }
    /** System contact picker for a phone number: grants temporary access to the picked row only. */
    private val contactPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res -> vm.onPicked(res.data?.data) }

    protected fun hasMic() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @Composable protected abstract fun Content()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // No grey system scrim behind the 3-button bar: the page colour runs to the bottom edge.
        if (android.os.Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        super.onCreate(savedInstanceState)
        VaaniJob.schedule(this)
        setContent { Content() }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                vm.requests.collect { r ->
                    when (r) {
                        null -> Unit
                        is UiRequest.Permission -> permissionLauncher.launch(r.permission)
                        UiRequest.MicPermission -> micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        is UiRequest.Picker -> when (r.kind) {
                            PickKind.PHOTO -> photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            PickKind.DOCUMENT_ANY -> docPicker.launch(arrayOf("*/*"))
                            PickKind.DOCUMENT_PDF -> docPicker.launch(arrayOf("application/pdf"))
                            PickKind.CONTACT_PHONE -> runCatching {
                                contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                            }.onFailure { vm.onPicked(null) }
                        }
                    }
                    if (r != null) vm.requests.value = null
                }
            }
        }
        if (savedInstanceState == null) handleExternal(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleExternal(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.container().speechOut.init() // released by onTrimMemory while in the background
        app.sahayak.quickaccess.BubbleService.hide(true)
        vm.refreshRecognition()
        // While this screen is in front, "बिल्लू …" comes straight here (and interrupts बिल्लू's talking).
        app.sahayak.speech.WakeHandoff.consumer = wakeConsumer
    }

    private val wakeConsumer: (app.sahayak.speech.WakeUtterance) -> Unit = { u -> vm.onWakeUtterance(u) }

    override fun onPause() {
        if (!isChangingConfigurations) vm.interruptVoice() else vm.cancelVoiceRetry()
        super.onPause()
        if (app.sahayak.speech.WakeHandoff.consumer === wakeConsumer) app.sahayak.speech.WakeHandoff.consumer = null
        app.sahayak.quickaccess.BubbleService.hide(false)
    }

    /** Only a fixed set of actions is honoured; extras from other apps are ignored. */
    protected open fun handleExternal(i: Intent?) {
        val action = i?.action ?: return
        if (action == Intent.ACTION_MAIN) return
        vm.onExternalAction(action, hasMic())
    }
}

class MainActivity : AssistantHostActivity() {
    @Composable override fun Content() = SahayakApp(vm, hasMic = ::hasMic)
}
