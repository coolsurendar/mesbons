package fr.personal.mesbons

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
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
import fr.personal.mesbons.ui.theme.MesBonsTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val container by lazy { (application as MesBonsApp).container }

    /** Latest intent that may carry a shared PDF or a voucher id from a notification. */
    private val incomingIntent = MutableStateFlow<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) incomingIntent.value = intent
        setContent {
            MesBonsTheme {
                AskNotificationPermission()
                AppNavigation(container, incomingIntent)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        incomingIntent.value = intent
    }
}

@Composable
private fun AskNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) { launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }
}

/** Back-stack result key: set by the checkout screen to make the detail screen ask what was spent. */
private const val ASK_USAGE = "askUsage"

private object Routes {
    const val LIST = "list"
    const val DETAIL = "detail/{id}"
    const val EDIT = "edit/{id}"
    const val CHECKOUT = "checkout/{id}"
    fun detail(id: Long) = "detail/$id"
    fun edit(id: Long) = "edit/$id"
    fun checkout(id: Long) = "checkout/$id"
}

@Composable
private fun AppNavigation(container: AppContainer, incomingIntent: MutableStateFlow<Intent?>) {
    val nav = rememberNavController()
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = container.repository

    fun importPdf(uri: Uri) = scope.launch {
        try {
            val result = container.importer.import(uri)
            val existing = result.parsed.code.takeIf { it.isNotBlank() }?.let { repository.findByCode(it) }
            if (existing != null) {
                Toast.makeText(context, "Already saved: ${existing.brand}", Toast.LENGTH_LONG).show()
                nav.navigate(Routes.detail(existing.id))
            } else {
                container.pendingImport = result
                nav.navigate(Routes.edit(0))
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Could not read this PDF: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    fun scanBarcode(onResult: (DetectedBarcode) -> Unit) {
        GmsBarcodeScanning.getClient(context).startScan()
            .addOnSuccessListener { barcode ->
                val format = barcode.format.toCodeFormat()
                val value = barcode.rawValue
                if (format != null && !value.isNullOrBlank()) onResult(DetectedBarcode(format, value))
            }
            .addOnFailureListener { Toast.makeText(context, "Scan failed: ${it.message}", Toast.LENGTH_LONG).show() }
    }

    val pickPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { importPdf(it) }
    }

    val pending by incomingIntent.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        val intent = pending ?: return@LaunchedEffect
        incomingIntent.value = null
        handleIntent(intent, nav, ::importPdf)
    }

    NavHost(nav, startDestination = Routes.LIST) {
        composable(Routes.LIST) {
            val vouchers by repository.observeAll().collectAsStateWithLifecycle(emptyList())
            VoucherListScreen(
                vouchers = vouchers,
                onOpen = { nav.navigate(Routes.detail(it)) },
                onImportPdf = { pickPdf.launch(arrayOf("application/pdf")) },
                onScan = {
                    scanBarcode { barcode ->
                        container.pendingImport = ImportResult(ParsedVoucher(), barcode, null)
                        nav.navigate(Routes.edit(0))
                    }
                },
                onAddManually = { nav.navigate(Routes.edit(0)) },
            )
        }
        composable(Routes.DETAIL, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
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
                        scope.launch { repository.delete(toDelete) }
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
                onScanBarcode = ::scanBarcode,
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
                    // Ask on the detail screen what was spent, while the purchase is fresh in mind.
                    nav.previousBackStackEntry?.savedStateHandle?.set(ASK_USAGE, true)
                    nav.popBackStack()
                },
            )
        }
    }
}

private fun handleIntent(intent: Intent, nav: NavHostController, importPdf: (Uri) -> Unit) {
    val voucherId = intent.getLongExtra(Notifications.EXTRA_VOUCHER_ID, 0L)
    when {
        voucherId != 0L -> nav.navigate(Routes.detail(voucherId))
        intent.action == Intent.ACTION_SEND ->
            IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)?.let(importPdf)
        intent.action == Intent.ACTION_VIEW -> intent.data?.let(importPdf)
    }
}
