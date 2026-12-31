package cd.ptrel.dshpostapi

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.SystemClock
import cd.ptrel.dshpostapi.compose.DiagLog
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Protocol
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket

/**
 * 连接阶段诊断（v0.27.7）。
 *
 * ## 解决什么问题
 *
 * 用户报「连不上 / connection reset」时，上传的 client log 里只有一句
 * `watch IOException SocketException: Connection reset` —— 但看不出：
 *   · DNS 解析到了哪个 IP（会不会被污染成别的地址？）
 *   · TCP 连上了没有（connectEnd / connectFailed）
 *   · 是建立连接时就失败，还是连上之后被断
 *   · 当时是 Wi-Fi 还是移动数据
 *
 * 这个对象把 3 件事写进 [DiagLog]（随「上传诊断日志」一起上送）：
 *   1. OkHttp [EventListener]：DNS 结果、connect 成功/失败（含异常类型）
 *   2. [probeAsync]：watch 失败后**另开一条**裸 TCP 连接试一下 ——
 *      区分「TCP 层连不上」还是「连上了但被 RST」
 *   3. [registerNetworkCallback]：网络切换（Wi-Fi ⇄ 移动数据）时记一笔
 *
 * 只记元数据，不含任何对话内容。
 */
object NetDiag {

    /** 挂在所有 OkHttp 客户端上（漏挂的客户端就没有连接阶段日志）。 */
    val listener: EventListener = object : EventListener() {

        override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
            try {
                DiagLog.add(
                    "net",
                    "dns " + domainName + " -> " + inetAddressList.joinToString(",") { it.hostAddress ?: "?" },
                )
            } catch (_: Exception) {}
        }

        override fun connectEnd(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy, protocol: Protocol?) {
            try {
                DiagLog.add(
                    "net",
                    "connect OK " + inetSocketAddress.hostString + ":" + inetSocketAddress.port +
                        " " + (protocol?.toString() ?: "?"),
                )
            } catch (_: Exception) {}
        }

        override fun connectFailed(
            call: Call,
            inetSocketAddress: InetSocketAddress,
            proxy: Proxy,
            protocol: Protocol?,
            ioe: IOException,
        ) {
            try {
                DiagLog.add(
                    "net",
                    "connect FAIL " + inetSocketAddress.hostString + ":" + inetSocketAddress.port +
                        " " + ioe.javaClass.simpleName + ": " + ioe.message,
                )
            } catch (_: Exception) {}
        }
    }

    /**
     * 直连探针：在后台另开一条**全新的** TCP 连接试 3 秒。
     *
     * 为什么另开：（假想）失败的请求可能是「连接池里的旧连接被中间设备记住」——
     * 用新连接再试一次，若新连接也失败 → 是路径/服务端问题；
     * 若新连接成功 → 说明网络本身通，是那条长连接被掐。
     */
    fun probeAsync(host: String, port: Int) {
        try {
            Thread {
                val t0 = SystemClock.elapsedRealtime()
                try {
                    Socket().use { s -> s.connect(InetSocketAddress(host, port), 3000) }
                    DiagLog.add(
                        "probe",
                        "TCP connect OK " + host + ":" + port + " " + (SystemClock.elapsedRealtime() - t0) + "ms net=" + AppVersionHeader.netType(),
                    )
                } catch (e: Exception) {
                    DiagLog.add(
                        "probe",
                        "TCP connect FAIL " + host + ":" + port + " " + e.javaClass.simpleName + ": " + e.message +
                            " net=" + AppVersionHeader.netType(),
                    )
                }
            }.start()
        } catch (_: Exception) {}
    }

    /**
     * 网络切换监听（v0.27.7）：Wi-Fi ⇄ 移动数据切换时往 DiagLog 记一笔。
     *
     * 「切 Wi-Fi 就断」的怀疑一直缺一个客观时间点 —— 有了这个就能对上号。
     */
    fun registerNetworkCallback(context: Context) {
        try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    try { DiagLog.add("net", "network UP net=" + AppVersionHeader.netType()) } catch (_: Exception) {}
                }

                override fun onLost(network: Network) {
                    try { DiagLog.add("net", "network LOST net=" + AppVersionHeader.netType()) } catch (_: Exception) {}
                }
            })
        } catch (_: Exception) {
            // 无权限（ACCESS_NETWORK_STATE 被剥离）/系统拒绝：只是少一条诊断，不影响功能
        }
    }
}
