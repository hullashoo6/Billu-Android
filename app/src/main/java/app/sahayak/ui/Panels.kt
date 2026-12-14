package app.sahayak.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import app.sahayak.engine.result.ExecutionStatus
import kotlinx.coroutines.*
import java.text.DateFormat
import java.util.Date

@Composable internal fun SavedPanel(vm:AssistantViewModel, state:UiState, enabled:Boolean) {
    val repo=vm.container().history
    val changes by repo.revision.collectAsState()
    var rows by remember { mutableStateOf<List<Triple<String,String,Long>>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    LaunchedEffect(changes,enabled) {
        rows=emptyList()
        if(enabled) try { rows=withContext(Dispatchers.IO){repo.recent()}; failed=false }
        catch(e:android.database.SQLException){failed=true}
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false}, title={Text("सहेजे गए सभी काम मिटाएँ?")},
        confirmButton={TextButton(onClick={confirm=false;scope.launch {
            try { withContext(Dispatchers.IO){repo.clear()} } catch(e:android.database.SQLException){failed=true}
        }}) {Text("मिटाएँ")}}, dismissButton={TextButton(onClick={confirm=false}){Text("रहने दें")}})
    LazyColumn(Modifier.fillMaxWidth().heightIn(max=520.dp).padding(horizontal=16.dp),
        contentPadding=PaddingValues(bottom=24.dp), verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item { Row { Text("सहेजे गए काम",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
            TextButton(onClick={confirm=true}) {Text("इतिहास मिटाएँ")} } }
        if(failed) item { Text("इतिहास नहीं खुला या बदलाव नहीं हो पाया।") }
        if(!enabled) item { Text("इतिहास बंद है। पुराने काम देखने के लिए निजता की सेटिंग में इतिहास चालू करें।") }
        else if(rows.isEmpty() && !failed) item {Text("अभी कोई काम सहेजा नहीं गया।")}
        if(enabled) items(rows) { (id,status,at) ->
            val value=ExecutionStatus.entries.firstOrNull{it.name==status}
            val outcome=when(status) {
                "CANCELLED" -> "रद्द हुआ"
                "PARTIALLY_COMPLETED" -> "कुछ काम हुआ"
                "AMBIGUOUS_COMMAND" -> "और जानकारी चाहिए"
                "COMPLETED_UNVERIFIED" -> "पूरी पुष्टि नहीं हुई"
                else -> statusLabelPublic(value) ?: "नतीजा पता नहीं"
            }
            Column { Text(actionTitles[id] ?: "फ़ोन का काम")
                Text(outcome+" · "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(Date(at)),style=MaterialTheme.typography.bodySmall) }
        }
        item { Text("अभी की बातचीत",style=MaterialTheme.typography.titleLarge) }
        items(state.transcript.asReversed()) { Bubble(it) }
    }
}

@Composable internal fun TracePanel() {
    if (app.sahayak.BuildConfig.DEBUG) SamplePanel()
    val log=Diagnostics.log
    val context=LocalContext.current
    var active by remember { mutableStateOf(log.active()) }
    var dialog by remember { mutableStateOf(false) }
    var exact by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var snapshot by remember { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/tab-separated-values")) { uri ->
        if(uri!=null && log.active() && snapshot.isNotBlank()) {
            val approved=snapshot
            scope.launch {
                val ok=withContext(Dispatchers.IO) { runCatching {
                    checkNotNull(context.contentResolver.openOutputStream(uri)).use{it.write(approved.toByteArray())}
                }.isSuccess }
                message=if(ok) "रिपोर्ट सहेजी गई।" else "रिपोर्ट नहीं सहेजी जा सकी।"
            }
        }
        snapshot="";preview=false
    }
    LaunchedEffect(active) { while(active){delay(1000);active=log.active();if(!active){preview=false;snapshot=""}} }
    TextButton(onClick={dialog=true;exact=false}) {Text(if(active) "जाँच फिर शुरू करें" else "वैकल्पिक जाँच शुरू करें")}
    if(active) {
        TextButton(onClick={log.clear();active=false;preview=false;snapshot=""}){Text("जाँच बंद करें और मिटाएँ")}
        TextButton(onClick={snapshot=log.view();preview=true}){Text("रिपोर्ट देखें")}
    }
    if(message.isNotEmpty())Text(message)
    if(dialog) AlertDialog(onDismissRequest={dialog=false},title={Text("दस मिनट की निजी जाँच")},
        text={Column {Text("काम का प्रकार, नतीजा और समय सिर्फ़ इस फ़ोन की अस्थायी मेमोरी में रहेंगे। आवाज़ रिकॉर्ड नहीं होगी। दोबारा शुरू करने पर पुरानी जाँच मिटेगी।")
            Row {Checkbox(exact,{exact=it});Text("मेरे बोले या लिखे शब्द और सुने गए विकल्प भी कुछ देर दिखाएँ। इनमें निजी जानकारी हो सकती है।")}}},
        confirmButton={TextButton(onClick={snapshot="";Diagnostics.enable(exact);active=true;dialog=false}){Text("सहमति है")}},
        dismissButton={TextButton(onClick={dialog=false}){Text("रहने दें")}})
    if(preview && active) AlertDialog(properties=DialogProperties(securePolicy=SecureFlagPolicy.SecureOn),
        onDismissRequest={preview=false;snapshot=""}, title={Text("जाँच की रिपोर्ट")},
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("नीचे स्थानीय विवरण है। फ़ाइल में बोले गए शब्द नहीं जाएँगे। काम के प्रकार और नतीजे रहेंगे। केवल निजी जगह पर सहेजें।")
            Text(log.view(true).ifEmpty{"अभी कोई जाँच नहीं हुई।"})
        }},confirmButton={TextButton(enabled=snapshot.isNotBlank(),onClick={save.launch("Billu-CP04.tsv")}){Text("शब्द हटाकर सहेजें")}},
        dismissButton={TextButton(onClick={preview=false;snapshot=""}){Text("बंद करें")}})
}
private val actionTitles=mapOf(
"flashlight.on" to "फोन की बत्ती जलाकर अंधेरे में रोशनी करना",
"flashlight.off" to "जलती टॉर्च बुझाना",
"flashlight.status" to "बत्ती जल रही है या नहीं बताना",
"flashlight.brighter" to "टॉर्च की रोशनी बढ़ाना",
"flashlight.dimmer" to "टॉर्च को मंद करना",
"audio.volume_up" to "फोन की आवाज ऊंची करना",
"audio.volume_down" to "शोर घटाकर धीमे बजाना",
"audio.volume_set" to "आवाज का प्रतिशत तय करना",
"audio.volume_max" to "आवाज पूरी तेज करना",
"audio.mute" to "ध्वनि म्यूट करना",
"audio.unmute" to "म्यूट हटाना",
"audio.volume_query" to "आवाज का स्तर बताना",
"audio.ringer_vibrate" to "घंटी के बदले कंपन लगाना",
"audio.ringer_silent" to "फोन साइलेंट करना",
"audio.ringer_normal" to "घंटी वापस चालू करना",
"audio.dnd_on" to "परेशान न करें मोड लगाना",
"audio.dnd_off" to "डीएनडी हटाना",
"display.brightness_up" to "स्क्रीन की चमक बढ़ाना",
"display.brightness_down" to "स्क्रीन की चमक घटाना",
"display.brightness_set" to "स्क्रीन की रोशनी प्रतिशत पर रखना",
"display.brightness_query" to "चमक का स्तर बताना",
"display.auto_brightness_on" to "अपने आप चमक बदलना चालू करना",
"display.auto_brightness_off" to "ऑटो चमक हटाना",
"display.rotation_on" to "फोन घुमाने पर पर्दा घूमने देना",
"display.rotation_off" to "स्क्रीन का घूमना रोकना",
"device.battery_level" to "बैटरी का बचा चार्ज बताना",
"device.charging" to "चार्ज लगने की स्थिति जांचना",
"device.battery_temperature" to "बैटरी का तापमान बताना",
"device.power_saver" to "बिजली बचत मोड जांचना",
"device.storage" to "फाइल रखने की खाली जगह बताना",
"apps.close" to "खुले ऐप से बाहर निकलना",
"device.phone_slow" to "धीमे या अटकते फोन में मदद",
"device.memory" to "रैम की जानकारी देना",
"device.model" to "मोबाइल मॉडल का नाम बताना",
"device.android_version" to "एंड्रॉयड का संस्करण बताना",
"device.time" to "घड़ी का अभी का समय सुनाना",
"device.date" to "आज की तारीख बताना",
"device.day" to "आज का वार बताना",
"device.timezone" to "समय क्षेत्र की जानकारी देना",
"device.internet_status" to "इंटरनेट चल रहा है या नहीं जांचना",
"device.wifi_status" to "वाईफाई जुड़ाव जांचना",
"device.bluetooth_status" to "ब्लूटूथ की स्थिति बताना",
"connectivity.change" to "नेटवर्क कनेक्शन बदलने में मदद",
"settings.open" to "फोन की सेटिंग खोलना",
"apps.open" to "नाम से ऐप खोलना",
"apps.info" to "ऐप की जानकारी दिखाना",
"apps.notification_settings" to "ऐप की सूचनाएं बदलने का पेज खोलना",
"apps.store_search" to "प्ले स्टोर में ऐप तलाशना",
"apps.uninstall" to "फोन से ऐप हटाने का विकल्प दिखाना",
"calls.contact" to "किसी परिचित का नाम या रिश्ता सुनकर फोन मिलाना",
"calls.number" to "बोले हुए नंबर पर फोन लगाना",
"calls.dialer" to "फोन का नंबर पैड दिखाना",
"contacts.tell_number" to "संपर्क का नंबर पढ़ना",
"contacts.show" to "संपर्क का कार्ड दिखाना",
"contacts.add" to "नया संपर्क सहेजना",
"contacts.set_alias" to "रिश्ते से संपर्क जोड़ना",
"messages.sms" to "छोटा संदेश एसएमएस लिखना",
"messages.whatsapp" to "व्हाट्सऐप संदेश तैयार करना",
"messages.email" to "ईमेल का मसौदा बनाना",
"messages.share_text" to "लिखे शब्द दूसरे ऐप से साझा करना",
"alarm.set" to "जगाने का अलार्म रखना",
"alarm.show" to "लगे अलार्म सुनाना",
"alarm.dismiss" to "बजती घंटी रोकना",
"alarm.snooze" to "अलार्म थोड़ी देर टालना",
"timer.start" to "उल्टी गिनती का टाइमर चलाना",
"timer.cancel" to "टाइमर रद्द करना",
"timer.pause" to "टाइमर कुछ देर रोकना",
"timer.resume" to "रुका टाइमर फिर चलाना",
"timer.status" to "टाइमर का बचा समय बताना",
"timer.modify" to "टाइमर की अवधि बदलना",
"timer.system" to "सिस्टम घड़ी के टाइमर दिखाना",
"stopwatch.start" to "स्टॉपवॉच से समय नापना शुरू करना",
"stopwatch.stop" to "स्टॉपवॉच रोकना",
"stopwatch.status" to "स्टॉपवॉच का समय सुनाना",
"stopwatch.reset" to "स्टॉपवॉच शून्य पर लाना",
"reminder.next" to "अगला रिमाइंडर बताना",
"lists.count" to "बिना खरीदे सामान की गिनती",
"lists.purchased" to "खरीदा हुआ सामान बताना",
"lists.snapshot" to "सूची की प्रति नोट में सहेजना",
"device.uptime" to "फोन चालू हुए बीता वक्त बताना",
"fun.coin" to "सिक्का उछाल कर चित पट बताना",
"fun.die" to "पासा फेंकना",
"calc.table" to "गिनती का पहाड़ा सुनाना",
"time.world" to "दूसरे शहर की घड़ी का समय बताना",
"time.after" to "कुछ देर बाद का समय निकालना",
"calc.shift" to "दिन जोड़कर तारीख निकालना",
"calc.day" to "किसी तारीख का वार निकालना",
"calc.age" to "जन्मतिथि से उम्र निकालना",
"calc.diwali" to "त्योहार तक दिन गिनना",
"calc.split" to "बिल बराबर बांटना",
"calc.tip" to "टिप का हिसाब करना",
"calc.discount" to "छूट के बाद दाम निकालना",
"calc.area" to "जमीन के माप बदलना",
"search.weather" to "मौसम की जानकारी खोजना",
"search.news" to "ताजा खबरें खोजना",
"media.recorder" to "आवाज रिकॉर्ड करने वाला ऐप खोलना",
"camera.timed" to "देरी से तस्वीर लेना",
"camera.slow" to "धीमी गति वीडियो बनाना",
"camera.lapse" to "टाइम लैप्स वीडियो बनाना",
"media.forward" to "चलते गाने में आगे बढ़ना",
"media.rewind" to "चलते गाने में पीछे जाना",
"media.stop" to "प्लेबैक समाप्त करना",
"notes.append" to "नोट में और लिखना",
"notes.replace" to "नोट का लिखा बदलना",
"reminder.create" to "काम याद दिलाने का समय रखना",
"reminder.list" to "सभी रिमाइंडर बताना",
"reminder.delete" to "रिमाइंडर हटाना",
"calendar.create" to "कैलेंडर में मुलाकात जोड़ना",
"calendar.open" to "दिन का कार्यक्रम दिखाना",
"camera.open" to "कैमरा खोलना",
"camera.photo" to "फोटो खींचना",
"camera.selfie" to "अपनी सेल्फी लेना",
"camera.video" to "वीडियो रिकॉर्ड करना",
"camera.gallery" to "पुरानी तस्वीरों की गैलरी दिखाना",
"camera.share_photo" to "तस्वीर साझा करना",
"media.play_search" to "गीत ढूंढ कर बजाना",
"media.youtube_search" to "यूट्यूब पर वीडियो खोजना",
"media.pause" to "गाना कुछ देर रोकना",
"media.resume" to "जहां रोका था वहीं से बजाना",
"media.next" to "अगला गाना बजाना",
"media.previous" to "पिछला गाना लगाना",
"search.web" to "इंटरनेट पर जानकारी तलाशना",
"search.website" to "वेबसाइट खोलना",
"search.shopping" to "ऑनलाइन खरीदने के लिए सामान खोजना",
"maps.navigate" to "मंजिल पहुंचने का रास्ता दिखाना",
"maps.find_place" to "शहर में जगह तलाशना",
"maps.nearby" to "आसपास की दुकान या सेवा खोजना",
"maps.saved_place" to "घर या दफ्तर का रास्ता बताना",
"notes.create" to "नई बात नोट में लिखना",
"notes.list" to "पुराने नोटों की सूची दिखाना",
"notes.read_last" to "सबसे नया नोट पढ़ना",
"notes.search" to "नोट में शब्द खोजना",
"notes.delete" to "नोट मिटाना",
"lists.add" to "सामान को सूची में जोड़ना",
"lists.show" to "खरीदारी की सूची सुनाना",
"lists.check" to "खरीदे सामान पर निशान लगाना",
"lists.clear" to "सूची खाली करना",
"calc.arithmetic" to "जोड़ घटाव और हिसाब करना",
"calc.convert" to "माप की इकाइयां बदलना",
"files.downloads" to "डाउनलोड फोल्डर खोलना",
"files.picker" to "फाइल चुनना",
"files.pdf" to "पीडीएफ दस्तावेज खोलना",
"files.share" to "फाइल साझा करना",
"assistant.help" to "बिल्लू के काम समझाना",
"assistant.stop" to "काम रद्द करना",
"assistant.repeat" to "अभी कही बात दोहराना",
"assistant.speech_slower" to "धीरे बोलकर बताना",
"assistant.speech_faster" to "तेज बोलकर बताना",
"assistant.greeting" to "अभिवादन का जवाब देना",
"assistant.thanks" to "धन्यवाद का जवाब देना",
"assistant.identity" to "बिल्लू का परिचय देना",
"assistant.settings" to "बिल्लू की सेटिंग खोलना",
"character.dance" to "नाचकर दिखाना",
"character.run" to "दौड़कर दिखाना",
"character.meow" to "म्याऊँ करना",
"character.groom" to "पंजे और फर साफ़ करना",
"character.sleep" to "सोने का अभिनय करना",
"character.knock" to "स्क्रीन पर दस्तक देना",
"character.show" to "बिल्लू को सामने बुलाना",
"character.hide" to "बिल्लू को छिपाना",
"social.chat" to "हालचाल पूछना और जवाब देना",
"social.play" to "हल्का मज़ाक करना",
"social.praise" to "तारीफ़ या शिकायत समझना",
"social.feelings" to "भावना पर सहज प्रतिक्रिया देना",
"social.story" to "छोटी कहानी सुनाना",
"social.riddle" to "पहेली खेलना",
"social.name" to "नाम याद रखने की अनुमति लेना",
"social.forget" to "याद रखी बात हटाना",
"social.end" to "बातचीत समाप्त करना",
"calendar.holiday" to "त्योहार की तारीख बताना",
"camera.first" to "चुनी गैलरी की पहली तस्वीर दिखाना",
"camera.delete" to "चुनी हुई तस्वीर हटाना",
"apps.status" to "व्हाट्सऐप स्टेटस दिखाना",
"apps.compose" to "चुने ऐप में लिखना",
"device.shutdown" to "फोन बंद करने की सीमा बताना",
"audio.caller_tune" to "कॉलर ट्यून की सीमा बताना",
"assistant.clarify" to "एक ज़रूरी सवाल पूछना",
"assistant.correct" to "पिछला निर्देश सुधारना",
"assistant.sequence" to "काम क्रम में करना",
"assistant.ignore" to "दूसरे लोगों की बात पर काम न करना",
"assistant.restore" to "पिछला सुरक्षित बदलाव वापस लेना",
)
