package fr.personal.mesbons.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import fr.personal.mesbons.AppContainer
import fr.personal.mesbons.importer.DetectedBarcode
import fr.personal.mesbons.importer.ImportResult
import fr.personal.mesbons.importer.ParsedVoucher
import fr.personal.mesbons.importer.toCodeFormat
import fr.personal.mesbons.reminder.Notifications
import fr.personal.mesbons.ui.checkout.CheckoutScreen
import fr.personal.mesbons.ui.detail.DetailActions
import fr.personal.mesbons.ui.detail.VoucherDetailScreen
import fr.personal.mesbons.ui.edit.VoucherEditScreen
import fr.personal.mesbons.ui.edit.VoucherEditViewModel
import fr.personal.mesbons.ui.list.VoucherListScreen
import fr.personal.mesbons.ui.receipts.AddReceiptActions
import fr.personal.mesbons.ui.receipts.PhotoViewerScreen
import fr.personal.mesbons.ui.receipts.ReceiptDetailActions
import fr.personal.mesbons.ui.receipts.ReceiptDetailScreen
import fr.personal.mesbons.ui.receipts.ReceiptEditScreen
import fr.personal.mesbons.ui.receipts.ReceiptEditViewModel
import fr.personal.mesbons.ui.receipts.ReceiptListScreen
import fr.personal.mesbons.ui.receipts.shareReceipt
import fr.personal.mesbons.ui.settings.BackupScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Back-stack result key: set by the checkout screen to make the detail screen ask what was spent. */
private const val ASK_USAGE = "askUsage"

private const val TAB_VOUCHERS = 0
private const val TAB_RECEIPTS = 1

private object Routes {
    const val HOME = "home"
    const val DETAIL = "detail/{id}"
    const val EDIT = "edit/{id}"
    const val CHECKOUT = "checkout/{id}"
    const val RECEIPT = "receipt/{id}"
    const val RECEIPT_EDIT = "receiptEdit/{id}"
    const val PHOTOS = "photos/{id}/{index}"
    const val BACKUP = "backup"
    fun detail(id: Long) = "detail/$id"
    fun edit(id: Long) = "edit/$id"
    fun checkout(id: Long) = "checkout/$id"
    fun receipt(id: Long) = "receipt/$id"
    fun receiptEdit(id: Long) = "receiptEdit/$id"
    fun photos(id: Long, index: Int) = "photos/$id/$index"
}

/** What a PDF should be imported as; AUTO decides from its content (voucher code found or not). */
private enum class PdfKind { AUTO, VOUCHER, RECEIPT }

/** Holds the callback of a launcher that serves several screens (new receipt vs. pages added to one). */
private class Pending<T> {
    var callback: ((T) -> Unit)? = null
}

@Composable
fun AppNavigation(container: AppContainer, incomingIntent: MutableStateFlow<Intent?>) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = container.repository
    var tab by rememberSaveable { mutableIntStateOf(TAB_VOUCHERS) }
    var busyMessage by remember { mutableStateOf<String?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun openReceiptDraft(load: suspend () -> fr.personal.mesbons.importer.ReceiptDraft) = scope.launch {
        busyMessage = "Reading the receipt…"
        runCatching { load() }
            .onSuccess { draft ->
                container.pendingReceipt = draft
                tab = TAB_RECEIPTS
                nav.navigate(Routes.receiptEdit(0))
            }
            .onFailure { toast("Could not read this receipt: ${it.message}") }
        busyMessage = null
    }

    fun importPdf(uri: Uri, kind: PdfKind) = scope.launch {
        busyMessage = "Reading the PDF…"
        try {
            val bytes = container.importer.readBytes(uri)
            val voucher: ImportResult? = if (kind == PdfKind.RECEIPT) null else container.importer.import(bytes)
            val isVoucher = kind == PdfKind.VOUCHER ||
                (voucher != null && voucher.parsed.code.isNotBlank() && (voucher.parsed.expiryDate != null || voucher.parsed.value != null))
            if (isVoucher && voucher != null) {
                val existing = voucher.parsed.code.takeIf { it.isNotBlank() }?.let { repository.findByCode(it) }
                tab = TAB_VOUCHERS
                if (existing != null) {
                    toast("Already saved: ${existing.brand}")
                    nav.navigate(Routes.detail(existing.id))
                } else {
                    container.pendingImport = voucher
                    nav.navigate(Routes.edit(0))
                }
            } else {
                container.pendingReceipt = container.receiptImporter.fromPdf(bytes)
                tab = TAB_RECEIPTS
                nav.navigate(Routes.receiptEdit(0))
            }
        } catch (e: Exception) {
            toast("Could not read this PDF: ${e.message}")
        }
        busyMessage = null
    }

    fun scanBarcode(onResult: (DetectedBarcode) -> Unit) {
        GmsBarcodeScanning.getClient(context).startScan()
            .addOnSuccessListener { barcode ->
                val format = barcode.format.toCodeFormat()
                val value = barcode.rawValue
                if (format != null && !value.isNullOrBlank()) onResult(DetectedBarcode(format, value))
            }
            .addOnFailureListener { toast("Scan failed: ${it.message}") }
    }

    // Document scanner (pages + PDF) and photo picker, each shared by "new receipt" and "add pages".
    val scanned = remember { Pending<Pair<List<Uri>, Uri?>>() }
    val scanLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val scan = GmsDocumentScanningResult.fromActivityResultIntent(result.data)
        val pages = scan?.pages?.map { it.imageUri }.orEmpty()
        if (result.resultCode == Activity.RESULT_OK && pages.isNotEmpty()) scanned.callback?.invoke(pages to scan?.pdf?.uri)
    }
    fun startScan(onScanned: (Pair<List<Uri>, Uri?>) -> Unit) {
        val activity = context as? Activity ?: return
        scanned.callback = onScanned
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true)
            .setPageLimit(10)
            .setResultFormats(GmsDocumentScannerOptions.RESULT_FORMAT_JPEG, GmsDocumentScannerOptions.RESULT_FORMAT_PDF)
            .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
            .build()
        GmsDocumentScanning.getClient(options).getStartScanIntent(activity)
            .addOnSuccessListener { scanLauncher.launch(IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { toast("Scanner unavailable: ${it.message}") }
    }

    val picked = remember { Pending<List<Uri>>() }
    val photoLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { uris ->
        if (uris.isNotEmpty()) picked.callback?.invoke(uris)
    }
    fun pickPhotos(onPicked: (List<Uri>) -> Unit) {
        picked.callback = onPicked
        photoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    var pdfKind by remember { mutableStateOf(PdfKind.AUTO) }
    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { importPdf(it, pdfKind) }
    }

    val pending by incomingIntent.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val intent = pending ?: return@LaunchedEffect
        incomingIntent.value = null
        handleIntent(
            intent = intent,
            nav = nav,
            onPdf = { importPdf(it, PdfKind.AUTO) },
            onImages = { uris -> openReceiptDraft { container.receiptImporter.fromImages(uris) } },
        )
    }

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = Routes.HOME) {
            composable(Routes.HOME) {
                HomeScreen(tab = tab, onTabChange = { tab = it }) {
                    if (tab == TAB_VOUCHERS) {
                        val vouchers by repository.observeAll().collectAsStateWithLifecycle(emptyList())
                        VoucherListScreen(
                            vouchers = vouchers,
                            onOpen = { nav.navigate(Routes.detail(it)) },
                            onImportPdf = { pdfKind = PdfKind.VOUCHER; pickPdf.launch(arrayOf("application/pdf")) },
                            onScan = {
                                scanBarcode { barcode ->
                                    container.pendingImport = ImportResult(ParsedVoucher(), barcode, null)
                                    nav.navigate(Routes.edit(0))
                                }
                            },
                            onAddManually = { nav.navigate(Routes.edit(0)) },
                            onOpenSettings = { nav.navigate(Routes.BACKUP) },
                        )
                    } else {
                        val receipts by container.receipts.observeAll().collectAsStateWithLifecycle(emptyList())
                        ReceiptListScreen(
                            receipts = receipts,
                            onOpen = { nav.navigate(Routes.receipt(it)) },
                            onOpenSettings = { nav.navigate(Routes.BACKUP) },
                            add = AddReceiptActions(
                                onScan = {
                                    startScan { (pages, pdf) -> openReceiptDraft { container.receiptImporter.fromImages(pages, pdf) } }
                                },
                                onPickPhotos = {
                                    pickPhotos { uris -> openReceiptDraft { container.receiptImporter.fromImages(uris) } }
                                },
                                onImportPdf = { pdfKind = PdfKind.RECEIPT; pickPdf.launch(arrayOf("application/pdf")) },
                                onManual = { nav.navigate(Routes.receiptEdit(0)) },
                            ),
                        )
                    }
                }
            }
            voucherRoutes(nav, container, ::scanBarcode)
            composable(Routes.RECEIPT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments!!.getLong("id")
                val receipt by container.receipts.observe(id).collectAsStateWithLifecycle(null)
                ReceiptDetailScreen(
                    receipt = receipt,
                    actions = ReceiptDetailActions(
                        onBack = { nav.popBackStack() },
                        onEdit = { nav.navigate(Routes.receiptEdit(id)) },
                        onShare = { receipt?.let { r -> scope.launch { shareReceipt(context, r, container.receipts.files) } } },
                        onOpenPhoto = { index -> nav.navigate(Routes.photos(id, index)) },
                        onSetArchived = { archived -> scope.launch { container.receipts.setArchived(id, archived) } },
                        onDelete = {
                            val toDelete = receipt ?: return@ReceiptDetailActions
                            scope.launch { container.receipts.delete(toDelete) }
                            nav.popBackStack()
                        },
                    ),
                )
            }
            composable(Routes.RECEIPT_EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                val id = entry.arguments!!.getLong("id")
                val viewModel: ReceiptEditViewModel = viewModel(
                    factory = viewModelFactory { initializer { ReceiptEditViewModel(container, id) } },
                )
                ReceiptEditScreen(
                    viewModel = viewModel,
                    onBack = { nav.popBackStack() },
                    onSaved = { savedId ->
                        nav.popBackStack()
                        if (id == 0L) nav.navigate(Routes.receipt(savedId))
                    },
                    onScanMore = { add ->
                        startScan { (pages, _) -> scope.launch { add(container.receiptImporter.saveImages(pages)) } }
                    },
                    onPickMore = { add ->
                        pickPhotos { uris -> scope.launch { add(container.receiptImporter.saveImages(uris)) } }
                    },
                )
            }
            composable(
                Routes.PHOTOS,
                arguments = listOf(navArgument("id") { type = NavType.LongType }, navArgument("index") { type = NavType.IntType }),
            ) { entry ->
                val receipt by container.receipts.observe(entry.arguments!!.getLong("id")).collectAsStateWithLifecycle(null)
                PhotoViewerScreen(receipt, entry.arguments!!.getInt("index"), onClose = { nav.popBackStack() })
            }
            composable(Routes.BACKUP) { BackupScreen(container.backup, onBack = { nav.popBackStack() }) }
        }
        busyMessage?.let { BusyOverlay(it) }
    }
}

private fun androidx.navigation.NavGraphBuilder.voucherRoutes(
    nav: NavHostController,
    container: AppContainer,
    scanBarcode: ((DetectedBarcode) -> Unit) -> Unit,
) {
    val repository = container.repository
    composable(Routes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
        val scope = rememberCoroutineScope()
        val id = entry.arguments!!.getLong("id")
        val voucher by repository.observe(id).collectAsStateWithLifecycle(null)
        val usages by repository.observeUsages(id).collectAsStateWithLifecycle(emptyList())
        val askUsage by entry.savedStateHandle.getStateFlow(ASK_USAGE, false).collectAsStateWithLifecycle()
        VoucherDetailScreen(
            askUsage = askUsage,
            onAskUsageHandled = { entry.savedStateHandle[ASK_USAGE] = false },
            voucher = voucher,
            usages = usages,
            pdfFile = voucher?.let(repository::pdfFile),
            renderPdf = { container.importer.renderFirstPage(it, 1400) },
            actions = DetailActions(
                onBack = { nav.popBackStack() },
                onCheckout = { nav.navigate(Routes.checkout(id)) },
                onEdit = { nav.navigate(Routes.edit(id)) },
                onDelete = {
                    val toDelete = voucher ?: return@DetailActions
                    // App-wide scope: the deletion must finish even though this screen is closing.
                    container.appScope.launch { repository.delete(toDelete) }
                    nav.popBackStack()
                },
                onRecordUse = { value, note -> scope.launch { repository.recordUsage(id, value, note) } },
                onCorrectBalance = { scope.launch { repository.correctBalance(id, it) } },
                onSetMarkedUsed = { scope.launch { repository.setMarkedUsed(id, it) } },
            ),
        )
    }
    composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
        val id = entry.arguments!!.getLong("id")
        val viewModel: VoucherEditViewModel = viewModel(
            factory = viewModelFactory { initializer { VoucherEditViewModel(container, id) } },
        )
        VoucherEditScreen(
            viewModel = viewModel,
            onBack = { nav.popBackStack() },
            onSaved = { savedId ->
                nav.popBackStack()
                if (id == 0L) nav.navigate(Routes.detail(savedId))
            },
            onScanBarcode = scanBarcode,
        )
    }
    composable(Routes.CHECKOUT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
        val id = entry.arguments!!.getLong("id")
        val voucher by repository.observe(id).collectAsStateWithLifecycle(null)
        CheckoutScreen(
            voucher = voucher,
            pdfFile = voucher?.let(repository::pdfFile),
            renderPdf = { container.importer.renderFirstPage(it, 1400) },
            onClose = {
                nav.previousBackStackEntry?.savedStateHandle?.set(ASK_USAGE, true)
                nav.popBackStack()
            },
        )
    }
}

@Composable
private fun HomeScreen(tab: Int, onTabChange: (Int) -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                NavigationBarItem(
                    selected = tab == TAB_VOUCHERS,
                    onClick = { onTabChange(TAB_VOUCHERS) },
                    icon = { Icon(Icons.Outlined.ConfirmationNumber, null) },
                    label = { Text("Vouchers") },
                )
                NavigationBarItem(
                    selected = tab == TAB_RECEIPTS,
                    onClick = { onTabChange(TAB_RECEIPTS) },
                    icon = { Icon(Icons.AutoMirrored.Outlined.ReceiptLong, null) },
                    label = { Text("Receipts") },
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(bottom = padding.calculateBottomPadding())) { content() }
    }
}

@Composable
private fun BusyOverlay(message: String) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.background(MaterialTheme.colorScheme.surface, RoundedCornerShape(20.dp)).padding(24.dp),
        ) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(message)
        }
    }
}

private fun handleIntent(intent: Intent, nav: NavHostController, onPdf: (Uri) -> Unit, onImages: (List<Uri>) -> Unit) {
    val voucherId = intent.getLongExtra(Notifications.EXTRA_VOUCHER_ID, 0L)
    val receiptId = intent.getLongExtra(Notifications.EXTRA_RECEIPT_ID, 0L)
    val isImage = intent.type?.startsWith("image/") == true
    when {
        voucherId != 0L -> nav.navigate(Routes.detail(voucherId))
        receiptId != 0L -> nav.navigate(Routes.receipt(receiptId))
        intent.action == Intent.ACTION_SEND_MULTIPLE ->
            IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.takeIf { it.isNotEmpty() }?.let(onImages)
        intent.action == Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let {
            if (isImage) onImages(listOf(it)) else onPdf(it)
        }
        intent.action == Intent.ACTION_VIEW -> intent.data?.let { if (isImage) onImages(listOf(it)) else onPdf(it) }
    }
}
