package lb.kiral.fatura.pdf

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import androidx.core.content.FileProvider
import lb.kiral.fatura.Invoice
import lb.kiral.fatura.PaperSize
import lb.kiral.fatura.data.Settings
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfActions {

    fun write(context: Context, invoice: Invoice, settings: Settings, paper: PaperSize): File {
        val dir = File(context.filesDir, "invoices").apply { mkdirs() }
        val name = "${invoice.type.name.lowercase()}-${invoice.number.toString().padStart(4, '0')}-${paper.name.lowercase()}"
        val file = File(dir, "$name.pdf")
        InvoicePdf.write(context, invoice, settings, file, paper)
        return file
    }

    /** The name the file gets in التنزيلات. */
    fun downloadName(invoice: Invoice): String =
        invoice.type.title + " " + invoice.number.toString().padStart(4, '0') + ".pdf"

    /**
     * Puts a real copy of the PDF in the phone's Downloads folder and hands back where it landed,
     * so the screen can offer to open it. Null means the copy did not happen and the screen says so.
     */
    fun saveToDownloads(context: Context, file: File, displayName: String): Uri? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { output -> file.inputStream().use { it.copyTo(output) } }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
            uri
        } else {
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!dir.exists()) dir.mkdirs()
            val target = File(dir, displayName)
            file.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            Uri.fromFile(target)
        }
    }.getOrNull()

    /** Opens the saved copy from the confirmation bar. */
    fun open(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun share(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الفاتورة"))
    }

    fun print(context: Context, file: File, jobName: String, paper: PaperSize = PaperSize.A4) {
        val manager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        val media = if (paper == PaperSize.RECEIPT_80) {
            // 80mm roll, as mils: the width is what matters for the receipt layout.
            PrintAttributes.MediaSize("receipt80", "80mm receipt", 3150, 11000)
        } else {
            PrintAttributes.MediaSize.ISO_A4
        }
        val attributes = PrintAttributes.Builder()
            .setMediaSize(media)
            .build()
        manager.print(jobName, PdfFileAdapter(file), attributes)
    }

    private class PdfFileAdapter(private val file: File) : PrintDocumentAdapter() {
        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes?,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            val info = PrintDocumentInfo.Builder(file.name)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>?,
            destination: ParcelFileDescriptor?,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            try {
                if (destination == null) {
                    callback.onWriteFailed("no destination")
                    return
                }
                FileInputStream(file).use { input ->
                    FileOutputStream(destination.fileDescriptor).use { output ->
                        input.copyTo(output)
                    }
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (error: Exception) {
                callback.onWriteFailed(error.message)
            }
        }
    }
}
