package com.macrodeck.mobile

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private val Bg = Color(0xFF101116)
private val Panel = Color(0xFF1B1D26)
private val Purple = Color(0xFF8B7CFF)

class MainActivity : ComponentActivity() {
    private lateinit var hid: HidController
    private var status by mutableStateOf("Bluetooth sin iniciar")
    private var importedMacros by mutableStateOf<List<Macro>?>(null)
    private var importRevision by mutableIntStateOf(0)
    private var pendingExportJson: String = ""
    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
            try { contentResolver.openOutputStream(uri)?.use { it.write(pendingExportJson.toByteArray(Charsets.UTF_8)) }; status = "Perfil exportado" }
            catch (_: Exception) { status = "No se pudo exportar el perfil" }
        }
    }
    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Archivo vacío")
                importedMacros = decodeMacros(json)
                importRevision++
                status = "Perfil importado"
            } catch (_: Exception) { status = "Archivo de perfil no válido" }
        }
    }
    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it }) hid.start() else status = "Permiso Bluetooth denegado"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        hid = HidController(this) { message -> runOnUiThread { status = message } }
        val macros = loadMacros()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary = Purple, background = Bg, surface = Panel)) {
                MacroDeckScreen(
                    initialMacros = macros,
                    status = status,
                    onConnect = { if (hid.isRegistered()) hid.connectPairedHost() else requestBluetooth() },
                    onAction = { macro ->
                        when (macro.actionType) {
                            "MEDIA" -> hid.sendMedia(macro.mediaUsage)
                            "SEQUENCE" -> hid.sendSequence(macro.steps.map { Triple(it.modifier, it.key, it.pauseAfterMs) })
                            else -> hid.sendKey(macro.modifier, macro.key)
                        }
                    },
                    onSave = { saveMacros(it) },
                    importedMacros = importedMacros,
                    importRevision = importRevision,
                    onImport = { importLauncher.launch(arrayOf("application/json", "text/*")) },
                    onExport = { pendingExportJson = encodeMacros(it); exportLauncher.launch("macrodeck-perfil.json") }
                )
            }
        }
    }

    private fun requestBluetooth() {
        if (Build.VERSION.SDK_INT >= 31) {
            permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE))
        } else hid.start()
    }

    private fun loadMacros(): List<Macro> {
        val raw = getSharedPreferences("macrodeck", MODE_PRIVATE).getString("macros", null) ?: return defaultMacros()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                Macro(
                    title = o.optString("title", "Nueva macro"),
                    subtitle = o.optString("subtitle", ""),
                    iconName = o.optString("icon", "keyboard"),
                    colorHex = o.optLong("color", 0xFF526A91).toULong().toString(16),
                    modifier = o.optInt("modifier", 0),
                    key = o.optInt("key", 0),
                    category = o.optString("category", "Trabajo"),
                    actionType = o.optString("actionType", "KEY"),
                    mediaUsage = o.optInt("mediaUsage", 0),
                    steps = o.optJSONArray("steps")?.let { arr -> (0 until arr.length()).map { j ->
                        val step = arr.getJSONObject(j); MacroStep(step.optInt("modifier"), step.optInt("key"), step.optLong("pauseAfterMs", 150L))
                    } } ?: emptyList()
                )
            }.ifEmpty { defaultMacros() }
        } catch (_: Exception) { defaultMacros() }
    }

    private fun saveMacros(macros: List<Macro>) {
        val array = JSONArray()
        macros.forEach { m ->
            array.put(JSONObject().apply {
                put("title", m.title); put("subtitle", m.subtitle); put("icon", m.iconName)
                put("color", m.colorValue); put("modifier", m.modifier); put("key", m.key); put("category", m.category)
                put("actionType", m.actionType); put("mediaUsage", m.mediaUsage)
                put("steps", JSONArray().apply { m.steps.forEach { step -> put(JSONObject().apply {
                    put("modifier", step.modifier); put("key", step.key); put("pauseAfterMs", step.pauseAfterMs)
                }) } })
            })
        }
        getSharedPreferences("macrodeck", MODE_PRIVATE).edit().putString("macros", array.toString()).apply()
    }

    override fun onDestroy() { super.onDestroy(); hid.close() }
}

private data class Macro(
    val title: String,
    val subtitle: String,
    val iconName: String,
    val colorHex: String,
    val modifier: Int,
    val key: Int,
    val category: String,
    val actionType: String = "KEY",
    val mediaUsage: Int = 0,
    val steps: List<MacroStep> = emptyList()
) {
    val colorValue: Long get() = colorHex.toULongOrNull(16)?.toLong() ?: 0xFF526A91
    val color: Color get() = Color(colorValue.toInt())
    val icon: ImageVector get() = when (iconName) {
        "mail" -> Icons.Default.Mail
        "copy" -> Icons.Default.ContentCopy
        "paste" -> Icons.Default.ContentPaste
        "search" -> Icons.Default.Search
        "play" -> Icons.Default.PlayArrow
        "volume" -> Icons.Default.VolumeOff
        "chat" -> Icons.Default.Chat
        "youtube" -> Icons.Default.SmartDisplay
        "timer" -> Icons.Default.Timer
        else -> Icons.Default.Keyboard
    }
}

private data class MacroStep(val modifier: Int, val key: Int, val pauseAfterMs: Long = 150L)
private data class ShortcutOption(val label: String, val modifier: Int, val key: Int, val actionType: String = "KEY", val mediaUsage: Int = 0)
private val shortcutOptions = listOf(
    ShortcutOption("Sin atajo (botón visual)", 0, 0),
    ShortcutOption("Ctrl + N · Nuevo", HidController.MOD_CTRL, HidController.KEY_N),
    ShortcutOption("Ctrl + C · Copiar", HidController.MOD_CTRL, HidController.KEY_C),
    ShortcutOption("Ctrl + V · Pegar", HidController.MOD_CTRL, HidController.KEY_V),
    ShortcutOption("Ctrl + F · Buscar", HidController.MOD_CTRL, HidController.KEY_F),
    ShortcutOption("Espacio · Reproducir/Pausar", 0, HidController.KEY_SPACE),
    ShortcutOption("Ctrl + Shift + N", HidController.MOD_CTRL or HidController.MOD_SHIFT, HidController.KEY_N),
    ShortcutOption("Ctrl + Shift + Esc · Administrador", HidController.MOD_CTRL or HidController.MOD_SHIFT, HidController.KEY_ESC),
    ShortcutOption("Alt + Tab · Cambiar ventana", HidController.MOD_ALT, HidController.KEY_TAB),
    ShortcutOption("Alt + F4 · Cerrar ventana", HidController.MOD_ALT, HidController.KEY_F4),
    ShortcutOption("Ctrl + L · Barra de direcciones", HidController.MOD_CTRL, HidController.KEY_L),
    ShortcutOption("Ctrl + T · Nueva pestaña", HidController.MOD_CTRL, HidController.KEY_T),
    ShortcutOption("Ctrl + W · Cerrar pestaña", HidController.MOD_CTRL, HidController.KEY_W),
    ShortcutOption("Win + D · Mostrar escritorio", HidController.MOD_META, HidController.KEY_D),
    ShortcutOption("▶ Reproducir / Pausar", 0, 0, "MEDIA", HidController.MEDIA_PLAY_PAUSE),
    ShortcutOption("⏭ Siguiente pista", 0, 0, "MEDIA", HidController.MEDIA_NEXT),
    ShortcutOption("⏮ Pista anterior", 0, 0, "MEDIA", HidController.MEDIA_PREVIOUS),
    ShortcutOption("🔇 Silenciar", 0, 0, "MEDIA", HidController.MEDIA_MUTE),
    ShortcutOption("Volumen +", 0, 0, "MEDIA", HidController.MEDIA_VOLUME_UP),
    ShortcutOption("Volumen −", 0, 0, "MEDIA", HidController.MEDIA_VOLUME_DOWN),
    ShortcutOption("■ Detener multimedia", 0, 0, "MEDIA", HidController.MEDIA_STOP)
)

private fun defaultMacros() = listOf(
    Macro("Nuevo correo", "Ctrl + N · Outlook", "mail", "FF285DA8", HidController.MOD_CTRL, HidController.KEY_N, "Trabajo"),
    Macro("Copiar", "Ctrl + C", "copy", "FF526A91", HidController.MOD_CTRL, HidController.KEY_C, "Trabajo"),
    Macro("Pegar", "Ctrl + V", "paste", "FF6C58A5", HidController.MOD_CTRL, HidController.KEY_V, "Trabajo"),
    Macro("Buscar", "Ctrl + F", "search", "FF287F9A", HidController.MOD_CTRL, HidController.KEY_F, "Trabajo"),
    Macro("WhatsApp", "Abrir con tecla configurada", "chat", "FF168C57", 0, 0, "Chat"),
    Macro("YouTube", "Reproducir/Pausar", "youtube", "FFC83232", 0, 0, "Media", "MEDIA", HidController.MEDIA_PLAY_PAUSE),
    Macro("Silenciar", "Silenciar audio", "volume", "FFB47A36", 0, 0, "Media", "MEDIA", HidController.MEDIA_MUTE),
    Macro("Volumen +", "Subir volumen", "volume", "FF8062B8", 0, 0, "Media", "MEDIA", HidController.MEDIA_VOLUME_UP),
    Macro("Siguiente", "Siguiente pista", "play", "FF287F9A", 0, 0, "Media", "MEDIA", HidController.MEDIA_NEXT)
)

@Composable
private fun MacroDeckScreen(
    initialMacros: List<Macro>, status: String, onConnect: () -> Unit,
    onAction: (Macro) -> Unit, onSave: (List<Macro>) -> Unit,
    importedMacros: List<Macro>?, importRevision: Int, onImport: () -> Unit, onExport: (List<Macro>) -> Unit
) {
    val macros = remember { mutableStateListOf<Macro>().apply { addAll(initialMacros) } }
    LaunchedEffect(importRevision) {
        importedMacros?.let { macros.clear(); macros.addAll(it); onSave(it) }
    }
    var selectedTab by remember { mutableStateOf("Trabajo") }
    var seconds by remember { mutableIntStateOf(25 * 60) }
    var running by remember { mutableStateOf(false) }
    var timerPhase by remember { mutableStateOf("Enfoque") }
    var completedCycles by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<Macro?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running && seconds > 0) { delay(1000); seconds-- }
        if (running && seconds == 0) {
            running = false
            if (timerPhase == "Enfoque") {
                completedCycles++
                timerPhase = if (completedCycles % 4 == 0) "Descanso largo" else "Descanso"
                seconds = if (completedCycles % 4 == 0) 15 * 60 else 5 * 60
            } else {
                timerPhase = "Enfoque"
                seconds = 25 * 60
            }
        }
    }

    val visibleMacros = macros.filter { it.category == selectedTab }
    Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("MACRODECK", color = Color.White, fontSize = 22.sp)
                    Text("Panel Bluetooth · Windows 11", color = Color.LightGray, fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = onImport) { Icon(Icons.Default.FileOpen, "Importar perfil", tint = Color.White) }
                    IconButton(onClick = { onExport(macros.toList()) }) { Icon(Icons.Default.SaveAlt, "Exportar perfil", tint = Color.White) }
                    FilledTonalButton(onClick = onConnect) { Icon(Icons.Default.Bluetooth, null); Spacer(Modifier.width(6.dp)); Text("Conectar") }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(status, color = Color(0xFFB9B6C9), fontSize = 12.sp)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                (listOf("Trabajo", "Chat", "Media") + macros.map { it.category }.distinct().filter { it !in listOf("Trabajo", "Chat", "Media") }).forEach { tab ->
                    FilterChip(selected = selectedTab == tab, onClick = { selectedTab = tab }, label = { Text(tab) })
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { editing = null; showEditor = true }) { Icon(Icons.Default.AddCircle, "Añadir macro", tint = Purple) }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 92.dp), modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(visibleMacros) { macro ->
                    Card(
                        onClick = { onAction(macro) },
                        colors = CardDefaults.cardColors(containerColor = macro.color),
                        shape = RoundedCornerShape(18.dp), modifier = Modifier.aspectRatio(1f)
                    ) {
                        Box(Modifier.fillMaxSize()) {
                            Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(macro.icon, null, tint = Color.White, modifier = Modifier.size(30.dp))
                                Spacer(Modifier.height(7.dp))
                                Text(macro.title, color = Color.White, fontSize = 13.sp)
                                Text(macro.subtitle, color = Color.White.copy(alpha = .75f), fontSize = 10.sp)
                            }
                            IconButton(onClick = { editing = macro; showEditor = true }, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                                Icon(Icons.Default.Edit, "Editar", tint = Color.White.copy(alpha = .9f), modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
            Card(colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("POMODORO · $timerPhase", color = Color.LightGray, fontSize = 11.sp)
                        Text("%02d:%02d".format(seconds / 60, seconds % 60), color = Color.White, fontSize = 28.sp)
                        Text("Ciclos completados: $completedCycles", color = Color.Gray, fontSize = 10.sp)
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilledTonalButton(onClick = { running = !running }) { Text(if (running) "Pausa" else "Iniciar") }
                            OutlinedButton(onClick = { running = false; timerPhase = "Enfoque"; seconds = 25 * 60; completedCycles = 0 }) { Text("Reiniciar") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(onClick = { running = false; timerPhase = "Enfoque"; seconds = 25 * 60 }) { Text("25m", fontSize = 10.sp) }
                            TextButton(onClick = { running = false; timerPhase = "Descanso"; seconds = 5 * 60 }) { Text("5m", fontSize = 10.sp) }
                            TextButton(onClick = { running = false; timerPhase = "Descanso largo"; seconds = 15 * 60 }) { Text("15m", fontSize = 10.sp) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(5.dp))
            Text("Mantén tus macros guardadas en este teléfono", color = Color.Gray, fontSize = 10.sp)
        }
    }

    if (showEditor) {
        MacroEditorDialog(
            initial = editing,
            onDismiss = { showEditor = false },
            onDelete = { target -> macros.remove(target); onSave(macros.toList()); showEditor = false },
            onSaveMacro = { updated ->
                val index = editing?.let { macros.indexOf(it) } ?: -1
                if (index >= 0) macros[index] = updated else macros.add(updated)
                onSave(macros.toList())
                selectedTab = updated.category
                showEditor = false
            }
        )
    }
}


private fun encodeMacros(macros: List<Macro>): String {
    val root = JSONObject().put("format", "macrodeck-profile").put("version", 1)
    root.put("macros", JSONArray().apply { macros.forEach { m ->
        put(JSONObject().apply {
            put("title", m.title); put("subtitle", m.subtitle); put("icon", m.iconName); put("color", m.colorValue)
            put("modifier", m.modifier); put("key", m.key); put("category", m.category)
            put("actionType", m.actionType); put("mediaUsage", m.mediaUsage)
            put("steps", JSONArray().apply { m.steps.forEach { step -> put(JSONObject().put("modifier", step.modifier).put("key", step.key).put("pauseAfterMs", step.pauseAfterMs)) } })
        })
    } })
    return root.toString(2)
}

private fun decodeMacros(json: String): List<Macro> {
    val root = JSONObject(json)
    val array = root.optJSONArray("macros") ?: throw IllegalArgumentException("No se encontraron macros")
    return (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        Macro(o.optString("title", "Macro"), o.optString("subtitle", ""), o.optString("icon", "keyboard"),
            o.optLong("color", 0xFF526A91).toULong().toString(16), o.optInt("modifier"), o.optInt("key"), o.optString("category", "Trabajo"),
            o.optString("actionType", "KEY"), o.optInt("mediaUsage"), o.optJSONArray("steps")?.let { steps ->
                (0 until steps.length()).map { j -> val st = steps.getJSONObject(j); MacroStep(st.optInt("modifier"), st.optInt("key"), st.optLong("pauseAfterMs", 150L)) }
            } ?: emptyList())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MacroEditorDialog(
    initial: Macro?, onDismiss: () -> Unit, onDelete: (Macro) -> Unit, onSaveMacro: (Macro) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title ?: "Nueva macro") }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "Trabajo") }
    var shortcutLabel by remember(initial) { mutableStateOf(shortcutOptions.firstOrNull {
        it.actionType == (initial?.actionType ?: "KEY") && it.modifier == initial?.modifier && it.key == initial?.key &&
            (it.actionType != "MEDIA" || it.mediaUsage == initial?.mediaUsage)
    }?.label ?: shortcutOptions[0].label) }
    var iconName by remember(initial) { mutableStateOf(initial?.iconName ?: "keyboard") }
    var colorHex by remember(initial) { mutableStateOf(initial?.colorHex ?: "FF526A91") }
    val sequenceSteps = remember(initial) { mutableStateListOf<MacroStep>().apply { addAll(initial?.steps ?: emptyList()) } }
    var shortcutExpanded by remember { mutableStateOf(false) }
    var iconExpanded by remember { mutableStateOf(false) }
    var colorExpanded by remember { mutableStateOf(false) }
    val selectedShortcut = shortcutOptions.firstOrNull { it.label == shortcutLabel } ?: shortcutOptions[0]

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Crear macro" else "Editar macro") },
        text = {
            Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Nombre del botón") }, singleLine = true)
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(24) },
                    label = { Text("Página / perfil") },
                    supportingText = { Text("Puedes crear páginas como Diseño, Reuniones o Personal") },
                    singleLine = true
                )
                ExposedDropdownMenuBox(expanded = shortcutExpanded, onExpandedChange = { shortcutExpanded = it }) {
                    OutlinedTextField(value = shortcutLabel, onValueChange = {}, readOnly = true, label = { Text("Atajo de teclado") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(shortcutExpanded) }, modifier = Modifier.menuAnchor())
                    ExposedDropdownMenu(expanded = shortcutExpanded, onDismissRequest = { shortcutExpanded = false }) {
                        shortcutOptions.forEach { option -> DropdownMenuItem(text = { Text(option.label) }, onClick = { shortcutLabel = option.label; shortcutExpanded = false }) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Secuencia opcional", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = {
                        if (selectedShortcut.actionType == "KEY" && selectedShortcut.key != 0) {
                            sequenceSteps.add(MacroStep(selectedShortcut.modifier, selectedShortcut.key, 150L))
                        }
                    }) { Text("Añadir paso") }
                }
                if (sequenceSteps.isNotEmpty()) {
                    sequenceSteps.forEachIndexed { index, step ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${index + 1}. ${shortcutOptions.firstOrNull { it.modifier == step.modifier && it.key == step.key }?.label ?: "Tecla"}", modifier = Modifier.weight(1f), fontSize = 12.sp)
                            IconButton(onClick = { sequenceSteps.removeAt(index) }) { Icon(Icons.Default.Close, "Quitar paso") }
                        }
                    }
                    Text("Los pasos se envían en orden con una pausa breve.", color = Color.Gray, fontSize = 10.sp)
                }
                ExposedDropdownMenuBox(expanded = iconExpanded, onExpandedChange = { iconExpanded = it }) {
                    OutlinedTextField(value = iconName, onValueChange = {}, readOnly = true, label = { Text("Icono") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(iconExpanded) }, modifier = Modifier.menuAnchor())
                    ExposedDropdownMenu(expanded = iconExpanded, onDismissRequest = { iconExpanded = false }) {
                        listOf("keyboard", "mail", "copy", "paste", "search", "play", "volume", "chat", "youtube", "timer").forEach { name -> DropdownMenuItem(text = { Text(name) }, onClick = { iconName = name; iconExpanded = false }) }
                    }
                }
                ExposedDropdownMenuBox(expanded = colorExpanded, onExpandedChange = { colorExpanded = it }) {
                    OutlinedTextField(value = colorHex, onValueChange = {}, readOnly = true, label = { Text("Color") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(colorExpanded) }, modifier = Modifier.menuAnchor())
                    ExposedDropdownMenu(expanded = colorExpanded, onDismissRequest = { colorExpanded = false }) {
                        listOf("FF285DA8", "FF168C57", "FFC83232", "FF8062B8", "FFB47A36", "FF526A91").forEach { hex -> DropdownMenuItem(text = { Text(hex) }, onClick = { colorHex = hex; colorExpanded = false }) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val type = when { sequenceSteps.isNotEmpty() -> "SEQUENCE"; selectedShortcut.actionType == "MEDIA" -> "MEDIA"; else -> "KEY" }
                onSaveMacro(Macro(title.trim().ifBlank { "Macro" }, if (type == "SEQUENCE") "${sequenceSteps.size} pasos" else selectedShortcut.label, iconName, colorHex,
                    selectedShortcut.modifier, selectedShortcut.key, category, type, selectedShortcut.mediaUsage, sequenceSteps.toList()))
            }) { Text("Guardar") }
        },
        dismissButton = {
            Row {
                if (initial != null) TextButton(onClick = { onDelete(initial) }) { Text("Eliminar", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        }
    )
}
