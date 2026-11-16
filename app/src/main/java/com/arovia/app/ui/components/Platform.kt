package com.arovia.app.ui.components

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.FileProvider
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.arovia.app.health.HealthConnectSource
import java.io.File
import java.util.Locale

class ImageSource(val takePhoto: () -> Unit, val pickPhoto: () -> Unit)

/**
 * Camera + gallery without runtime permissions: the system camera app and the system photo picker
 * hand back just the one image the user chooses.
 */
@Composable
fun rememberImageSource(onImage: (Uri) -> Unit): ImageSource {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<Uri?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = pending
        if (ok && u != null) onImage(u)
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) onImage(uri) }
    return remember {
        ImageSource(
            takePhoto = {
                val dir = File(ctx.cacheDir, "captures").apply { mkdirs() }
                val f = File.createTempFile("cap_", ".jpg", dir)
                val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
                pending = uri
                camera.launch(uri)
            },
            pickPhoto = { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        )
    }
}

/** Increments each time the app returns to the foreground — used to refresh permission status after Settings. */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

@Composable
fun rememberHealthPermissionRequest(onResult: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { onResult() }
    return { try { launcher.launch(HealthConnectSource.ALL_PERMISSIONS) } catch (_: Exception) { onResult() } }
}

@Composable
fun rememberNotificationPermissionRequest(onResult: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onResult() }
    val ctx = LocalContext.current
    return {
        if (Build.VERSION.SDK_INT >= 33) launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else openAppNotificationSettings(ctx)
    }
}

fun openAppNotificationSettings(ctx: Context) {
    val i = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }
}

fun openChannelSettings(ctx: Context, channelId: String) {
    if (Build.VERSION.SDK_INT >= 26) {
        val i = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, channelId).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    } else openAppNotificationSettings(ctx)
}

fun openExactAlarmSettings(ctx: Context) {
    if (Build.VERSION.SDK_INT >= 31) {
        val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(i) }
    }
}

fun openAppSettings(ctx: Context) {
    val i = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { ctx.startActivity(i) }
}

fun openHealthConnectSettings(ctx: Context) {
    val i = Intent("androidx.health.ACTION_HEALTH_CONNECT_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (_: ActivityNotFoundException) { openHealthConnectStore(ctx) }
}

fun openHealthConnectStore(ctx: Context) {
    val uri = Uri.parse("market://details?id=${HealthConnectSource.PROVIDER_PACKAGE}&url=healthconnect%3A%2F%2Fonboarding")
    val i = Intent(Intent.ACTION_VIEW, uri).apply { setPackage("com.android.vending"); putExtra("overlay", true); putExtra("callerId", ctx.packageName); addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    try { ctx.startActivity(i) } catch (_: ActivityNotFoundException) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=${HealthConnectSource.PROVIDER_PACKAGE}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

// ------------------------------------------------------------------- speech

@Composable
fun rememberSpeechInput(language: String, onText: (String) -> Unit, onUnavailable: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
        }
    }
    return {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Arovia AI")
            languageTag(language)?.let { putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
        }
        try { launcher.launch(i) } catch (_: ActivityNotFoundException) { onUnavailable() }
    }
}

fun languageTag(name: String): String? = when (name.lowercase()) {
    "english" -> "en-IN"; "hindi" -> "hi-IN"; "tamil" -> "ta-IN"; "telugu" -> "te-IN"; "kannada" -> "kn-IN"
    "malayalam" -> "ml-IN"; "marathi" -> "mr-IN"; "bengali" -> "bn-IN"; "gujarati" -> "gu-IN"; "punjabi" -> "pa-IN"
    "spanish" -> "es-ES"; "french" -> "fr-FR"; "german" -> "de-DE"; "arabic" -> "ar-SA"
    else -> null
}

class SpeechOut(ctx: Context, private val language: String) {
    private var ready = false
    private var queued: String? = null
    private var tts: TextToSpeech? = null

    init {
        tts = TextToSpeech(ctx.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val loc = languageTag(language)?.let { Locale.forLanguageTag(it) } ?: Locale.getDefault()
                val r = tts?.setLanguage(loc)
                if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts?.setLanguage(Locale.getDefault())
                ready = true
                queued?.let { speak(it) }; queued = null
            }
        }
    }

    fun speak(text: String) {
        if (!ready) { queued = text; return }
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "arovia")
    }

    fun stop() { tts?.stop() }
    fun shutdown() { tts?.stop(); tts?.shutdown(); tts = null }
}

@Composable
fun rememberSpeechOut(language: String): SpeechOut {
    val ctx = LocalContext.current
    val out = remember(language) { SpeechOut(ctx, language) }
    DisposableEffect(out) { onDispose { out.shutdown() } }
    return out
}
