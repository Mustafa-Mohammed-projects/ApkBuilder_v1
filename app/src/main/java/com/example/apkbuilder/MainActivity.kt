package com.example.apkbuilder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { App() } } }
    }
}

fun install(ctx: Context, apk: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fp", apk)
    ctx.startActivity(Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val sp = remember { ctx.getSharedPreferences("cfg", 0) }
    var url by remember { mutableStateOf(sp.getString("u", "")!!) }
    var ready by remember { mutableStateOf(Local.ready(ctx)) }
    var zip by remember { mutableStateOf<Uri?>(null) }
    var offline by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var apk by remember { mutableStateOf<File?>(null) }
    val log = remember { mutableStateListOf<String>() }
    val scope = rememberCoroutineScope()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { zip = it ?: zip }
    val addLog: (String) -> Unit = { log.add(it); if (log.size > 300) log.removeAt(0) }
    fun run(block: () -> Unit) {
        busy = true
        scope.launch(Dispatchers.IO) {
            try { block() } catch (e: Exception) { addLog("خطأ: ${e.message}") }
            busy = false
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("1) الأدوات: " + if (ready) "جاهزة ✓" else "غير مثبتة")
        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(),
            label = { Text("رابط ZIP للأدوات (jdk / gradle / sdk)") }, singleLine = true)
        Button(enabled = !busy && url.startsWith("http"), modifier = Modifier.fillMaxWidth(), onClick = {
            sp.edit().putString("u", url).apply()
            run { Local.installToolchain(ctx, url.trim(), addLog); ready = Local.ready(ctx) }
        }) { Text("تثبيت الأدوات") }

        Text("2) المشروع")
        OutlinedButton({ pick.launch(arrayOf("application/zip", "application/octet-stream")) }, Modifier.fillMaxWidth()) {
            Text(zip?.lastPathSegment ?: "اختيار مشروع Kotlin (ZIP)")
        }
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Checkbox(offline, { offline = it }); Text("بدون إنترنت (يستخدم الكاش)")
        }
        Button(enabled = !busy && ready && zip != null, modifier = Modifier.fillMaxWidth(), onClick = {
            apk = null; log.clear()
            run {
                addLog("استيراد المشروع...")
                val proj = Local.importProject(ctx, zip!!)
                apk = Local.build(ctx, proj, offline, addLog)
                addLog("تم! APK جاهز ✓")
            }
        }) { Text(if (busy) "جارٍ العمل..." else "ابنِ APK") }
        apk?.let { f -> Button({ install(ctx, f) }, Modifier.fillMaxWidth()) { Text("تثبيت التطبيق") } }
        log.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
    }
}
