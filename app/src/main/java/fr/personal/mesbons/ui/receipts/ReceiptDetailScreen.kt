package fr.personal.mesbons.ui.receipts

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Euro
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.KeyboardReturn
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.personal.mesbons.MesBonsApp
import fr.personal.mesbons.data.Receipt
import fr.personal.mesbons.ui.common.DISPLAY_DATE
import fr.personal.mesbons.ui.common.formatCents

data class ReceiptDetailActions(
    val onBack: () -> Unit,
    val onEdit: () -> Unit,
    val onShare: () -> Unit,
    val onOpenPhoto: (index: Int) -> Unit,
    val onSetArchived: (Boolean) -> Unit,
    val onDelete: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReceiptDetailScreen(receipt: Receipt?, actions: ReceiptDetailActions) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = actions.onEdit) { Icon(Icons.Outlined.Edit, "Edit") }
                    Box {
                        IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            val archived = receipt?.archived == true
                            DropdownMenuItem(
                                text = { Text(if (archived) "Unarchive" else "Archive") },
                                leadingIcon = { Icon(if (archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
                                onClick = { menuOpen = false; actions.onSetArchived(!archived) },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                leadingIcon = { Icon(Icons.Outlined.Delete, null) },
                                onClick = { menuOpen = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (receipt == null) return@Scaffold
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PhotoStrip(receipt, actions.onOpenPhoto)
            Column {
                Text(receipt.title(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(
                    listOfNotNull(receipt.store.takeIf { it.isNotBlank() && it != receipt.title() }, "Bought ${receipt.purchaseDate.format(DISPLAY_DATE)}")
                        .joinToString(" · "),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            WarrantyCard(receipt)
            Button(
                onClick = actions.onShare,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.onSurface),
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null)
                Spacer(Modifier.width(10.dp))
                Text("Share receipt as PDF", style = MaterialTheme.typography.titleMedium)
            }
            DetailsCard(receipt)
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this receipt?") },
            text = { Text("The receipt and its photos are removed from this phone. Archive it instead to keep it out of the way.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; actions.onDelete() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PhotoStrip(receipt: Receipt, onOpen: (Int) -> Unit) {
    if (receipt.imageFiles.isEmpty()) return
    val pager = rememberPagerState { receipt.imageFiles.size }
    Box {
        HorizontalPager(pager, pageSpacing = 12.dp) { page ->
            ReceiptPhoto(
                name = receipt.imageFiles[page],
                maxEdge = 1400,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(320.dp).clip(RoundedCornerShape(24.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { onOpen(page) },
            )
        }
        if (receipt.imageFiles.size > 1) {
            Text(
                "${pager.currentPage + 1} / ${receipt.imageFiles.size}",
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
fun ReceiptPhoto(name: String, maxEdge: Int, contentScale: ContentScale, modifier: Modifier) {
    val app = LocalContext.current.applicationContext as MesBonsApp
    val bitmap by produceState<Bitmap?>(null, name, maxEdge) { value = app.container.thumbnails.load(name, maxEdge) }
    Box(modifier, contentAlignment = Alignment.Center) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = "Receipt photo",
                contentScale = contentScale,
                // When cropped, keep the top of the receipt (store name, date) in view.
                alignment = if (contentScale == ContentScale.Crop) Alignment.TopCenter else Alignment.Center,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun WarrantyCard(receipt: Receipt) {
    val color = warrantyColor(receipt)
    Surface(shape = RoundedCornerShape(20.dp), color = color.copy(alpha = 0.10f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = color)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(warrantyText(receipt), style = MaterialTheme.typography.titleMedium, color = color)
                    receipt.warrantyEnd?.let {
                        Text("Warranty until ${it.format(DISPLAY_DATE)}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            warrantyProgress(receipt)?.let { progress ->
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    color = color,
                    trackColor = color.copy(alpha = 0.2f),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                )
            }
            receipt.returnDaysLeft()?.takeIf { it >= 0 }?.let { days ->
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.KeyboardReturn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (days == 0L) "Last day to return it" else "Can be returned until ${receipt.returnBy!!.format(DISPLAY_DATE)} ($days days)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailsCard(receipt: Receipt) {
    val rows = buildList<Triple<ImageVector, String, String>> {
        if (receipt.store.isNotBlank()) add(Triple(Icons.Outlined.Storefront, "Store", receipt.store))
        add(Triple(Icons.Outlined.Event, "Purchase date", receipt.purchaseDate.format(DISPLAY_DATE)))
        receipt.priceCents?.let { add(Triple(Icons.Outlined.Euro, "Price", formatCents(it))) }
        add(Triple(Icons.Outlined.Category, "Category", receipt.category.label))
        if (receipt.notes.isNotBlank()) add(Triple(Icons.AutoMirrored.Outlined.Notes, "Notes", receipt.notes))
    }
    Text("Details", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 4.dp))
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(8.dp)) {
            rows.forEach { (icon, label, value) ->
                ListItem(
                    leadingContent = { Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                    overlineContent = { Text(label) },
                    headlineContent = { Text(value) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

/** Full-screen photo viewer: swipe between pages, pinch to zoom, double-tap-free reset by swiping. */
@Composable
fun PhotoViewerScreen(receipt: Receipt?, startIndex: Int, onClose: () -> Unit) {
    if (receipt == null || receipt.imageFiles.isEmpty()) return
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, receipt.imageFiles.lastIndex)) { receipt.imageFiles.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, modifier = Modifier.fillMaxSize()) { page ->
            ZoomableReceiptPhoto(receipt.imageFiles[page])
        }
        IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(8.dp)) {
            Icon(Icons.Outlined.Close, "Close", tint = Color.White)
        }
    }
}

@Composable
private fun ZoomableReceiptPhoto(name: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    ReceiptPhoto(
        name = name,
        maxEdge = 2400,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(name) {
                // Only pinches, or pans while zoomed in, are handled here; a one-finger swipe at normal size is left
                // to the pager so the user can move between pages.
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            offset = if (scale == 1f) Offset.Zero else offset + event.calculatePan()
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
    )
}
