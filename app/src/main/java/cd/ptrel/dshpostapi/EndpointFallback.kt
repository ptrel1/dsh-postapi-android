package cd.ptrel.dshpostapi

import cd.ptrel.dshpostapi.compose.DiagLog
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/**
 * 备用端点自动回退（v0.27.8）。
 *
 * ## 背景（2026-12-31 实测）
 *
 * 某些 Wi-Fi 出口下，去 47.98.244.173:443 的 TLS 握手会被路径上的设备注入 RST
 * （中转机抓包:TTL 56 / id 1 的伪造 RST,而手机真实包是 TTL 51）。
 * 同一条链路换端口 8443 就可到达同一后端（中转机 nginx 同时监听 443 和 8443）——
 * 说明被盯的是「那个域名/端口」,换个端点即可绕开。
 *
 * ## 做法
 *
 * 给需要的 OkHttp 客户端装一个 application 拦截器：
 *   1. 请求先按原样发（主端点）;
 *   2. 抛 [IOException]（连接被 reset / 超时 / DNS 失败）时,按 [ALTERNATES] 里的
 *      备用基址重写 URL 的 scheme/host/port 再试;
 *   3. 记住最近一次成功的端点（进程内）→ 下次优先用它,避免每次都白等主端点失败。
 *
 * ## 边界
 *
 * - 只改写「origin 正与主端点相同」的请求（别把 CDN/第三方 URL 也改掉）;
 * - 只覆盖挂在拦截器的客户端：CompatApi（主通道）、流式客户端、UpdateClient（检查更新/下载）、
 *   ApiClient（登录）。WebView 完整模式不在此列（WebView 自己发请求）。
 * - 备用表是**按主基址查的**;未知主基址（用户填了别的服务器）时什么都不做。
 */
object EndpointFallback {

    private const val TAG = "EndpointFallback"

    /**
     * 主端点 → 备用端点（同一后端、同一 frp 通道）。
     *
     * 键是归一化后的 origin：scheme://host[:port]（默认端口不写）。
     */
    private val ALTERNATES: Map<String, List<String>> = mapOf(
        "https://dsh.ptrel.de5.net" to listOf("https://dsh.ptrel.cc.cd:8443"),
        "https://dsh1.ptrel.de5.net" to listOf("https://dsh.ptrel.cc.cd:8443"),
        "https://dsh.ptrel.cc.cd" to listOf("https://dsh.ptrel.cc.cd:8443", "https://dsh.ptrel.de5.net"),
        "https://dsh.ptrel.cc.cd:8443" to listOf("https://dsh.ptrel.de5.net"),
    )

    /** 进程内记住「最近一次成功的端点」。key = 主端点 origin，value = 实际成功的端点 origin。 */
    private val preferred = ConcurrentHashMap<String, String>()

    /** 归一化 origin：小写、去尾斜杠；默认端口（443/80）不保留。 */
    private fun originOf(u: HttpUrl): String {
        val defaultPort = HttpUrl.defaultPort(u.scheme)
        val portPart = if (u.port == defaultPort) "" else ":" + u.port
        return u.scheme + "://" + u.host + portPart
    }

    private fun originOf(raw: String): String? {
        val u = raw.trim().trimEnd('/').toHttpUrlOrNull() ?: return null
        return originOf(u)
    }

    /** 主基址对应的备用基址列表（可能为空）。 */
    fun alternatesFor(baseUrl: String): List<String> {
        val o = originOf(baseUrl) ?: return emptyList()
        return ALTERNATES[o].orEmpty()
    }

    private val NOOP = Interceptor { chain -> chain.proceed(chain.request()) }

    /**
     * 给一个「主基址」装回退拦截器。
     * 没有备用端点时返回 no-op 拦截器（不影响行为）。
     */
    fun interceptorFor(baseUrl: String): Interceptor {
        val baseOrigin = originOf(baseUrl) ?: return NOOP
        val alts = ALTERNATES[baseOrigin].orEmpty()
        if (alts.isEmpty()) return NOOP
        val baseUrlObj = baseOrigin.toHttpUrlOrNull() ?: return NOOP

        return Interceptor { chain ->
            val req = chain.request()
            // 只处理发往主端点的请求 —— 第三方 URL 原样放行
            if (req.url.scheme != baseUrlObj.scheme ||
                req.url.host != baseUrlObj.host ||
                req.url.port != baseUrlObj.port
            ) {
                return@Interceptor chain.proceed(req)
            }

            // 候选顺序：上次成功的端点（若与主端点不同）→ 主端点 → 其余备用
            val order = ArrayList<String>(alts.size + 2)
            preferred[baseOrigin]?.let { if (it != baseOrigin) order.add(it) }
            order.add(baseOrigin)
            for (a in alts) if (!order.contains(a)) order.add(a)

            var last: IOException? = null
            for (cand in order) {
                val target = if (cand == baseOrigin) {
                    req
                } else {
                    val cu = cand.toHttpUrlOrNull() ?: continue
                    req.newBuilder()
                        .url(req.url.newBuilder().scheme(cu.scheme).host(cu.host).port(cu.port).build())
                        .build()
                }
                try {
                    val resp = chain.proceed(target)
                    if (preferred[baseOrigin] != cand) {
                        preferred[baseOrigin] = cand
                        if (cand != baseOrigin) {
                            DiagLog.add("net", "endpoint fallback -> " + cand)
                            android.util.Log.i(TAG, "fallback in use: " + cand)
                        }
                    }
                    return@Interceptor resp
                } catch (e: IOException) {
                    last = e
                    if (cand != baseOrigin) {
                        DiagLog.add("net", "fallback FAIL " + cand + " " + e.javaClass.simpleName + ": " + e.message)
                    }
                }
            }
            throw last ?: IOException("all endpoints failed: " + baseOrigin)
        }
    }

    /** 从任意 URL 推断主基址后装回退（下载 APK 这类只拿到完整 URL 的场景）。 */
    fun interceptorForUrl(url: String): Interceptor {
        val u = url.toHttpUrlOrNull() ?: return NOOP
        return interceptorFor(originOf(u))
    }
}
