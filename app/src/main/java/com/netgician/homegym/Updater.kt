package com.netgician.homegym

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/*
 * Updates come from this repo's GitHub Releases: tag vX.Y.Z with a home-gym.apk file.
 * This is the only time the app goes online. Offline, checks just fail quietly.
 */
object Updater {
    const val REPO = "netgician/home-gym"
    const val ASSET = "home-gym.apk"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"
    private const val AGENT = "HomeGym-Android"

    fun parseLatest(json: String): UpdateInfo? {
        val o = JSONObject(json)
        val tag = o.optString("tag_name").takeIf { it.isNotEmpty() } ?: return null
        val code = UpdateRules.versionCode(tag) ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.optString("name") == ASSET) {
                val url = a.optString("browser_download_url").takeIf { it.isNotEmpty() } ?: return null
                return UpdateInfo(tag, code, url)
            }
        }
        return null
    }

    /** The newest release, or null when there is none yet. Throws when GitHub can't be reached. */
    suspend fun latest(): UpdateInfo? = withContext(Dispatchers.IO) {
        val conn = (URL(LATEST).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", AGENT)
        }
        try {
            when (conn.responseCode) {
                200 -> parseLatest(conn.inputStream.bufferedReader().use { it.readText() })
                404 -> throw IOException("No releases found. The home-gym repo has to be public for the app to see them.")
                else -> throw IOException("GitHub answered ${conn.responseCode}. Try again later.")
            }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun download(context: Context, url: String, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val out = apkFile(context)
        var conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", AGENT)
        // GitHub sends release downloads through a redirect to another host.
        var hops = 0
        while (conn.responseCode in 301..308 && hops < 5) {
            val next = conn.getHeaderField("Location")
            conn.disconnect()
            conn = URL(next).openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", AGENT)
            hops++
        }
        try {
            if (conn.responseCode != 200) throw IOException("Download failed (${conn.responseCode}).")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            conn.disconnect()
        }
        out
    }

    fun apkFile(context: Context) = File(context.cacheDir, ASSET)

    fun canInstall(context: Context): Boolean = context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("base.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pi = PendingIntent.getBroadcast(context, 3, Intent(context, InstallReceiver::class.java), flags)
            session.commit(pi.intentSender)
        }
    }
}

class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "The update didn't install."
                Updates.failed(msg)
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** What the update parts of the screens show while checking or downloading. */
data class UpdateUi(val busy: Boolean = false, val status: String? = null, val progress: Float? = null)

object Updates {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _ui = MutableStateFlow(UpdateUi())
    val ui: StateFlow<UpdateUi> = _ui

    /** The update to offer right now, judged against the installed version. */
    fun available(s: GymState): UpdateInfo? = UpdateRules.newer(s.latestRelease, BuildConfig.VERSION_CODE)

    /** On app start: forget a release that's already installed, then check once a day. */
    fun onLaunch() {
        val s = Store.state.value
        if (s.latestRelease != null && available(s) == null) {
            Store.update { it.copy(latestRelease = null) }
        }
        if (UpdateRules.checkDue(s.lastUpdateCheck, System.currentTimeMillis())) check(quiet = true)
    }

    fun check(quiet: Boolean = false) {
        if (_ui.value.busy) return
        if (!quiet) _ui.value = UpdateUi(busy = true, status = "Checking…")
        scope.launch {
            runCatching { Updater.latest() }
                .onSuccess { latest ->
                    Store.update { it.copy(latestRelease = latest, lastUpdateCheck = System.currentTimeMillis()) }
                    val offer = UpdateRules.newer(latest, BuildConfig.VERSION_CODE)
                    _ui.value = if (quiet) {
                        UpdateUi()
                    } else {
                        UpdateUi(
                            status = if (offer != null) "Version ${offer.name} is ready." else "You have the newest version.",
                        )
                    }
                }
                .onFailure { e ->
                    _ui.value = if (quiet) UpdateUi() else UpdateUi(status = e.message ?: "Couldn't check. Are you online?")
                }
        }
    }

    fun install(context: Context, info: UpdateInfo) {
        if (_ui.value.busy) return
        if (!Updater.canInstall(context)) {
            _ui.value = UpdateUi(status = "Allow Home Gym to install updates, then tap Install again.")
            Updater.openInstallPermission(context)
            return
        }
        _ui.value = UpdateUi(busy = true, status = "Downloading version ${info.name}…", progress = 0f)
        val app = context.applicationContext
        scope.launch {
            runCatching {
                val apk = Updater.download(app, info.url) { p -> _ui.value = _ui.value.copy(progress = p) }
                Updater.install(app, apk)
            }
                .onSuccess { _ui.value = UpdateUi(status = "Installing… The app restarts when it's done.") }
                .onFailure { e -> _ui.value = UpdateUi(status = e.message ?: "The download didn't finish. Try again.") }
        }
    }

    fun failed(message: String) {
        _ui.value = UpdateUi(status = message)
    }
}
