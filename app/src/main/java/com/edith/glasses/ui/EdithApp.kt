package com.edith.glasses.ui

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.util.Size as AndroidSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.edith.glasses.audio.ApiKeyPrefs
import com.edith.glasses.audio.AutoDownloadPrefs
import com.edith.glasses.audio.CameraPrefs
import com.edith.glasses.audio.ElevenLabsPrefs
import com.edith.glasses.audio.MicPrefs
import com.edith.glasses.audio.MicSource
import com.edith.glasses.audio.VoiceAssistant
import com.edith.glasses.media.BleGlassesLink
import com.edith.glasses.media.GlassesLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.resume

private enum class Tab { DEVICES, GALLERY, LIVE, SETTINGS }

private val PHOTO_QUALITY_LABELS =
    listOf("Instantánea", "Rápida", "Fluida", "Fina", "Más clara", "Detallada")

private val VIDEO_DURATION_OPTIONS = listOf(15, 30, 60, 180, 540, 720)

private fun videoDurationLabel(seconds: Int): String = when (seconds) {
    15 -> "15 s"
    30 -> "30 s"
    60 -> "1 min"
    180 -> "3 min"
    540 -> "9 min"
    720 -> "12 min"
    else -> "$seconds s"
}

private val MetaBlue = Color(0xFF0B84FF)
private val MetaLightColors = lightColorScheme(
    primary = MetaBlue,
    onPrimary = Color.White,
    background = Color(0xFFF7F7F8),
    onBackground = Color(0xFF14171A),
    surface = Color.White,
    onSurface = Color(0xFF14171A),
    surfaceVariant = Color(0xFFEDEEF0),
    onSurfaceVariant = Color(0xFF5B6470),
    outline = Color(0xFFD9DDE3),
    primaryContainer = Color(0xFFE3F0FF),
    onPrimaryContainer = Color(0xFF0B84FF),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EdithApp() {
    MaterialTheme(colorScheme = MetaLightColors) {
        val context = LocalContext.current
        var tab by remember { mutableStateOf(Tab.DEVICES) }
        var micSource by remember { mutableStateOf(MicPrefs.get(context)) }
        var photoQuality by remember { mutableStateOf(CameraPrefs.photoQuality(context)) }
        var videoDuration by remember { mutableStateOf(CameraPrefs.videoDuration(context)) }
        var autoDownload by remember { mutableStateOf(AutoDownloadPrefs.enabled(context)) }
        var geminiKey by remember { mutableStateOf(ApiKeyPrefs.get(context)) }
        var elevenKey by remember { mutableStateOf(ElevenLabsPrefs.apiKey(context)) }
        var voiceId by remember { mutableStateOf(ElevenLabsPrefs.voiceId(context)) }
        var status by remember { mutableStateOf("Lista. Toca Talk y pregúntame algo, jefe.") }
        var lastAnswer by remember { mutableStateOf("") }
        var busy by remember { mutableStateOf(false) }
        var btConnected by remember { mutableStateOf<Boolean?>(null) }
        var showAskDialog by remember { mutableStateOf(false) }

        val voiceAssistant = remember { VoiceAssistant(context) }
        val scope = rememberCoroutineScope()
        DisposableEffect(Unit) {
            onDispose { voiceAssistant.shutdown() }
        }

        LaunchedEffect(Unit) {
            btConnected = withContext(Dispatchers.IO) {
                checkBluetoothAudioConnected(context)
            }
        }

        val startTalk: () -> Unit = {
            if (!busy) {
                if (geminiKey.isBlank()) {
                    status = "Falta tu llave de Gemini. Guárdala en Ajustes → Acerca de."
                } else {
                    busy = true
                    status = "Escuchando…"
                    scope.launch {
                        try {
                            val answer = voiceAssistant.askOnce(micSource, geminiKey) { label ->
                                scope.launch { status = label }
                            }
                            lastAnswer = answer
                            status = "Listo"
                            voiceAssistant.speakAnswer(answer, elevenKey, voiceId)
                        } catch (e: Exception) {
                            status = "Error: ${e.message}"
                        } finally {
                            busy = false
                        }
                    }
                }
            }
        }

        if (showAskDialog) {
            AskDialog(
                onDismiss = { showAskDialog = false },
                onSend = { question ->
                    showAskDialog = false
                    if (geminiKey.isBlank()) {
                        status = "Falta tu llave de Gemini. Guárdala en Ajustes → Acerca de."
                    } else {
                        busy = true
                        status = "Pensando…"
                        scope.launch {
                            try {
                                val answer = withContext(Dispatchers.IO) {
                                    com.edith.glasses.ai.GeminiClient(geminiKey).askText(question)
                                }
                                lastAnswer = answer
                                status = "Listo"
                                voiceAssistant.speakAnswer(answer, elevenKey, voiceId)
                            } catch (e: Exception) {
                                status = "Error: ${e.message}"
                            } finally {
                                busy = false
                            }
                        }
                    }
                }
            )
        }

        Scaffold(
            bottomBar = {
                Column {
                    AskBar(
                        busy = busy,
                        status = status,
                        onAskTap = { showAskDialog = true },
                        onTalk = startTalk,
                    )
                    NavigationBar(containerColor = Color.White) {
                        NavigationBarItem(
                            selected = tab == Tab.DEVICES,
                            onClick = { tab = Tab.DEVICES },
                            icon = { Icon(Icons.Filled.Devices, contentDescription = "Dispositivos") },
                            label = { Text("Devices") }
                        )
                        NavigationBarItem(
                            selected = tab == Tab.GALLERY,
                            onClick = { tab = Tab.GALLERY },
                            icon = { Icon(Icons.Filled.PhotoLibrary, contentDescription = "Galería") },
                            label = { Text("Galería") }
                        )
                        NavigationBarItem(
                            selected = tab == Tab.LIVE,
                            onClick = { tab = Tab.LIVE },
                            icon = { Icon(Icons.Filled.Videocam, contentDescription = "Vista en vivo") },
                            label = { Text("En vivo") }
                        )
                        NavigationBarItem(
                            selected = tab == Tab.SETTINGS,
                            onClick = { tab = Tab.SETTINGS },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = "Ajustes") },
                            label = { Text("Ajustes") }
                        )
                    }
                }
            }
        ) { innerPadding ->
            when (tab) {
                Tab.DEVICES -> DevicesHome(
                    innerPadding = innerPadding,
                    btConnected = btConnected,
                    status = status,
                    lastAnswer = lastAnswer,
                    onOpenLive = { tab = Tab.LIVE },
                    onOpenGallery = { tab = Tab.GALLERY },
                    onOpenSettings = { tab = Tab.SETTINGS },
                    onTalk = startTalk,
                )

                Tab.GALLERY -> GalleryScreen(innerPadding = innerPadding)

                Tab.LIVE -> LiveViewScreen(innerPadding = innerPadding)

                Tab.SETTINGS -> SettingsScreen(
                    innerPadding = innerPadding,
                    micSource = micSource,
                    onMicSelect = {
                        micSource = it
                        MicPrefs.set(context, it)
                    },
                    photoQuality = photoQuality,
                    onPhotoQuality = {
                        photoQuality = it
                        CameraPrefs.setPhotoQuality(context, it)
                    },
                    videoDuration = videoDuration,
                    onVideoDuration = {
                        videoDuration = it
                        CameraPrefs.setVideoDuration(context, it)
                    },
                    autoDownload = autoDownload,
                    onAutoDownload = {
                        autoDownload = it
                        AutoDownloadPrefs.set(context, it)
                    },
                    geminiKey = geminiKey,
                    elevenKey = elevenKey,
                    voiceId = voiceId,
                    onGeminiKey = {
                        geminiKey = it
                        ApiKeyPrefs.set(context, it)
                    },
                    onElevenKey = {
                        elevenKey = it
                        ElevenLabsPrefs.setApiKey(context, it)
                    },
                    onVoiceId = {
                        voiceId = it
                        ElevenLabsPrefs.setVoiceId(context, it)
                    },
                )
            }
        }
    }
}

// ---------------- Ask bar + dialog ----------------

@Composable
private fun AskBar(
    busy: Boolean,
    status: String,
    onAskTap: () -> Unit,
    onTalk: () -> Unit,
) {
    Surface(color = Color.White, shadowElevation = 4.dp) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (status.isNotBlank()) {
                Text(
                    status,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
                        .clickable(onClick = onAskTap),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Pregúntale a E.D.I.T.H....",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Button(
                    onClick = onTalk,
                    enabled = !busy,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MetaBlue),
                    modifier = Modifier.height(48.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text("Talk", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AskDialog(onDismiss: () -> Unit, onSend: (String) -> Unit) {
    var question by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pregúntale a E.D.I.T.H.") },
        text = {
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                label = { Text("Tu pregunta") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (question.isNotBlank()) onSend(question.trim()) },
                enabled = question.isNotBlank()
            ) { Text("Preguntar") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

// ---------------- Devices home ----------------

@Composable
private fun DevicesHome(
    innerPadding: PaddingValues,
    btConnected: Boolean?,
    status: String,
    lastAnswer: String,
    onOpenLive: () -> Unit,
    onOpenGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    onTalk: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Devices",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MetaBlue),
                    contentAlignment = Alignment.Center
                ) {
                    Text("S", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            GlassesCard(
                btConnected = btConnected,
                onOpenSettings = onOpenSettings
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickChip(
                    icon = { Icon(Icons.Filled.Videocam, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = "Vista en vivo",
                    onClick = onOpenLive,
                    modifier = Modifier.weight(1f)
                )
                QuickChip(
                    icon = { Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = "Hablar",
                    onClick = onTalk,
                    modifier = Modifier.weight(1f)
                )
                QuickChip(
                    icon = { Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    label = "Galería",
                    onClick = onOpenGallery,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item { PageDots() }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Galería",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onOpenGallery) { Text("Ver todo  >") }
            }
        }
        item { GalleryPreview(onOpenGallery = onOpenGallery) }
        if (lastAnswer.isNotBlank()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "E.D.I.T.H.",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MetaBlue
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(lastAnswer, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickChip(
    icon: @Composable () -> Unit,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
        color = Color.White,
        shape = RoundedCornerShape(22.dp),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            icon
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PageDots() {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MetaBlue)
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline)
        )
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.outline)
        )
    }
}

@Composable
private fun GlassesCard(btConnected: Boolean?, onOpenSettings: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Filled.Settings,
                        contentDescription = "Ajustes",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            ) {
                val strokeWidth = 5.dp.toPx()
                val stroke = Stroke(width = strokeWidth)
                val lensW = size.width * 0.30f
                val lensH = size.height * 0.60f
                val top = (size.height - lensH) / 2
                val leftX = size.width * 0.10f
                val rightX = size.width * 0.60f
                val corner = CornerRadius(22.dp.toPx(), 22.dp.toPx())
                val lineColor = Color(0xFF14171A)
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(leftX, top),
                    size = Size(lensW, lensH),
                    cornerRadius = corner,
                    style = stroke
                )
                drawRoundRect(
                    color = lineColor,
                    topLeft = Offset(rightX, top),
                    size = Size(lensW, lensH),
                    cornerRadius = corner,
                    style = stroke
                )
                val bridgeY = top + lensH * 0.35f
                drawLine(lineColor, Offset(leftX + lensW, bridgeY), Offset(rightX, bridgeY), strokeWidth = strokeWidth)
                drawLine(
                    lineColor,
                    Offset(leftX, top + lensH * 0.3f),
                    Offset(leftX - 26.dp.toPx(), top + lensH * 0.1f),
                    strokeWidth = strokeWidth
                )
                drawLine(
                    lineColor,
                    Offset(rightX + lensW, top + lensH * 0.3f),
                    Offset(rightX + lensW + 26.dp.toPx(), top + lensH * 0.1f),
                    strokeWidth = strokeWidth
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "E.D.I.T.H. Glasses",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.BatteryFull,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = if (btConnected == true) Color(0xFF1FA855) else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    when (btConnected) {
                        true -> "Conectados por Bluetooth"
                        false -> "Sin conexión Bluetooth"
                        null -> "Revisando conexión…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------- Media model + queries ----------------

private data class MediaItem(
    val name: String,
    val uri: Uri,
    val dateAdded: Long,
    val isVideo: Boolean,
)

private fun queryRecentMedia(context: Context, limit: Int = 60): List<MediaItem> {
    val items = mutableListOf<MediaItem>()
    val projection = arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.DATE_ADDED,
    )
    val queries = listOf(
        Triple(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, MediaStore.Images.Media._ID),
        Triple(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, MediaStore.Video.Media._ID),
    )
    for ((uri, isVideo, idCol) in queries) {
        try {
            context.contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${MediaStore.MediaColumns.DATE_ADDED} DESC"
            )?.use { cursor ->
                val idIdx = cursor.getColumnIndexOrThrow(idCol)
                val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val dateIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                while (cursor.moveToNext() && items.size < limit) {
                    val id = cursor.getLong(idIdx)
                    items.add(
                        MediaItem(
                            name = cursor.getString(nameIdx) ?: "archivo",
                            uri = ContentUris.withAppendedId(uri, id),
                            dateAdded = cursor.getLong(dateIdx),
                            isVideo = isVideo,
                        )
                    )
                }
            }
        } catch (e: SecurityException) {
            // Sin permiso de medios: se muestra el estado vacío.
        }
    }
    return items.sortedByDescending { it.dateAdded }.take(limit)
}

private fun loadThumbnail(context: Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.loadThumbnail(uri, AndroidSize(360, 360), null)
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeStream(stream, null, opts)
            }
        }
    } catch (e: Exception) {
        null
    }
}

private fun openMedia(context: Context, item: MediaItem) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(item.uri, if (item.isVideo) "video/*" else "image/*")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(intent)
}

@Composable
private fun MediaThumb(item: MediaItem, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var bitmap by remember(item.uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(item.uri) {
        bitmap = withContext(Dispatchers.IO) { loadThumbnail(context, item.uri) }
    }
    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = item.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        } else {
            Text(
                if (item.isVideo) "▶" else "▦",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun GalleryPreview(onOpenGallery: () -> Unit) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<MediaItem>?>(null) }
    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { queryRecentMedia(context, limit = 8) }
    }
    val list = items
    when {
        list == null -> {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(90.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
            }
        }
        list.isEmpty() -> {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenGallery),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Text(
                    "Toma una foto o graba un video con los lentes y aparecerá aquí.",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        else -> {
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                userScrollEnabled = false
            ) {
                items(list, key = { it.uri.toString() }) { item ->
                    MediaThumb(
                        item = item,
                        modifier = Modifier.clickable { openMedia(context, item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun GalleryScreen(innerPadding: PaddingValues) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<MediaItem>?>(null) }
    LaunchedEffect(Unit) {
        items = withContext(Dispatchers.IO) { queryRecentMedia(context) }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            "Galería",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Fotos y videos del teléfono, incluidos los rescatados de los lentes (DCIM/CyanBridge).",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        val list = items
        when {
            list == null -> {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            list.isEmpty() -> {
                Text(
                    "No hay medios todavía. Toma una foto o graba un video con los lentes y descárgalo desde la pestaña En vivo.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(list, key = { it.uri.toString() }) { item ->
                        Column {
                            MediaThumb(
                                item = item,
                                modifier = Modifier.clickable { openMedia(context, item) }
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                DateFormat.getDateTimeInstance().format(Date(item.dateAdded * 1000)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Vista en vivo ----------------

@Composable
private fun LiveViewScreen(innerPadding: PaddingValues) {
    val context = LocalContext.current
    val link = remember { GlassesLink(context) }
    val ble = remember { BleGlassesLink(context) }
    var status by remember { mutableStateOf("Toca Conectar para ver lo que ve la cámara de los lentes.") }
    var frame by remember { mutableStateOf<Bitmap?>(null) }
    var frameName by remember { mutableStateOf<String?>(null) }
    var frameBytes by remember { mutableStateOf<ByteArray?>(null) }
    var connected by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var rescueLog by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    DisposableEffect(Unit) {
        onDispose { link.disconnect() }
    }

    // Bucle de vista casi en vivo: cada ~1.5 s revisa la lista de medios de los
    // lentes y muestra la foto más reciente. Los lentes Hey Cyan no transmiten
    // video continuo (ver nota abajo); esto muestra la última captura al instante.
    LaunchedEffect(connected) {
        if (!connected) return@LaunchedEffect
        var lastName: String? = null
        while (true) {
            val list = link.fetchMediaList()
            if (list == null) {
                status = "Sin respuesta de los lentes. Revisa que sigan en modo transferencia."
                delay(3_000)
                continue
            }
            val newestPhoto = list.lastOrNull {
                it.lowercase().endsWith(".jpg") || it.lowercase().endsWith(".jpeg")
            }
            if (newestPhoto == null) {
                status = "Conectado. Aún no hay fotos en los lentes; toma una con el botón de los lentes y aparecerá aquí."
            } else if (newestPhoto != lastName) {
                val bytes = link.downloadFile(newestPhoto)
                if (bytes != null) {
                    val bmp = withContext(Dispatchers.Default) { link.decodePhoto(bytes) }
                    if (bmp != null) {
                        frame = bmp
                        frameName = newestPhoto
                        frameBytes = bytes
                        lastName = newestPhoto
                        status = "En vivo · última captura: $newestPhoto"
                    }
                }
            }
            delay(1_500)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text(
            "Vista en vivo",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val bmp = frame
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Vista de la cámara de los lentes",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text(
                    "Sin imagen todavía",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
            if (connected) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE53935))
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "EN VIVO",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Text(
            status,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    if (connected) {
                        link.disconnect()
                        ble.exitTransferMode()
                        connected = false
                        status = "Desconectado."
                    } else {
                        busy = true
                        scope.launch {
                            // 1) Bluetooth: conectar con los lentes y activar el modo transferencia.
                            status = "Conectando por Bluetooth con los lentes…"
                            val bleOk = withContext(Dispatchers.IO) { ble.connect() }
                            var ip: String? = null
                            if (bleOk) {
                                status = "Bluetooth conectado. Activando modo transferencia…"
                                ip = withContext(Dispatchers.IO) { ble.enterTransferMode() }
                                if (ip != null) {
                                    status = "Lentes en modo transferencia ($ip). Conectando por Wi-Fi…"
                                } else {
                                    status = "Bluetooth conectado, pero los lentes no dieron IP (${ble.lastError ?: "sin detalle"}). Probando Wi-Fi Direct directo…"
                                }
                            } else {
                                status = "Bluetooth no conectó (${ble.lastError ?: "sin detalle"}). Probando Wi-Fi Direct directo…"
                            }
                            // 2) Wi-Fi Direct con la IP reportada por BLE (o sondeo como respaldo).
                            connected = link.connect(
                                onStatus = { label -> scope.launch { status = label } },
                                knownIp = ip
                            )
                            busy = false
                        }
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = MetaBlue)
            ) {
                Text(if (connected) "Desconectar" else "Conectar")
            }
            OutlinedButton(
                onClick = {
                    val bytes = frameBytes
                    val name = frameName
                    if (bytes != null && name != null) {
                        val uri = link.saveToGallery(name, bytes)
                        status = if (uri != null) "Foto guardada en la galería (DCIM/CyanBridge)." else "No se pudo guardar la foto."
                    } else {
                        status = "Todavía no hay una foto en pantalla para guardar."
                    }
                },
                enabled = connected && frameBytes != null,
                modifier = Modifier.weight(1f)
            ) {
                Text("Guardar foto")
            }
        }
        OutlinedButton(
            onClick = {
                if (!connected) {
                    status = "Primero conecta los lentes."
                    return@OutlinedButton
                }
                busy = true
                rescueLog = ""
                scope.launch {
                    val list = link.fetchMediaList()
                    if (list == null) {
                        rescueLog = "No se pudo leer la lista de medios de los lentes."
                    } else {
                        var saved = 0
                        var failed = 0
                        for (name in list) {
                            val bytes = link.downloadFile(name)
                            if (bytes != null && link.saveToGallery(name, bytes) != null) {
                                saved++
                            } else {
                                failed++
                            }
                        }
                        rescueLog = "Rescate listo: $saved guardados, $failed fallidos (de ${list.size} archivos)."
                    }
                    busy = false
                }
            },
            enabled = connected && !busy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Descargar todos los medios a la galería")
        }
        if (busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Trabajando…", style = MaterialTheme.typography.bodySmall)
            }
        }
        if (rescueLog.isNotBlank()) {
            Text(rescueLog, style = MaterialTheme.typography.bodySmall)
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(
                "Cómo funciona: los lentes Hey Cyan no transmiten video continuo; capturan foto/video y lo " +
                    "sirven por Wi-Fi Direct. Esta pantalla descarga la última captura cada segundo y medio, " +
                    "así que ves casi en vivo lo que la cámara acaba de tomar (toma una foto con el botón de " +
                    "los lentes y aparece aquí). Toca Conectar: la app conecta por Bluetooth, activa el modo " +
                    "transferencia en los lentes y luego baja las fotos por Wi-Fi. Si el Bluetooth falla, " +
                    "prueba abrir CyanBridge o la app oficial y luego toca Conectar aquí.",
                modifier = Modifier.padding(16.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------- Ajustes (secciones en una sola pantalla) ----------------

@Composable
private fun SettingsScreen(
    innerPadding: PaddingValues,
    micSource: MicSource,
    onMicSelect: (MicSource) -> Unit,
    photoQuality: Int,
    onPhotoQuality: (Int) -> Unit,
    videoDuration: Int,
    onVideoDuration: (Int) -> Unit,
    autoDownload: Boolean,
    onAutoDownload: (Boolean) -> Unit,
    geminiKey: String,
    elevenKey: String,
    voiceId: String,
    onGeminiKey: (String) -> Unit,
    onElevenKey: (String) -> Unit,
    onVoiceId: (String) -> Unit,
) {
    val context = LocalContext.current
    var connected by remember { mutableStateOf<Boolean?>(null) }
    var devices by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(Unit) {
        connected = withContext(Dispatchers.IO) { checkBluetoothAudioConnected(context) }
        devices = withContext(Dispatchers.IO) { bondedDeviceNames(context) }
    }
    var geminiInput by remember(geminiKey) { mutableStateOf(geminiKey) }
    var elevenInput by remember(elevenKey) { mutableStateOf(elevenKey) }
    var voiceInput by remember(voiceId) { mutableStateOf(voiceId) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Text(
                "Ajustes",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
        }

        item { SettingsSectionTitle("Micrófono") }
        item {
            Text(
                "Elige qué micrófono usa la conversación de voz. La respuesta sigue saliendo por la bocina de los lentes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            Column(modifier = Modifier.selectableGroup()) {
                MicSource.entries.forEach { source ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .selectable(
                                selected = source == micSource,
                                role = Role.RadioButton,
                                onClick = { onMicSelect(source) }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = source == micSource, onClick = null)
                        Column(modifier = Modifier.padding(start = 12.dp)) {
                            Text(source.label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                source.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider()
                }
            }
        }

        item { SettingsSectionTitle("Cámara") }
        item {
            Text(
                "Calidad de foto (aplica a las capturas para la IA)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        item {
            Column(modifier = Modifier.selectableGroup()) {
                PHOTO_QUALITY_LABELS.forEachIndexed { index, label ->
                    OptionRow(
                        label = label,
                        selected = index == photoQuality,
                        onClick = { onPhotoQuality(index) }
                    )
                }
            }
        }
        item {
            Text(
                "Duración de video",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
        }
        item {
            Column(modifier = Modifier.selectableGroup()) {
                VIDEO_DURATION_OPTIONS.forEach { seconds ->
                    OptionRow(
                        label = videoDurationLabel(seconds),
                        selected = seconds == videoDuration,
                        onClick = { onVideoDuration(seconds) }
                    )
                }
            }
        }
        item {
            InfoCard(
                "La resolución del video la fija el firmware de los lentes y no se puede cambiar. " +
                    "Estos ajustes se guardan en el teléfono; enviarlos a los lentes requiere el protocolo de CyanBridge."
            )
        }

        item { SettingsSectionTitle("Conectividad") }
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.Bluetooth,
                            contentDescription = null,
                            tint = if (connected == true) Color(0xFF1FA855) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Audio Bluetooth", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        when (connected) {
                            true -> "Hay un dispositivo de audio conectado (los lentes deberían ser uno de ellos)."
                            false -> "Ningún dispositivo de audio conectado por Bluetooth."
                            null -> "Revisando…"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        item {
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Abrir ajustes de Bluetooth")
            }
        }
        item {
            Text("Dispositivos emparejados", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
        if (devices.isEmpty()) {
            item {
                Text(
                    "No se pudieron listar (revisa el permiso de Bluetooth) o no hay ninguno.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            items(devices) { name ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(name, modifier = Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        item {
            InfoCard(
                "La batería de los lentes y el control directo de la cámara requieren el protocolo de CyanBridge; " +
                    "aquí solo se muestra el estado Bluetooth estándar."
            )
        }

        item { SettingsSectionTitle("Descargas") }
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .toggleable(
                        value = autoDownload,
                        role = Role.Switch,
                        onValueChange = onAutoDownload
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Auto-descarga tras grabar", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "Al detener un video, descargar los medios automáticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoDownload, onCheckedChange = null)
            }
        }
        item {
            InfoCard(
                "El rescate de medios se hace desde la pestaña En vivo: conecta los lentes por Wi-Fi Direct " +
                    "y descarga todo a la galería (DCIM/CyanBridge)."
            )
        }

        item { SettingsSectionTitle("Acerca de") }
        item {
            Text(
                "Llave de Gemini (gratis en Google AI Studio). Se guarda solo en este teléfono.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            OutlinedTextField(
                value = geminiInput,
                onValueChange = { geminiInput = it },
                label = { Text("API key de Gemini") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedButton(
                onClick = { onGeminiKey(geminiInput) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Guardar llave de Gemini")
            }
        }
        item { HorizontalDivider() }
        item {
            Text(
                "Voz Aria (ElevenLabs). Pega tu llave de ElevenLabs para que E.D.I.T.H. responda con la voz Aria; sin llave usa la voz del sistema. La voz por defecto es Aria (9BWtsMINqrJLrRacOk9x); puedes cambiar el ID si usas otra voz.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            OutlinedTextField(
                value = elevenInput,
                onValueChange = { elevenInput = it },
                label = { Text("API key de ElevenLabs") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = voiceInput,
                onValueChange = { voiceInput = it },
                label = { Text("Voice ID") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedButton(
                onClick = {
                    onElevenKey(elevenInput)
                    onVoiceId(voiceInput)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Guardar voz")
            }
        }
        item { HorizontalDivider() }
        item {
            Text(
                "Qué hace esta app\n" +
                    "• Conversación de voz con E.D.I.T.H. (réplica con su personalidad), con voz Aria si configuras ElevenLabs.\n" +
                    "• Vista en vivo: muestra la última captura de la cámara de los lentes casi en tiempo real (Wi-Fi Direct).\n" +
                    "• Rescate de medios: descarga fotos y videos de los lentes a la galería.\n" +
                    "• Selector de micrófono: lentes, teléfono o USB.\n" +
                    "• Galería de medios recientes del teléfono y estado de conectividad Bluetooth.\n\n" +
                    "Qué no hace todavía\n" +
                    "• Los lentes Hey Cyan no transmiten video continuo: la vista en vivo es la última captura refrescada, no un stream de video.\n" +
                    "• Entrar al modo transferencia de los lentes usa el protocolo BLE de CyanBridge; esta app detecta el servidor cuando ya está activo (CyanBridge o la app oficial lo activan).\n" +
                    "• La batería de los lentes no se puede leer sin ese protocolo.\n" +
                    "• El botón físico de los lentes sigue siendo el disparador confiable.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun InfoCard(text: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp)
    ) {
        Text(
            text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

// ---------------- Bluetooth helpers ----------------

private suspend fun checkBluetoothAudioConnected(context: Context): Boolean =
    suspendCancellableCoroutine { cont ->
        try {
            val manager = context.applicationContext
                .getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter
            if (adapter == null || !adapter.isEnabled) {
                if (cont.isActive) cont.resume(false)
                return@suspendCancellableCoroutine
            }
            adapter.getProfileProxy(
                context.applicationContext,
                object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                        val connected = when (profile) {
                            BluetoothProfile.A2DP ->
                                (proxy as? BluetoothA2dp)?.connectedDevices?.isNotEmpty() == true
                            BluetoothProfile.HEADSET ->
                                (proxy as? BluetoothHeadset)?.connectedDevices?.isNotEmpty() == true
                            else -> false
                        }
                        adapter.closeProfileProxy(profile, proxy)
                        if (cont.isActive) cont.resume(connected)
                    }

                    override fun onServiceDisconnected(profile: Int) {
                        if (cont.isActive) cont.resume(false)
                    }
                },
                BluetoothProfile.A2DP
            )
        } catch (e: SecurityException) {
            if (cont.isActive) cont.resume(false)
        }
    }

private fun bondedDeviceNames(context: Context): List<String> {
    return try {
        val manager = context.applicationContext
            .getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        manager?.adapter?.bondedDevices
            ?.map { device: BluetoothDevice -> device.name ?: device.address }
            ?.sorted() ?: emptyList()
    } catch (e: SecurityException) {
        emptyList()
    }
}
