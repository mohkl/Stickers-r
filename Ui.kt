package com.rfm.stickermaker

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

val Violet = Color(0xFF7C5CFF)
val Coral = Color(0xFFFF6A88)
val BRAND = Brush.linearGradient(listOf(Violet, Coral))
val EMOJIS = listOf("😀", "😂", "😍", "😎", "🥳", "😭", "😡", "🤔", "👍", "🙏", "❤️", "🔥", "🎉", "😴", "🤣", "😅")

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val cs = when (Prefs.theme) {
        1 -> lightColorScheme(primary = Color.Black, onPrimary = Color.White, background = Color.White, surface = Color.White,
            onSurface = Color.Black, onBackground = Color.Black, secondary = Color.Black, surfaceVariant = Color(0xFFEDEDED), onSurfaceVariant = Color.Black, primaryContainer = Color.Black, onPrimaryContainer = Color.White)
        2 -> darkColorScheme(primary = Color.White, onPrimary = Color.Black, background = Color.Black, surface = Color.Black,
            onSurface = Color.White, onBackground = Color.White, secondary = Color.White, surfaceVariant = Color(0xFF1E1E1E), onSurfaceVariant = Color.White, primaryContainer = Color.White, onPrimaryContainer = Color.Black)
        else -> lightColorScheme(primary = Violet, secondary = Coral, background = Color(0xFFF7F5FF), surface = Color.White,
            surfaceVariant = Color(0xFFECE8FF), primaryContainer = Color(0xFFE5DFFF), onPrimaryContainer = Color(0xFF2A1B7A))
    }
    CompositionLocalProvider(LocalLayoutDirection provides if (Prefs.ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
        MaterialTheme(colorScheme = cs) { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { content() } }
    }
}

sealed class Route {
    object Tabs : Route()
    class Work(val s: Session) : Route()
    object About : Route()
}

class Session(val uris: List<Uri>, val packId: String) {
    var index by mutableStateOf(0)
    var saved by mutableStateOf(0)
}

@Composable
fun AppRoot(initialShared: List<Uri>) {
    val ctx = LocalContext.current
    var route by remember { mutableStateOf<Route>(Route.Tabs) }
    var tab by remember { mutableStateOf(0) }
    var pendingUris by remember { mutableStateOf(initialShared) }
    var refresh by remember { mutableStateOf(0) }
    val toast = { m: String -> android.widget.Toast.makeText(ctx, m, android.widget.Toast.LENGTH_LONG).show() }

    pendingUris.takeIf { it.isNotEmpty() }?.let { uris ->
        PackPicker(false, onDismiss = { pendingUris = emptyList() }) { id ->
            pendingUris = emptyList(); route = Route.Work(Session(uris.take(20), id))
        }
    }
    when (val r = route) {
        is Route.Work -> WorkFlow(r.s) { tab = 1; refresh++; route = Route.Tabs }
        Route.About -> { BackBar(T("عن التطبيق", "About")) { route = Route.Tabs }; About() }
        Route.Tabs -> Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().padding(bottom = 90.dp)) {
                when (tab) {
                    0 -> Home({ route = it }, toast) { tab = 1; refresh++ }
                    1 -> key(refresh) { MyPacks(toast) }
                    else -> SettingsScreen { route = Route.About }
                }
            }
            FloatingBar(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
        }
    }
}

@Composable
fun FloatingBar(sel: Int, onSel: (Int) -> Unit, modifier: Modifier) {
    val items = listOf(
        Triple(Icons.Rounded.Home, T("الرئيسية", "Home"), 0),
        Triple(Icons.Rounded.Inventory2, T("باقاتي", "My packs"), 1),
        Triple(Icons.Rounded.Settings, T("الإعدادات", "Settings"), 2))
    Surface(modifier.padding(16.dp).shadow(10.dp, RoundedCornerShape(32.dp)), shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEach { (ic, label, i) ->
                val on = sel == i
                Row(Modifier.clip(RoundedCornerShape(26.dp))
                    .background(if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable { onSel(i) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(ic, null, tint = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                    Text(label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
fun BackBar(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onBack) { Icon(Icons.Rounded.ArrowBack, null) }
        Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun BigButton(text: String, icon: ImageVector, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, modifier.fillMaxWidth().height(52.dp), enabled = enabled, shape = RoundedCornerShape(26.dp)) {
        Icon(icon, null); Spacer(Modifier.width(8.dp)); Text(text, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun FeatureCard(title: String, sub: String, icon: ImageVector, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(3.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(if (Prefs.theme == 0) BRAND else Brush.linearGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primary))),
                contentAlignment = Alignment.Center) { Icon(icon, null, tint = if (Prefs.theme == 0) Color.White else MaterialTheme.colorScheme.onPrimary) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f))
            }
        }
    }
}

/** Chooses (or creates) the pack that new stickers will go into. */
@Composable
fun PackPicker(animated: Boolean, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val packs = remember { Store.list().filter { it.animated == animated && it.stickers.size < Store.MAX } }
    var name by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest = onDismiss, confirmButton = {}, dismissButton = { TextButton(onDismiss) { Text(T("إلغاء", "Cancel")) } },
        title = { Text(T("إضافة إلى أي باقة؟", "Add to which pack?")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(T("اسم باقة جديدة", "New pack name")) }, singleLine = true)
                Button({ onPick(Store.create(name.ifBlank { T("باقتي", "My pack") }, animated).id) }, Modifier.fillMaxWidth()) { Text(T("باقة جديدة", "New pack")) }
                packs.forEach { p ->
                    OutlinedButton({ onPick(p.id) }, Modifier.fillMaxWidth()) { Text("${p.name} (${p.stickers.size}/${Store.MAX})") }
                }
            }
        })
}

@Composable
fun Home(go: (Route) -> Unit, toast: (String) -> Unit, openPacks: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var animatedTab by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<List<Uri>?>(null) }
    var quickBusy by remember { mutableStateOf("") }
    var onePhoto by remember { mutableStateOf<Uri?>(null) }
    var gifPick by remember { mutableStateOf<Uri?>(null) }
    var importPick by remember { mutableStateOf<List<Uri>?>(null) }
    var pending by remember { mutableStateOf(0) } // 1 batch, 2 quick, 3 one photo
    val multi = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { u ->
        if (u.isNotEmpty()) { if (pending == 1) picker = u else if (pending == 2) {
            scope.launch {
                val p = Store.create(T("باقة سريعة", "Quick pack") + " " + (Store.list().size + 1), false)
                var n = 0
                for (uri in u.take(Store.MAX)) {
                    quickBusy = T("جاري التحويل ", "Converting ") + (n + 1) + "/" + u.size
                    val ok = withContext(Dispatchers.Default) {
                        val b = decode(ctx, uri) ?: return@withContext false
                        saveStatic(p, faceCrop(b), "😀")
                    }
                    if (ok) n++
                }
                quickBusy = ""
                toast(T("تم تحويل $n صورة", "Converted $n photos")); openPacks()
            }
        } }
    }
    val single = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) onePhoto = u }
    val gif = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> if (u != null) gifPick = u }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { u -> if (u.isNotEmpty()) importPick = u }
    val img = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)

    picker?.let { PackPicker(false, { picker = null }) { id -> val u = picker!!; picker = null; go(Route.Work(Session(u, id))) } }
    gifPick?.let { uri -> PackPicker(true, { gifPick = null }) { id ->
        gifPick = null
        scope.launch {
            quickBusy = T("جاري إنشاء الملصق المتحرك...", "Building animated sticker...")
            val ok = withContext(Dispatchers.Default) {
                try {
                    val p = Store.load(id)!!
                    val mime = ctx.contentResolver.getType(uri) ?: ""
                    val frames = if (mime.startsWith("video")) videoFrames(ctx, uri)
                    else gifFrames(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() })
                    saveAnimated(p, frames, "😀")
                } catch (e: Throwable) { false }
            }
            quickBusy = ""
            toast(if (ok) T("تمت إضافة الملصق المتحرك", "Animated sticker added") else T("تعذر التحويل (الملف كبير أو غير مدعوم)", "Could not convert (too big or unsupported)"))
            if (ok) openPacks()
        }
    } }
    onePhoto?.let { uri -> PackPicker(false, { onePhoto = null }) { id ->
        onePhoto = null
        scope.launch {
            quickBusy = T("جاري إنشاء ٨ ملصقات...", "Creating 8 stickers...")
            val n = withContext(Dispatchers.Default) { onePhotoPack(ctx, uri, Store.load(id)!!) }
            quickBusy = ""
            toast(T("تم إنشاء $n ملصق", "Created $n stickers")); openPacks()
        }
    } }
    importPick?.let { uris -> PackPicker(false, { importPick = null }) { id ->
        importPick = null
        scope.launch {
            val n = withContext(Dispatchers.Default) {
                var c = 0
                val p = Store.load(id)!!
                uris.forEach { u ->
                    val b = decode(ctx, u) ?: return@forEach
                    val sq = renderCrop(b, 2, 1f, 0f, 0f, minOf(b.width, b.height).toFloat().coerceAtLeast(1f).let { maxOf(b.width, b.height).toFloat() })
                    if (saveStatic(p, sq, "😀")) c++
                }
                c
            }
            toast(T("تم استيراد $n", "Imported $n")); openPacks()
        }
    } }
    if (quickBusy.isNotEmpty()) AlertDialog({}, confirmButton = {}, text = { Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(28.dp)); Spacer(Modifier.width(14.dp)); Text(quickBusy) } })

    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(BRAND), contentAlignment = Alignment.Center) { Text("✂️", fontSize = 28.sp) }
                Spacer(Modifier.width(12.dp))
                Column { Text("Stickers r", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold); Text(T("حوّل صورك لملصقات واتساب", "Turn photos into WhatsApp stickers"), fontSize = 13.sp) }
            }
        }
        item {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(4.dp)) {
                listOf(T("ثابتة", "Static") to false, T("متحركة", "Animated") to true).forEach { (l, a) ->
                    val on = animatedTab == a
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (on) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { animatedTab = a }.padding(10.dp), contentAlignment = Alignment.Center) { Text(l, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
                }
            }
        }
        if (!animatedTab) {
            item { FeatureCard(T("اختار صور (حتى ٢٠)", "Pick photos (up to 20)"), T("قص وعدّل كل صورة ثم أضفها", "Crop and edit each photo"), Icons.Rounded.PhotoLibrary) { pending = 1; multi.launch(img) } }
            item { FeatureCard(T("تحويل سريع", "Quick convert"), T("قص تلقائي حول الوجه لكل الصور", "Automatic face crop for all photos"), Icons.Rounded.Bolt) { pending = 2; multi.launch(img) } }
            item { FeatureCard(T("باقة من صورة واحدة", "One-photo pack"), T("٨ ملصقات بعبارات مصرية من صورة واحدة", "8 captioned stickers from one photo"), Icons.Rounded.AutoFixHigh) { single.launch(img) } }
            item { FeatureCard(T("استيراد ملفات", "Import files"), T("أضف ملصقات WebP أو صور من الملفات", "Add WebP/PNG files from storage"), Icons.Rounded.FileOpen) { files.launch(arrayOf("image/*")) } }
        } else {
            item { FeatureCard(T("GIF أو فيديو", "GIF or video"), T("حتى ١٠ ثواني و٥٠٠ كيلوبايت (يتظبط تلقائياً)", "Up to 10 s and 500 KB (auto-optimised)"), Icons.Rounded.Movie) { gif.launch(arrayOf("image/gif", "video/*")) } }
            item { Text(T("ملاحظة: الباقة المتحركة لازم ٣ ملصقات على الأقل ولا تختلط مع الثابتة.", "Note: an animated pack needs at least 3 stickers and cannot mix with static ones."), fontSize = 12.sp) }
            item { FeatureCard(T("ملصقات بصوت", "Sound stickers"), T("قريباً: واتساب لسه مفتحش الخاصية للتطبيقات", "Soon: WhatsApp has not opened this to apps yet"), Icons.Rounded.MusicNote) { toast(T("قريباً", "Coming soon")) } }
        }
    }
}

val CAPTIONS = listOf("تمام", "هموت من الضحك", "لا ده كتير", "إيه ده؟!", "صباح الفل", "تسلم إيدك", "حاضر", "مش فاضي")

suspend fun onePhotoPack(ctx: Context, uri: Uri, p: Pack): Int {
    val src = decode(ctx, uri) ?: return 0
    val face = faceCrop(src, false)
    var n = 0
    val colors = listOf(android.graphics.Color.WHITE, 0xFFFFE066.toInt(), 0xFFFF6A88.toInt(), 0xFF84FAB0.toInt())
    CAPTIONS.forEachIndexed { i, cap ->
        val o = Opts(text = cap, color = colors[i % 4], textPos = if (i % 2 == 0) 0.9f else 0.05f, filter = intArrayOf(0, 3, 2, 0, 5, 4, 1, 3)[i],
            brightness = if (i == 5) 0.2f else 0f, font = i % 4, overlay = if (i == 1) "😂" else "")
        if (saveStatic(p, render(face, o), EMOJIS[i % EMOJIS.size])) n++
    }
    return n
}

@Composable
fun WorkFlow(s: Session, done: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var src by remember(s.index) { mutableStateOf<Bitmap?>(null) }
    var cropped by remember(s.index) { mutableStateOf<Bitmap?>(null) }
    val next = { s.index++ }
    LaunchedEffect(s.index) {
        if (s.index < s.uris.size) src = withContext(Dispatchers.IO) { decode(ctx, s.uris[s.index]) }
    }
    if (s.index >= s.uris.size) {
        LaunchedEffect(Unit) { android.widget.Toast.makeText(ctx, T("تم حفظ ${s.saved} ملصق", "Saved ${s.saved} stickers"), android.widget.Toast.LENGTH_LONG).show(); done() }
        return
    }
    val b = src
    if (b == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }; return }
    val c = cropped
    if (c == null) CropScreen(b, "${s.index + 1}/${s.uris.size}", onSkip = { next() }, onCancel = done) { cropped = it }
    else EditorScreen(c, "${s.index + 1}/${s.uris.size}", onBack = { cropped = null }) { bmp, emoji ->
        val p = Store.load(s.packId)
        if (p != null && saveStatic(p, bmp, emoji)) s.saved++
        else android.widget.Toast.makeText(ctx, T("الباقة ممتلئة أو الملصق كبير", "Pack full or sticker too large"), android.widget.Toast.LENGTH_SHORT).show()
        next()
    }
}

@Composable
fun CropScreen(src: Bitmap, label: String, onSkip: () -> Unit, onCancel: () -> Unit, onDone: (Bitmap) -> Unit) {
    var shape by remember { mutableStateOf(0) }
    var scale by remember { mutableStateOf(1f) }
    var off by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var box by remember { mutableStateOf(0f) }
    val prev = if (box > 0) remember(shape, scale, off, box) { renderCrop(src, shape, scale, off.x, off.y, box, 512) } else null
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onCancel) { Icon(Icons.Rounded.Close, null) }
            Text(T("قص الصورة", "Crop") + "  " + label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        val dens = LocalDensity.current
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFF333333))
            .onSizeChanged { box = it.width.toFloat() }
            .pointerInput(shape) {
                detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(0.3f, 6f); off += pan }
            }) {
            if (prev != null) Image(prev.asImageBitmap(), null, Modifier.fillMaxSize())
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(T("مربع", "Square"), T("دائرة", "Circle"), T("حر", "Free")).forEachIndexed { i, l ->
                FilterChip(shape == i, { shape = i; scale = 1f; off = androidx.compose.ui.geometry.Offset.Zero }, { Text(l) })
            }
        }
        Text(T("اسحب وكبّر بإصبعين", "Drag and pinch to zoom"), fontSize = 12.sp)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onSkip, Modifier.weight(1f)) { Text(T("تخطي", "Skip")) }
            Button({ onDone(renderCrop(src, shape, scale, off.x, off.y, box.coerceAtLeast(1f))) }, Modifier.weight(2f)) { Text(T("التالي", "Next"), fontWeight = FontWeight.Bold) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

val TEXT_COLORS = listOf(android.graphics.Color.WHITE, android.graphics.Color.BLACK, 0xFFFFE066.toInt(), 0xFFFF6A88.toInt(), 0xFF7C5CFF.toInt(), 0xFF84FAB0.toInt())

@Composable
fun EditorScreen(base0: Bitmap, label: String, onBack: () -> Unit, onSave: (Bitmap, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var base by remember { mutableStateOf(base0) }
    var o by remember { mutableStateOf(Opts()) }
    var emoji by remember { mutableStateOf("😀") }
    var busy by remember { mutableStateOf(false) }
    var cutOut by remember { mutableStateOf(false) }
    val out = remember(o, base) { render(base, o) }
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(12.dp).verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.Rounded.ArrowBack, null) }
            Text(T("تعديل", "Edit") + "  " + label, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)).background(Color(0xFFD9D4EE))) {
            Image(out.asImageBitmap(), null, Modifier.fillMaxSize())
            if (busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        OutlinedTextField(o.text, { o = o.copy(text = it) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text(T("النص", "Text")) }, maxLines = 3)
        Text(T("الخط", "Font"), Modifier.padding(top = 6.dp), fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FONTS.forEachIndexed { i, f -> FilterChip(o.font == i, { o = o.copy(font = i) }, { Text(f.first) }) }
        }
        Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TEXT_COLORS.forEach { col ->
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color(col)).border(if (o.color == col) 3.dp else 1.dp, MaterialTheme.colorScheme.primary, CircleShape).clickable { o = o.copy(color = col) })
            }
            FilterChip(o.outline, { o = o.copy(outline = !o.outline) }, { Text(T("حدود", "Outline")) })
        }
        Text(T("مكان النص", "Text position"), fontSize = 12.sp)
        Slider(o.textPos, { o = o.copy(textPos = it) })
        Text(T("حجم النص", "Text size"), fontSize = 12.sp)
        Slider(o.textScale, { o = o.copy(textScale = it) }, valueRange = 0.5f..1.3f)
        Text(T("فلتر", "Filter"), fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            filterNames().forEachIndexed { i, n -> FilterChip(o.filter == i, { o = o.copy(filter = i) }, { Text(n) }) }
        }
        Text(T("السطوع", "Brightness"), fontSize = 12.sp)
        Slider(o.brightness, { o = o.copy(brightness = it) }, valueRange = -1f..1f)
        Text(T("إيموجي على الصورة", "Emoji on picture"), fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(o.overlay.isEmpty(), { o = o.copy(overlay = "") }, { Text(T("بدون", "None")) })
            EMOJIS.forEach { e -> FilterChip(o.overlay == e, { o = o.copy(overlay = e) }, { Text(e) }) }
        }
        OutlinedButton({
            if (cutOut) { base = base0; cutOut = false } else scope.launch {
                busy = true
                try { base = withContext(Dispatchers.Default) { removeBackground(base0) }; cutOut = true } catch (e: Throwable) { }
                busy = false
            }
        }, Modifier.fillMaxWidth().padding(top = 8.dp)) {
            Icon(Icons.Rounded.AutoFixHigh, null); Spacer(Modifier.width(6.dp))
            Text(if (cutOut) T("إرجاع الخلفية", "Restore background") else T("إزالة الخلفية (للأشخاص)", "Remove background (people)"))
        }
        Text(T("إيموجي الملصق في واتساب", "Sticker emoji for WhatsApp"), Modifier.padding(top = 8.dp), fontSize = 12.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            EMOJIS.forEach { e -> FilterChip(emoji == e, { emoji = e }, { Text(e) }) }
        }
        Spacer(Modifier.height(12.dp))
        BigButton(T("حفظ والتالي", "Save and next"), Icons.Rounded.Check) { onSave(out, emoji) }
        Spacer(Modifier.height(16.dp))
    }
}

fun addToWhatsApp(ctx: Context, p: Pack, toast: (String) -> Unit) {
    val i = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK")
    i.putExtra("sticker_pack_id", p.id)
    i.putExtra("sticker_pack_authority", BuildConfig.CONTENT_PROVIDER_AUTHORITY)
    i.putExtra("sticker_pack_name", p.name)
    try { ctx.startActivity(i) } catch (e: Exception) {
        toast(T("واتساب غير مثبت أو لا يدعم الملصقات", "WhatsApp is not installed or does not support stickers"))
    }
}

@Composable
fun MyPacks(toast: (String) -> Unit) {
    val ctx = LocalContext.current
    var packs by remember { mutableStateOf(Store.list()) }
    var sel by remember { mutableStateOf<Pair<Pack, Sticker>?>(null) }
    var rename by remember { mutableStateOf<Pack?>(null) }
    var delPack by remember { mutableStateOf<Pack?>(null) }
    val reload = { packs = Store.list() }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { u ->
        if (u != null) {
            ctx.contentResolver.openOutputStream(u)?.use { os ->
                ZipOutputStream(os).use { z ->
                    Store.root.walkTopDown().filter { it.isFile }.forEach { f ->
                        z.putNextEntry(ZipEntry(f.relativeTo(Store.root).path)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
                    }
                }
            }
            toast(T("تم حفظ النسخة الاحتياطية", "Backup saved"))
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            var n = 0
            ctx.contentResolver.openInputStream(u)?.use { ins ->
                ZipInputStream(ins).use { z ->
                    var e = z.nextEntry
                    while (e != null) {
                        val t = File(Store.root, e.name)
                        if (!e.isDirectory && t.canonicalPath.startsWith(Store.root.canonicalPath + File.separator)) {
                            t.parentFile?.mkdirs(); t.outputStream().use { z.copyTo(it) }; n++
                        }
                        e = z.nextEntry
                    }
                }
            }
            reload(); toast(T("تمت الاستعادة", "Restored"))
        }
    }
    rename?.let { p ->
        var nm by remember { mutableStateOf(p.name) }
        AlertDialog({ rename = null }, confirmButton = { TextButton({ p.name = nm.take(60); Store.save(p); rename = null; reload() }) { Text(T("حفظ", "Save")) } },
            title = { Text(T("اسم الباقة", "Pack name")) }, text = { OutlinedTextField(nm, { nm = it }, singleLine = true) })
    }
    delPack?.let { p ->
        AlertDialog({ delPack = null }, confirmButton = { TextButton({ Store.delete(p); delPack = null; reload() }) { Text(T("حذف", "Delete")) } },
            dismissButton = { TextButton({ delPack = null }) { Text(T("إلغاء", "Cancel")) } }, title = { Text(T("حذف الباقة؟", "Delete pack?")) })
    }
    sel?.let { (p, s) ->
        var copy by remember { mutableStateOf(false) }
        AlertDialog({ sel = null }, confirmButton = {}, dismissButton = { TextButton({ sel = null }) { Text(T("إغلاق", "Close")) } },
            title = { Text(s.emoji) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ Store.remove(p, s); sel = null; reload() }, Modifier.fillMaxWidth()) { Text(T("حذف الملصق", "Delete sticker")) }
                    OutlinedButton({ copy = !copy }, Modifier.fillMaxWidth()) { Text(T("نسخ إلى باقة أخرى", "Copy to another pack")) }
                    if (copy) packs.filter { it.id != p.id && it.animated == p.animated && it.stickers.size < Store.MAX }.forEach { t ->
                        OutlinedButton({ Store.copyTo(p, s, t); sel = null; reload(); toast(T("تم النسخ", "Copied")) }, Modifier.fillMaxWidth()) { Text(t.name) }
                    }
                }
            })
    }
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Text(T("باقاتي", "My packs"), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ backup.launch("sticker-maker-backup.zip") }) { Icon(Icons.Rounded.CloudUpload, null); Spacer(Modifier.width(4.dp)); Text(T("نسخ احتياطي", "Backup")) }
                OutlinedButton({ restore.launch(arrayOf("application/zip", "application/octet-stream")) }) { Icon(Icons.Rounded.Restore, null); Spacer(Modifier.width(4.dp)); Text(T("استعادة", "Restore")) }
            }
        }
        if (packs.isEmpty()) item { Text(T("لسه مفيش باقات. ابدأ من الرئيسية.", "No packs yet. Start from Home.")) }
        items(packs, key = { it.id }) { p ->
            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface), elevation = CardDefaults.cardElevation(3.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("${p.stickers.size}/${Store.MAX} · " + (if (p.animated) T("متحركة", "Animated") else T("ثابتة", "Static")) +
                                (if (!p.valid) " · " + T("مسودة (محتاج ٣ على الأقل)", "Draft (needs 3+)") else ""), fontSize = 12.sp)
                        }
                        IconButton({ rename = p }) { Icon(Icons.Rounded.Edit, null) }
                        IconButton({ delPack = p }) { Icon(Icons.Rounded.Delete, null) }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.stickers.forEach { s ->
                            val bm = remember(s.file, p.version) { android.graphics.BitmapFactory.decodeFile(Store.file(p.id, s.file).path) }
                            Box(Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable { sel = p to s }, Alignment.Center) {
                                if (bm != null) Image(bm.asImageBitmap(), null, Modifier.fillMaxSize()) else Text(s.emoji, fontSize = 24.sp)
                            }
                        }
                    }
                    BigButton(T("إضافة إلى واتساب", "Add to WhatsApp"), Icons.Rounded.Add, enabled = p.valid) { addToWhatsApp(ctx, p, toast) }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
fun SettingsScreen(about: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(T("الإعدادات", "Settings"), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
        Text(T("اللغة", "Language"), fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(Prefs.ar, { Prefs.ar = true; Prefs.save() }, { Text("العربية") })
            FilterChip(!Prefs.ar, { Prefs.ar = false; Prefs.save() }, { Text("English") })
        }
        Text(T("الألوان", "Theme"), fontWeight = FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(T("ملوّن", "Colors"), T("أبيض وأسود (فاتح)", "B&W (light)"), T("أبيض وأسود (داكن)", "B&W (dark)")).forEachIndexed { i, l ->
                FilterChip(Prefs.theme == i, { Prefs.theme = i; Prefs.save() }, { Text(l) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(T("أعلى جودة", "Maximum quality"), fontWeight = FontWeight.Bold)
                Text(T("الحجم يتظبط تلقائياً تحت ١٠٠ كيلوبايت في الحالتين", "Size is always auto-fitted under 100 KB"), fontSize = 12.sp)
            }
            Switch(Prefs.highQuality, { Prefs.highQuality = it; Prefs.save() })
        }
        OutlinedButton(about, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Info, null); Spacer(Modifier.width(6.dp)); Text(T("عن التطبيق والمطور", "About and developer")) }
    }
}

@Composable
fun About() {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(96.dp).clip(RoundedCornerShape(28.dp)).background(BRAND), Alignment.Center) { Text("✂️", fontSize = 48.sp) }
        Text("Stickers r", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Text("v1.0.0")
        Text(T("المطور: rFM", "Developer: rFM"), fontWeight = FontWeight.Bold)
        Text("+201027814323")
        Button({ ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/201027814323"))) }) { Text(T("تواصل واتساب", "Chat on WhatsApp")) }
        Text(T("كل المعالجة بتتم على جهازك بدون إنترنت.", "All processing happens on your device, offline."), textAlign = TextAlign.Center, fontSize = 12.sp)
    }
}
