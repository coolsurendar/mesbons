package fr.personal.mesbons

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import fr.personal.mesbons.backup.BackupManager
import fr.personal.mesbons.data.AppDatabase
import fr.personal.mesbons.data.PdfStore
import fr.personal.mesbons.data.ReceiptFiles
import fr.personal.mesbons.data.ReceiptRepository
import fr.personal.mesbons.data.VoucherRepository
import fr.personal.mesbons.importer.BrandLogos
import fr.personal.mesbons.importer.ImportResult
import fr.personal.mesbons.importer.PdfVoucherImporter
import fr.personal.mesbons.importer.ReceiptDraft
import fr.personal.mesbons.importer.ReceiptImporter
import fr.personal.mesbons.reminder.Notifications
import fr.personal.mesbons.reminder.ReminderScheduler
import fr.personal.mesbons.ui.receipts.Thumbnails

class MesBonsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
        container = AppContainer(this)
        Notifications.createChannel(this)
        ReminderScheduler.ensureScheduled(this)
        prefetchDocumentScanner()
        container.appScope.launch { container.receipts.deleteOrphanFiles() }
    }

    /**
     * The receipt scanner is a Google Play services module downloaded on first use; asking for it now means it's
     * ready (and works offline) the first time the user wants to scan a receipt in a shop.
     */
    private fun prefetchDocumentScanner() {
        runCatching {
            val scanner = GmsDocumentScanning.getClient(GmsDocumentScannerOptions.Builder().build())
            ModuleInstall.getClient(this).installModules(ModuleInstallRequest.newBuilder().addApi(scanner).build())
        }
    }
}

/** Hand-wired dependencies; the app is small enough not to need a DI framework. */
class AppContainer(context: Context) {
    private val database = AppDatabase.build(context)
    private val pdfStore = PdfStore(context)
    val repository = VoucherRepository(database.voucherDao(), pdfStore)
    val importer = PdfVoucherImporter(context)
    val logos = BrandLogos(pdfStore, importer)

    private val receiptFiles = ReceiptFiles(context)
    val receipts = ReceiptRepository(database.receiptDao(), receiptFiles)
    val receiptImporter = ReceiptImporter(context, receiptFiles, importer)
    val thumbnails = Thumbnails(receiptFiles)
    val backup = BackupManager(context, database)

    /** For work that must finish even if the screen that started it closes (e.g. deleting). */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** A voucher import waiting to be reviewed on the edit screen. Consumed (set back to null) by that screen. */
    var pendingImport: ImportResult? = null

    /** Same for a receipt. */
    var pendingReceipt: ReceiptDraft? = null
}
