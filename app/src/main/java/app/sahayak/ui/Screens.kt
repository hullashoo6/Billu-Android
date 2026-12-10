package app.sahayak.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sahayak.BuildConfig
import app.sahayak.R
import app.sahayak.capabilities.Availability
import app.sahayak.capabilities.CapabilityRegistry
import app.sahayak.engine.Awaiting
import app.sahayak.engine.intent.Category
import app.sahayak.engine.result.ExecutionStatus

@Composable
fun SahayakApp(vm: AssistantViewModel, hasMic: () -> Boolean) {
    SahayakTheme {
        val st by vm.state.collectAsState()
        BackHandler(enabled = st.screen != Screen.ASSISTANT) { vm.navigate(Screen.ASSISTANT) }
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when (st.screen) {
                Screen.ASSISTANT -> AssistantScreen(vm, st, hasMic)
                Screen.COMMANDS -> CommandsScreen(vm)
                Screen.SETTINGS -> SettingsScreen(vm)
                Screen.ALIASES -> AliasesScreen(vm)
                Screen.NOTES -> NotesScreen(vm)
                Screen.PRIVACY -> PrivacyScreen(vm)
                Screen.DIAGNOSTICS -> DiagnosticsScreen(vm)
                Screen.ONBOARDING -> OnboardingScreen(vm, st)
            }
        }
    }
}

// =============================================================================== main screen
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistantScreen(vm: AssistantViewModel, st: UiState, hasMic: () -> Boolean) {
    var typed by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    LaunchedEffect(st.transcript.size) { if (st.transcript.isNotEmpty()) list.animateScrollToItem(st.transcript.size - 1) }
    Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("फोन सहायक", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(start = 8.dp).semantics { heading() })
            IconButton(onClick = { vm.navigate(Screen.COMMANDS) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.List, contentDescription = "मैं क्या-क्या कर सकता हूँ")
            }
            IconButton(onClick = { vm.navigate(Screen.SETTINGS) }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Default.Settings, contentDescription = "सेटिंग")
            }
        }
        RecognitionBanner(vm, st)
        LazyColumn(state = list, modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (st.transcript.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("बताइए, मैं आपके फोन में क्या करूँ?", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Text("नीचे माइक दबाकर हिंदी में बोलिए। जैसे:", style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("टॉर्च जला दो", "बैटरी कितनी है", "आवाज़ कम करो", "पाँच मिनट का टाइमर लगाओ", "कल सुबह सात बजे का अलार्म लगाओ", "मम्मी को फोन लगाओ")
                            .forEach { ex -> ExampleChip(ex) { vm.submit(ex) } }
                    }
                }
            }
            items(st.transcript) { t -> Bubble(t) }
            if (st.partial.isNotBlank()) item { Text(st.partial, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        // Clarification / confirmation controls
        if (st.awaiting == Awaiting.CONFIRMATION) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { vm.confirm(true) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("हाँ, कर दो") }
                OutlinedButton(onClick = { vm.confirm(false) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("नहीं") }
            }
        }
        if (st.options.isNotEmpty() && (st.awaiting == Awaiting.CHOICE || st.awaiting == Awaiting.CLARIFICATION)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                st.options.forEachIndexed { i, o ->
                    FilledTonalButton(onClick = { vm.chooseOption(o) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text("${i + 1}. ${o.label}", textAlign = TextAlign.Start, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        StatusLine(st)
        // Mic + typing
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(value = typed, onValueChange = { typed = it.take(300) }, modifier = Modifier.weight(1f),
                placeholder = { Text("या यहाँ लिखिए…") }, singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { vm.submit(typed); typed = "" }),
                trailingIcon = {
                    if (typed.isNotBlank()) IconButton(onClick = { vm.submit(typed); typed = "" }) { Icon(Icons.AutoMirrored.Filled.Send, "भेजिए") }
                })
            Spacer(Modifier.width(12.dp))
            MicButton(st, onClick = { vm.onMicTapped(hasMic()) })
        }
    }
}

@Composable
private fun RecognitionBanner(vm: AssistantViewModel, st: UiState) {
    val r = st.recognition ?: return
    val settings by vm.settings.collectAsState()
    val msg = when {
        !r.onDeviceAvailable && !settings.allowOnlineRecognizer ->
            "इस फोन में बिना इंटरनेट आवाज़ पहचानने की सुविधा नहीं मिली। आप लिखकर बता सकते हैं, या सेटिंग में फोन की सामान्य आवाज़ पहचान चालू कर सकते हैं (उसमें इंटरनेट लग सकता है)।"
        r.onDeviceAvailable && r.hindiInstalledOnDevice == false ->
            "बिना इंटरनेट हिंदी पहचानने का पैक फोन में नहीं है।" + if (r.hindiDownloadable == true) " नीचे दबाकर डाउनलोड कीजिए।" else ""
        else -> return
    }
    Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(msg, style = MaterialTheme.typography.bodyMedium)
            if (r.hindiInstalledOnDevice == false && r.hindiDownloadable == true) {
                TextButtonLike("हिंदी पैक डाउनलोड करें") { vm.container().speechIn.requestHindiModelDownload(); vm.refreshRecognition() }
            }
        }
    }
}

@Composable
private fun TextButtonLike(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text(text) }
}

@Composable
private fun Bubble(t: Turn) {
    val mine = t.fromUser
    val bg = when {
        mine -> MaterialTheme.colorScheme.primaryContainer
        t.status == ExecutionStatus.FAILED || t.status == ExecutionStatus.UNSUPPORTED_ON_DEVICE -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Box(Modifier.clip(RoundedCornerShape(18.dp)).background(bg).padding(14.dp).semantics(mergeDescendants = true) {
            if (!mine) liveRegion = LiveRegionMode.Polite
        }) {
            Column {
                Text(if (mine) "आप: " + t.text else t.text, style = MaterialTheme.typography.bodyLarge)
                statusLabel(t.status)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

/** Visible honesty about what actually happened. */
private fun statusLabel(s: ExecutionStatus?): String? = when (s) {
    ExecutionStatus.COMPLETED_AND_VERIFIED -> "✓ हो गया"
    ExecutionStatus.COMPLETED_UNVERIFIED -> "भेज दिया (पुष्टि नहीं हो सकी)"
    ExecutionStatus.DELEGATED_TO_APPLICATION -> "दूसरे ऐप में खोला — वहाँ पूरा कीजिए"
    ExecutionStatus.USER_ACTION_REQUIRED -> "आपको एक कदम खुद करना है"
    ExecutionStatus.AWAITING_PERMISSION -> "अनुमति चाहिए"
    ExecutionStatus.AWAITING_USER_CONFIRMATION -> "आपकी हाँ/ना का इंतज़ार"
    ExecutionStatus.UNSUPPORTED_ON_DEVICE, ExecutionStatus.APPLICATION_NOT_INSTALLED -> "यह काम नहीं हो सकता"
    ExecutionStatus.FAILED -> "नहीं हो पाया"
    else -> null
}

@Composable
private fun StatusLine(st: UiState) {
    val text = when (st.phase) {
        Phase.LISTENING -> "सुन रहा हूँ..."
        Phase.PROCESSING -> "आपकी बात समझ रहा हूँ..."
        Phase.EXECUTING -> "काम कर रहा हूँ..."
        Phase.AWAITING_USER -> "आपके जवाब का इंतज़ार है"
        else -> ""
    }
    Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).heightIn(min = 30.dp).semantics { liveRegion = LiveRegionMode.Polite },
        textAlign = TextAlign.Center)
}

@Composable
private fun MicButton(st: UiState, onClick: () -> Unit) {
    val listening = st.phase == Phase.LISTENING
    val s by animateFloatAsState(if (listening) 1f + st.micLevel * 0.18f else 1f, label = "mic")
    Box(Modifier.size(84.dp).scale(s).clip(CircleShape)
        .background(if (listening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        .clickable(onClickLabel = if (listening) "सुनना बंद करें" else "बोलना शुरू करें", role = Role.Button, onClick = onClick)
        .semantics { contentDescription = if (listening) "सुनना बंद करने के लिए दबाइए" else "बोलने के लिए दबाइए" },
        contentAlignment = Alignment.Center) {
        if (listening) Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.onError, modifier = Modifier.size(40.dp))
        else Icon(painterResource(R.drawable.ic_mic), null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(44.dp))
    }
}

// =============================================================================== secondary screens
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Page(title: String, vm: AssistantViewModel, content: @Composable () -> Unit) {
    Scaffold(topBar = {
        TopAppBar(title = { Text(title, modifier = Modifier.semantics { heading() }) }, navigationIcon = {
            IconButton(onClick = { vm.navigate(Screen.ASSISTANT) }, modifier = Modifier.size(56.dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "वापस") }
        })
    }) { pad -> Box(Modifier.padding(pad).fillMaxSize()) { content() } }
}

@Composable
private fun CommandsScreen(vm: AssistantViewModel) {
    val ctx = LocalContext.current
    val c = vm.container()
    val statuses = remember { CapabilityRegistry.all.map { CapabilityRegistry.status(ctx, it, c::specialGranted) } }
    Page("मैं क्या-क्या कर सकता हूँ", vm) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
            for (cat in Category.entries) {
                val inCat = statuses.filter { it.descriptor.category == cat && it.availability != Availability.ANDROID_TOO_OLD && it.availability != Availability.NO_HARDWARE }
                if (inCat.isEmpty()) continue
                item { Text(cat.hindi, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp).semantics { heading() }) }
                items(inCat) { s ->
                    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { s.descriptor.examples.firstOrNull()?.let { vm.navigate(Screen.ASSISTANT); vm.submit(it) } }) {
                        Column(Modifier.padding(12.dp)) {
                            Text("“${s.descriptor.examples.first()}”", style = MaterialTheme.typography.bodyLarge)
                            if (s.descriptor.examples.size > 1) Text(s.descriptor.examples.drop(1).joinToString("  •  "), style = MaterialTheme.typography.bodyMedium)
                            if (s.availability != Availability.AVAILABLE) Text(s.availability.hindi + if (s.detail.isNotBlank() && s.availability == Availability.NEEDS_SPECIAL_ACCESS) ": ${s.detail}" else "",
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            if (s.descriptor.externalNetwork) Text("इसके लिए इंटरनेट चाहिए (दूसरे ऐप में)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun SettingsScreen(vm: AssistantViewModel) {
    val s by vm.settings.collectAsState()
    val ctx = LocalContext.current
    val c = vm.container()
    val tts by c.speechOut.status.collectAsState()
    val st by vm.state.collectAsState()
    Page("सेटिंग", vm) {
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { SectionTitle("आवाज़") }
            item { ToggleRow("जवाब बोलकर सुनाएँ", "बंद करने पर जवाब सिर्फ़ स्क्रीन पर दिखेगा।", s.speakResponses) { v -> vm.updateSettings { it.copy(speakResponses = v) } } }
            item {
                Column(Modifier.padding(vertical = 6.dp)) {
                    Text("बोलने की गति: ${"%.1f".format(s.speechRate)}x", style = MaterialTheme.typography.bodyLarge)
                    Slider(value = s.speechRate, onValueChange = { v -> vm.updateSettings { it.copy(speechRate = v) } }, valueRange = 0.5f..1.6f, steps = 10)
                }
            }
            item {
                InfoRow("हिंदी आवाज़ (बोलना)", when {
                    !tts.ready -> "आवाज़ सेवा शुरू हो रही है…"
                    !tts.hindiAvailable -> "फोन में हिंदी आवाज़ नहीं मिली। नीचे दबाकर इंस्टॉल कीजिए।"
                    tts.offlineVoice -> "हिंदी आवाज़ उपलब्ध है (बिना इंटरनेट)।"
                    else -> "हिंदी आवाज़ उपलब्ध है; यह इंटरनेट माँग सकती है।"
                })
            }
            if (tts.ready && !tts.hindiAvailable) item { TextButtonLike("हिंदी आवाज़ इंस्टॉल करें") { ctx.startActivity(c.speechOut.installDataIntent()) } }
            item {
                val r = st.recognition
                InfoRow("हिंदी आवाज़ पहचान (सुनना)", when {
                    r == null -> "जाँच हो रही है…"
                    r.onDeviceAvailable && r.hindiInstalledOnDevice == true -> "बिना इंटरनेट हिंदी पहचान तैयार है।"
                    r.onDeviceAvailable && r.hindiInstalledOnDevice == null -> "फोन में बिना इंटरनेट पहचान है (इस एंड्रॉयड में हिंदी पैक की जाँच नहीं हो सकती)।"
                    r.onDeviceAvailable -> "बिना इंटरनेट पहचान है, पर हिंदी पैक नहीं है।"
                    else -> "इस फोन में बिना इंटरनेट पहचान उपलब्ध नहीं है।"
                })
            }
            item {
                ToggleRow("फोन की सामान्य आवाज़ पहचान इस्तेमाल करें",
                    "बिना इंटरनेट पहचान न होने पर ही काम आता है। इसमें आपकी आवाज़ पहचानने वाली कंपनी के सर्वर पर जा सकती है। हम खुद कुछ नहीं भेजते।",
                    s.allowOnlineRecognizer) { v -> vm.updateSettings { it.copy(allowOnlineRecognizer = v) } }
            }
            item { SectionTitle("फोन और संपर्क") }
            item { ToggleRow("सीधे कॉल लगाएँ", "बंद होने पर नंबर डायल पैड में लगता है और कॉल आप खुद हरा बटन दबाकर करते हैं। चालू होने पर भी हर बार पूछकर ही कॉल लगेगी; आपात नंबर हमेशा डायल पैड में ही लगेंगे।", s.directCalling) { v -> vm.updateSettings { it.copy(directCalling = v) } } }
            item { NavRow("रिश्तों के नाम (मम्मी, पापा…)", "किसे ‘मम्मी’ कहें, यह आप तय कीजिए") { vm.navigate(Screen.ALIASES) } }
            item { AddressField("घर का पता (रास्ता दिखाने के लिए)", s.homeAddress) { v -> vm.updateSettings { it.copy(homeAddress = v) } } }
            item { AddressField("ऑफिस/दुकान का पता", s.officeAddress) { v -> vm.updateSettings { it.copy(officeAddress = v) } } }
            item { SectionTitle("खास अनुमतियाँ") }
            item { SpecialRow("स्क्रीन की रोशनी और घुमाना बदलने की अनुमति", c.device.canWriteSettings()) {
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            item { SpecialRow("फोन साइलेंट / डू नॉट डिस्टर्ब की अनुमति", c.device.hasDndAccess()) {
                ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            if (android.os.Build.VERSION.SDK_INT >= 31) item { SpecialRow("समय पर टाइमर/रिमाइंडर (अलार्म और रिमाइंडर)", c.scheduler.canExact()) {
                ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            item { SpecialRow("ऐप की बाकी अनुमतियाँ देखें या हटाएँ", null) {
                ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
            item { SectionTitle("आपका डेटा") }
            item { NavRow("नोट्स और लिस्ट", "जो आपने सेव कराया है") { vm.navigate(Screen.NOTES) } }
            item { NavRow("निजता (प्राइवेसी)", "हम क्या रखते हैं, क्या नहीं") { vm.navigate(Screen.PRIVACY) } }
            item { ToggleRow("काम का इतिहास रखें", "सिर्फ़ यह कि कौन सा काम कब हुआ। आपकी कही बात, नाम या नंबर कभी नहीं।", s.keepHistory) { v -> vm.updateSettings { it.copy(keepHistory = v) } } }
            if (BuildConfig.DEBUG) item { NavRow("डेवलपर जाँच (क्षमता सूची)", "किस फोन पर क्या उपलब्ध है") { vm.navigate(Screen.DIAGNOSTICS) } }
            item { InfoRow("ऐप का वर्जन", BuildConfig.VERSION_NAME) }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable private fun SectionTitle(t: String) = Text(t, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 18.dp, bottom = 4.dp).semantics { heading() })

@Composable
private fun ToggleRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Switch) { onChange(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun NavRow(title: String, sub: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(vertical = 8.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).semantics(mergeDescendants = true) {}) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SpecialRow(title: String, granted: Boolean?, onClick: () -> Unit) {
    NavRow(title, when (granted) { true -> "✓ दी हुई है (बदलने के लिए दबाइए)"; false -> "नहीं दी है — देने के लिए दबाइए"; null -> "देखने के लिए दबाइए" }, onClick)
}

@Composable
private fun AddressField(label: String, value: String, onSave: (String) -> Unit) {
    var v by remember(value) { mutableStateOf(value) }
    OutlinedTextField(value = v, onValueChange = { v = it.take(300) }, label = { Text(label) }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { onSave(v) }),
        trailingIcon = { if (v != value) IconButton(onClick = { onSave(v) }) { Icon(Icons.AutoMirrored.Filled.Send, "सेव करें") } })
}

@Composable
private fun AliasesScreen(vm: AssistantViewModel) {
    val c = vm.container()
    var aliases by remember { mutableStateOf(c.aliases.all()) }
    Page("रिश्तों के नाम", vm) {
        LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("जब आप ‘मम्मी को फोन लगाओ’ कहते हैं, तो मैं कभी अंदाज़ा नहीं लगाता कि मम्मी कौन हैं। पहली बार मैं आपसे संपर्क चुनने को कहूँगा और फिर याद रखूँगा। यहाँ से आप उसे हटा या बदल सकते हैं।",
                    style = MaterialTheme.typography.bodyMedium)
            }
            item {
                FlowRowButtons(listOf("मम्मी", "पापा", "भाई", "बहन", "पत्नी", "पति", "बेटा", "बेटी")) { rel ->
                    vm.navigate(Screen.ASSISTANT); vm.submit("$rel का नंबर सेट करो")
                }
            }
            if (aliases.isEmpty()) item { Text("अभी कोई रिश्ता सेट नहीं है।", style = MaterialTheme.typography.bodyLarge) }
            items(aliases) { a ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(relationLabel(a.relation), style = MaterialTheme.typography.titleMedium)
                            Text("${a.displayName} • …${a.phone.takeLast(4)}", style = MaterialTheme.typography.bodyMedium)
                        }
                        OutlinedButton(onClick = { c.aliases.delete(a.relation); aliases = c.aliases.all() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("हटाएँ") }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowButtons(labels: List<String>, onClick: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        labels.forEach { l -> ExampleChip("$l चुनें") { onClick(l) } }
    }
}

/** A tappable suggestion that grows with its text: fixed-height chips clip wrapped Hindi at large font scales. */
@Composable
private fun ExampleChip(text: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

private fun relationLabel(r: String) = mapOf("mother" to "मम्मी / माँ", "father" to "पापा", "brother" to "भाई", "sister" to "बहन / दीदी",
    "wife" to "पत्नी", "husband" to "पति", "son" to "बेटा", "daughter" to "बेटी", "grandfather" to "दादा / नाना", "grandmother" to "दादी / नानी",
    "home" to "घर", "uncle" to "चाचा / मामा", "aunt" to "चाची / मामी", "doctor" to "डॉक्टर", "friend" to "दोस्त")[r] ?: r

@Composable
private fun NotesScreen(vm: AssistantViewModel) {
    val c = vm.container()
    var notes by remember { mutableStateOf(c.notes.all()) }
    val listNames = remember { c.lists.listNames() }
    Page("नोट्स और लिस्ट", vm) {
        LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (ln in listNames) {
                val items = c.lists.items(ln)
                item { SectionTitle("$ln की लिस्ट (${items.size})") }
                items(items) { i -> Text("• ${i.text}", style = MaterialTheme.typography.bodyLarge) }
            }
            item { SectionTitle("नोट्स (${notes.size})") }
            if (notes.isEmpty()) item { Text("अभी कोई नोट नहीं है। बोलिए: ‘नोट बनाओ कि …’", style = MaterialTheme.typography.bodyLarge) }
            items(notes) { n ->
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = { c.notes.delete(n.id); notes = c.notes.all() }, modifier = Modifier.heightIn(min = 48.dp)) { Text("मिटाएँ") }
                    }
                }
            }
            item {
                val rem = c.reminders.list()
                Column {
                    SectionTitle("रिमाइंडर (${rem.size})")
                    rem.forEach { r ->
                        val dt = java.time.LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(r.triggerAt), java.time.ZoneId.systemDefault())
                        Text("• ${c.engine.timeParser.describe(dt)} — ${r.text}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun PrivacyScreen(vm: AssistantViewModel) {
    var confirmDelete by remember { mutableStateOf(false) }
    Page("निजता", vm) {
        LazyColumn(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text("""
                    • यह ऐप इंटरनेट इस्तेमाल ही नहीं करता — इसके पास इंटरनेट की अनुमति ही नहीं है। आपकी कोई बात, संपर्क, मैसेज या जगह हमारे पास नहीं आती।
                    • आपकी आवाज़ फोन की अपनी आवाज़-पहचान सेवा पहचानती है। हम बिना-इंटरनेट वाली सेवा ही चुनते हैं; अगर आप सेटिंग में सामान्य सेवा चालू करें तो वह सेवा इंटरनेट इस्तेमाल कर सकती है।
                    • माइक सिर्फ़ तब चलता है जब आप माइक बटन दबाते हैं। हम आवाज़ रिकॉर्ड करके नहीं रखते।
                    • नोट्स, लिस्ट, रिमाइंडर और रिश्तों के नाम सिर्फ़ इसी फोन में रहते हैं। इनका बैकअप भी नहीं बनता।
                    • मैसेज, ईमेल या व्हाट्सऐप मैं खुद नहीं भेजता — मैं तैयार करके खोलता हूँ, भेजें आप दबाते हैं।
                    • पैसे भेजना, ओटीपी पढ़ना या पासवर्ड बताना मैं कभी नहीं करता।
                    • जब मैं गूगल, यूट्यूब, नक्शा या प्ले स्टोर खोलता हूँ, तो वे ऐप अपने नियमों से इंटरनेट इस्तेमाल करते हैं।
                """.trimIndent(), style = MaterialTheme.typography.bodyLarge)
            }
            item {
                if (!confirmDelete) OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text("मेरा सारा सहेजा डेटा मिटाएँ") }
                else Column {
                    Text("पक्का? सारे नोट्स, लिस्ट, रिमाइंडर, टाइमर, रिश्ते और सेटिंग मिट जाएँगे। यह वापस नहीं होगा।", style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Button(onClick = { vm.deleteAllData(); confirmDelete = false; vm.navigate(Screen.ASSISTANT) }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("हाँ, मिटाएँ") }
                        OutlinedButton(onClick = { confirmDelete = false }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text("नहीं") }
                    }
                }
            }
        }
    }
}

/** Developer-only capability audit (spec §30). Contains no personal data. */
@Composable
private fun DiagnosticsScreen(vm: AssistantViewModel) {
    val ctx = LocalContext.current
    val c = vm.container()
    val st by vm.state.collectAsState()
    val tts by c.speechOut.status.collectAsState()
    val rows = remember { CapabilityRegistry.all.map { CapabilityRegistry.status(ctx, it, c::specialGranted) } }
    val report = remember(rows, st.recognition, tts) {
        buildString {
            appendLine("device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} api=${android.os.Build.VERSION.SDK_INT} app=${BuildConfig.VERSION_NAME}")
            appendLine("asr.onDevice=${st.recognition?.onDeviceAvailable} asr.hiInstalled=${st.recognition?.hindiInstalledOnDevice} asr.hiDownloadable=${st.recognition?.hindiDownloadable} asr.any=${st.recognition?.anyRecognizer}")
            appendLine("tts.ready=${tts.ready} tts.hindi=${tts.hindiAvailable} tts.offlineVoice=${tts.offlineVoice} tts.engine=${tts.engine}")
            appendLine("flash=${c.device.hasFlash()} torchMaxLevel=${c.device.torchMaxLevel()} writeSettings=${c.device.canWriteSettings()} dnd=${c.device.hasDndAccess()} exactAlarms=${c.scheduler.canExact()} notifications=${c.executor.canNotify()}")
            appendLine("id\tclass\trisk\tavailability\tdetail\tverification\tnetwork")
            rows.forEach { r -> appendLine("${r.descriptor.id}\t${r.descriptor.execution}\t${r.descriptor.risk}\t${r.availability}\t${r.detail}\t${r.descriptor.verification}\t${r.descriptor.externalNetwork}") }
        }
    }
    Page("क्षमता जाँच (डेवलपर)", vm) {
        Column(Modifier.fillMaxSize().padding(12.dp)) {
            Button(onClick = {
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "रिपोर्ट भेजें")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }, modifier = Modifier.fillMaxWidth()) { Text("रिपोर्ट शेयर करें (आपकी अनुमति से)") }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            LazyColumn { items(report.lines()) { l -> Text(l, style = MaterialTheme.typography.labelMedium) } }
        }
    }
}

@Composable
private fun OnboardingScreen(vm: AssistantViewModel, st: UiState) {
    // Text scrolls; the button stays pinned so it is reachable at any font size (found on a real device at large text).
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 24.dp, vertical = 16.dp)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("नमस्ते! 🙏", style = MaterialTheme.typography.headlineMedium)
        Text("मैं आपका फोन सहायक हूँ। आप हिंदी में बोलिए — मैं टॉर्च, आवाज़, अलार्म, टाइमर, फोन, मैसेज, रास्ता और बहुत से काम करने में मदद करूँगा।", style = MaterialTheme.typography.bodyLarge)
        Text("• माइक सिर्फ़ तब चलेगा जब आप माइक बटन दबाएँगे।\n• मैं इंटरनेट इस्तेमाल नहीं करता; आपकी बातें फोन में ही रहती हैं।\n• कोई अनुमति तभी माँगूँगा जब उस काम की ज़रूरत होगी।\n• मैसेज भेजना, कॉल लगाना जैसे काम आपकी पुष्टि के बाद ही होंगे।", style = MaterialTheme.typography.bodyLarge)
        val r = st.recognition
        if (r != null && !r.onDeviceAvailable) Text("ध्यान दें: इस फोन में बिना इंटरनेट हिंदी आवाज़ पहचानने की सुविधा नहीं मिली। आप लिखकर इस्तेमाल कर सकते हैं।",
            style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
    }
        Spacer(Modifier.height(12.dp))
        Button(onClick = { vm.updateSettings { it.copy(onboardingDone = true) }; vm.navigate(Screen.ASSISTANT) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
            Text("शुरू करें")
        }
    }
}
