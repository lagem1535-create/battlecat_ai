package com.mandarin.bcu

import android.content.Context
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.widget.EditText
import android.widget.LinearLayout
import androidx.lifecycle.lifecycleScope
import com.mandarin.bcu.androidutil.StaticStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** AI 모델과의 연결. 주소와 키는 이 기기의 보안 저장소로 잠가 두고, 백업 파일이나 기록에 남기지 않음 */
class PadAi(c: Context) {
    enum class Kind(val label: String, val sub: String) {
        CLAUDE("Claude API", "인터넷으로 연결해요. 키가 필요해요"),
        LOCAL("로컬 클로드 주소", "내 컴퓨터에서 켠 클로드 주소로 연결해요"),
        OPENAI("다른 로컬 모델", "Ollama, LM Studio처럼 OpenAI 방식을 쓰는 모델")
    }

    /** 사람이 읽을 수 있는 설명만 담는 오류. 주소와 키는 넣지 않음 */
    class Failed(m: String) : IOException(m)

    private val sp = c.applicationContext.getSharedPreferences("pad_ai", Context.MODE_PRIVATE)

    var kind: Kind
        get() = Kind.values().firstOrNull { it.name == sp.getString("kind", null) } ?: Kind.LOCAL
        set(v) = sp.edit().putString("kind", v.name).apply()

    var address: String
        get() = Vault.open(sp.getString("address", null))
        set(v) = sp.edit().putString("address", Vault.lock(v)).apply()

    var key: String
        get() = Vault.open(sp.getString("key", null))
        set(v) = sp.edit().putString("key", Vault.lock(v)).apply()

    var model: String
        get() = sp.getString("model", "") ?: ""
        set(v) = sp.edit().putString("model", v).apply()

    /** 설정이 충분해서 말을 걸 수 있는지 */
    val ready get() = model.isNotEmpty() && if (kind == Kind.CLAUDE) key.isNotEmpty() else address.isNotEmpty()

    fun clear() = sp.edit().clear().apply()

    /** 화면에 보여 줄 주소. 경로에 키가 있을 수 있어서 가림 */
    fun shown(): String = if (address.isEmpty()) "" else try {
        val u = URI(address)
        u.scheme + "://" + u.host + (if (u.port > 0) ":${u.port}" else "") + if (u.path.isNullOrEmpty()) "" else "/..."
    } catch (_: Exception) { "" }

    private val base get() = if (kind == Kind.CLAUDE) "https://api.anthropic.com" else address

    /** 쓸 수 있는 모델 이름들 */
    fun models(): List<String> {
        val a = call("/v1/models", null).optJSONArray("data") ?: JSONArray()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it)?.optString("id") }.filter { it.isNotEmpty() }
    }

    /** 한 번 묻고 답을 받음. 화면 스레드에서 부르면 안 됨 */
    fun send(prompt: String, max: Int) = chat("", listOf(prompt), max)

    /** talk는 내 말과 AI의 답을 번갈아 담은 것. 마지막은 내 말 */
    fun chat(system: String, talk: List<String>, max: Int): String {
        val open = kind == Kind.OPENAI
        val ms = JSONArray()
        if (open && system.isNotEmpty()) ms.put(JSONObject().put("role", "system").put("content", system))
        talk.forEachIndexed { i, t -> ms.put(JSONObject().put("role", if (i % 2 == 0) "user" else "assistant").put("content", t)) }
        val body = JSONObject().put("model", model).put("max_tokens", max).put("messages", ms)
        if (!open && system.isNotEmpty()) body.put("system", system)
        val bad = "답의 형식이 달라요. 연결 종류를 바꿔 보세요"
        val s = if (open) {
            val m = call("/v1/chat/completions", body).optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message") ?: throw Failed(bad)
            if (m.isNull("content")) "" else m.optString("content")
        } else {
            val a = call("/v1/messages", body).optJSONArray("content") ?: throw Failed(bad)
            (0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") }
        }
        // 로컬 모델이 속으로 한 생각은 뺌
        return s.replace(Regex("(?s)<think>.*?</think>"), "").trim()
    }

    @Volatile private var live: HttpURLConnection? = null
    @Volatile private var stopped = false

    /** 기다리던 답을 그만 받음 */
    fun stop() {
        stopped = true
        Thread { live?.disconnect() }.start()
    }

    private fun call(path: String, body: JSONObject?): JSONObject {
        val b = base
        if (b.isEmpty()) throw Failed("주소를 먼저 넣어 주세요")
        val u = URL(b + path)
        if (u.protocol != "https" && !isLocal(u.host)) throw Failed("집 밖의 주소는 https로 시작해야 해요")
        if (stopped) throw Failed("그만뒀어요")
        val c = u.openConnection() as HttpURLConnection
        live = c
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 300_000
            // 키가 다른 곳으로 넘어가지 않게 함
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept", "application/json")
            val k = key
            if (kind == Kind.OPENAI) {
                if (k.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $k")
            } else {
                c.setRequestProperty("anthropic-version", "2023-06-01")
                if (k.isNotEmpty()) c.setRequestProperty("x-api-key", k)
            }
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray()) }
            }
            val code = c.responseCode
            val text = (if (code < 400) c.inputStream else c.errorStream)?.use { String(it.readBytes()) } ?: ""
            if (code !in 200..299) throw Failed(explain(code, text))
            return try { JSONObject(text) } catch (_: Exception) { throw Failed("답의 형식이 달라요. 주소나 연결 종류를 확인해 주세요") }
        } catch (e: Failed) {
            throw e
        } catch (_: ConnectException) {
            throw Failed(if (isSelf(u.host)) "연결하지 못했어요. ${u.host}은(는) 컴퓨터가 아니라 이 패드를 뜻해요. 아래 도움말을 봐 주세요" else "연결하지 못했어요. 컴퓨터의 프로그램이 켜져 있는지 확인해 주세요")
        } catch (_: NoRouteToHostException) {
            throw Failed("그 주소까지 갈 수 없어요. 같은 와이파이인지 확인해 주세요")
        } catch (_: SocketTimeoutException) {
            throw Failed("대답이 너무 늦어요. 주소와 와이파이를 확인해 주세요")
        } catch (_: UnknownHostException) {
            throw Failed("주소를 찾지 못했어요. 인터넷과 주소를 확인해 주세요")
        } catch (e: IOException) {
            throw Failed("연결이 끊겼어요 (${e.javaClass.simpleName})")
        } finally { c.disconnect() }
    }

    private fun explain(code: Int, text: String): String {
        val why = try { JSONObject(text).optJSONObject("error")?.optString("message") } catch (_: Exception) { null }
        val s = when (code) {
            401, 403 -> "키가 맞지 않거나 쓸 수 없는 키예요"
            404 -> "주소나 모델 이름을 찾지 못했어요"
            429 -> "너무 많이 불렀거나 한도를 다 썼어요. 잠시 뒤에 다시 해 주세요"
            in 300..399 -> "다른 주소로 넘기려고 해서 멈췄어요. 마지막 주소를 직접 넣어 주세요"
            in 500..599 -> "모델 쪽에서 문제가 생겼어요"
            else -> "요청이 거절됐어요"
        }
        var m = why?.take(160) ?: ""
        if (key.isNotEmpty()) m = m.replace(key, "...")
        return "$s ($code)" + if (m.isNotEmpty()) "\n$m" else ""
    }

    companion object {
        /** 붙여 넣은 주소를 다듬음. 끝의 /v1 이나 /v1/messages 는 앱이 붙이므로 뺌. 잘못된 주소면 null */
        fun clean(s: String): String? {
            var t = s.trim().trimEnd('/')
            if (t.isEmpty()) return ""
            if (!t.contains("://")) t = (if (isLocal(t.substringBefore('/').substringBeforeLast(':'))) "http://" else "https://") + t
            for (x in listOf("/v1/messages", "/v1/chat/completions", "/v1/models", "/v1")) t = t.removeSuffix(x)
            return try {
                val u = URI(t)
                if ((u.scheme == "http" || u.scheme == "https") && !u.host.isNullOrEmpty() && u.query == null && u.fragment == null) t.trimEnd('/') else null
            } catch (_: Exception) { null }
        }

        fun isSelf(h: String) = h == "localhost" || h.startsWith("127.") || h == "[::1]" || h == "::1"

        /** 이 패드나 같은 와이파이 안의 주소인지. 숫자 주소가 아니면 이름 끝이 local 일 때만 */
        fun isLocal(h: String): Boolean {
            if (h == "localhost" || h == "[::1]" || h == "::1" || h.endsWith(".local")) return true
            val n = h.split('.').map { it.toIntOrNull() ?: return false }
            if (n.size != 4 || n.any { it !in 0..255 }) return false
            return n[0] == 127 || n[0] == 10 || (n[0] == 192 && n[1] == 168) || (n[0] == 172 && n[1] in 16..31) || (n[0] == 100 && n[1] in 64..127)
        }
    }

    /** 기기 밖으로 꺼낼 수 없는 열쇠로 글을 잠금 */
    private object Vault {
        private const val NAME = "nyangsim_ai"

        private fun secret(): SecretKey {
            val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (ks.getKey(NAME, null) as? SecretKey)?.let { return it }
            return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(NAME, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            }.generateKey()
        }

        fun lock(s: String): String? {
            if (s.isEmpty()) return null
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, secret()) }
            return Base64.encodeToString(c.iv + c.doFinal(s.toByteArray()), Base64.NO_WRAP)
        }

        fun open(s: String?): String = if (s == null) "" else try {
            val b = Base64.decode(s, Base64.NO_WRAP)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, b, 0, 12)) }
            String(c.doFinal(b, 12, b.size - 12))
        } catch (_: Exception) { "" }
    }
}

/** AI 연결 설정 화면 */
class PadAiScreen : PadScreen() {
    private lateinit var ai: PadAi
    private var state = ""
    private var working = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHead("AI 연결")
        ai = PadAi(this)
        build()
    }

    override fun goBack() = finish()

    private fun build() {
        list.removeAllViews()

        section("어디에 연결할까요?")
        row("연결 종류", ai.kind.sub) {
            val all = PadAi.Kind.values()
            dialog().setTitle("연결 종류").setItems(all.map { "${it.label}\n${it.sub}" }.toTypedArray()) { _, i ->
                if (all[i] != ai.kind) { ai.kind = all[i]; ai.model = ""; state = "" }
                build()
            }.show()
        }.text = ai.kind.label
        if (ai.kind != PadAi.Kind.CLAUDE) row("주소", if (ai.kind == PadAi.Kind.LOCAL) "예: http://192.168.0.10:8787/k/내키" else "예: http://192.168.0.10:11434") {
            askText("주소", ai.address) { s ->
                val t = PadAi.clean(s)
                if (t == null) StaticStore.showShortMessage(this, "주소가 맞지 않아요")
                else { ai.address = t; ai.model = ""; state = ""; build() }
            }
        }.text = ai.shown().ifEmpty { "넣기" }
        row("키", if (ai.kind == PadAi.Kind.CLAUDE) "Claude Console에서 만든 API 키" else "주소에 키가 들어 있거나 필요 없으면 비워 두세요") { askKey() }.text = if (ai.key.isEmpty()) "넣기" else "넣음"
        row("모델", "연결 확인을 누르면 목록을 가져와요") { pickModel() }.text = ai.model.ifEmpty { "고르기" }

        section("확인")
        row("연결 확인", state.ifEmpty { "짧은 말을 한 번 보내서 답이 오는지 봐요" }, R.drawable.pad_link) { check() }.text = if (working) "확인 중" else ""
        row("연결 지우기", "넣은 주소와 키를 이 패드에서 지워요", R.drawable.pad_trash) {
            ask("주소와 키를 지울까요?", "지우기") { ai.clear(); state = ""; build() }
        }

        section("컴퓨터에서 켠 모델에 연결하려면")
        row("127.0.0.1은 이 패드를 뜻해요", "컴퓨터 주소를 그대로 옮기면 연결되지 않아요. 아래 둘 중 하나를 써요")
        row("와이파이로", "127.0.0.1 대신 컴퓨터의 주소(192.168로 시작)를 넣어요. 컴퓨터 프로그램이 다른 기기의 접속을 허용해야 해요")
        row("USB 케이블로", "컴퓨터에서 adb reverse tcp:8787 tcp:8787 을 실행하면 127.0.0.1:8787 주소를 그대로 쓸 수 있어요")

        section("알아 두세요")
        row("커스텀 공방에서 써요", "AI로 만들기, 고치기, 어려운 맵 공략이 있어요", R.drawable.pad_studio)
        row("AI에게 보내는 것", "부탁한 말, 만든 캐릭터와 스테이지의 코드, 편성, 게임 자료만 보내요. Claude API는 쓴 만큼 요금이 나와요")
        row("주소와 키는 이 패드에만 있어요", "잠가서 저장하고, 백업 파일과 내보낸 팩에는 넣지 않아요")
    }

    private fun askKey() {
        val e = EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = if (ai.key.isEmpty()) "키를 붙여 넣으세요" else "새 키를 넣으면 바뀌어요"
            textSize = 20f
            setTextColor(attr(R.attr.TextPrimary))
            setHintTextColor(attr(R.attr.HintPrimary))
        }
        val box = LinearLayout(this).apply {
            setPadding(px(20f), px(8f), px(20f), 0)
            addView(e, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        dialog().setTitle("키").setView(box).setPositiveButton("확인") { _, _ ->
            val s = e.text.toString().trim()
            if (s.any { it.code !in 33..126 }) StaticStore.showShortMessage(this, "키에 쓸 수 없는 글자가 있어요")
            else if (s.isNotEmpty()) { ai.key = s; state = ""; build() }
        }.setNeutralButton("비우기") { _, _ -> ai.key = ""; state = ""; build() }.setNegativeButton("취소", null).show()
    }

    /** 시간이 걸리는 일을 뒤에서 하고, 잘못되면 이유를 보여 줌 */
    private fun <T> work(what: () -> T, done: (T) -> Unit) {
        if (working) return
        working = true
        state = "연결하는 중이에요"
        build()
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(what) }
            working = false
            state = ""
            r.onSuccess(done).onFailure { state = (it as? PadAi.Failed)?.message ?: "연결하지 못했어요 (${it.javaClass.simpleName})" }
            build()
        }
    }

    private fun typeModel() = askText("모델 이름", ai.model) { ai.model = it; state = ""; build() }

    private fun pickModel() = work({ ai.models() }) { all ->
        if (all.isEmpty()) typeModel()
        else dialog().setTitle("모델").setItems((all + "직접 쓰기").toTypedArray()) { _, i ->
            if (i == all.size) typeModel() else { ai.model = all[i]; build() }
        }.show()
    }

    private fun check() {
        val t = System.currentTimeMillis()
        work({
            if (ai.model.isEmpty()) ai.model = ai.models().firstOrNull() ?: throw PadAi.Failed("모델 목록이 비어 있어요. 모델 이름을 직접 넣어 주세요")
            ai.send("연결을 확인하고 있어요. 한국어로 아주 짧게 인사해 주세요.", 100)
        }) { state = "연결됐어요 (${(System.currentTimeMillis() - t + 500) / 1000}초)" + if (it.isEmpty()) "" else "\n답: ${it.take(200)}" }
    }
}
