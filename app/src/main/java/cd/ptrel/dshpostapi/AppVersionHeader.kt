package cd.ptrel.dshpostapi

import okhttp3.Interceptor
import okhttp3.Response

/**
 * 每个请求附带 App 版本号（v0.27.4）。
 *
 * ## 为什么需要
 *
 * 排查「手机上到底装的是哪个版本」时，服务端只有 UA 这一条线索；
 * 而 UA 因为前缀太长（120 字符），access-log 把 `DSHApp/0.27.3` 截掉了 ——
 * 日志里只能看到 `...DSH`，分不出旧版和 0.27.3。
 *
 * 显式头 `X-App-Version` / `X-App-Code` 不依赖 UA 长度，服务端日志里一眼可见。
 *
 * ## 挂在哪
 *
 * 所有 OkHttp 客户端：ApiClient（登录）、CompatApi（兼容模式主通道）、
 * UpdateClient（检查更新/下载）、DshStreamClient（流式）。
 * 漏一个就会出现「这个请求看不到版本」的盲区。
 */
object AppVersionHeader {

    const val HEADER_VERSION = "X-App-Version"
    const val HEADER_CODE = "X-App-Code"

    /**
     * 当前网络类型（v0.27.7）：wifi / cellular / ethernet / vpn / none / unknown。
     *
     * 排查「连 Wi-Fi 就连不上」时，只有手机 IP 分不出是 Wi-Fi 还是移动数据
     * （同一个运营商宽带和手机流量甚至可能同段）。显式头上报，服务端日志一眼可辨。
     */
    const val HEADER_NET = "X-Net-Type"

    @Volatile
    private var appContext: android.content.Context? = null

    /** 由 DshApp.onCreate 调用；没初始化时 netType() 返回 unknown。 */
    fun init(context: android.content.Context) {
        appContext = context.applicationContext
    }

    /** 读当前网络类型。读不到（无权限/异常）返回 unknown —— 只是诊断字段，绝不影响请求。 */
    fun netType(): String {
        val ctx = appContext ?: return "unknown"
        return try {
            val cm = ctx.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
                as? android.net.ConnectivityManager ?: return "unknown"
            val network = cm.activeNetwork ?: return "none"
            val caps = cm.getNetworkCapabilities(network) ?: return "none"
            when {
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) -> "vpn"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) -> "cellular"
                caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET) -> "ethernet"
                else -> "other"
            }
        } catch (e: Exception) {
            "unknown"
        }
    }

    val interceptor: Interceptor = Interceptor { chain ->
        val req = chain.request()
        val withHeaders = req.newBuilder()
            .header(HEADER_VERSION, BuildConfig.VERSION_NAME)
            .header(HEADER_CODE, BuildConfig.VERSION_CODE.toString())
            .header(HEADER_NET, netType())
            .build()
        chain.proceed(withHeaders)
    }
}
