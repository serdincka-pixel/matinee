package com.tcltv.sahne.data

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** One backup file in the backups folder: its name and when it was made. */
data class BackupInfo(val file: File, val savedAt: Long, val sizeBytes: Long) {
    val name: String get() = file.name

    /** Automatic backups carry a prefix so they can be rotated and told apart from ones the user made. */
    val automatic: Boolean get() = file.name.startsWith(AUTO_PREFIX)

    private companion object {
        const val AUTO_PREFIX = "auto-"
    }
}

/**
 * Complete backups of the user's setup in one zip file: the settings, the pictures chosen for apps and wallpapers,
 * and the profile photo. They live in Matinee's own external files folder, so a file manager, a computer over adb or
 * the TV's own file picker can copy them to another TV without any storage permission.
 */
class BackupStore(context: Context, private val settingsStore: SettingsStore) {

    private val appContext = context.applicationContext
    private val images = UserImages(appContext)
    private val createLock = Mutex()

    /** Null when external storage isn't mounted; backups then stay in the app's private folder. */
    val folder: File by lazy {
        File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, FOLDER)
    }

    fun list(): List<BackupInfo> = folder.listFiles()
        ?.filter { it.isFile && it.name.endsWith(EXTENSION) }
        ?.sortedByDescending { it.lastModified() }
        ?.map { BackupInfo(it, it.lastModified(), it.length()) }
        .orEmpty()

    /** Writes the current setup into a new backup file; null when it couldn't be written. */
    suspend fun create(versionName: String, automatic: Boolean = false): BackupInfo? = createLock.withLock {
        withContext(Dispatchers.IO) { writeBackup(versionName, automatic) }
    }

    /**
     * Makes an automatic backup when the newest one is a day old (or there is none). Runs from the home screen, so a
     * TV that is switched on now and then still gets a fresh copy without anyone remembering to press anything.
     */
    suspend fun autoBackupIfDue(versionName: String): BackupInfo? {
        if (!isAutoDue()) return null
        return create(versionName, automatic = true)
    }

    fun isAutoDue(now: Long = System.currentTimeMillis()): Boolean {
        val newest = list().firstOrNull { it.automatic } ?: return true
        return now - newest.savedAt >= AUTO_INTERVAL_MS
    }

    private suspend fun writeBackup(versionName: String, automatic: Boolean): BackupInfo? {
        try {
            folder.mkdirs()
            val now = System.currentTimeMillis()
            val stamp = FILE_TIME.format(Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()))
            val base = (if (automatic) AUTO_PREFIX else "") + "sertv-$stamp"
            var target = File(folder, "$base$EXTENSION")
            var suffix = 2
            while (target.exists()) target = File(folder, "$base-${suffix++}$EXTENSION")
            val temp = File(folder, "${target.name}.tmp")
            ZipOutputStream(temp.outputStream().buffered()).use { zip ->
                zip.putNextEntry(ZipEntry(SETTINGS_ENTRY))
                val json = BackupFormat.encode(
                    packageName = appContext.packageName,
                    versionName = versionName,
                    language = AppLanguage.current(appContext).name,
                    createdAt = now,
                    entries = settingsStore.backupEntries(),
                )
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                images.files().forEach { file ->
                    zip.putNextEntry(ZipEntry("$IMAGES_PREFIX${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
                profilePhotoFile()?.let { file ->
                    zip.putNextEntry(ZipEntry("$PROFILE_PREFIX${file.name}"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            if (automatic) pruneAutomatic()
            return BackupInfo(target, now, target.length())
        } catch (e: IOException) {
            Log.w(TAG, "couldn't create backup: ${e.message}")
            return null
        } catch (e: SecurityException) {
            Log.w(TAG, "couldn't create backup: ${e.message}")
            return null
        }
    }

    /** Keeps the newest few automatic backups; ones the user made by hand are never touched. */
    private fun pruneAutomatic() {
        list().filter { it.automatic }.drop(MAX_AUTO_BACKUPS).forEach { it.file.delete() }
    }

    fun canExportToDownloads(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    /** Copies a backup into the public Downloads/SerTV folder, where a file manager, USB stick or PC can reach it. */
    suspend fun exportToDownloads(info: BackupInfo): Boolean = withContext(Dispatchers.IO) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@withContext false
        try {
            copyToDownloads(info)
        } catch (e: IOException) {
            Log.w(TAG, "couldn't copy backup to Downloads: ${e.message}")
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "couldn't copy backup to Downloads: ${e.message}")
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun copyToDownloads(info: BackupInfo): Boolean {
        val resolver = appContext.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, info.name)
            put(MediaStore.Downloads.MIME_TYPE, "application/zip")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$DOWNLOADS_FOLDER")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
        return try {
            val stream = resolver.openOutputStream(uri) ?: throw IOException("no output stream")
            stream.use { out -> info.file.inputStream().use { it.copyTo(out) } }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            true
        } catch (e: IOException) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    /**
     * Replaces the settings and the user's pictures with the backup's. The whole file is checked before anything is
     * changed, so a broken or unrelated zip leaves the current setup alone.
     */
    suspend fun restore(info: BackupInfo): Boolean = createLock.withLock {
        withContext(Dispatchers.IO) { restoreLocked(info) }
    }

    private suspend fun restoreLocked(info: BackupInfo): Boolean {
        return try {
            ZipFile(info.file).use { zip ->
                val settingsEntry = zip.getEntry(SETTINGS_ENTRY) ?: return@use false
                val text = runCatching { zip.getInputStream(settingsEntry).bufferedReader().use { it.readText() } }.getOrNull()
                    ?: return@use false
                val backup = BackupFormat.decode(text, appContext.packageName) ?: return@use false

                // Settings first, then the pictures they refer to; an unknown picture type is simply skipped.
                settingsStore.restoreEntries(backup.entries)
                backup.language?.let { language ->
                    AppLanguage.entries.firstOrNull { it.name == language }?.let { AppLanguage.save(appContext, it) }
                }
                images.clear()
                val entriesList = zip.entries()
                while (entriesList.hasMoreElements()) {
                    val entry = entriesList.nextElement()
                    if (entry.isDirectory) continue
                    when {
                        entry.name.startsWith(IMAGES_PREFIX) -> {
                            val name = safeName(entry.name.removePrefix(IMAGES_PREFIX)) ?: continue
                            zip.getInputStream(entry).use { input -> images.file(name).outputStream().use { input.copyTo(it) } }
                        }
                        entry.name.startsWith(PROFILE_PREFIX) -> {
                            val name = safeName(entry.name.removePrefix(PROFILE_PREFIX)) ?: continue
                            val dir = appContext.getExternalFilesDir(null) ?: continue
                            dir.mkdirs()
                            zip.getInputStream(entry).use { input -> File(dir, name).outputStream().use { input.copyTo(it) } }
                        }
                    }
                }
                true
            }
        } catch (e: IOException) {
            Log.w(TAG, "couldn't restore backup: ${e.message}")
            false
        } catch (e: SecurityException) {
            Log.w(TAG, "couldn't restore backup: ${e.message}")
            false
        }
    }

    /** Deletes one backup file; false when it couldn't be removed. */
    fun delete(info: BackupInfo): Boolean = info.file.delete()

    private fun profilePhotoFile(): File? {
        val dir = appContext.getExternalFilesDir(null) ?: return null
        return PROFILE_NAMES.map { File(dir, it) }.firstOrNull { it.isFile }
    }

    private fun safeName(name: String): String? =
        name.takeIf { it.isNotBlank() && '/' !in it && '\\' !in it && it != "." && it != ".." }

    private companion object {
        const val TAG = "BackupStore"
        const val FOLDER = "backups"
        const val DOWNLOADS_FOLDER = "SerTV"
        const val EXTENSION = ".zip"
        const val AUTO_PREFIX = "auto-"
        const val MAX_AUTO_BACKUPS = 3
        const val AUTO_INTERVAL_MS = 24 * 60 * 60_000L
        const val SETTINGS_ENTRY = "backup.json"
        const val IMAGES_PREFIX = "images/"
        const val PROFILE_PREFIX = "profile/"
        val PROFILE_NAMES = listOf("avatar.jpg", "avatar.jpeg", "avatar.png", "avatar.webp")
        val FILE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
    }
}

/** What a backup's `backup.json` holds: the language and the settings, as plain values. */
internal data class BackupContents(val language: String?, val entries: Map<String, Any>)

/** Reads and writes the JSON part of a backup; kept apart from file I/O so it can be tested on the JVM. */
internal object BackupFormat {
    private const val FORMAT = 1

    fun encode(packageName: String, versionName: String, language: String, createdAt: Long, entries: Map<String, Any>): String {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("app", packageName)
            .put("version", versionName)
            .put("createdAt", createdAt)
            .put("language", language)
        val prefs = JSONObject()
        entries.forEach { (key, value) ->
            prefs.put(key, if (value is Set<*>) JSONArray(value.filterIsInstance<String>().sorted()) else value)
        }
        root.put("prefs", prefs)
        return root.toString()
    }

    /** Null when the text isn't a backup this version can read, or belongs to another app. */
    fun decode(text: String, expectedPackage: String): BackupContents? {
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        if (root.optInt("format", 0) != FORMAT) return null
        if (root.optString("app") != expectedPackage) return null
        val prefs = root.optJSONObject("prefs") ?: return null
        return BackupContents(
            language = root.optString("language").takeIf { it.isNotBlank() },
            entries = decodeEntries(prefs),
        )
    }

    private fun decodeEntries(prefs: JSONObject): Map<String, Any> {
        val entries = mutableMapOf<String, Any>()
        prefs.keys().forEach { key ->
            when (val value = prefs.opt(key)) {
                null, JSONObject.NULL -> Unit
                is Boolean -> entries[key] = value
                is Int -> entries[key] = value
                is Long -> entries[key] = value
                is Double -> entries[key] = value
                // Some JSON parsers hand decimals back as BigDecimal; the settings store wants a Double.
                is java.math.BigDecimal -> entries[key] = value.toDouble()
                is java.math.BigInteger -> entries[key] = value.toLong()
                is String -> entries[key] = value
                is JSONArray -> entries[key] = (0 until value.length()).mapNotNull { i ->
                    value.optString(i).takeIf { it.isNotBlank() }
                }.toSet()
            }
        }
        return entries
    }
}
