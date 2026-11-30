package fr.personal.mesbons

import android.app.Application
import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import fr.personal.mesbons.data.AppDatabase
import fr.personal.mesbons.data.PdfStore
import fr.personal.mesbons.data.VoucherRepository
import fr.personal.mesbons.importer.BrandLogos
import fr.personal.mesbons.importer.ImportResult
import fr.personal.mesbons.importer.PdfVoucherImporter
import fr.personal.mesbons.reminder.Notifications
import fr.personal.mesbons.reminder.ReminderScheduler

class MesBonsApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(this)
        container = AppContainer(this)
        Notifications.createChannel(this)
        ReminderScheduler.ensureScheduled(this)
    }
}

/** Hand-wired dependencies; the app is small enough not to need a DI framework. */
class AppContainer(context: Context) {
    private val database = AppDatabase.build(context)
    private val pdfStore = PdfStore(context)
    val repository = VoucherRepository(database.voucherDao(), pdfStore)
    val importer = PdfVoucherImporter(context)
    val logos = BrandLogos(pdfStore, importer)

    /** An import waiting to be reviewed on the edit screen. Consumed (set back to null) by that screen. */
    var pendingImport: ImportResult? = null
}
