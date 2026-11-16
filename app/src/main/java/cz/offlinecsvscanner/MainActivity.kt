package cz.offlinecsvscanner

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.exifinterface.media.ExifInterface
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.Executors

data class CsvData(val headers: MutableList<String>, val rows: MutableList<MutableList<String>>, val delimiter: Char)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { ScannerApp() } } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScannerApp() {
    val context = LocalContext.current
    var csv by remember { mutableStateOf<CsvData?>(null) }
    var codeColumn by remember { mutableIntStateOf(0) }
    var statusColumn by remember { mutableIntStateOf(-1) }
    var quantityColumn by remember { mutableIntStateOf(-1) }
    var loadedColumn by remember { mutableIntStateOf(-1) }
    var ocrMode by remember { mutableStateOf(OcrMode.AUTO) }
    var detected by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("Importujte CSV soubor a poté skenujte kódy.") }
    var manual by remember { mutableStateOf(false) }
    var manualCode by remember { mutableStateOf("") }
    var camera by remember { mutableStateOf(false) }
    // Mutable CSV row contents do not trigger Compose recomposition by themselves.
    // This state is incremented whenever a row status changes so the counters refresh.
    var statsVersion by remember { mutableIntStateOf(0) }
    var photoText by remember { mutableStateOf("") }
    var photoProcessing by remember { mutableStateOf(false) }
    val photoRecognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    DisposableEffect(photoRecognizer) {
        onDispose { photoRecognizer.close() }
    }

    fun finishPhotoOcr(text: String, error: Exception? = null) {
        photoProcessing = false
        if (error != null) {
            message = "Chyba při čtení fotografie: ${error.localizedMessage ?: "neznámá chyba"}"
            return
        }
        val code = extractCode(text)
        photoText = if (code.isNotBlank()) code else text.trim().replace(Regex("\\s+"), " ")
        message = if (code.isNotBlank()) "Kód z fotografie rozpoznán. Zkontrolujte jej a stiskněte HLEDAT." else "Text z fotografie načten. Kód případně opravte a stiskněte HLEDAT."
    }

    fun readGrayPhoto(uri: Uri) {
        try {
            val bitmap = loadGrayscalePhoto(context, uri)
            photoRecognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    bitmap.recycle()
                    finishPhotoOcr(result.text)
                }
                .addOnFailureListener { error ->
                    bitmap.recycle()
                    finishPhotoOcr("", error)
                }
        } catch (e: Exception) {
            finishPhotoOcr("", e)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            photoProcessing = true
            photoText = ""
            message = "Načítám fotografii a rozpoznávám text…"
            if (ocrMode == OcrMode.GRAY) {
                readGrayPhoto(uri)
            } else {
                try {
                    photoRecognizer.process(InputImage.fromFilePath(context, uri))
                        .addOnSuccessListener { result ->
                            val code = extractCode(result.text)
                            if (ocrMode == OcrMode.AUTO && code.isBlank()) readGrayPhoto(uri)
                            else finishPhotoOcr(result.text)
                        }
                        .addOnFailureListener { error ->
                            if (ocrMode == OcrMode.AUTO) readGrayPhoto(uri) else finishPhotoOcr("", error)
                        }
                } catch (e: Exception) {
                    if (ocrMode == OcrMode.AUTO) readGrayPhoto(uri) else finishPhotoOcr("", e)
                }
            }
        }
    }

    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val content = context.contentResolver.openInputStream(uri)!!.bufferedReader(Charsets.UTF_8).readText().removePrefix("\uFEFF")
            val data = parseCsv(content)
            require(data.headers.isNotEmpty()) { "CSV neobsahuje hlavičku." }
            csv = data
            codeColumn = data.headers.indexOfFirst { it.contains("kod", true) || it.contains("kód", true) || it.contains("code", true) }.let { if (it < 0) 0 else it }
            quantityColumn = data.headers.indexOfFirst { h -> h.equals("Počet kusů", true) || h.equals("Pocet kusu", true) || h.equals("Množství", true) || h.equals("Mnozstvi", true) || h.equals("Qty", true) }
            if (quantityColumn < 0) {
                data.headers.add("Počet kusů")
                data.rows.forEach { it.add("1") }
                quantityColumn = data.headers.lastIndex
            }
            loadedColumn = data.headers.indexOfFirst { h -> h.equals("Načteno", true) || h.equals("Nacteno", true) || h.equals("Naskenováno", true) }
            if (loadedColumn < 0) {
                data.headers.add("Načteno")
                data.rows.forEach { it.add("0") }
                loadedColumn = data.headers.lastIndex
            }
            statusColumn = data.headers.indexOfFirst { it.equals("Stav", true) }
            if (statusColumn < 0) {
                data.headers.add("Stav")
                data.rows.forEach { it.add("") }
                statusColumn = data.headers.lastIndex
            }
            data.rows.forEach { row ->
                while (row.size < data.headers.size) row.add("")
                val required = row.getOrNull(quantityColumn).orEmpty().toIntOrNull()?.coerceAtLeast(1) ?: 1
                row[quantityColumn] = required.toString()
                val alreadyOk = row.getOrNull(statusColumn).orEmpty().equals("OK", true)
                val loadedRaw = row.getOrNull(loadedColumn).orEmpty()
                val loaded = if (alreadyOk && (loadedRaw.isBlank() || loadedRaw == "0")) required else loadedRaw.toIntOrNull()?.coerceIn(0, required) ?: 0
                row[loadedColumn] = loaded.toString()
                row[statusColumn] = if (loaded >= required) "OK" else ""
            }
            statsVersion++
            message = "Načteno ${data.rows.size} řádků. Počty kusů byly připraveny."
        } catch (e: Exception) { message = "Chyba importu: ${e.message}" }
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null && csv != null) try {
            context.contentResolver.openOutputStream(uri)!!.bufferedWriter(Charsets.UTF_8).use { it.write(encodeCsv(csv!!)) }
            message = "CSV bylo exportováno."
        } catch (e: Exception) { message = "Chyba exportu: ${e.message}" }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        camera = granted
        if (!granted) message = "Pro skenování povolte fotoaparát."
    }

    fun match(raw: String) {
        detected = raw
        val data = csv ?: return
        val key = normalize(raw)
        val index = data.rows.indexOfFirst { row ->
            normalize(row.getOrNull(codeColumn).orEmpty()) == key && key.isNotBlank() &&
                (row.getOrNull(loadedColumn).orEmpty().toIntOrNull() ?: 0) < (row.getOrNull(quantityColumn).orEmpty().toIntOrNull() ?: 1)
        }
        if (index >= 0) {
            val row = data.rows[index]
            val required = row.getOrNull(quantityColumn).orEmpty().toIntOrNull()?.coerceAtLeast(1) ?: 1
            val loaded = (row.getOrNull(loadedColumn).orEmpty().toIntOrNull() ?: 0).coerceAtMost(required - 1) + 1
            row[loadedColumn] = loaded.toString()
            row[statusColumn] = if (loaded >= required) "OK" else ""
            statsVersion++
            message = if (loaded >= required) "Nalezeno: ${row[codeColumn]} — načteno $loaded/$required kusů, Stav = OK." else "Nalezeno: ${row[codeColumn]} — načteno $loaded/$required kusů, zbývá ${required-loaded}."
        } else {
            val completeIndex = data.rows.indexOfFirst { normalize(it.getOrNull(codeColumn).orEmpty()) == key && key.isNotBlank() }
            if (completeIndex >= 0) {
                val row = data.rows[completeIndex]
                message = "Kód ${row[codeColumn]} už má požadované množství (${row[loadedColumn]}/${row[quantityColumn]}). Další kus se nezapočítal."
            } else {
            message = "Kód '$raw' nebyl nalezen. Můžete jej ručně opravit."
            manualCode = raw
            manual = true
            }
        }
    }

    // Read the revision state so Compose recalculates the counters after in-place CSV edits.
    val total = run { statsVersion; csv?.rows?.sumOf { it.getOrNull(quantityColumn).orEmpty().toIntOrNull()?.coerceAtLeast(1) ?: 1 } ?: 0 }
    val found = run { statsVersion; csv?.rows?.sumOf { row ->
        val required = row.getOrNull(quantityColumn).orEmpty().toIntOrNull()?.coerceAtLeast(1) ?: 1
        (row.getOrNull(loadedColumn).orEmpty().toIntOrNull() ?: if (row.getOrNull(statusColumn).orEmpty() == "OK") required else 0).coerceIn(0, required)
    } ?: 0 }

    Scaffold(topBar = { TopAppBar(title = { Text("Offline CSV Scanner") }) }) { inset ->
        Column(Modifier.padding(inset).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { import.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel")) }, modifier = Modifier.weight(1f)) { Icon(Icons.Default.FileOpen, null); Text(" Import CSV") }
                OutlinedButton(onClick = { export.launch("upraveny_soubor.csv") }, enabled = csv != null, modifier = Modifier.weight(1f)) { Icon(Icons.Default.FileDownload, null); Text(" Export") }
            }
            Card(Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Metric("Požadováno", total); Metric("Načteno", found); Metric("Zbývá", total - found)
                }
            }
            Text("Režim rozpoznávání", style = MaterialTheme.typography.titleSmall)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                OcrMode.entries.forEachIndexed { index, item ->
                    SegmentedButton(selected = ocrMode == item, onClick = { ocrMode = item }, shape = SegmentedButtonDefaults.itemShape(index, OcrMode.entries.size)) { Text(item.label) }
                }
            }
            Text(when (ocrMode) {
                OcrMode.COLOR -> "Rozpoznávání původní barevné fotografie."
                OcrMode.GRAY -> "Rozpoznávání černobílé fotografie se zvýrazněným kontrastem."
                OcrMode.AUTO -> "Nejprve barevná fotografie; při nenalezení kódu se zkusí černobílá verze."
            }, style = MaterialTheme.typography.bodySmall)
            if (csv != null) {
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
                    OutlinedTextField(value = csv!!.headers.getOrElse(codeColumn) { "" }, onValueChange = {}, readOnly = true, label = { Text("Sloupec s kódem") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        csv!!.headers.forEachIndexed { i, h -> DropdownMenuItem(text = { Text(h) }, onClick = { codeColumn = i; expanded = false }) }
                    }
                }
            }
            Button(onClick = {
                if (csv == null) message = "Nejprve importujte CSV."
                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) camera = true
                else permission.launch(Manifest.permission.CAMERA)
            }, enabled = csv != null, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CameraAlt, null); Text(" Spustit skener") }
            if (camera) CameraScanner(mode = ocrMode, onSearch = { match(it) }, onClose = { camera = false })
            OutlinedButton(
                onClick = { photoPicker.launch("image/*") },
                enabled = csv != null && !photoProcessing,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.PhotoLibrary, null)
                Text(if (photoProcessing) " NAČÍTÁM FOTOGRAFII…" else " VYBRAT FOTOGRAFII Z GALERIE")
            }
            if (photoText.isNotBlank()) {
                OutlinedTextField(
                    value = photoText,
                    onValueChange = { photoText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Text z fotografie – lze ručně opravit") },
                    minLines = 1,
                    maxLines = 4
                )
                Button(onClick = { match(photoText.trim()); photoText = "" }, enabled = !photoProcessing, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Search, null); Text(" HLEDAT KÓD Z FOTOGRAFIE")
                }
            }
            OutlinedButton(onClick = { manualCode = detected; manual = true }, enabled = csv != null, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.Edit, null); Text(" Ruční zadání / oprava") }
            if (detected.isNotBlank()) Text("Poslední OCR: $detected")
            Text(message)
            if (csv != null) {
                Text("Náhled CSV", style = MaterialTheme.typography.titleMedium)
                Text(csv!!.headers.joinToString(" | "), style = MaterialTheme.typography.labelMedium)
                csv!!.rows.take(10).forEach { Text(it.joinToString(" | "), style = MaterialTheme.typography.bodySmall); HorizontalDivider() }
                if (total > 10) Text("… dalších ${total - 10} řádků")
            }
        }
    }
    if (manual) AlertDialog(
        onDismissRequest = { manual = false },
        title = { Text("Ruční zadání / oprava") },
        text = { Column { Text("Zadejte kód, např. 473-5845 P20"); OutlinedTextField(value = manualCode, onValueChange = { manualCode = it }, label = { Text("Kód") }, singleLine = true) } },
        confirmButton = { TextButton(onClick = { manual = false; match(manualCode) }) { Text("Vyhledat") } },
        dismissButton = { TextButton(onClick = { manual = false }) { Text("Zrušit") } }
    )
}

@Composable
private fun Metric(label: String, value: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value.toString(), style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun CameraScanner(mode: OcrMode, onSearch: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val recognizer = remember { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var torchEnabled by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }
    var recognizedText by remember { mutableStateOf("") }
    var scanMessage by remember { mutableStateOf("Zaměřte označení dílu a stiskněte SPUSTIT SKENOVÁNÍ.") }

    DisposableEffect(Unit) {
        onDispose {
            boundCamera?.cameraControl?.enableTorch(false)
            torchEnabled = false
            recognizer.close()
            executor.shutdown()
        }
    }

    fun captureAndRead() {
        val capture = imageCapture
        if (capture == null) {
            scanMessage = "Kamera se ještě připravuje. Zkuste to za chvíli."
            return
        }
        if (processing) return
        processing = true
        scanMessage = "Pořizuji snímek a rozpoznávám text…"
        capture.takePicture(executor, object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val mediaImage = image.image
                if (mediaImage == null) {
                    image.close()
                    processing = false
                    scanMessage = "Nepodařilo se načíst snímek. Zkuste skenování znovu."
                    return
                }
                val rotation = image.imageInfo.rotationDegrees
                val grayBitmap = try {
                    if (mode != OcrMode.COLOR) image.toGrayscaleBitmap(rotation) else null
                } catch (e: Exception) {
                    image.close()
                    processing = false
                    scanMessage = "Nepodařilo se připravit černobílý snímek: ${e.localizedMessage ?: "chyba převodu"}"
                    return
                }
                fun finish(text: String, error: Exception? = null) {
                    if (error != null) scanMessage = "Chyba OCR: ${error.localizedMessage ?: "neznámá chyba"}"
                    else {
                        val code = extractCode(text)
                        recognizedText = if (code.isNotBlank()) code else text.trim().replace(Regex("\\s+"), " ")
                        scanMessage = if (code.isNotBlank()) "Kód rozpoznán. Zkontrolujte jej a stiskněte HLEDAT." else "Kód nebyl jednoznačně rozpoznán. Upravte text ručně a stiskněte HLEDAT."
                    }
                    grayBitmap?.recycle()
                    image.close()
                    processing = false
                }
                fun runGrayFallback() {
                    val bitmap = grayBitmap
                    if (bitmap == null) { finish(""); return }
                    recognizer.process(InputImage.fromBitmap(bitmap, 0))
                        .addOnSuccessListener { finish(it.text) }
                        .addOnFailureListener { finish("", it) }
                }
                when (mode) {
                    OcrMode.GRAY -> runGrayFallback()
                    OcrMode.COLOR, OcrMode.AUTO -> {
                        val input = InputImage.fromMediaImage(mediaImage, rotation)
                        recognizer.process(input)
                            .addOnSuccessListener { result ->
                                if (extractCode(result.text).isNotBlank() || mode == OcrMode.COLOR) finish(result.text)
                                else runGrayFallback()
                            }
                            .addOnFailureListener { error -> if (mode == OcrMode.AUTO) runGrayFallback() else finish("", error) }
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                processing = false
                scanMessage = "Chyba fotoaparátu: ${exception.message ?: "snímek se nepodařilo pořídit"}"
            }
        })
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AndroidView(factory = { ctx ->
                val view = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
                val future = ProcessCameraProvider.getInstance(ctx)
                future.addListener({
                    val provider = future.get()
                    val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                    val stillCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                        .setJpegQuality(100)
                        .build()
                    try {
                        provider.unbindAll()
                        val activeCamera = provider.bindToLifecycle(owner, CameraSelector.DEFAULT_BACK_CAMERA, preview, stillCapture)
                        boundCamera = activeCamera
                        imageCapture = stillCapture
                        torchEnabled = false
                    } catch (e: Exception) {
                        scanMessage = "Kameru se nepodařilo spustit: ${e.localizedMessage}"
                    }
                }, ContextCompat.getMainExecutor(ctx))
                view
            }, modifier = Modifier.fillMaxWidth().height(300.dp))

            OutlinedButton(
                onClick = {
                    val next = !torchEnabled
                    boundCamera?.cameraControl?.enableTorch(next)
                    torchEnabled = next
                    scanMessage = if (next) "Světlo je zapnuté." else "Světlo je vypnuté."
                },
                enabled = boundCamera?.cameraInfo?.hasFlashUnit() == true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff, null)
                Text(if (torchEnabled) " VYPNOUT SVĚTLO" else " ZAPNOUT SVĚTLO")
            }
            if (boundCamera?.cameraInfo?.hasFlashUnit() == false) {
                Text("Toto zařízení nemá přisvětlovací LED blesk.", style = MaterialTheme.typography.bodySmall)
            }

            Text("Kamera běží. OCR je vypnuté, dokud nestisknete tlačítko.", style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { captureAndRead() },
                enabled = !processing && imageCapture != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.CameraAlt, null)
                Text(if (processing) " ZPRACOVÁVÁM SNÍMEK…" else " SPUSTIT SKENOVÁNÍ")
            }
            OutlinedTextField(
                value = recognizedText,
                onValueChange = { recognizedText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Rozpoznaný text – lze ručně opravit") },
                placeholder = { Text("Např. 473-5845 P20") },
                singleLine = true
            )
            Button(
                onClick = { onSearch(recognizedText.trim()) },
                enabled = recognizedText.isNotBlank() && !processing,
                modifier = Modifier.fillMaxWidth()
            ) { Icon(Icons.Default.Search, null); Text(" HLEDAT") }
            Text(scanMessage, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onClose, modifier = Modifier.align(Alignment.End)) { Text("Zavřít kameru") }
        }
    }
}

private enum class OcrMode(val label: String) { COLOR("Barevně"), GRAY("Černobíle"), AUTO("Automaticky") }

/** Creates a stride-aware grayscale bitmap from CameraX Y plane and rotates it to upright orientation. */
private fun ImageProxy.toGrayscaleBitmap(rotationDegrees: Int): Bitmap {
    val plane = planes[0]
    val buffer = plane.buffer.duplicate()
    val pixels = IntArray(width * height)
    val base = buffer.position()
    for (y in 0 until height) {
        for (x in 0 until width) {
            val index = base + y * plane.rowStride + x * plane.pixelStride
            val luminance = buffer.get(index).toInt() and 0xFF
            // Mild contrast stretch around mid-gray; preserve fine stamped/etched details.
            val enhanced = (((luminance - 128) * 1.22f) + 128f).toInt().coerceIn(0, 255)
            pixels[y * width + x] = (0xFF shl 24) or (enhanced shl 16) or (enhanced shl 8) or enhanced
        }
    }
    val source = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    source.setPixels(pixels, 0, width, 0, 0, width, height)
    if (rotationDegrees % 360 == 0) return source
    val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).also { if (it !== source) source.recycle() }
}

/** Decode a gallery image, respect EXIF orientation, and create a contrast-enhanced grayscale copy. */
private fun loadGrayscalePhoto(context: android.content.Context, uri: Uri): Bitmap {
    val source = context.contentResolver.openInputStream(uri).use { stream ->
        requireNotNull(stream) { "Fotografii se nepodařilo otevřít." }
        BitmapFactory.decodeStream(stream)
    } ?: error("Soubor fotografie není platný obrázek.")

    val orientation = try {
        context.contentResolver.openInputStream(uri).use { stream ->
            if (stream != null) ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            else ExifInterface.ORIENTATION_NORMAL
        }
    } catch (_: Exception) { ExifInterface.ORIENTATION_NORMAL }

    val matrix = Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
        }
    }
    val oriented = if (orientation == ExifInterface.ORIENTATION_NORMAL || orientation == ExifInterface.ORIENTATION_UNDEFINED) source
        else Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true).also { if (it !== source) source.recycle() }

    val width = oriented.width
    val height = oriented.height
    val pixels = IntArray(width * height)
    oriented.getPixels(pixels, 0, width, 0, 0, width, height)
    for (i in pixels.indices) {
        val c = pixels[i]
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        val luminance = (0.299f * r + 0.587f * g + 0.114f * b).toInt()
        val enhanced = (((luminance - 128) * 1.28f) + 128f).toInt().coerceIn(0, 255)
        pixels[i] = (0xFF shl 24) or (enhanced shl 16) or (enhanced shl 8) or enhanced
    }
    val gray = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    gray.setPixels(pixels, 0, width, 0, 0, width, height)
    if (oriented !== source || oriented === source) oriented.recycle()
    return gray
}

/**
 * Extracts the part-number pattern from ML Kit output. It checks individual lines first,
 * then the full text, and corrects common OCR confusions only inside numeric positions.
 * Examples: O->0, I/l/|->1, S->5, B->8. This is deliberately pattern-based so
 * letters in the part prefix/suffix are not globally rewritten.
 */
private fun extractCode(text: String): String {
    if (text.isBlank()) return ""
    val numericChars = "0-9OQDIL|!ZSGB"
    val regex = Regex(
        "(?<![A-Z0-9])([$numericChars]{3})\\s*[-–—]?\\s*([$numericChars]{4})\\s*P\\s*([$numericChars]{1,3})(?![A-Z0-9])",
        RegexOption.IGNORE_CASE
    )
    val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    val candidates = lines + listOf(text.replace('\n', ' '))
    for (candidate in candidates) {
        val match = regex.find(candidate) ?: continue
        fun digits(value: String): String = value.uppercase()
            .replace('O', '0').replace('Q', '0').replace('D', '0')
            .replace('I', '1').replace('L', '1').replace('|', '1').replace('!', '1')
            .replace('Z', '2').replace('S', '5').replace('G', '6').replace('B', '8')
        val first = digits(match.groupValues[1])
        val second = digits(match.groupValues[2])
        val suffix = digits(match.groupValues[3])
        if (first.length == 3 && second.length == 4 && suffix.isNotEmpty()) {
            return "$first-$second P$suffix"
        }
    }
    return ""
}
private fun normalize(value: String) = value.uppercase().replace(Regex("\\s+"), "").replace("–", "-").replace("—", "-")

private fun parseCsv(content: String): CsvData {
    val first = content.lineSequence().firstOrNull().orEmpty()
    val delimiter = listOf(';', ',', '\t').maxByOrNull { d -> first.count { it == d } } ?: ';'
    val records = mutableListOf<MutableList<String>>()
    var row = mutableListOf<String>(); val field = StringBuilder(); var quoted = false; var i = 0
    while (i < content.length) {
        val c = content[i]
        when {
            c == '"' && quoted && i + 1 < content.length && content[i + 1] == '"' -> { field.append('"'); i++ }
            c == '"' -> quoted = !quoted
            c == delimiter && !quoted -> { row.add(field.toString()); field.clear() }
            (c == '\n' || c == '\r') && !quoted -> {
                if (c == '\r' && i + 1 < content.length && content[i + 1] == '\n') i++
                row.add(field.toString()); field.clear()
                if (row.any { it.isNotEmpty() }) records.add(row)
                row = mutableListOf()
            }
            else -> field.append(c)
        }; i++
    }
    if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); records.add(row) }
    val headers = records.firstOrNull()?.toMutableList() ?: mutableListOf()
    val rows = records.drop(1).map { r -> MutableList(headers.size) { j -> r.getOrElse(j) { "" } } }.toMutableList()
    return CsvData(headers, rows, delimiter)
}
private fun encodeCsv(data: CsvData): String {
    fun escape(s: String) = if (s.contains(data.delimiter) || s.contains('"') || s.contains('\n') || s.contains('\r')) "\"" + s.replace("\"", "\"\"") + "\"" else s
    return (listOf(data.headers) + data.rows).joinToString("\r\n") { row -> row.joinToString(data.delimiter.toString()) { escape(it) } }
}
