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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import app.sahayak.capabilities.PickKind
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: AssistantViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onPermissionResult(it) }
    private val micLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.onMicPermissionResult(it) }
    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { vm.onPicked(it) }
    private val docPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { vm.onPicked(it) }
    /** System contact picker for a phone number: grants temporary access to the picked row only. */
    private val contactPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res -> vm.onPicked(res.data?.data) }

    private fun hasMic() = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { SahayakApp(vm, hasMic = ::hasMic) }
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
        vm.refreshRecognition()
    }

    /** Only a fixed set of actions is honoured; extras from other apps are ignored. */
    private fun handleExternal(i: Intent?) {
        val action = i?.action ?: return
        if (action == Intent.ACTION_MAIN) return
        vm.onExternalAction(action, hasMic())
    }
}
