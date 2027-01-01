package com.ytmusic.rust.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.ytmusic.rust.ui.components.adaptiveDialogContainerColor
import com.ytmusic.rust.ui.components.adaptiveDialogShape
import com.ytmusic.rust.ui.theme.YtBlack
import com.ytmusic.rust.ui.theme.YtRed
import com.ytmusic.rust.ui.theme.YtSurface
import com.ytmusic.rust.ui.theme.YtTextPrimary
import com.ytmusic.rust.ui.theme.YtTextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import uniffi.ytmusic_core.AccountInfo
import uniffi.ytmusic_core.YtMusicEngine
import java.util.concurrent.atomic.AtomicBoolean

private const val GOOGLE_LOGIN_URL =
    "https://accounts.google.com/ServiceLogin?service=youtube&uilel=3&passive=true&continue=https%3A%2F%2Fmusic.youtube.com%2F&hl=es"

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun GoogleLoginScreen(
    engine: YtMusicEngine,
    onBack: () -> Unit,
    onSignedIn: (AccountInfo) -> Unit
) {
    val scope = rememberCoroutineScope()
    var pageLoading by remember { mutableStateOf(true) }
    var finishingLogin by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    val submitted = remember { AtomicBoolean(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(YtBlack)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(YtSurface)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Atrás",
                    tint = YtTextPrimary
                )
            }
            Spacer(Modifier.width(4.dp))
            Text(
                text = "Iniciar sesión con Google",
                color = YtTextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        if (pageLoading || finishingLogin) {
            LinearProgressIndicator(
                color = YtRed,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (errorMsg != null) {
            Text(
                text = errorMsg!!,
                color = YtRed,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(YtSurface)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val cookieManager = CookieManager.getInstance()
                    cookieManager.setAcceptCookie(true)
                    WebView(ctx).apply {
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        // Remove WebView marker so Google Sign-In allows login cleanly
                        settings.userAgentString = settings.userAgentString
                            .replace("; wv", "")
                            .replace("Version/4.0 ", "")

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageStarted(
                                view: WebView?,
                                url: String?,
                                favicon: android.graphics.Bitmap?
                            ) {
                                pageLoading = true
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                pageLoading = false
                                val currentUrl = url ?: return
                                if (!currentUrl.startsWith("https://music.youtube.com")) return
                                val cookie = cookieManager.getCookie("https://music.youtube.com") ?: return
                                if (!cookie.contains("SAPISID=") && !cookie.contains("__Secure-3PAPISID=")) {
                                    return
                                }
                                if (!submitted.compareAndSet(false, true)) return
                                finishingLogin = true
                                errorMsg = null

                                val js = """
                                    (function() {
                                      try {
                                        var dsid = (window.ytcfg && window.ytcfg.get) ? (window.ytcfg.get('DATASYNC_ID') || '') : '';
                                        var vd = (window.ytcfg && window.ytcfg.get) ? (window.ytcfg.get('VISITOR_DATA') || '') : '';
                                        return JSON.stringify({ dataSyncId: dsid, visitorData: vd });
                                      } catch (e) {
                                        return JSON.stringify({ dataSyncId: '', visitorData: '' });
                                      }
                                    })();
                                """.trimIndent()

                                view?.evaluateJavascript(js) { raw ->
                                    var dataSyncId: String? = null
                                    var visitorData: String? = null
                                    try {
                                        if (raw != null && raw != "null") {
                                            val unquoted = JSONObject("{\"v\":$raw}").getString("v")
                                            val obj = JSONObject(unquoted)
                                            dataSyncId = obj.optString("dataSyncId").takeIf { it.isNotBlank() }
                                            visitorData = obj.optString("visitorData").takeIf { it.isNotBlank() }
                                        }
                                    } catch (_: Exception) {
                                    }

                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            runCatching {
                                                engine.signInWithCookies(cookie, dataSyncId, visitorData)
                                            }
                                        }
                                        res.onSuccess { info ->
                                            finishingLogin = false
                                            onSignedIn(info)
                                        }.onFailure { err ->
                                            finishingLogin = false
                                            submitted.set(false)
                                            errorMsg = err.message ?: "No se pudo completar el inicio de sesión"
                                        }
                                    }
                                }
                            }
                        }
                        loadUrl(GOOGLE_LOGIN_URL)
                    }
                }
            )

            if (finishingLogin) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(YtBlack.copy(alpha = 0.78f)),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = YtRed)
                        Text("Conectando tu cuenta…", color = YtTextPrimary, fontSize = 15.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun AccountDialog(
    account: AccountInfo,
    onDismiss: () -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = adaptiveDialogShape(),
        containerColor = adaptiveDialogContainerColor(),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (account.signedIn && !account.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = account.avatarUrl,
                        contentDescription = account.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.AccountCircle,
                        contentDescription = null,
                        tint = if (account.signedIn) YtRed else YtTextSecondary,
                        modifier = Modifier.size(40.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = if (account.signedIn) (account.name ?: "Cuenta de Google") else "Sin sesión",
                        color = YtTextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    val handle = account.handle
                    if (account.signedIn && !handle.isNullOrBlank()) {
                        Text(handle, color = YtTextSecondary, fontSize = 12.sp)
                    }
                }
            }
        },
        text = {
            Text(
                text = if (account.signedIn) {
                    "Tu cuenta de YouTube Music está conectada. Se sincronizan tus recomendaciones, playlists, Me gusta e historial de reproducción."
                } else {
                    "Inicia sesión con Google para ver tus recomendaciones personalizadas, playlists, canciones con Me gusta y guardar tu historial en tu cuenta."
                },
                color = YtTextSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            if (account.signedIn) {
                Button(
                    onClick = onSignOutClick,
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed)
                ) {
                    Text("Cerrar sesión", color = Color.White)
                }
            } else {
                Button(
                    onClick = onSignInClick,
                    colors = ButtonDefaults.buttonColors(containerColor = YtRed)
                ) {
                    Text("Iniciar sesión", color = Color.White)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = YtTextSecondary)
            }
        }
    )
}
