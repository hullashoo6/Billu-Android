package app.sahayak.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import app.sahayak.capabilities.YoutubeLookup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
private fun SavedVideos() {
    val context = LocalContext.current
    var titles by remember { mutableStateOf(YoutubeLookup.titles(context)) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("मेरे पसंदीदा वीडियो", style = MaterialTheme.typography.titleMedium)
            Text("लिंक को “मेरा गाना” नाम से सहेजें। फिर बोलें “बिल्लू, मेरा गाना चला दो।” चाबी नहीं चाहिए। इंटरनेट ज़रूरी है।",
                style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(onClick = { adding = true }) { Text("वीडियो जोड़ें") }
            for (name in titles) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Text("“$name चला दो”", Modifier.weight(1f))
                    TextButton(onClick = { removing = name }) { Text("हटाएँ") }
                }
            }
        }
    }
    removing?.let { name ->
        AlertDialog(onDismissRequest = { removing = null },
            title = { Text("‘$name’ हटाएँ?") },
            confirmButton = { TextButton(onClick = {
                YoutubeLookup.removeVideo(context, name)
                titles = YoutubeLookup.titles(context)
                removing = null
            }) { Text("हटाएँ") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("रद्द करें") } })
    }
    if (!adding) return
    var name by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    AlertDialog(onDismissRequest = { adding = false },
        title = { Text("वीडियो जोड़ें") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(70); error = false }, singleLine = true,
                    label = { Text("बोलने का नाम") }, placeholder = { Text("मेरा गाना") })
                OutlinedTextField(link, { link = it.trim().take(1024); error = false }, singleLine = true,
                    label = { Text("यूट्यूब लिंक") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
                if (error) Text(if (YoutubeLookup.linkId(link) == null) "सही यूट्यूब वीडियो लिंक डालें।"
                    else "कोई अलग और छोटा नाम चुनें।", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = { Button(enabled = name.isNotBlank() && link.isNotBlank(), onClick = {
            if (YoutubeLookup.addVideo(context, name, link)) {
                titles = YoutubeLookup.titles(context)
                adding = false
            } else error = true
        }) { Text("सहेजें") } },
        dismissButton = { TextButton(onClick = { adding = false }) { Text("रद्द करें") } })
}

@Composable
internal fun YoutubeSettings() {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(YoutubeLookup.configured(ctx)) }
    var editing by remember { mutableStateOf(false) }
    SavedVideos()
    Spacer(Modifier.height(12.dp))
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("नए वीडियो की खोज", style = MaterialTheme.typography.titleMedium)
            Text(if (enabled) "चाबी सहेजी गई है। वीडियो खोजने के लिए उसका नाम गूगल को भेजा जाएगा।"
                 else "वैकल्पिक • अभी बंद है। अपनी चाबी जोड़ने पर बिल्लू यूट्यूब का पहला मिलान खोलने की कोशिश करेगा।",
                style = MaterialTheme.typography.bodyMedium)
            OutlinedButton(modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), onClick = {
                if (enabled) {
                    YoutubeLookup.clear(ctx)
                    enabled = false
                } else editing = true
            }) { Text(if (enabled) "बंद करें और चाबी हटाएँ" else "चाबी जोड़ें") }
        }
    }
    if (!editing) return
    var key by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        properties = DialogProperties(securePolicy = SecureFlagPolicy.SecureOn),
        onDismissRequest = { if (!saving) editing = false },
        title = { Text("यूट्यूब की एपीआई चाबी") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("सिर्फ़ यूट्यूब डेटा एपीआई की चाबी डालें। इंटरनेट लगेगा। गूगल को खोज के शब्द भेजे जाएँगे, आवाज़ नहीं।")
                OutlinedTextField(value = key, onValueChange = { key = it.trim().take(100); error = false },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = PasswordVisualTransformation(), singleLine = true, enabled = !saving,
                    isError = error, label = { Text("चाबी") })
                if (error) Text("चाबी सहेजी नहीं जा सकी।", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            Button(enabled = key.isNotBlank() && !saving, onClick = {
                saving = true
                scope.launch {
                    val value = key
                    enabled = withContext(Dispatchers.IO) { YoutubeLookup.save(ctx, value) }
                    saving = false
                    error = !enabled
                    if (enabled) { key = ""; editing = false }
                }
            }) { Text("चालू करें") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = { editing = false }) { Text("रद्द करें") } }
    )
}
