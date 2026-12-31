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

    val interceptor: Interceptor = Interceptor { chain ->
        val req = chain.request()
        val withHeaders = req.newBuilder()
            .header(HEADER_VERSION, BuildConfig.VERSION_NAME)
            .header(HEADER_CODE, BuildConfig.VERSION_CODE.toString())
            .build()
        chain.proceed(withHeaders)
    }
}
