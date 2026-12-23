package com.mandarin.bcu

import android.content.Context
import android.content.Intent
import com.mandarin.bcu.androidutil.StaticStore
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlin.system.exitProcess

/** 만든 캐릭터, 스테이지, 그림, 편성을 파일 하나로 저장하고 되돌림 */
object PadBackup {
    private const val MARK = "nyangsim-backup.json"
    private const val KEEP = 5
    private const val LIMIT = 512L * 1024 * 1024

    private fun parts(c: Context) = listOf("workspace" to File(StaticStore.getExternalWorkspace(c)), "user" to File(StaticStore.getExternalUser(c)), "looks" to File(c.filesDir, "looks"))

    private fun folder(c: Context) = File(StaticStore.getExternalBackup(c), "pad").apply { mkdirs() }

    fun name() = "nyangsim-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".zip"

    fun write(c: Context, out: OutputStream) = ZipOutputStream(out.buffered()).use { z ->
        z.putNextEntry(ZipEntry(MARK))
        z.write(JSONObject().put("version", 1).put("time", System.currentTimeMillis()).toString().toByteArray())
        z.closeEntry()
        for ((name, dir) in parts(c)) dir.walkTopDown().filter { it.isFile }.forEach { f ->
            z.putNextEntry(ZipEntry(name + "/" + f.relativeTo(dir).invariantSeparatorsPath))
            f.inputStream().use { it.copyTo(z) }
            z.closeEntry()
        }
    }

    /** 자동 백업 목록. 새것부터 */
    fun list(c: Context) = folder(c).listFiles { f -> f.name.endsWith(".zip") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** 여섯 시간에 한 번 저절로 백업함. 최근 것만 남김 */
    fun auto(c: Context, now: Boolean = false) {
        try {
            val old = list(c)
            if (!now && old.isNotEmpty() && System.currentTimeMillis() - old[0].lastModified() < 6 * 3600_000L) return
            if (File(StaticStore.getExternalWorkspace(c)).walkTopDown().none { it.isFile }) return
            val tmp = File(folder(c), "making.tmp")
            tmp.outputStream().use { write(c, it) }
            tmp.renameTo(File(folder(c), name()))
            list(c).drop(KEEP).forEach { it.delete() }
        } catch (e: Exception) { e.printStackTrace() }
    }

    /** 백업을 풀어 지금 것과 바꿈. 잘못된 파일이면 아무것도 건드리지 않음 */
    fun restore(c: Context, input: InputStream) {
        val tmp = File(StaticStore.getExternalBackup(c), "opening").apply { deleteRecursively(); mkdirs() }
        try {
            val root = tmp.canonicalPath + File.separator
            var total = 0L
            var marked = false
            ZipInputStream(input.buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val f = File(tmp, e.name)
                    require(f.canonicalPath.startsWith(root)) { "백업 파일이 아니에요" }
                    if (e.name == MARK) marked = true
                    if (e.isDirectory) continue
                    f.parentFile?.mkdirs()
                    f.outputStream().use { o ->
                        val b = ByteArray(65536)
                        while (true) {
                            val n = z.read(b)
                            if (n < 0) break
                            total += n
                            require(total < LIMIT) { "파일이 너무 커요" }
                            o.write(b, 0, n)
                        }
                    }
                }
            }
            require(marked && File(tmp, "workspace").isDirectory) { "냥시뮬 패드 백업 파일이 아니에요" }
            // 되돌리기 전의 것도 하나 남겨 둠
            auto(c, true)
            for ((name, dir) in parts(c)) {
                val from = File(tmp, name)
                if (name == "user" && !from.isDirectory) continue
                dir.deleteRecursively()
                if (from.isDirectory && !from.renameTo(dir)) from.copyRecursively(dir, true)
            }
        } finally { tmp.deleteRecursively() }
    }

    /** 바뀐 자료를 처음부터 다시 읽도록 앱을 새로 켬 */
    fun restart(c: Context) {
        c.startActivity(Intent(c, CheckUpdateScreen::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        exitProcess(0)
    }
}
