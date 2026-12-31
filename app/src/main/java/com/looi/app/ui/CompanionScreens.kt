package com.looi.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.text.KeyboardOptions
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.looi.app.alarm.ReminderParser
import com.looi.app.engine.PhotoDecorator
import com.looi.app.model.LooiMood
import com.looi.app.model.PcConnectionState
import com.looi.app.model.PcMode
import com.looi.app.model.PhotoRecord
import com.looi.app.pc.PcRules
import com.looi.app.viewmodel.LooiViewModel
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// ---------------- Componentes visuais compartilhados ----------------

@Composable
internal fun V3SectionTitle(text: String, accent: Color = LooiColors.Cyan) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 14.dp, bottom = 8.dp)) {
        Box(
            Modifier
                .size(width = 4.dp, height = 16.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(accent)
        )
        Spacer(Modifier.width(8.dp))
        Text(text, color = LooiColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun V3Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(LooiColors.Surface1)
            .border(1.dp, LooiColors.Stroke, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Column(Modifier.fillMaxWidth()) { content() }
    }
}

@Composable
internal fun V3Chip(
    label: String,
    selected: Boolean = false,
    accent: Color = LooiColors.Cyan,
    onClick: (() -> Unit)? = null
) {
    val bg = if (selected) accent.copy(alpha = 0.18f) else LooiColors.Surface2
    val border = if (selected) accent.copy(alpha = 0.65f) else LooiColors.Stroke
    val fg = if (selected) accent else LooiColors.TextSecondary
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(50))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 11.dp, vertical = 6.dp)
    ) {
        Text(label, color = fg, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun V3Label(text: String) {
    Text(text = text, color = LooiColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
}

@Composable
internal fun V3PrimaryButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = LooiColors.Cyan,
    onClick: () -> Unit
) {
    val bg = if (enabled) accent else LooiColors.Surface2
    val fg = if (enabled) LooiColors.Ink else LooiColors.TextMuted
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = fg, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
internal fun V3OutlinedButton(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accent: Color = LooiColors.Cyan,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(LooiColors.Surface2)
            .border(1.dp, if (enabled) accent.copy(alpha = 0.45f) else LooiColors.Stroke, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) accent else LooiColors.TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
internal fun V3SwitchRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    accent: Color = LooiColors.Cyan,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = LooiColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (subtitle.isNotBlank()) {
                Text(subtitle, color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = LooiColors.Ink,
                checkedTrackColor = accent,
                uncheckedThumbColor = LooiColors.TextSecondary,
                uncheckedTrackColor = LooiColors.Surface2,
                uncheckedBorderColor = LooiColors.Stroke
            )
        )
    }
}

@Composable
internal fun V3TextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    singleLine: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    accent: Color = LooiColors.Cyan
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = LooiColors.TextMuted, fontSize = 13.sp) },
        label = label?.let { { Text(it, color = LooiColors.TextMuted, fontSize = 12.sp) } },
        singleLine = singleLine,
        maxLines = if (singleLine) 1 else 4,
        textStyle = androidx.compose.ui.text.TextStyle(color = LooiColors.TextPrimary, fontSize = 14.sp),
        shape = RoundedCornerShape(14.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = LooiColors.TextPrimary,
            unfocusedTextColor = LooiColors.TextPrimary,
            cursorColor = accent,
            focusedContainerColor = LooiColors.Surface2,
            unfocusedContainerColor = LooiColors.Surface2,
            focusedBorderColor = accent.copy(alpha = 0.75f),
            unfocusedBorderColor = LooiColors.Stroke,
            focusedLabelColor = accent,
            unfocusedLabelColor = LooiColors.TextMuted
        )
    )
}

@Composable
internal fun V3VSlider(
    label: String,
    value: Float,
    accent: Color = LooiColors.Cyan,
    onChangeFinished: (Float) -> Unit
) {
    var local by remember(value) { mutableFloatStateOf(value.coerceIn(0f, 1f)) }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = LooiColors.TextSecondary, fontSize = 13.sp)
            Text("${(local * 100).toInt()}%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChangeFinished(local) },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = LooiColors.Surface2
            )
        )
    }
}

@Composable
internal fun V3BipolarSlider(
    leftLabel: String,
    rightLabel: String,
    value: Float,
    accent: Color = LooiColors.Cyan,
    onChangeFinished: (Float) -> Unit
) {
    var local by remember(value) { mutableFloatStateOf(value.coerceIn(-1f, 1f)) }
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(leftLabel, color = if (local < -0.05f) accent else LooiColors.TextMuted, fontSize = 12.sp)
            Text("${((local + 1f) * 50f).toInt()}/${((1f - local) * 50f).toInt()}", color = LooiColors.TextSecondary, fontSize = 11.sp)
            Text(rightLabel, color = if (local > 0.05f) accent else LooiColors.TextMuted, fontSize = 12.sp)
        }
        Slider(
            value = local,
            onValueChange = { local = it },
            onValueChangeFinished = { onChangeFinished(local) },
            valueRange = -1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent.copy(alpha = 0.85f),
                inactiveTrackColor = LooiColors.Surface2
            )
        )
    }
}

@Composable
private fun ScreenTitle(title: String, subtitle: String, accent: Color = LooiColors.Cyan, trailing: @Composable () -> Unit = {}) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = LooiColors.TextPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            Text(subtitle, color = LooiColors.TextMuted, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

private fun formatTs(ts: Long): String = SimpleDateFormat("dd/MM HH:mm", Locale("pt", "BR")).format(Date(ts))
private fun formatDay(ts: Long): String = SimpleDateFormat("dd/MM/yyyy", Locale("pt", "BR")).format(Date(ts))

// ---------------- Pessoas ----------------

@Composable
fun PeopleV3Screen(vm: LooiViewModel, modifier: Modifier = Modifier) {
    val people by vm.people.collectAsStateWithLifecycle()
    val faceModel by vm.cameraController.faceModelLoaded.collectAsStateWithLifecycle()
    val camActive by vm.cameraController.cameraActive.collectAsStateWithLifecycle()
    val pendingUnknown by vm.pendingUnknown.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var relationship by rememberSaveable { mutableStateOf("") }
    var primary by rememberSaveable { mutableStateOf(false) }
    var unknownName by remember { mutableStateOf("") }
    var unknownRel by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        ScreenTitle("Pessoas", "Quem mora no coração do LOOI", LooiColors.Pink)
        if (pendingUnknown != null) {
            V3Card {
                Text("Rosto desconhecido detectado", color = LooiColors.Pink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text("Quer guardar quem é essa pessoa? O rosto fica só neste aparelho.", color = LooiColors.TextMuted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                V3TextField(unknownName, { unknownName = it }, placeholder = "Nome da pessoa")
                Spacer(Modifier.height(8.dp))
                V3TextField(unknownRel, { unknownRel = it }, placeholder = "Relação (opcional)")
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V3PrimaryButton("Salvar rosto", modifier = Modifier.weight(1f), enabled = unknownName.isNotBlank(), accent = LooiColors.Pink) {
                        vm.saveUnknownPerson(unknownName, unknownRel, people.isEmpty())
                        unknownName = ""; unknownRel = ""
                    }
                    V3OutlinedButton("Agora não", modifier = Modifier.weight(1f), accent = LooiColors.TextMuted) {
                        vm.dismissUnknownPerson(); unknownName = ""; unknownRel = ""
                    }
                }
            }
        }
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                V3Chip(if (camActive) "Câmera ativa" else "Câmera desligada", selected = camActive, accent = LooiColors.Cyan)
                Spacer(Modifier.width(8.dp))
                V3Chip(if (faceModel) "MobileFaceNet OK" else "MobileFaceNet ausente", selected = faceModel, accent = if (faceModel) LooiColors.Cyan else LooiColors.Amber)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (faceModel) {
                    "Para cadastrar um rosto, deixe a pessoa bem iluminada e com o rosto preenchendo o quadro da câmera. O embedding é salvo localmente."
                } else {
                    "O reconhecimento facial honesto depende do modelo MobileFaceNet em assets/mobilefacenet.tflite. Sem o arquivo, o cadastro por rosto fica desativado — mas você ainda pode cadastrar pessoas manualmente para lembretes e conversa."
                },
                color = LooiColors.TextMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }

        V3SectionTitle("Cadastrar pessoa", LooiColors.Pink)
        V3Card {
            V3TextField(name, { name = it }, placeholder = "Nome da pessoa")
            Spacer(Modifier.height(8.dp))
            V3TextField(relationship, { relationship = it }, placeholder = "Relação (mãe, amigo, irmã...)")
            Spacer(Modifier.height(8.dp))
            V3SwitchRow("É a pessoa principal (dona do LOOI)?", checked = primary, accent = LooiColors.Pink, onCheckedChange = { primary = it })
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3OutlinedButton(
                    "Cadastrar rosto",
                    modifier = Modifier.weight(1f),
                    enabled = name.isNotBlank() && camActive && faceModel,
                    accent = LooiColors.Pink
                ) {
                    vm.enrollPerson(name, primary) { msg -> message = msg }
                }
                V3PrimaryButton(
                    "Salvar manual",
                    modifier = Modifier.weight(1f),
                    enabled = name.isNotBlank(),
                    accent = LooiColors.Pink
                ) {
                    vm.addPersonManual(name, relationship, primary)
                    name = ""
                    relationship = ""
                    primary = false
                    message = "Pessoa salva na lista!"
                }
            }
            message?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
                TextButton(onClick = { message = null }) { Text("Fechar aviso", color = LooiColors.TextMuted, fontSize = 12.sp) }
            }
        }

        V3SectionTitle("Pessoas cadastradas (${people.size})", LooiColors.Pink)
        if (people.isEmpty()) {
            Text("Ninguém cadastrado ainda. Cadastre quem você ama para o LOOI lembrar de cada um!", color = LooiColors.TextMuted, fontSize = 13.sp)
        }
        people.forEach { person ->
            Box(Modifier.padding(bottom = 10.dp)) {
                V3Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(42.dp).clip(CircleShape).background(LooiColors.Pink.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(person.name.take(1).uppercase(Locale("pt", "BR")), color = LooiColors.Pink, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(person.displayName, color = LooiColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                if (person.isPrimaryUser) {
                                    Spacer(Modifier.width(6.dp))
                                    V3Chip("Principal", selected = true, accent = LooiColors.Pink)
                                }
                                if (person.embedding.isNotEmpty()) {
                                    Spacer(Modifier.width(6.dp))
                                    V3Chip("Rosto salvo", selected = true, accent = LooiColors.Cyan)
                                }
                            }
                            val details = buildList {
                                if (person.relationship.isNotBlank()) add(person.relationship)
                                if (person.lastSeenAt > 0) add("visto em ${formatTs(person.lastSeenAt)}")
                                if (person.note.isNotBlank()) add(person.note)
                            }.joinToString(" • ")
                            if (details.isNotBlank()) Text(details, color = LooiColors.TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        IconButton(onClick = { vm.removePerson(person.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remover", tint = LooiColors.Orange, modifier = Modifier.size(20.dp))
                        }
                    }
                    if (!person.isPrimaryUser) {
                        TextButton(onClick = { vm.setPrimaryPerson(person.id) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) {
                            Text("Tornar pessoa principal", color = LooiColors.Cyan, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ---------------- Diário ----------------

@Composable
fun DiaryV3Screen(vm: LooiViewModel, modifier: Modifier = Modifier) {
    val moodLogs by vm.moodLogs.collectAsStateWithLifecycle()
    val dreams by vm.dreams.collectAsStateWithLifecycle()
    val notes by vm.familyNotes.collectAsStateWithLifecycle()
    val friendship by vm.friendship.collectAsStateWithLifecycle()
    val photos by vm.photos.collectAsStateWithLifecycle()

    var selectedMood by rememberSaveable { mutableStateOf(LooiMood.FELIZ.name) }
    var moodNote by rememberSaveable { mutableStateOf("") }
    var dreamText by rememberSaveable { mutableStateOf("") }
    var noteSender by rememberSaveable { mutableStateOf("") }
    var noteText by rememberSaveable { mutableStateOf("") }
    var nickDraft by rememberSaveable(friendship.nickname) { mutableStateOf(friendship.nickname) }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        ScreenTitle("Diário", "Emoções, sonhos, família e memórias em fotos", LooiColors.Amber)

        V3SectionTitle("Check-in emocional", LooiColors.Amber)
        V3Card {
            val moods = listOf(LooiMood.FELIZ, LooiMood.CURIOSO, LooiMood.EMPOLGADO, LooiMood.BRINCALHAO, LooiMood.TRISTE, LooiMood.SONOLENTO, LooiMood.IRRITADO)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                moods.forEach { m ->
                    V3Chip(m.label, selected = selectedMood == m.name, accent = m.accent) { selectedMood = m.name }
                }
            }
            Spacer(Modifier.height(8.dp))
            V3TextField(moodNote, { moodNote = it }, placeholder = "Quer contar por que se sente assim? (opcional)")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton("Registrar", modifier = Modifier.weight(1f), enabled = true, accent = LooiColors.Amber) {
                    val mood = LooiMood.entries.firstOrNull { it.name == selectedMood } ?: LooiMood.FELIZ
                    vm.logMoodCheckin(mood.label, moodNote)
                    moodNote = ""
                }
                V3OutlinedButton("LOOI sentir junto", modifier = Modifier.weight(1f), accent = LooiColors.Amber) {
                    val mood = LooiMood.entries.firstOrNull { it.name == selectedMood } ?: LooiMood.FELIZ
                    vm.logMoodCheckin(mood.label, moodNote)
                    vm.selectMood(mood)
                }
            }
            if (moodLogs.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                val recentMoods = moodLogs.takeLast(14)
                Text("Evolução do humor (últimos ${recentMoods.size} registros)", color = LooiColors.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(78.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    recentMoods.forEach { log ->
                        val score = when {
                            log.mood.contains("Triste", true) || log.mood.contains("Irritado", true) -> 0.2f
                            log.mood.contains("Sonolento", true) -> 0.4f
                            log.mood.contains("Feliz", true) || log.mood.contains("Empolgado", true) -> 1f
                            else -> 0.7f
                        }
                        val accent = LooiMood.entries.firstOrNull { it.label.equals(log.mood, true) }?.accent ?: LooiColors.Amber
                        Box(
                            Modifier.weight(1f).height((12f + score * 50f).dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.75f))
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                moodLogs.take(6).forEach { log ->
                    Text("${formatTs(log.ts)} • ${log.mood}${if (log.note.isNotBlank()) " — ${log.note}" else ""}", color = LooiColors.TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(vertical = 2.dp))
                }
            }
        }

        V3SectionTitle("Sonhos", LooiColors.Cyan)
        V3Card {
            V3TextField(dreamText, { dreamText = it }, placeholder = "Sonhei que...", singleLine = false)
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton("Guardar sonho", enabled = dreamText.isNotBlank(), accent = LooiColors.Cyan) {
                vm.addDream(dreamText)
                dreamText = ""
            }
            if (dreams.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                dreams.take(8).forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(formatDay(d.date), color = LooiColors.TextMuted, fontSize = 10.sp)
                            Text(d.text, color = LooiColors.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        IconButton(onClick = { vm.deleteDream(d.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Excluir sonho", tint = LooiColors.Orange, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }

        V3SectionTitle("Recados da família", LooiColors.Pink)
        V3Card {
            V3TextField(noteSender, { noteSender = it }, placeholder = "De quem é o recado? (ex.: Mãe, João)")
            Spacer(Modifier.height(8.dp))
            V3TextField(noteText, { noteText = it }, placeholder = "Ex.: Ligue para a vó, ela sentiu sua falta!", singleLine = false)
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton("Deixar recado", enabled = noteText.isNotBlank(), accent = LooiColors.Pink) {
                vm.addFamilyNote(noteSender, noteText)
                noteSender = ""
                noteText = ""
            }
            if (notes.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                notes.take(10).forEach { n ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 5.dp).size(7.dp).clip(CircleShape).background(if (n.read) LooiColors.TextMuted else LooiColors.Pink))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("${n.sender} • ${formatTs(n.ts)}${if (n.read) " • lido" else ""}", color = LooiColors.TextMuted, fontSize = 10.sp)
                            Text(n.text, color = LooiColors.TextPrimary, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        if (!n.read) {
                            TextButton(onClick = { vm.markFamilyNoteRead(n.id) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(2.dp)) {
                                Text("Li", color = LooiColors.Cyan, fontSize = 11.sp)
                            }
                        }
                        IconButton(onClick = { vm.deleteFamilyNote(n.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Excluir recado", tint = LooiColors.Orange, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }

        V3SectionTitle("Amizade", LooiColors.Cyan)
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Favorite, contentDescription = null, tint = LooiColors.Pink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Nível ${friendship.levelLabel} • ${friendship.daysTogether} dias juntos", color = LooiColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text("${friendship.totalChats} conversas • ${friendship.petsReceived} cafunés • ${friendship.eyeContactSeconds}s de olho no olho • ${friendship.jokesShared} risadas", color = LooiColors.TextSecondary, fontSize = 12.sp, lineHeight = 17.sp)
            if (friendship.traits.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    friendship.traits.forEach { V3Chip(it, selected = true, accent = LooiColors.Pink) }
                }
            }
            if (friendship.insideJokes.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text("Piadas internas: ${friendship.insideJokes.joinToString("; ")}", color = LooiColors.TextMuted, fontSize = 11.sp)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                V3TextField(nickDraft, { nickDraft = it }, modifier = Modifier.weight(1f), placeholder = "Apelido carinhoso")
                Spacer(Modifier.width(8.dp))
                V3OutlinedButton("Salvar", accent = LooiColors.Pink) { vm.setFriendshipNickname(nickDraft) }
            }
        }

        V3SectionTitle("Álbum de fotos (${photos.size})", LooiColors.Amber)
        if (photos.isEmpty()) {
            Text("Nenhuma foto ainda. Toque em \"Tirar foto\" no painel do robô para criar lembranças com moldura do LOOI!", color = LooiColors.TextMuted, fontSize = 13.sp)
        } else {
            val context = LocalContext.current
            photos.forEach { photo ->
                PhotoCard(photo = photo, onDelete = { vm.deletePhoto(photo) }, onShare = {
                    vm.photoUri(photo.path)?.let { uri ->
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Compartilhar foto")) }
                    }
                }, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PhotoCard(photo: PhotoRecord, onDelete: () -> Unit, onShare: () -> Unit, modifier: Modifier = Modifier) {
    val bmp by produceState<Bitmap?>(initialValue = null, photo.path) {
        value = withContext(Dispatchers.IO) { PhotoDecorator.decodeFile(photo.path) }
    }
    V3Card(modifier) {
        val image = bmp
        if (image != null) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = photo.caption,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(photo.caption.ifBlank { "Foto do LOOI" }, color = LooiColors.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text("${photo.filter.lowercase(Locale("pt", "BR"))} • ${formatTs(photo.createdAt)}", color = LooiColors.TextMuted, fontSize = 11.sp)
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Rounded.Share, contentDescription = "Compartilhar", tint = LooiColors.Cyan, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.Delete, contentDescription = "Excluir foto", tint = LooiColors.Orange, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ---------------- Agenda v3 com lembretes ----------------

@Composable
fun AgendaV3Screen(vm: LooiViewModel, modifier: Modifier = Modifier) {
    val reminders by vm.reminders.collectAsStateWithLifecycle()
    val agenda by vm.agenda.collectAsStateWithLifecycle()
    val alarmStatus by vm.alarmStatus.collectAsStateWithLifecycle()
    val standbyClock by vm.standbyClock.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var title by rememberSaveable { mutableStateOf("") }
    var whenText by rememberSaveable { mutableStateOf("") }
    var repeat by rememberSaveable { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }
    var agendaText by rememberSaveable { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }
    val timeText = remember(now) { SimpleDateFormat("HH:mm", Locale("pt", "BR")).format(Date(now)) }
    val dateText = remember(now) {
        SimpleDateFormat("EEEE, d 'de' MMMM", Locale("pt", "BR")).format(Date(now))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale("pt", "BR")) else it.toString() }
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        ScreenTitle("Relógio", "Hora, lembretes falados e compromissos", LooiColors.Amber)
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(timeText, color = LooiColors.Amber, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold)
                    Text(dateText, color = LooiColors.TextSecondary, fontSize = 12.sp)
                    if (standbyClock != null) {
                        Text("Modo espera no rosto: $standbyClock", color = LooiColors.TextMuted, fontSize = 11.sp, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    V3OutlinedButton("Clima agora", accent = LooiColors.Cyan) { vm.checkWeather() }
                    V3OutlinedButton("Notícias", accent = LooiColors.Amber) { vm.checkNews() }
                }
            }
        }
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                V3Chip(alarmStatus.ifBlank { "Alarmes" }, selected = alarmStatus.contains("exatos"), accent = if (alarmStatus.contains("exatos")) LooiColors.Cyan else LooiColors.Amber)
            }
            if (!alarmStatus.contains("exatos")) {
                Spacer(Modifier.height(6.dp))
                V3OutlinedButton("Liberar alarmes exatos", accent = LooiColors.Amber) {
                    runCatching {
                        val i = Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        context.startActivity(i)
                    }
                }
            }
        }

        V3SectionTitle("Novo lembrete", LooiColors.Amber)
        V3Card {
            V3TextField(title, { title = it }, placeholder = "O que devo lembrar? Ex.: Tomar remédio")
            Spacer(Modifier.height(8.dp))
            V3TextField(whenText, { whenText = it }, placeholder = "Quando? Ex.: 08:00, amanhã 15h, daqui a 20 min")
            Spacer(Modifier.height(4.dp))
            V3SwitchRow("Repetir todos os dias", checked = repeat, accent = LooiColors.Amber, onCheckedChange = { repeat = it })
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton("Criar lembrete", enabled = title.isNotBlank() && whenText.isNotBlank(), accent = LooiColors.Amber) {
                val ok = if (Regex("^\\s*([01]?\\d|2[0-3]):[0-5]\\d\\s*$").matches(whenText)) {
                    vm.addReminderFromTime(title, whenText, repeat)
                } else {
                    vm.addReminderNatural(title, whenText, repeat)
                }
                if (ok) {
                    title = ""
                    whenText = ""
                    repeat = false
                    feedback = "Lembrete criado! Vou te avisar com notificação e voz."
                } else {
                    feedback = "Não entendi o horário. Tente \"08:00\", \"amanhã 15h\" ou \"daqui a 20 min\"."
                }
            }
            feedback?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
                TextButton(onClick = { feedback = null }) { Text("Fechar aviso", color = LooiColors.TextMuted, fontSize = 12.sp) }
            }
        }

        V3SectionTitle("Lembretes ativos (${reminders.size})", LooiColors.Amber)
        if (reminders.isEmpty()) {
            Text("Nenhum lembrete. Diga \"LOOI, me lembra de beber água às 15h\" ou crie aqui em cima!", color = LooiColors.TextMuted, fontSize = 13.sp)
        }
        reminders.sortedBy { it.triggerAtMillis }.forEach { r ->
            Box(Modifier.padding(bottom = 8.dp)) {
                V3Card {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.title, color = LooiColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text("${ReminderParser.formatDate(r.triggerAtMillis)}${if (r.repeatDaily) " • todo dia" else ""}${if (r.notes.isNotBlank()) " • ${r.notes.take(60)}" else ""}", color = LooiColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        V3OutlinedButton("Concluir", accent = LooiColors.Cyan) { vm.completeReminder(r.id) }
                        V3OutlinedButton("Adiar 10 min", accent = LooiColors.Amber) { vm.snoozeReminder(r.id, 10) }
                        V3OutlinedButton("Excluir", accent = LooiColors.Orange) { vm.deleteReminder(r.id) }
                    }
                }
            }
        }

        V3SectionTitle("Agenda rápida (${agenda.size})", LooiColors.Cyan)
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                V3TextField(agendaText, { agendaText = it }, modifier = Modifier.weight(1f), placeholder = "Compromisso sem hora")
                Spacer(Modifier.width(8.dp))
                V3PrimaryButton("Anotar", enabled = agendaText.isNotBlank()) {
                    vm.addAgendaItem(agendaText)
                    agendaText = ""
                }
            }
            if (agenda.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                agenda.forEach { item ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("• ${item.text}", color = LooiColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                        IconButton(onClick = { vm.removeAgenda(item.id) }, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Remover", tint = LooiColors.Orange, modifier = Modifier.size(17.dp))
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ---------------- PC Agent ----------------

@Composable
fun PcV3Screen(vm: LooiViewModel, modifier: Modifier = Modifier) {
    val pairing by vm.pcPairing.collectAsStateWithLifecycle()
    val state by vm.pcBridge.state.collectAsStateWithLifecycle()
    val status by vm.pcBridge.status.collectAsStateWithLifecycle()
    val monitors by vm.pcBridge.monitors.collectAsStateWithLifecycle()
    val error by vm.pcBridge.error.collectAsStateWithLifecycle()
    val latency by vm.pcBridge.latencyMs.collectAsStateWithLifecycle()
    val flags by vm.pcFlags.collectAsStateWithLifecycle()
    val reading by vm.pcReading.collectAsStateWithLifecycle()

    val context = LocalContext.current
    var showScanner by remember { mutableStateOf(false) }
    var manualQr by rememberSaveable { mutableStateOf("") }
    var manualName by rememberSaveable { mutableStateOf("Meu PC") }
    var manualHost by rememberSaveable { mutableStateOf("") }
    var manualPort by rememberSaveable { mutableStateOf("8765") }
    var manualToken by rememberSaveable { mutableStateOf("") }
    var manualFip by rememberSaveable { mutableStateOf("") }
    var pairMessage by remember { mutableStateOf<String?>(null) }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) showScanner = true else pairMessage = "Permita a câmera para escanear o QR do PC."
    }
    fun openScanner() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            showScanner = true
        } else {
            cameraPermission.launch(Manifest.permission.CAMERA)
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onResult = { raw ->
                val err = vm.pcPairFromQr(raw)
                showScanner = false
                pairMessage = err ?: "QR lido! Conectando ao PC..."
            },
            onDismiss = { showScanner = false },
            onScannerActive = { active -> vm.cameraController.setScannerActive(active) }
        )
    }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        ScreenTitle("Computador", "O LOOI vê sua tela só com a sua permissão", LooiColors.Cyan)
        V3Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Computer, contentDescription = null, tint = LooiColors.Cyan, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Estado: ${state.label}", color = LooiColors.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                if (latency >= 0) V3Chip("${latency}ms", accent = LooiColors.Cyan)
            }
            error?.takeIf { it.isNotBlank() && state != PcConnectionState.CONNECTED }?.let {
                Spacer(Modifier.height(6.dp))
                Text(it, color = LooiColors.Orange, fontSize = 12.sp)
            }
            if (pairing != null) {
                Spacer(Modifier.height(6.dp))
                Text("Pareado com ${pairing!!.name} • ${pairing!!.host}:${pairing!!.port}", color = LooiColors.TextSecondary, fontSize = 12.sp)
            } else {
                Spacer(Modifier.height(6.dp))
                Text("Nenhum PC pareado. Rode o pc-agent no computador (pasta pc-agent do repositório), abra o QR Code na bandeja e escaneie aqui.", color = LooiColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
            }
            if (state == PcConnectionState.CONNECTED || state == PcConnectionState.PAUSED) {
                Spacer(Modifier.height(8.dp))
                val s = status
                val titleVisible = !s.blocked && !PcRules.isSensitive(s.app, s.title)
                val line = when {
                    s.blocked -> "Tela protegida pela privacidade — ${s.app.ifBlank { "app sensível" }}"
                    s.paused -> "Leitura pausada pelo PC"
                    else -> "${s.app.ifBlank { "Área de trabalho" }}${if (titleVisible && s.title.isNotBlank()) " — ${s.title.take(70)}" else ""}${if (s.idleSec >= 60) " • ocioso ${s.idleSec / 60}min" else ""}"
                }
                Text(line, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
                if (monitors.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        monitors.forEach { mon ->
                            V3Chip("Monitor ${mon.id}${if (mon.primary) " (principal)" else ""} ${mon.w}x${mon.h}", accent = LooiColors.Cyan) {
                                vm.pcSelectMonitor(mon.id)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3PrimaryButton(if (reading) "Olhando..." else "Olhar minha tela agora", modifier = Modifier.weight(1f), enabled = state == PcConnectionState.CONNECTED && !status.paused && !reading) {
                    vm.pcInspectNow()
                }
                if (pairing != null) {
                    V3OutlinedButton("Desconectar", accent = LooiColors.Amber) { vm.pcDisconnect() }
                }
            }
            if (pairing != null) {
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    V3OutlinedButton("Reconectar", accent = LooiColors.Cyan) { vm.pcReconnect() }
                    V3OutlinedButton("Desparear", accent = LooiColors.Orange) {
                        vm.pcUnpair()
                        pairMessage = null
                    }
                }
            }
        }

        V3SectionTitle("Parear PC", LooiColors.Cyan)
        V3Card {
            V3OutlinedButton("Escanear QR Code do PC", modifier = Modifier.fillMaxWidth(), accent = LooiColors.Cyan) { openScanner() }
            Spacer(Modifier.height(8.dp))
            V3TextField(manualQr, { manualQr = it }, placeholder = "Ou cole aqui o JSON do QR...", singleLine = false)
            Spacer(Modifier.height(8.dp))
            V3PrimaryButton("Parear com este QR", enabled = manualQr.isNotBlank()) {
                val err = vm.pcPairFromQr(manualQr.trim())
                pairMessage = err ?: "QR lido! Conectando ao PC..."
                if (err == null) manualQr = ""
            }
            Spacer(Modifier.height(10.dp))
            V3Label("Ou informe os dados manualmente (TLS obrigatório)")
            V3TextField(manualName, { manualName = it }, placeholder = "Nome do PC", label = "Nome")
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                V3TextField(manualHost, { manualHost = it }, modifier = Modifier.weight(2f), placeholder = "192.168.0.10", label = "IP ou host")
                V3TextField(manualPort, { manualPort = it }, modifier = Modifier.weight(1f), placeholder = "8765", label = "Porta", keyboardType = KeyboardType.Number)
            }
            Spacer(Modifier.height(6.dp))
            V3TextField(manualToken, { manualToken = it }, placeholder = "Token seguro (43+ caracteres)", label = "Token")
            Spacer(Modifier.height(6.dp))
            V3TextField(manualFip, { manualFip = it }, placeholder = "Fingerprint TLS do agente", label = "Fingerprint TLS")
            Spacer(Modifier.height(8.dp))
            V3OutlinedButton("Parear manualmente", modifier = Modifier.fillMaxWidth(), enabled = manualHost.isNotBlank() && manualToken.isNotBlank() && manualFip.isNotBlank(), accent = LooiColors.Cyan) {
                val err = vm.pcPairManual(manualName, manualHost.trim(), manualPort, manualToken.trim(), manualFip.trim())
                pairMessage = err ?: "Dados aceitos! Conectando ao PC..."
                if (err == null) manualToken = ""
            }
            pairMessage?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, color = LooiColors.Cyan, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }

        V3SectionTitle("Privacidade e modos", LooiColors.Pink)
        V3Card {
            val paused = state == PcConnectionState.PAUSED || status.paused
            V3SwitchRow("Pausar leitura de tela", "Atalho no PC: Ctrl+Shift+L. Quando bloqueado, nada é capturado nem enviado.", checked = paused, accent = LooiColors.Pink) { pause ->
                vm.pcSetPaused(pause)
            }
            Spacer(Modifier.height(6.dp))
            Text("Modo de acompanhamento", color = LooiColors.TextSecondary, fontSize = 12.sp)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PcMode.entries.forEach { mode ->
                    V3Chip(mode.label, selected = flags.mode == mode, accent = LooiColors.Pink) { vm.pcSetMode(mode) }
                }
            }
            if (flags.mode != PcMode.ON_DEMAND) {
                Spacer(Modifier.height(6.dp))
                Text("Intervalo do acompanhamento: ${flags.watchIntervalSec}s", color = LooiColors.TextMuted, fontSize = 11.sp)
                var interval by remember(flags.watchIntervalSec) { mutableFloatStateOf(flags.watchIntervalSec.toFloat()) }
                Slider(
                    value = interval,
                    onValueChange = { interval = it },
                    onValueChangeFinished = { vm.pcUpdateFlags(flags.copy(watchIntervalSec = interval.toInt().coerceIn(30, 300))) },
                    valueRange = 30f..300f,
                    colors = SliderDefaults.colors(thumbColor = LooiColors.Pink, activeTrackColor = LooiColors.Pink, inactiveTrackColor = LooiColors.Surface2)
                )
            }
            Spacer(Modifier.height(4.dp))
            V3SwitchRow("Pausa saudável", "Sugere pausa após 2h em apps de foco", checked = flags.healthyPause, accent = LooiColors.Cyan) { vm.pcUpdateFlags(flags.copy(healthyPause = it)) }
            V3SwitchRow("Controlar mídia do PC", "play/pause, próxima, volume (desligado por padrão)", checked = flags.mediaControl, accent = LooiColors.Cyan) { vm.pcUpdateFlags(flags.copy(mediaControl = it)) }
            V3SwitchRow("Enviar texto para a área de transferência", "Somente quando você pedir", checked = flags.clipboard, accent = LooiColors.Cyan) { vm.pcUpdateFlags(flags.copy(clipboard = it)) }
            V3SwitchRow("Abrir URLs https no PC", "Somente links https quando você pedir", checked = flags.openUrl, accent = LooiColors.Cyan) { vm.pcUpdateFlags(flags.copy(openUrl = it)) }
            Spacer(Modifier.height(6.dp))
            Text("O agente bloqueia bancos, senhas e abas anônimas antes de qualquer captura. O LOOI nunca executa comandos de shell no PC.", color = LooiColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
        }
        Spacer(Modifier.height(16.dp))
    }
}
