package app.sahayak.capabilities

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.net.ssl.HttpsURLConnection

/** Optional user-supplied credential. No key in the APK, URL, backups or logs. */
object YoutubeLookup {
    private const val ALIAS = "billu.youtube.v1"
    private fun prefs(c: Context) = c.getSharedPreferences(ALIAS, Context.MODE_PRIVATE)
    fun configured(c: Context) = prefs(c).contains("ciphertext")
    fun clear(c: Context) { prefs(c).edit().clear().apply() }

    // A personal shortcut stores only its spoken label and a validated ID. Never open pasted URLs directly.
    private fun videos(c: Context) = c.getSharedPreferences("billu.saved.videos", Context.MODE_PRIVATE)
    private fun label(text: String) = text.trim().lowercase().replace(Regex("""\s+"""), " ")
    fun titles(c: Context) = videos(c).all.keys.sorted()
    fun removeVideo(c: Context, name: String) = videos(c).edit().remove(label(name)).apply()
    fun clearVideos(c: Context) = videos(c).edit().clear().apply()

    internal fun linkId(link: String): String? {
        val uri = Uri.parse(link.trim())
        if (uri.scheme != "https" || uri.userInfo != null || uri.port != -1) return null
        val parts = uri.pathSegments
        val id = when (uri.encodedAuthority?.lowercase()) {
            "youtu.be" -> parts.singleOrNull()
            "youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com" -> when {
                uri.path == "/watch" -> uri.getQueryParameters("v").singleOrNull()
                parts.size == 2 && parts.first() in setOf("shorts", "live", "embed") -> parts.last()
                else -> null
            }
            else -> null
        }
        return id?.takeIf { it.matches(Regex("[a-zA-Z0-9_-]{11}")) }
    }

    fun addVideo(c: Context, name: String, link: String): Boolean {
        val id = linkId(link) ?: return false
        val title = label(name)
        if (title.length !in 1..70 || videos(c).contains(title)) return false
        // Reject labels that the actual spoken phrase would route to a device action.
        val engine = app.sahayak.engine.AssistantEngine({ java.time.LocalDateTime.now() }, { 0L })
        val action = engine.process("बिल्लू $title चला दो").actions.singleOrNull()
            as? app.sahayak.engine.Action.Execute ?: return false
        if (action.command.intent != app.sahayak.engine.intent.IntentType.PLAY_MUSIC ||
            action.command.entities.query != title) return false
        videos(c).edit().putString(title, id).apply()
        return true
    }

    private fun secret(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    fun save(c: Context, key: String): Boolean = runCatching {
        require(key.matches(Regex("[A-Za-z0-9_-]{25,100}")))
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secret(true))
        val data = cipher.doFinal(key.toByteArray())
        prefs(c).edit().putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ciphertext", Base64.encodeToString(data, Base64.NO_WRAP)).commit()
    }.getOrDefault(false)

    private fun read(c: Context): String {
        fun bytes(name: String) = Base64.decode(prefs(c).getString(name, null)!!, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secret(false), GCMParameterSpec(128, bytes("iv")))
        return String(cipher.doFinal(bytes("ciphertext")), Charsets.UTF_8)
    }

    internal fun url(title: String): String =
        Uri.parse("https://youtube.googleapis.com/youtube/v3/search").buildUpon()
            .appendQueryParameter("part", "snippet").appendQueryParameter("type", "video")
            .appendQueryParameter("order", "relevance").appendQueryParameter("safeSearch", "moderate")
            .appendQueryParameter("regionCode", "IN").appendQueryParameter("maxResults", "1")
            .appendQueryParameter("fields", "items(id/videoId)").appendQueryParameter("q", title).build().toString()

    internal fun watchUrl(body: String): Uri? {
        val id = runCatching { JSONObject(body).getJSONArray("items").getJSONObject(0)
            .getJSONObject("id").getString("videoId") }.getOrNull() ?: return null
        if (!id.matches(Regex("[a-zA-Z0-9_-]{11}"))) return null
        return Uri.parse("https://www.youtube.com/watch?v=$id")
    }

    @Suppress("DEPRECATION")
    private fun fetch(c: Context, endpoint: String, key: String): String {
        val conn = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            conn.connectTimeout = 3000
            conn.readTimeout = 3500
            conn.instanceFollowRedirects = false
            conn.useCaches = false
            conn.setRequestProperty("X-Goog-Api-Key", key)
            conn.setRequestProperty("X-Android-Package", c.packageName)
            val info = c.packageManager.getPackageInfo(c.packageName, android.content.pm.PackageManager.GET_SIGNATURES)
            info.signatures?.firstOrNull()?.let {
                val cert = MessageDigest.getInstance("SHA-1").digest(it.toByteArray())
                conn.setRequestProperty("X-Android-Cert", cert.joinToString("") { b -> "%02X".format(b) })
            }
            if (conn.responseCode != 200) return ""
            return conn.inputStream.bufferedReader().use { reader ->
                val data = CharArray(8192)
                var size = 0
                while (size < data.size) {
                    val read = reader.read(data, size, data.size - size)
                    if (read < 0) break
                    size += read
                }
                String(data, 0, size)
            }
        } finally { conn.disconnect() }
    }

    internal suspend fun resolve(c: Context, title: String, transport: (Context, String, String) -> String = ::fetch): Uri? {
        videos(c).getString(label(title), null)?.takeIf { it.matches(Regex("[a-zA-Z0-9_-]{11}")) }?.let {
            return Uri.parse("https://www.youtube.com/watch?v=$it")
        }
        if (!configured(c) || title.isBlank() || title.length > 160) return null
        return withContext(Dispatchers.IO) {
            runCatching { watchUrl(transport(c, url(title), read(c))) }.getOrNull()
        }
    }
}
