package com.b13.mauselite

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Bundle
import android.util.DisplayMetrics
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import rikka.shizuku.Shizuku
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {
    private val requestPermissionsCode = 44
    private val requestShizukuCode = 77

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.POST_NOTIFICATIONS), requestPermissionsCode
            )
        }
        setContent {
            MaterialTheme(colorScheme = scheme()) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color(0xFF08070A)
                ) {
                    B13Screen(this)
                }
            }
        }
    }

    private fun scheme() = darkColorScheme(
        primary = Color(0xFFE11D33),
        secondary = Color(0xFF7A1626),
        background = Color(0xFF08070A),
        surface = Color(0xFF10090C),
        onPrimary = Color.White,
        onSurface = Color(0xFFF3E8EA)
    )

    private fun toast(message: String) {
        runOnUiThread { Toast.makeText(this, message, Toast.LENGTH_LONG).show() }
    }

    private fun connect() {
        if (!B13Bridge.shizukuRunning()) {
            toast("Abra o Shizuku e inicie o serviço.")
            return
        }
        if (!B13Bridge.granted()) {
            Shizuku.requestPermission(requestShizukuCode)
            return
        }
        B13Bridge.bind(this) { ok, message -> toast(if (ok) "Conectado ao serviço do B13." else message) }
    }

    private fun startMapping(config: Prefs.Config) {
        val pkg = config.targetPackage
        if (pkg.isBlank()) {
            toast("Escolha o app alvo primeiro.")
            return
        }
        B13Bridge.bind(this) { ok, message ->
            if (!ok) {
                toast(message)
                return@bind
            }
            val uid = try {
                packageManager.getApplicationInfo(pkg, 0).uid
            } catch (_: Exception) {
                -1
            }
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getRealMetrics(metrics)
            val result = B13Bridge.start(
                this, config, pkg, uid, metrics.widthPixels, metrics.heightPixels
            )
            toast(result ?: "O serviço privilegiado não respondeu.")
            startService(Intent(this, MapperService::class.java))
        }
    }

    private fun stopMapping() {
        B13Bridge.stop(full = true)
        stopService(Intent(this, MapperService::class.java))
        toast("Mapeamento parado.")
    }

    @Composable
    private fun B13Screen(activity: MainActivity) {
        var tab by remember { mutableIntStateOf(0) }
        var config by remember { mutableStateOf(Prefs.load(activity)) }
        var shizuku by remember { mutableStateOf("Consultando Shizuku…") }
        var status by remember { mutableStateOf("Serviço ainda não iniciado.") }
        var connected by remember { mutableStateOf(false) }
        var search by remember { mutableStateOf("") }
        var pointerVersion by remember { mutableIntStateOf(0) }

        val pickPointer = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            try {
                activity.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(Prefs.pointerFile(activity)).use { output ->
                        input.copyTo(output)
                    }
                }
                pointerVersion++
                activity.toast("Ponteiro PNG salvo.")
            } catch (error: Exception) {
                activity.toast("Não foi possível salvar o PNG: ${error.message}")
            }
        }

        val apps = remember {
            val pm = activity.packageManager
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            pm.queryIntentActivities(intent, 0)
                .mapNotNull { info ->
                    val label = info.loadLabel(pm).toString()
                    AppItem(label, info.activityInfo.packageName)
                }
                .distinctBy { it.pkg }
                .sortedBy { it.label.lowercase() }
        }

        LaunchedEffect(Unit) {
            B13Bridge.bind(activity) { ok, message ->
                shizuku = if (ok) B13Bridge.identity() else "Desconectado: $message"
                connected = ok
            }
            while (true) {
                shizuku = B13Bridge.identity()
                connected = B13Bridge.state() != null
                status = B13Bridge.status() ?: "Serviço privilegiado não conectado."
                delay(1000)
            }
        }

        fun update(block: (Prefs.Config) -> Prefs.Config) {
            val next = block(config)
            config = next
            Prefs.save(activity, next)
        }

        Column(Modifier.fillMaxSize()) {
            Text(
                "B13 mause lite",
                color = Color.White,
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)
            )
            TabRow(
                selectedTabIndex = tab,
                containerColor = Color(0xFF0B0709),
                contentColor = Color(0xFFE11D33)
            ) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("App alvo") })
                Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Configurações") })
            }
            when (tab) {
                0 -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Card {
                        Text("Conexão do app", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(shizuku, color = Color(0xFFF3E8EA), fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AccentButton("Conectar") { activity.connect() }
                            AccentButton("Parar", outlined = true) { activity.stopMapping() }
                        }
                    }
                    Card {
                        Text(
                            config.targetPackage.ifEmpty { "Nenhum app alvo escolhido" },
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            label = { Text("Buscar app") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        val filtered = apps.filter {
                            it.label.contains(search, true) || it.pkg.contains(search, true)
                        }
                        LazyColumn(
                            Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                        ) {
                            items(filtered) { item ->
                                val selected = item.pkg == config.targetPackage
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            update { it.copy(targetPackage = item.pkg) }
                                        }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (selected) "●" else "○",
                                        color = if (selected) Color(0xFFE11D33) else Color(0xFF7A1626),
                                        modifier = Modifier.padding(end = 10.dp)
                                    )
                                    Column {
                                        Text(item.label, color = Color.White, fontSize = 14.sp)
                                        Text(item.pkg, color = Color(0xFF9C8C90), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        AccentButton("Iniciar mapeamento") { activity.startMapping(config) }
                    }
                    Card {
                        Text("Diagnóstico", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            status,
                            color = Color(0xFFD7C7CB),
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Serviço conectado: ${if (connected) "sim" else "não"}",
                            color = Color(0xFF9C8C90),
                            fontSize = 12.sp
                        )
                    }
                }
                1 -> Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Card {
                        Text("Ponteiro do mouse", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Escolha um PNG próprio para a seta. Sem PNG, o B13 usa uma seta vetorial interna.",
                            color = Color(0xFFC9B9BD),
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val file = remember(pointerVersion) { Prefs.pointerFile(activity) }
                            val bitmap = remember(pointerVersion) {
                                if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                            }
                            val box = Modifier
                                .size(64.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, Color(0xFF7A1626), RoundedCornerShape(10.dp))
                            if (bitmap != null) {
                                Image(
                                    bitmap = bitmap.asImageBitmap(),
                                    contentDescription = "Prévia do ponteiro",
                                    contentScale = ContentScale.Fit,
                                    modifier = box
                                )
                            } else {
                                Text(
                                    "PADRÃO",
                                    color = Color(0xFF9C8C90),
                                    fontSize = 10.sp,
                                    modifier = box.padding(16.dp)
                                )
                            }
                            Spacer(Modifier.size(14.dp))
                            AccentButton("Escolher PNG") { pickPointer.launch("image/*") }
                        }
                        Spacer(Modifier.height(12.dp))
                        SliderField("Tamanho da seta", config.pointerSizeDp, 12f..48f) {
                            update { c -> c.copy(pointerSizeDp = it) }
                        }
                        SliderField("Ponto de click X", config.hotspotX, 0f..1f) {
                            update { c -> c.copy(hotspotX = it) }
                        }
                        SliderField("Ponto de click Y", config.hotspotY, 0f..1f) {
                            update { c -> c.copy(hotspotY = it) }
                        }
                    }
                    Card {
                        Text("Movimento", color = Color.White, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        SliderField("Sensibilidade X", config.sensitivityX, 0f..500f) {
                            update { c -> c.copy(sensitivityX = it) }
                        }
                        SliderField("Sensibilidade Y", config.sensitivityY, 0f..500f) {
                            update { c -> c.copy(sensitivityY = it) }
                        }
                        SliderField("Força da curva", config.acceleration, 0f..1f) {
                            update { c -> c.copy(acceleration = it) }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Curva quadratica", color = Color(0xFFF3E8EA))
                            Switch(checked = config.curve, onCheckedChange = {
                                update { c -> c.copy(curve = it) }
                            })
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Reiniciar câmera na borda", color = Color(0xFFF3E8EA))
                            Switch(checked = config.resetAtEdge, onCheckedChange = {
                                update { c -> c.copy(resetAtEdge = it) }
                            })
                        }
                    }
                }
            }
        }
    }
}

private data class AppItem(val label: String, val pkg: String)

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, Color(0xFF7A1626), RoundedCornerShape(16.dp))
            .padding(16.dp)
    ) {
        content()
    }
}

@Composable
private fun AccentButton(text: String, outlined: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        colors = if (outlined) {
            ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFE11D33))
        } else {
            ButtonDefaults.buttonColors(containerColor = Color(0xFFB3142B))
        },
        modifier = Modifier.height(44.dp)
    ) {
        Text(text)
    }
}

@Composable
private fun SliderField(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Text(
        "$label: ${String.format("%.2f", value)}",
        color = Color(0xFFF3E8EA),
        fontSize = 13.sp
    )
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        modifier = Modifier.fillMaxWidth()
    )
}
