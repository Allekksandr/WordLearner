package com.example.wordlearner.utils

import android.content.Context
import android.util.Log
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DiagnosticLog {
    private const val LIMIT = 5_000_000L
    private const val COUNT = 10
    private const val TAG = "WordLearner"
    private var installed = false
    val levels = listOf("DEBUG", "INFO", "WARNING", "ERROR")
    private fun prefs(c: Context) = c.getSharedPreferences("diagnostics", Context.MODE_PRIVATE)
    fun enabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun level(c: Context) = prefs(c).getString("level", "DEBUG") ?: "DEBUG"
    fun setEnabled(c: Context, value: Boolean) { prefs(c).edit().putBoolean("enabled", value).apply() }
    fun setLevel(c: Context, value: String) { prefs(c).edit().putString("level", value).apply() }
    private fun dir(c: Context) = File(c.filesDir, "diagnostics").apply { mkdirs() }
    private fun file(c: Context, i: Int) = File(dir(c), "wordlearner-$i.log")

    @Synchronized fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try { write(app, "ERROR", "Uncaught on ${thread.name}: ${Log.getStackTraceString(error)}") }
            finally {
                if (previous != null) previous.uncaughtException(thread, error)
                else { android.os.Process.killProcess(android.os.Process.myPid()); kotlin.system.exitProcess(10) }
            }
        }
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull()
        write(app, "INFO", "Application started version=$version")
    }

    @Synchronized fun write(c: Context, level: String, message: String) {
        if (!enabled(c) || levels.indexOf(level) < levels.indexOf(level(c))) return
        try {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
            val line = "$stamp [$level] ${message.replace("\r", " ").replace("\n", " ")}\n"
            val bytes = line.take(100000).toByteArray(Charsets.UTF_8)
            Log.println(when(level) { "ERROR" -> Log.ERROR; "WARNING" -> Log.WARN; "INFO" -> Log.INFO; else -> Log.DEBUG }, TAG, message.take(4000))
            val active = file(c, 0)
            if (active.length() + bytes.size > LIMIT) {
                val oldest = file(c, COUNT - 1)
                check(!oldest.exists() || oldest.delete())
                for (i in COUNT - 2 downTo 0) {
                    val source = file(c, i)
                    if (source.exists()) check(source.renameTo(file(c, i + 1)))
                }
            }
            active.appendBytes(bytes)
        } catch (e: Exception) { Log.e(TAG, "Diagnostic write failed", e) }
    }
    @Synchronized fun size(c: Context): Long = (0 until COUNT).sumOf { file(c, it).length() }
    @Synchronized fun clear(c: Context) {
        for (i in 0 until COUNT) { val f = file(c, i); check(!f.exists() || f.delete()) }
    }
    @Synchronized fun preview(c: Context): String {
        val f = file(c, 0)
        if (!f.exists()) return "Журнал пуст"
        return java.io.RandomAccessFile(f, "r").use {
            val count = minOf(it.length(), 64000L).toInt()
            it.seek(it.length() - count)
            val bytes = ByteArray(count)
            it.readFully(bytes)
            String(bytes, Charsets.UTF_8)
        }
    }
    @Synchronized fun export(c: Context, output: OutputStream) {
        ZipOutputStream(output).use { zip ->
            for (i in COUNT - 1 downTo 0) {
                val f = file(c, i)
                if (!f.exists()) continue
                zip.putNextEntry(ZipEntry(f.name))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }
}
