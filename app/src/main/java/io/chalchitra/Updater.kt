package io.chalchitra

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONObject
import rikka.shizuku.Shizuku
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** What GitHub says the newest release is. */
data class Release(val version: String, val notes: String, val url: String, val size: Long, val sha256: String?)

object Upd {
    private const val REPO = "stonecaper1-lab/chalchitra"
    private const val CHANNEL = "upd"
    const val JOB_ID = 2
    private const val ACTION = "io.chalchitra.INSTALL_RESULT"

    fun installed(ctx: Context): String =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"

    /** "v1.2.3" -> [1,2,3]; anything unparsable counts as zero. */
    private fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 }

    fun newer(latest: String, current: String): Boolean {
        val a = parts(latest)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Returns the newest release only if it is newer than what is installed. */
    fun check(ctx: Context): Release? {
        val j = JSONObject(Net.text("https://api.github.com/repos/$REPO/releases/latest"))
        val tag = j.getString("tag_name")
        if (!newer(tag, installed(ctx))) return null
        val assets = j.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name") == "chalchitra.apk") {
                val d = a.optString("digest", "")
                return Release(
                    tag.removePrefix("v"),
                    j.optString("body", "").take(1200),
                    a.getString("browser_download_url"),
                    a.optLong("size", -1),
                    if (d.startsWith("sha256:")) d.substring(7) else null,
                )
            }
        }
        throw IOException("Release $tag has no chalchitra.apk. Someone forgot the main character.")
    }

    private fun file(ctx: Context) = File(ctx.cacheDir, "update").apply { mkdirs() }.let { File(it, "chalchitra.apk") }

    /** Downloads and verifies size, digest and signing certificate. Throws on any mismatch. */
    fun download(ctx: Context, r: Release): File {
        val f = file(ctx)
        f.delete()
        Net.download(r.url, f)
        if (r.size > 0 && f.length() != r.size) {
            f.delete()
            throw IOException("Download is the wrong size. Try again later.")
        }
        r.sha256?.let {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().use { s ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = s.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            val hex = md.digest().joinToString("") { b -> "%02x".format(b) }
            if (!hex.equals(it, true)) {
                f.delete()
                throw IOException("Checksum mismatch. Refusing to install a stranger.")
            }
        }
        if (!sameSigner(ctx, f)) {
            f.delete()
            throw IOException("Update is signed by someone else. Not installing it.")
        }
        return f
    }

    @Suppress("DEPRECATION")
    private fun sameSigner(ctx: Context, apk: File): Boolean {
        val pm = ctx.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val mine = pm.getPackageInfo(ctx.packageName, flags).signingInfo ?: return false
        val theirs = pm.getPackageArchiveInfo(apk.path, flags)?.signingInfo ?: return false
        if (theirs.hasMultipleSigners() || mine.hasMultipleSigners()) {
            return mine.apkContentsSigners.toSet() == theirs.apkContentsSigners.toSet()
        }
        return mine.signingCertificateHistory.any { m -> theirs.signingCertificateHistory.any { it == m } }
    }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun openInstallSettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    // ---- Shizuku ----

    fun shizukuRunning(): Boolean = try { Shizuku.pingBinder() } catch (_: Throwable) { false }

    fun shizukuGranted(): Boolean = try {
        shizukuRunning() && !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    } catch (_: Throwable) { false }

    fun shizukuAsk() {
        try { if (shizukuRunning()) Shizuku.requestPermission(7) } catch (_: Throwable) {}
    }

    /** Streams the APK into `pm install` running as shell. Fully silent. */
    private fun shizukuInstall(f: File): Boolean = try {
        val m = Shizuku::class.java.getDeclaredMethod(
            "newProcess", Array<String>::class.java, Array<String>::class.java, String::class.java,
        )
        m.isAccessible = true
        val p = m.invoke(null, arrayOf("pm", "install", "-r", "-S", f.length().toString()), null, null) as Process
        p.outputStream.use { o -> f.inputStream().use { it.copyTo(o) } }
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor() == 0 && out.contains("Success")
    } catch (_: Throwable) {
        false
    }

    // ---- Install ----

    /** Installs [f]. Silent via Shizuku if enabled, otherwise PackageInstaller (system confirms if it must). */
    fun install(ctx: Context, f: File) {
        if (Prefs(ctx).useShizuku && shizukuGranted() && shizukuInstall(f)) return
        val pi = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(ctx.packageName)
        params.setSize(f.length())
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            f.inputStream().use { i -> s.openWrite("chalchitra", 0, f.length()).use { o -> i.copyTo(o); s.fsync(o) } }
            val cb = PendingIntent.getBroadcast(
                ctx, id,
                Intent(ACTION).setPackage(ctx.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            s.commit(cb.intentSender)
        }
    }

    /** Check, download, install. Returns a short status line for the UI. */
    fun run(ctx: Context, install: Boolean = true): String {
        Prefs(ctx).lastUpdateCheck = System.currentTimeMillis()
        val r = check(ctx) ?: return "You're on the latest version. Smug, aren't you."
        if (!canInstall(ctx)) {
            notify(ctx, "Chalchitra ${r.version} is out", "Allow installs from this app and it will update itself.", settingsIntent(ctx))
            return "Update ${r.version} found, but Android won't let me install it yet."
        }
        val f = download(ctx, r)
        if (install) install(ctx, f)
        return "Installing ${r.version}."
    }

    private fun settingsIntent(ctx: Context) = PendingIntent.getActivity(
        ctx, 0,
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")),
        PendingIntent.FLAG_IMMUTABLE,
    )

    fun notify(ctx: Context, title: String, text: String, tap: PendingIntent?) {
        try {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_DEFAULT))
            val n = Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_mono)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(tap)
                .build()
            nm.notify(2, n)
        } catch (_: Exception) {
        }
    }

    fun ensureJob(ctx: Context) {
        try {
            val js = ctx.getSystemService(JobScheduler::class.java)
            val p = Prefs(ctx)
            if (!p.autoUpdate) {
                js.cancel(JOB_ID)
                return
            }
            val info = JobInfo.Builder(JOB_ID, ComponentName(ctx, UpdateJob::class.java))
                .setPeriodic(24 * 60 * 60_000L)
                .setRequiredNetworkType(if (p.updateWifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build()
            js.schedule(info)
        } catch (_: Exception) {
        }
    }

    /** Called when the app opens: at most one check every 6 hours. */
    fun checkOnOpen(ctx: Context) {
        val p = Prefs(ctx)
        if (!p.autoUpdate || System.currentTimeMillis() - p.lastUpdateCheck < 6 * 3600_000L) return
        Thread { try { run(ctx) } catch (_: Exception) {} }.start()
    }
}

class UpdateJob : JobService() {
    private var worker: Thread? = null

    override fun onStartJob(p: JobParameters): Boolean {
        val app = applicationContext
        worker = Thread {
            try {
                Upd.run(app)
            } catch (_: Exception) {
            }
            jobFinished(p, false)
        }.also { it.start() }
        return true
    }

    override fun onStopJob(p: JobParameters): Boolean {
        worker?.interrupt()
        return true
    }
}

/** Receives the PackageInstaller verdict. If Android wants a tap, hands it to the user. */
class InstallResult : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) != PackageInstaller.STATUS_PENDING_USER_ACTION) return
        val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Upd.notify(
            ctx, "Chalchitra update ready", "Tap to finish installing.",
            PendingIntent.getActivity(ctx, 1, confirm, PendingIntent.FLAG_IMMUTABLE),
        )
        try { ctx.startActivity(confirm) } catch (_: Exception) {}
    }
}
