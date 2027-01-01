package com.moon.player.online

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.moon.player.Palette
import java.security.MessageDigest

/**
 * Optional YouTube Music auth & anti-bot token store (Cookie + SAPISIDHASH + poToken + visitorData).
 * Works completely anonymously when empty.
 */
object YtmAuthStore {
    private const val PREFS = "moon_ytm_auth"
    private const val KEY_COOKIE = "cookie"
    private const val KEY_PO_TOKEN = "po_token"
    private const val KEY_VISITOR = "visitor_data"

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getCookie(ctx: Context): String = sp(ctx).getString(KEY_COOKIE, "") ?: ""
    fun getPoToken(ctx: Context): String = sp(ctx).getString(KEY_PO_TOKEN, "") ?: ""
    fun getVisitorData(ctx: Context): String = sp(ctx).getString(KEY_VISITOR, "") ?: ""

    fun isSignedIn(ctx: Context): Boolean = extractSapisid(getCookie(ctx)) != null

    fun saveCookie(ctx: Context, cookie: String) {
        sp(ctx).edit().putString(KEY_COOKIE, cookie.trim()).apply()
    }

    fun saveTokens(ctx: Context, poToken: String, visitorData: String) {
        sp(ctx).edit()
            .putString(KEY_PO_TOKEN, poToken.trim())
            .putString(KEY_VISITOR, visitorData.trim())
            .apply()
    }

    fun clear(ctx: Context) {
        sp(ctx).edit().clear().apply()
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (_: Throwable) {
        }
    }

    fun authHeaders(ctx: Context, origin: String = "https://music.youtube.com"): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        val visitor = getVisitorData(ctx)
        if (visitor.isNotBlank()) out["X-Goog-Visitor-Id"] = visitor
        val cookie = getCookie(ctx)
        if (cookie.isBlank()) return out
        out["Cookie"] = cookie
        val sapisid = extractSapisid(cookie) ?: return out
        val ts = System.currentTimeMillis() / 1000L
        val hash = sha1Hex("$ts $sapisid $origin")
        out["Authorization"] = "SAPISIDHASH ${ts}_$hash"
        out["X-Goog-AuthUser"] = "0"
        out["X-Origin"] = origin
        return out
    }

    private fun extractSapisid(cookie: String): String? {
        if (cookie.isBlank()) return null
        val parts = cookie.split(';')
        for (raw in parts) {
            val idx = raw.indexOf('=')
            if (idx <= 0) continue
            val k = raw.substring(0, idx).trim()
            val v = raw.substring(idx + 1).trim()
            if ((k == "SAPISID" || k == "__Secure-3PAPISID") && v.isNotBlank()) return v
        }
        return null
    }

    private fun sha1Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YtmAuthDialog(
    ctx: Context,
    pal: Palette,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
) {
    var modeWeb by remember { mutableStateOf(true) }
    var poToken by remember { mutableStateOf(YtmAuthStore.getPoToken(ctx)) }
    var visitorData by remember { mutableStateOf(YtmAuthStore.getVisitorData(ctx)) }
    var status by remember { mutableStateOf(if (YtmAuthStore.isSignedIn(ctx)) "Signed in to YouTube Music" else "Sign in below or configure optional PO Token") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = pal.bg,
        titleContentColor = pal.text,
        textContentColor = pal.text,
        title = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Online Account & Tokens", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(status, color = pal.accent, fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { modeWeb = true }) {
                        Text("YTM Login", color = if (modeWeb) pal.accent else pal.muted, fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = { modeWeb = false }) {
                        Text("PO Token / Visitor", color = if (!modeWeb) pal.accent else pal.muted, fontWeight = FontWeight.Bold)
                    }
                }
                if (modeWeb) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        factory = { context ->
                            WebView(context).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        val ck = CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty()
                                        if (ck.contains("SAPISID=") || ck.contains("__Secure-3PAPISID=")) {
                                            YtmAuthStore.saveCookie(context, ck)
                                            status = "Captured YTM session! Tap Done to sync."
                                        }
                                    }
                                }
                                loadUrl("https://accounts.google.com/ServiceLogin?service=youtube&continue=https%3A%2F%2Fmusic.youtube.com%2F")
                            }
                        }
                    )
                } else {
                    val tfColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = pal.accent,
                        unfocusedBorderColor = pal.muted.copy(alpha = 0.35f),
                        focusedTextColor = pal.text,
                        unfocusedTextColor = pal.text,
                        cursorColor = pal.accent,
                    )
                    OutlinedTextField(
                        value = poToken,
                        onValueChange = { poToken = it },
                        label = { Text("PO Token (optional)", color = pal.muted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = visitorData,
                        onValueChange = { visitorData = it },
                        label = { Text("Visitor Data (optional)", color = pal.muted, fontSize = 12.sp) },
                        singleLine = true,
                        colors = tfColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Optional: helps bypass YouTube 403 throttling if direct clients are rate-limited. Piped & Invidious fallbacks run automatically.",
                        color = pal.muted,
                        fontSize = 11.sp
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val ck = try { CookieManager.getInstance().getCookie("https://music.youtube.com").orEmpty() } catch (_: Throwable) { "" }
                if (ck.contains("SAPISID=") || ck.contains("__Secure-3PAPISID=")) {
                    YtmAuthStore.saveCookie(ctx, ck)
                }
                YtmAuthStore.saveTokens(ctx, poToken, visitorData)
                onSaved()
            }) { Text("Done", color = pal.accent, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (YtmAuthStore.isSignedIn(ctx)) {
                    TextButton(onClick = {
                        YtmAuthStore.clear(ctx)
                        onSaved()
                    }) { Text("Sign Out", color = pal.comp2) }
                }
                TextButton(onClick = onDismiss) { Text("Close", color = pal.muted) }
            }
        }
    )
}
