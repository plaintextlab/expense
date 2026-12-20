package app.simpleexpense.backup

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.simpleexpense.ExpenseApp
import app.simpleexpense.domain.BackupFiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Daily auto-backup into a folder the user picks (Storage Access Framework), so the files live
 * outside the app: they survive uninstalling it, and nothing leaves the phone. Each run writes
 * today's expenses, categories, cards and income CSVs (overwriting today's if they exist) and keeps the newest
 * [BackupFiles.KEEP_DAYS] days. Restoring is Settings › Backup & data › Import CSV.
 */
object Backup {
    private const val PREFS = "backup"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_FOLDER = "folder"
    private const val KEY_LAST = "last_backup_millis"
    private const val KEY_ERROR = "last_error"
    private const val DAILY = "daily-backup"
    private const val NOW = "backup-now"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    data class Status(val enabled: Boolean, val folder: Uri?, val lastBackupMillis: Long?, val lastError: String?)

    fun status(context: Context): Status {
        val p = prefs(context)
        return Status(
            enabled = p.getBoolean(KEY_ENABLED, false),
            folder = p.getString(KEY_FOLDER, null)?.let(Uri::parse),
            lastBackupMillis = p.getLong(KEY_LAST, 0L).takeIf { it > 0 },
            lastError = p.getString(KEY_ERROR, null),
        )
    }

    /** Remembers the folder and keeps permission to write there across reboots. */
    fun setFolder(context: Context, folder: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(folder, flags)
        val old = prefs(context).getString(KEY_FOLDER, null)?.let(Uri::parse)
        if (old != null && old != folder) runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        prefs(context).edit().putString(KEY_FOLDER, folder.toString()).remove(KEY_ERROR).apply()
    }

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        val wm = WorkManager.getInstance(context)
        if (enabled) {
            schedule(context)
            runNow(context)
        } else {
            wm.cancelUniqueWork(DAILY)
        }
    }

    /** Once a day, whenever the system finds a good moment; no network is involved. */
    private fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(DAILY, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun runNow(context: Context) {
        WorkManager.getInstance(context)
            .enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<BackupWorker>().build())
    }

    /**
     * Called at app start: re-arms the daily job and catches up if the last backup is over a day
     * old (e.g. the phone was off), so a day is rarely missed.
     */
    fun onAppStart(context: Context) {
        val s = status(context)
        if (!s.enabled || s.folder == null) return
        schedule(context)
        val last = s.lastBackupMillis ?: 0L
        if (System.currentTimeMillis() - last > TimeUnit.HOURS.toMillis(24)) runNow(context)
    }

    /** Writes today's two files and prunes old ones. Throws with a readable message on failure. */
    suspend fun write(context: Context) {
        val folderUri = status(context).folder ?: error("No backup folder chosen")
        val folder = DocumentFile.fromTreeUri(context, folderUri)
        if (folder == null || !folder.canWrite()) error("Can't write to the backup folder. Choose it again.")

        val today = LocalDate.now()
        writeAll(context, folder, today)

        // Prune only files this app names; anything else in the folder is left alone.
        val names = folder.listFiles().mapNotNull { it.name }
        val stale = BackupFiles.toDelete(names, today).toSet()
        folder.listFiles().filter { it.name in stale }.forEach { it.delete() }

        prefs(context).edit().putLong(KEY_LAST, System.currentTimeMillis()).remove(KEY_ERROR).apply()
    }

    /**
     * Writes the four files (expenses, categories, cards, income) for [day] into [folder], replacing
     * that day's files if they exist. Shared by the daily backup and Export all.
     * @return the number of expenses written.
     */
    suspend fun writeAll(context: Context, folder: DocumentFile, day: LocalDate): Int {
        val repository = (context.applicationContext as ExpenseApp).repository
        val (expensesCsv, count) = repository.exportCsv()
        val categoriesCsv = repository.exportCategoriesCsv()
        val cardsCsv = repository.exportCardsCsv()
        val incomeCsv = repository.exportIncomeCsv()
        withContext(Dispatchers.IO) {
            writeFile(context, folder, BackupFiles.expensesName(day), expensesCsv)
            writeFile(context, folder, BackupFiles.categoriesName(day), categoriesCsv)
            writeFile(context, folder, BackupFiles.cardsName(day), cardsCsv)
            writeFile(context, folder, BackupFiles.incomeName(day), incomeCsv)
        }
        return count
    }

    private fun writeFile(context: Context, folder: DocumentFile, name: String, text: String) {
        val file = folder.findFile(name) ?: folder.createFile("text/csv", name) ?: error("Couldn't create $name")
        val out = context.contentResolver.openOutputStream(file.uri, "wt") ?: error("Couldn't open $name")
        out.use { it.write(text.toByteArray(Charsets.UTF_8)) }
    }

    internal fun recordError(context: Context, message: String) {
        prefs(context).edit().putString(KEY_ERROR, message).apply()
    }
}

class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val s = Backup.status(applicationContext)
        if (!s.enabled || s.folder == null) return Result.success()
        return try {
            Backup.write(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Backup.recordError(applicationContext, e.message ?: e.javaClass.simpleName)
            // Tomorrow's run (or the next app start) tries again; no tight retry loop.
            Result.success()
        }
    }
}
