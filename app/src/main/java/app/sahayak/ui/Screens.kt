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
import androidx.compose.ui.semantics.selected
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
                Screen.ASSISTANT -> HomeScreen(vm, st, hasMic)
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

@Composable
internal fun RecognitionBanner(vm: AssistantViewModel, st: UiState, buttonModifier: Modifier = Modifier) {
    val r = st.recognition ?: return
    if (!(r.googleSpeechApp && r.googleHindiOffline == false)) return
    // Google's offline Hindi pack makes listening far more accurate, still without internet.
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("अच्छी तरह सुनने के लिए हिंदी पैक लगाएँ", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2)
            FilledTonalButton(onClick = { vm.openHindiPack() }, modifier = buttonModifier.heightIn(min = 48.dp)) { Text("पैक लगाएँ") }
        }
    }
}

@Composable
private fun TextButtonLike(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text(text) }
}

@Composable
internal fun Bubble(t: Turn) {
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
                statusLabelPublic(t.status)?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

/** Visible honesty about what actually happened. */
internal fun statusLabelPublic(s: ExecutionStatus?): String? = when (s) {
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
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("रूप")
                        run {
                            CharacterCoatPicker(s.characterId) { id ->
                                vm.updateSettings { it.copy(characterId = id) }
                            }
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("आवाज़")
                        run { ToggleRow("जवाब बोलकर सुनाएँ", "बंद करने पर जवाब सिर्फ़ स्क्रीन पर दिखेगा।", s.speakResponses) { v -> vm.updateSettings { it.copy(speakResponses = v) } } }
                        run {
                            Column(Modifier.padding(vertical = 6.dp)) {
                                Text("गति · ${when { s.speechRate < .9f -> "धीमी"; s.speechRate > 1.1f -> "तेज़"; else -> "सामान्य" }}", style = MaterialTheme.typography.bodyLarge)
                                Slider(value = s.speechRate, onValueChange = { v -> vm.updateSettings { it.copy(speechRate = v) } }, valueRange = 0.5f..1.6f)
                            }
                        }
                        run {
                            InfoRow("हिंदी आवाज़ (बोलना)", when {
                                !tts.ready -> "आवाज़ सेवा शुरू हो रही है…"
                                !tts.hindiAvailable -> "फोन में हिंदी आवाज़ नहीं मिली। नीचे दबाकर इंस्टॉल कीजिए।"
                                tts.offlineVoice -> "हिंदी आवाज़ उपलब्ध है (बिना इंटरनेट)।"
                                else -> "हिंदी आवाज़ उपलब्ध है; यह इंटरनेट माँग सकती है।"
                            })
                        }
                        if (tts.ready && !tts.hindiAvailable) run { TextButtonLike("हिंदी आवाज़ इंस्टॉल करें") { ctx.startActivity(c.speechOut.installDataIntent()) } }
                        run { VoiceSection(vm) }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("बिल्लू को बुलाना")
                        run {
                            val canOverlay = android.provider.Settings.canDrawOverlays(ctx)
                            ToggleRow("\"बिल्लू\" बोलकर जगाएँ",
                                if (canOverlay) "फोन खुला हो तो दूसरे ऐप में भी “बिल्लू” बोलें। तैरता बटन ज़रूरी नहीं है। माइक चालू रहता है और बैटरी खर्च होती है।" else "पहले दूसरे ऐप्स के ऊपर दिखाने की अनुमति दें।",
                                s.wakeWordEnabled) { v ->
                                if (v && !android.provider.Settings.canDrawOverlays(ctx)) {
                                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                    vm.speakGuide("खुली हुई सूची में 'बिल्लू' के आगे वाला बटन चालू कीजिए, फिर पीछे आकर यह बटन दोबारा दबाइए।")
                                } else vm.setWakeWord(v)
                            }
                        }
                        run {
                            val canOverlay = android.provider.Settings.canDrawOverlays(ctx)
                            ToggleRow("तैरता बटन (वैकल्पिक)",
                                if (canOverlay && s.characterId == "ginger") "बोलने के लिए थपथपाएँ। दौड़ाने के लिए बटन को तेज़ी से बगल में खिसकाएँ, नचाने के लिए ऊपर। रोकने के लिए बिल्लू को छुएँ। बटन हटाने के लिए दबाए रखें।" else if (canOverlay) "दबाकर बोलें। हटाने के लिए दबाए रखें।" else "दूसरे ऐप्स के ऊपर दिखाने की अनुमति दें।",
                                s.bubbleEnabled && canOverlay) { v ->
                                if (v && !android.provider.Settings.canDrawOverlays(ctx)) {
                                    ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:" + ctx.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                                    vm.speakGuide("खुली हुई सूची में 'बिल्लू' के आगे वाला बटन चालू कीजिए, फिर पीछे आकर यह बटन दोबारा दबाइए।")
                                } else {
                                    vm.updateSettings { it.copy(bubbleEnabled = v) }
                                    if (v) app.sahayak.quickaccess.BubbleService.start(ctx) else app.sahayak.quickaccess.BubbleService.stop(ctx)
                                }
                            }
                        }
                        run {
                            NavRow("बिल्लू को फोन का सहायक बनाएँ", "होम बटन लंबा दबाने पर बिल्लू खुलेगा। खुली सूची में 'डिजिटल असिस्टेंट ऐप' चुनकर 'बिल्लू' चुनिए।") {
                                val i = android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                runCatching { ctx.startActivity(i) }.onFailure { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                vm.speakGuide("खुली सेटिंग में 'डिजिटल असिस्टेंट ऐप' दबाइए, फिर 'बिल्लू' चुनिए।")
                            }
                        }
                        run { ToggleRow("कहाँ दबाना है, बोलकर बताना", "ज़रूरत पर बोलकर और पंजे से इशारा करेगा।", s.tapGuidance) { v -> vm.updateSettings { it.copy(tapGuidance = v) } } }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("सुनना")
                        run {
                            val r = st.recognition
                            InfoRow("हिंदी आवाज़ पहचान (सुनना)", when {
                                r == null -> "जाँच हो रही है…"
                                r.onDeviceAvailable && r.hindiInstalledOnDevice == true -> "बिना इंटरनेट हिंदी पहचान तैयार है।"
                                r.onDeviceAvailable && r.hindiInstalledOnDevice == null -> "फोन में बिना इंटरनेट पहचान है (इस एंड्रॉयड में हिंदी पैक की जाँच नहीं हो सकती)।"
                                r.onDeviceAvailable -> "बिना इंटरनेट पहचान है, पर हिंदी पैक नहीं है।"
                                else -> "इस फोन में बिना इंटरनेट पहचान उपलब्ध नहीं है।"
                            })
                        }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("फोन और संपर्क")
                        run { ToggleRow("सीधे कॉल लगाएँ", "हर बार पुष्टि होगी। आपात कॉल डायल पैड से करें।", s.directCalling) { v -> vm.updateSettings { it.copy(directCalling = v) } } }
                        run { NavRow("रिश्तों के नाम (मम्मी, पापा…)", "किसे ‘मम्मी’ कहें, यह आप तय कीजिए") { vm.navigate(Screen.ALIASES) } }
                        run { AddressField("घर का पता (रास्ता दिखाने के लिए)", s.homeAddress) { v -> vm.updateSettings { it.copy(homeAddress = v) } } }
                        run { AddressField("ऑफिस/दुकान का पता", s.officeAddress) { v -> vm.updateSettings { it.copy(officeAddress = v) } } }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("खास अनुमतियाँ")
                        run { SpecialRow("स्क्रीन की रोशनी और घुमाना बदलने की अनुमति", c.device.canWriteSettings()) {
                            ctx.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                        run { SpecialRow("फोन साइलेंट / डू नॉट डिस्टर्ब की अनुमति", c.device.hasDndAccess()) {
                            ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                        if (android.os.Build.VERSION.SDK_INT >= 31) run { SpecialRow("समय पर टाइमर/रिमाइंडर (अलार्म और रिमाइंडर)", c.scheduler.canExact()) {
                            ctx.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                        run { SpecialRow("ऐप की बाकी अनुमतियाँ देखें या हटाएँ", null) {
                            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                    }
                }
            }
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        SectionTitle("निजता और डेटा")
                        run { NavRow("नोट्स और लिस्ट", "जो आपने सेव कराया है") { vm.navigate(Screen.NOTES) } }
                        run { NavRow("निजता (प्राइवेसी)", "हम क्या रखते हैं, क्या नहीं") { vm.navigate(Screen.PRIVACY) } }
                        run { ToggleRow("काम का इतिहास रखें", "सिर्फ़ यह कि कौन सा काम कब हुआ। आपकी कही बात, नाम या नंबर कभी नहीं।", s.keepHistory) { v -> vm.updateSettings { it.copy(keepHistory = v) } } }
                        if (BuildConfig.DEBUG) run { NavRow("डेवलपर जाँच (क्षमता सूची)", "किस फोन पर क्या उपलब्ध है") { vm.navigate(Screen.DIAGNOSTICS) } }
                        run { InfoRow("ऐप का वर्जन", BuildConfig.VERSION_NAME) }
                    }
                }
            }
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
                        var confirm by remember(n.id) { mutableStateOf(false) }
                        OutlinedButton(onClick = { confirm = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("मिटाएँ") }
                        if (confirm) androidx.compose.material3.AlertDialog(
                            onDismissRequest = { confirm = false },
                            title = { Text("यह नोट मिटाएँ?") },
                            text = { Text(n.text, maxLines = 3) },
                            confirmButton = { OutlinedButton(onClick = { confirm = false; c.notes.delete(n.id); notes = c.notes.all() }) { Text("हाँ, मिटाएँ") } },
                            dismissButton = { OutlinedButton(onClick = { confirm = false }) { Text("रहने दें") } },
                        )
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
                    • आवाज़ पहचानने के लिए ऑफ़लाइन सेवा या बिल्लू का अपना मॉडल इस्तेमाल होता है।
                    • बिल्लू की प्रियंवदा आवाज़ सिर्फ़ निजी, गैर-व्यावसायिक इस्तेमाल के लिए है।
                    • माइक तब चलता है जब आप माइक बटन दबाते हैं — या, अगर आपने "बिल्लू" बोलकर जगाना चालू किया है, तो स्क्रीन चालू होने पर सिर्फ़ "बिल्लू" नाम सुनने के लिए। यह पहचान फोन में ही होती है; आवाज़ कहीं भेजी या रखी नहीं जाती।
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
private fun CharacterCoatPicker(selectedId: String, onSelect: (String) -> Unit) {
    val choices = listOf(
        "ginger" to "नारंगी",
        "silver" to "चाँदी",
        "tuxedo" to "काला",
        "brown-tabby" to "देसी",
    )
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        choices.forEach { (id, label) ->
            val selected = selectedId == id
            val shape = RoundedCornerShape(14.dp)
            if (selected) {
                Button(
                    onClick = { onSelect(id) },
                    shape = shape,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
            } else {
                OutlinedButton(
                    onClick = { onSelect(id) },
                    shape = shape,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp),
                ) { Text(label, maxLines = 1, style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun OnboardingScreen(vm: AssistantViewModel, st: UiState) {
    val ctx = LocalContext.current
    val settings by vm.settings.collectAsState()
    val talking by vm.container().speechOut.speaking.collectAsState()
    val pulse by vm.container().speechOut.wordPulse.collectAsState()
    val canOverlay = Settings.canDrawOverlays(ctx)

    // Interactive first-run: live 3D Billu coat selection, purr-on-touch, and wake readiness in one screen.
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("बिल्लू से मिलिए! 🐾", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth())
            Text(
                "मैं आपका हिंदी फोन सहायक हूँ। नीचे अपना पसंदीदा बिल्लू चुनें और छूकर/सहलाकर देखिए!",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth(),
            )
            app.sahayak.character.BilluCat(
                characterId = settings.characterId,
                mood = st.mood,
                talking = talking,
                wordPulse = pulse,
                micLevel = st.micLevel,
                pointAngle = null,
                phase = st.phase,
                quietMode = !settings.speakResponses,
                modifier = Modifier.fillMaxWidth().height(90.dp),
                onTap = { head -> vm.onCatTapped(head) },
            )
            CharacterCoatPicker(settings.characterId) { id ->
                vm.updateSettings { it.copy(characterId = id) }
            }
            ToggleRow(
                "\"बिल्लू\" बोलकर जगाएँ",
                if (canOverlay) "कहीं भी \"बिल्लू\" बोलते ही स्क्रीन पर आ जाएगा।" else "अन्य ऐप्स के ऊपर दिखाने की अनुमति के साथ तुरंत चालू करें।",
                settings.wakeWordEnabled && canOverlay,
            ) { v ->
                if (v && !Settings.canDrawOverlays(ctx)) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    vm.speakGuide("बिल्लू के आगे वाला बटन चालू करके वापस आइए।")
                } else {
                    vm.setWakeWord(v)
                }
            }
            Text(
                "• 100% आपके फोन पर — कोई इंटरनेट अनुमति नहीं।\n• कॉल/मैसेज हमेशा आपकी पुष्टि के बाद ही होंगे।",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
            val r = st.recognition
            if (r != null && !r.onDeviceAvailable) {
                Text(
                    "ध्यान दें: इस फोन में ऑफ़लाइन सिस्टम पैक नहीं मिला — बिल्लू का अपना हिंदी मॉडल या कीबोर्ड काम करेगा।",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { vm.updateSettings { it.copy(onboardingDone = true) }; vm.navigate(Screen.ASSISTANT) },
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp),
        ) {
            Text("सब तैयार है · शुरू करें")
        }
    }
}


/** Voice picker: every offline Hindi voice on this phone, with a "सुनें" preview, plus pitch. */
@Composable
private fun VoiceSection(vm: AssistantViewModel) {
    val c = vm.container()
    val s by vm.settings.collectAsState()
    val voices by c.speechOut.voices.collectAsState()
    val tts by c.speechOut.status.collectAsState()
    val ctx = LocalContext.current
    Column(Modifier.padding(vertical = 6.dp)) {
        ToggleRow("बिल्लू की असली (प्राकृतिक) आवाज़",
            "बंद करने पर फोन की आवाज़ सुनाई देगी।",
            s.naturalVoice) { v -> vm.updateSettings { it.copy(naturalVoice = v) }; vm.previewVoice(s.voiceName) }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = if (s.voicePitch == 1.5f && s.speechRate == 1.0f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent), onClick = { vm.updateSettings { it.copy(voicePitch = 1.5f, speechRate = 1.0f) }; vm.previewVoice(s.voiceName) }, modifier = Modifier.weight(1f).semantics { selected = s.voicePitch == 1.5f && s.speechRate == 1.0f }.heightIn(min = 52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("प्यारी", maxLines = 1, softWrap = false) }
            OutlinedButton(colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = if (s.voicePitch == 1.3f && s.speechRate == .95f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent), onClick = { vm.updateSettings { it.copy(voicePitch = 1.3f, speechRate = 0.95f) }; vm.previewVoice(s.voiceName) }, modifier = Modifier.weight(1f).semantics { selected = s.voicePitch == 1.3f && s.speechRate == .95f }.heightIn(min = 52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("हल्की", maxLines = 1, softWrap = false) }
            OutlinedButton(colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = if (s.voicePitch == 1.0f && s.speechRate == .95f) MaterialTheme.colorScheme.primaryContainer else androidx.compose.ui.graphics.Color.Transparent), onClick = { vm.updateSettings { it.copy(voicePitch = 1.0f, speechRate = 0.95f) }; vm.previewVoice(s.voiceName) }, modifier = Modifier.weight(1f).semantics { selected = s.voicePitch == 1.0f && s.speechRate == .95f }.heightIn(min = 52.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp)) { Text("सामान्य", maxLines = 1, softWrap = false) }
        }
        Text("सुर · ${when { s.voicePitch < .95f -> "गहरा"; s.voicePitch < 1.2f -> "सामान्य"; s.voicePitch < 1.45f -> "हल्का"; else -> "प्यारा" }}", style = MaterialTheme.typography.bodyLarge)
        Slider(value = s.voicePitch, onValueChange = { v -> vm.updateSettings { it.copy(voicePitch = v) } }, valueRange = 0.8f..1.7f)
        OutlinedButton(onClick = { vm.previewVoice(s.voiceName) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(top = 4.dp)) { Text("बिल्लू की आवाज़ सुनें") }
        Text(if (s.naturalVoice) "फोन की आवाज़ें (बिल्लू की आवाज़ बंद करने पर काम आती हैं)" else "आवाज़ चुनिए", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        if (voices.isEmpty()) Text("बिना इंटरनेट वाली हिंदी आवाज़ नहीं मिली। नीचे से डाउनलोड कीजिए।", style = MaterialTheme.typography.bodyMedium)
        val current = s.voiceName.ifEmpty { tts.voiceName ?: "" }
        voices.forEach { v ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { vm.updateSettings { it.copy(voiceName = v.name) } },
                verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.RadioButton(selected = v.name == current, onClick = { vm.updateSettings { it.copy(voiceName = v.name) } })
                Text(v.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    vm.updateSettings { it.copy(voiceName = v.name) }
                    vm.previewPhoneVoice(v.name)
                }, modifier = Modifier.heightIn(min = 48.dp)) { Text("सुनें") }
            }
        }
        TextButtonLike("और अच्छी आवाज़ें डाउनलोड करें") { runCatching { ctx.startActivity(c.speechOut.installDataIntent()) } }
    }
}
