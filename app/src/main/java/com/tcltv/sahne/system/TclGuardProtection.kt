package com.tcltv.sahne.system

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Keeps music apps and SE TV out of TCL Guard's "Memory Shrinker". On TCL TVs that cleaner kills Spotify a couple of
 * seconds after the user returns to the launcher, so playback stops and the Now Playing controls disappear.
 *
 * TCL Guard 1.x keeps a live kill whitelist in its legacy memory-manager service and loads it at startup from the
 * ConfigProvider `TGuardMemoryManager` row (created here when the firmware shipped without one). Newer firmware keeps
 * a `BackgroundProcess` row instead, which is updated when present. All commands need the grant Automatic ADB gives.
 */
class TclGuardProtection(context: Context) {

    private val appContext = context.applicationContext
    private val adb = LocalAdb(appContext)
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Adds one package (for example the app currently publishing a media session) and remembers it for later runs. */
    fun protect(packageName: String): Boolean = protect(listOf(packageName))

    fun protect(packages: Collection<String>): Boolean = synchronized(lock) {
        val wanted = packages.filter(TclGuardProtocol::isValidPackageName).toSet()
        if (wanted.isEmpty()) return false
        remember(wanted)
        ensure(wanted)
    }

    /** Protects SE TV, Spotify when installed, and every media app seen playing so far. Blocking; call off the main thread. */
    fun ensureAll(): Boolean = synchronized(lock) {
        val wanted = buildSet {
            add(appContext.packageName)
            if (isInstalled(SPOTIFY_PACKAGE)) add(SPOTIFY_PACKAGE)
            addAll(remembered())
        }.filter(TclGuardProtocol::isValidPackageName).toSet()
        ensure(wanted)
    }

    private fun ensure(packages: Set<String>): Boolean {
        val before = adb.output(TclGuardProtocol.dumpCommand()) ?: return false
        val liveOk = if (before.contains(TclGuardProtocol.TGUARD_KEY + ":")) ensureLive(before, packages) else true
        val configOk = ensureLegacyRow(packages) && ensureBackgroundRow(packages)
        if (!liveOk || !configOk) {
            Log.w(TAG, "TCL Guard protection incomplete (live=$liveOk, config=$configOk)")
        }
        return liveOk && configOk
    }

    private fun ensureLive(dump: String, packages: Set<String>): Boolean {
        val current = TclGuardProtocol.parseKillWhitelist(dump)
        val missing = packages - current
        if (missing.isEmpty()) return true

        // TGuard 1.x on Android 11 adds with --ma; older builds replace the whole list.
        adb.runQuietly(TclGuardProtocol.addCommand(missing))
        val afterAdd = adb.output(TclGuardProtocol.dumpCommand())?.let(TclGuardProtocol::parseKillWhitelist)
        if (afterAdd?.containsAll(packages) == true) return true
        val merged = (afterAdd?.takeIf { it.isNotEmpty() } ?: current) + packages
        adb.runQuietly(TclGuardProtocol.replaceCommand(merged))
        val afterReplace = adb.output(TclGuardProtocol.dumpCommand())?.let(TclGuardProtocol::parseKillWhitelist)
        return afterReplace?.containsAll(packages) == true
    }

    private fun ensureLegacyRow(packages: Set<String>): Boolean {
        var firstReachable: String? = null
        var foundRow = false
        for (authority in TclGuardProtocol.AUTHORITIES) {
            val output = adb.output(TclGuardProtocol.queryCommand(authority, TclGuardProtocol.TGUARD_MODULE)) ?: continue
            if (!TclGuardProtocol.isReachable(output)) continue
            if (firstReachable == null) firstReachable = authority
            if (!TclGuardProtocol.hasRow(output)) continue
            foundRow = true
            if (syncRow(authority, TclGuardProtocol.TGUARD_MODULE, TclGuardProtocol.TGUARD_KEY, packages, output, requireEntry = false)) {
                return true
            }
        }
        if (foundRow) return false
        val authority = firstReachable ?: return true
        val fresh = TclGuardProtocol.addConfigPackages(
            JSONArray(),
            TclGuardProtocol.TGUARD_KEY,
            packages,
            requireEntry = false,
        ) ?: return false
        return writeAndVerify(authority, TclGuardProtocol.TGUARD_MODULE, TclGuardProtocol.TGUARD_KEY, packages, fresh, insert = true)
    }

    private fun ensureBackgroundRow(packages: Set<String>): Boolean {
        for (authority in TclGuardProtocol.AUTHORITIES) {
            val output = adb.output(TclGuardProtocol.queryCommand(authority, TclGuardProtocol.BACKGROUND_MODULE)) ?: continue
            if (!TclGuardProtocol.hasRow(output)) continue
            if (syncRow(authority, TclGuardProtocol.BACKGROUND_MODULE, TclGuardProtocol.BACKGROUND_KEY, packages, output, requireEntry = true)) {
                return true
            }
        }
        return true
    }

    private fun syncRow(
        authority: String,
        module: String,
        key: String,
        packages: Set<String>,
        queryOutput: String,
        requireEntry: Boolean,
    ): Boolean {
        val json = TclGuardProtocol.parseConfigRow(queryOutput) ?: run {
            Log.w(TAG, "keeping unreadable $module row untouched")
            return false
        }
        val current = TclGuardProtocol.configPackages(json, key)
        if (current != null && current.containsAll(packages)) return true
        if (current == null && requireEntry) return false
        val updated = TclGuardProtocol.addConfigPackages(json, key, packages, requireEntry) ?: return false
        if (updated.toString() == json.toString()) return true
        return writeAndVerify(authority, module, key, packages, updated, insert = false)
    }

    private fun writeAndVerify(
        authority: String,
        module: String,
        key: String,
        packages: Set<String>,
        json: JSONArray,
        insert: Boolean,
    ): Boolean {
        val plain = json.toString()
        // Android 11's content tool rejects JSON colons unless they are escaped; newer builds take them as they are.
        val attempts = listOf(plain, plain.replace(":", "\\:"))
        for (content in attempts) {
            val command = if (insert) {
                TclGuardProtocol.insertCommand(authority, module, content)
            } else {
                TclGuardProtocol.updateCommand(authority, module, content)
            }
            adb.runQuietly(command)
            val after = adb.output(TclGuardProtocol.queryCommand(authority, module)) ?: return false
            val saved = TclGuardProtocol.parseConfigRow(after)?.let { TclGuardProtocol.configPackages(it, key) }
            if (saved != null && saved.containsAll(packages)) return true
        }
        Log.w(TAG, "couldn't persist $module/$key on $authority")
        return false
    }

    private fun isInstalled(packageName: String): Boolean = try {
        appContext.packageManager.getApplicationInfo(packageName, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    private fun remembered(): Set<String> = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty().toSet()

    private fun remember(packages: Set<String>) {
        val before = prefs.getStringSet(KEY_PACKAGES, emptySet()).orEmpty()
        if (before.containsAll(packages)) return
        prefs.edit().putStringSet(KEY_PACKAGES, before + packages).apply()
    }

    private companion object {
        val lock = Any()
        const val TAG = "TclGuardProtection"
        const val PREFS = "tcl_guard"
        const val KEY_PACKAGES = "protected_packages"
        const val SPOTIFY_PACKAGE = "com.spotify.tv.android"
    }
}

/** The shell protocol of TCL Guard's whitelist and ConfigProvider rows, kept pure so it can be unit tested. */
internal object TclGuardProtocol {

    const val GUARD_SERVICE = "com.tcl.guard/.memorymanager.TGuardService"
    const val LEGACY_AUTHORITY = "com.tcl.config.ConfigProvider"
    const val MODERN_AUTHORITY = "com.tcl.providers.config"
    const val TGUARD_MODULE = "TGuardMemoryManager"
    const val TGUARD_KEY = "KillWhiteList"
    const val BACKGROUND_MODULE = "BackgroundProcess"
    const val BACKGROUND_KEY = "backgroundProcessIgnoreList"
    val AUTHORITIES = listOf(LEGACY_AUTHORITY, MODERN_AUTHORITY)

    private val packagePattern = Regex("""[A-Za-z0-9_]+(?:\.[A-Za-z0-9_]+)+""")

    fun isValidPackageName(packageName: String): Boolean = packagePattern.matches(packageName)

    fun dumpCommand(): String = "dumpsys activity service $GUARD_SERVICE"

    fun addCommand(packages: Collection<String>): String =
        "${dumpCommand()} --ma mKillWhiteList ${packages.joinToString(",")}"

    fun replaceCommand(packages: Collection<String>): String =
        "${dumpCommand()} mKillWhiteList ${packages.joinToString(",")}"

    fun parseKillWhitelist(output: String): LinkedHashSet<String> {
        val packages = linkedSetOf<String>()
        for (line in output.lineSequence()) {
            val entry = line.trim()
            if (!entry.startsWith("$TGUARD_KEY:")) continue
            val packageName = entry.substringAfter(':').trim()
            if (isValidPackageName(packageName)) packages += packageName
        }
        return packages
    }

    fun queryCommand(authority: String, module: String): String =
        "content query --uri content://$authority/$module --projection project_id:config_content"

    fun updateCommand(authority: String, module: String, content: String): String =
        "content update --uri content://$authority/$module --bind config_content:s:${shellQuote(content)}"

    fun insertCommand(authority: String, module: String, content: String): String =
        "content insert --uri content://$authority/$module " +
            "--bind project_id:s:$module --bind config_content:s:${shellQuote(content)}"

    fun hasRow(output: String): Boolean = output.lineSequence().any { it.trim().startsWith("Row:") }

    fun isReachable(output: String): Boolean =
        hasRow(output) || output.contains("No result found", ignoreCase = true) || output.contains("config_content=")

    fun parseConfigRow(output: String): JSONArray? {
        val rows = output.lineSequence().map(String::trim).filter { it.startsWith("Row:") }.toList()
        val row = rows.singleOrNull() ?: return null
        val marker = "config_content="
        val start = row.indexOf(marker)
        if (start < 0) return null
        val content = row.substring(start + marker.length).trim()
        if (!content.startsWith("[") || !content.endsWith("]")) return null
        return runCatching { JSONTokener(content).nextValue() as? JSONArray }.getOrNull()
    }

    fun configPackages(json: JSONArray, key: String): Set<String>? {
        for (index in 0 until json.length()) {
            val entry = json.optJSONObject(index) ?: continue
            if (entry.optString("name") != key) continue
            val values = entry.optJSONArray("value") ?: return null
            val packages = linkedSetOf<String>()
            for (i in 0 until values.length()) {
                val packageName = values.opt(i) as? String ?: return null
                if (!isValidPackageName(packageName)) return null
                packages += packageName
            }
            return packages
        }
        return null
    }

    /** Returns a copy of [json] with [packages] added to the `name == key` list; null when the row is unusable. */
    fun addConfigPackages(
        json: JSONArray,
        key: String,
        packages: Collection<String>,
        requireEntry: Boolean,
    ): JSONArray? {
        val wanted = packages.filter(::isValidPackageName)
        val copy = JSONArray(json.toString())
        var found = false
        for (index in 0 until copy.length()) {
            val entry = copy.optJSONObject(index) ?: continue
            if (entry.optString("name") != key) continue
            found = true
            val values = entry.optJSONArray("value") ?: return null
            val existing = linkedSetOf<String>()
            for (i in 0 until values.length()) {
                val packageName = values.opt(i) as? String ?: return null
                existing += packageName
            }
            for (packageName in wanted) {
                if (packageName !in existing) values.put(packageName)
            }
            return copy
        }
        if (found) return null
        if (requireEntry) return null
        copy.put(JSONObject().put("name", key).put("value", JSONArray(wanted)))
        return copy
    }

    private fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
