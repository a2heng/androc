package com.a2heng.androc

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.RouteInfo
import android.net.wifi.ScanResult
import android.net.wifi.SupplicantState
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.Locale

/**
 * 给 agent 用的设备 API，类似 Termux:API 但不需要配套 App：
 * 本应用自己就是服务，沙箱通过与安装器相同的机制调用它。
 *
 * 只暴露不需要敏感权限的能力：电池、剪贴板、提示、震动、亮度、音量、网络、传感器。
 * 短信、联系人、相机、麦克风、定位、系统通知有意不提供。
 */
object DeviceApi {
    private val MAIN = Handler(Looper.getMainLooper())

    /** 执行一个动作。返回 JSON 响应，动作不存在时返回 null。 */
    @JvmStatic
    fun run(ctx: Context, action: String?, args: List<String>?): String? {
        return try {
            when (action ?: "") {
                "battery" -> battery(ctx)
                "clipboard-get" -> clipboardGet(ctx)
                "clipboard-set" -> clipboardSet(ctx, arg(args, 0))
                "toast" -> toast(ctx, arg(args, 0))
                "vibrate" -> vibrate(ctx, arg(args, 0))
                "brightness" -> brightness(ctx, args)
                "volume" -> volume(ctx, args)
                "wifi-info" -> wifiInfo(ctx)
                "sensor-list" -> sensorList(ctx)
                "sensor" -> sensorSample(ctx, args)
                else -> null
            }
        } catch (e: Exception) {
            err(e.message)
        }
    }

    private fun err(msg: String?): String = try {
        JSONObject().put("error", msg ?: "unknown").toString()
    } catch (_: Exception) {
        "{\"error\":\"json\"}"
    }

    private fun arg(args: List<String>?, i: Int): String =
        if (args == null || args.size <= i) "" else args[i]

    // ------------------------------------------------------------ 电池

    private fun battery(ctx: Context): String {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val o = JSONObject()
        if (i == null) return o.toString()
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        o.put("battery", level)
        o.put("scale", scale)
        o.put("percentage", if (scale > 0) level * 100 / scale else -1)
        o.put("status", status)
        o.put(
            "is_charging",
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
        )
        o.put("temperature", i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0)
        o.put("voltage", i.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1))
        o.put("technology", i.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY))
        o.put("health", i.getIntExtra(BatteryManager.EXTRA_HEALTH, -1))
        o.put("plugged", i.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1))
        // 充电循环次数只有内核知道，通常要 root。
        try {
            if ("on" == RootShell.state(ctx)) {
                val c = RootShell.run(ctx, "cat /sys/class/power_supply/battery/cycle_count", 5000)
                if (c != null && c.matches(Regex("\\d+"))) o.put("cycle_count", c.toInt())
            }
        } catch (_: Exception) {
        }
        return o.toString()
    }

    // ------------------------------------------------------- 剪贴板

    private fun clipboardGet(ctx: Context): String {
        val o = JSONObject()
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm == null || !cm.hasPrimaryClip()) {
                o.put("text", "")
                return o.toString()
            }
            val clip = cm.primaryClip
            if (clip == null || clip.itemCount == 0) {
                o.put("text", "")
                return o.toString()
            }
            val text = clip.getItemAt(0).coerceToText(ctx)
            o.put("text", text?.toString() ?: "")
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    private fun clipboardSet(ctx: Context, text: String): String {
        val o = JSONObject()
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (cm == null) {
                o.put("error", "no clipboard")
                return o.toString()
            }
            cm.setPrimaryClip(ClipData.newPlainText("opencode", text))
            o.put("status", "ok")
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    // -------------------------------------------------------------- 提示

    private fun toast(ctx: Context, text: String): String {
        val o = JSONObject()
        try {
            MAIN.post { Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show() }
            o.put("status", "ok")
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    private fun vibrate(ctx: Context, ms: String): String {
        val o = JSONObject()
        try {
            var duration = 500L
            try {
                if (ms.isNotEmpty()) duration = ms.trim().toLong()
            } catch (_: Exception) {
            }
            val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (v == null || !v.hasVibrator()) {
                o.put("error", "no vibrator")
                return o.toString()
            }
            if (Build.VERSION.SDK_INT >= 26) {
                v.vibrate(VibrationEffect.createOneShot(duration, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                v.vibrate(duration)
            }
            o.put("status", "ok")
            o.put("duration", duration)
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    // ------------------------------------------------------------- 屏幕

    private fun brightness(ctx: Context, args: List<String>?): String {
        val o = JSONObject()
        try {
            val value = arg(args, 0)
            if (value.isEmpty()) {
                val sys = Settings.System.getInt(
                    ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1,
                )
                o.put("brightness", sys)
                o.put("max", 255)
                o.put("can_write", Settings.System.canWrite(ctx))
                return o.toString()
            }
            val v = value.trim().toInt()
            if (!Settings.System.canWrite(ctx)) {
                o.put("error", "sin permiso WRITE_SETTINGS")
                return o.toString()
            }
            Settings.System.putInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, v)
            o.put("status", "ok")
            o.put("brightness", v)
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    private fun volume(ctx: Context, args: List<String>?): String {
        val o = JSONObject()
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am == null) {
                o.put("error", "no audio")
                return o.toString()
            }
            var type = AudioManager.STREAM_MUSIC
            when {
                arg(args, 0).startsWith("alarm") -> type = AudioManager.STREAM_ALARM
                arg(args, 0).startsWith("ring") -> type = AudioManager.STREAM_RING
                arg(args, 0).startsWith("notification") -> type = AudioManager.STREAM_NOTIFICATION
                arg(args, 0).startsWith("voice") -> type = AudioManager.STREAM_VOICE_CALL
                arg(args, 0).startsWith("system") -> type = AudioManager.STREAM_SYSTEM
            }
            val max = am.getStreamMaxVolume(type)
            var cur = am.getStreamVolume(type)
            val value = arg(args, 1)
            if (value.isNotEmpty()) {
                var v = value.trim().toInt()
                if (v < 0) v = max + v // "-1" = 降一档
                v = v.coerceIn(0, max)
                am.setStreamVolume(type, v, 0)
                cur = v
                o.put("status", "ok")
            }
            o.put("stream", type)
            o.put("volume", cur)
            o.put("max", max)
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    // ----------------------------------------------------------------- 网络

    private fun wifiInfo(ctx: Context): String {
        val o = JSONObject()
        try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                o.put("error", "no connectivity")
                return o.toString()
            }
            val net = cm.activeNetwork
            if (net == null) {
                o.put("connected", false)
                putWifiState(ctx, o, false)
                return o.toString()
            }
            val caps = cm.getNetworkCapabilities(net)
            o.put("connected", caps != null)
            if (caps != null) {
                o.put("transport", transportName(caps))
                o.put("wifi", caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                o.put("cellular", caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
                o.put("ethernet", caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))
                o.put("vpn", caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                o.put("bluetooth", caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH))
                o.put("metered", !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
                o.put("validated", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                o.put("internet", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
                o.put("captive_portal", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL))
            }
            cm.getLinkProperties(net)?.let { putLinkProperties(o, it) }
            @Suppress("DEPRECATION")
            val info = cm.activeNetworkInfo
            if (info != null) {
                o.put("type", info.typeName)
                o.put("connected", info.isConnected)
            }
            putWifiState(ctx, o, caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
            putNetworks(cm, o)
        } catch (e: Exception) {
            return err(e.message)
        }
        return o.toString()
    }

    /** 当前网络的地址、DNS、路由、网关和代理。 */
    private fun putLinkProperties(o: JSONObject, lp: LinkProperties) {
        lp.interfaceName?.let { o.put("interface", it) }
        if (Build.VERSION.SDK_INT >= 29 && lp.mtu > 0) o.put("mtu", lp.mtu)
        val addresses = JSONArray()
        var ipv4: String? = null
        var ipv6: String? = null
        for (la in lp.linkAddresses) {
            val a = JSONObject()
            val host = la.address.hostAddress
            val v6 = la.address is Inet6Address
            a.put("address", host)
            a.put("prefix_length", la.prefixLength)
            a.put("family", if (v6) "IPv6" else "IPv4")
            addresses.put(a)
            if (!v6 && ipv4 == null) ipv4 = host
            if (v6 && ipv6 == null) ipv6 = host
        }
        o.put("ip_addresses", addresses)
        ipv4?.let { o.put("ipv4", it) }
        ipv6?.let { o.put("ipv6", it) }

        val dns = JSONArray()
        for (address in lp.dnsServers) dns.put(address.hostAddress)
        o.put("dns_servers", dns)
        if (!lp.domains.isNullOrEmpty()) o.put("domains", lp.domains)

        val routes = JSONArray()
        var gateway: String? = null
        for (route in lp.routes) {
            val r = JSONObject()
            r.put("destination", route.destination.toString())
            r.put("gateway", route.gateway?.hostAddress ?: "")
            r.put("interface", route.`interface`)
            r.put("default", route.isDefaultRoute)
            if (gateway == null && route.isDefaultRoute && route.gateway != null &&
                !route.gateway!!.isAnyLocalAddress
            ) {
                gateway = route.gateway!!.hostAddress
            }
            routes.put(r)
        }
        o.put("routes", routes)
        gateway?.let { o.put("gateway", it) }

        lp.httpProxy?.let { proxy ->
            val p = JSONObject()
            proxy.host?.let { p.put("host", it) }
            p.put("port", proxy.port)
            proxy.pacFileUrl?.let { p.put("pac", it.toString()) }
            o.put("http_proxy", p)
        }
        if (Build.VERSION.SDK_INT >= 28) {
            o.put("private_dns_active", lp.isPrivateDnsActive)
            lp.privateDnsServerName?.let { o.put("private_dns_server", it) }
        }
        if (Build.VERSION.SDK_INT >= 30) {
            lp.dhcpServerAddress?.let { o.put("dhcp_server", it.hostAddress) }
        }
    }

    /** 有 Wi-Fi 连接时，SSID、BSSID、信号和链路速度。 */
    private fun putWifiState(ctx: Context, o: JSONObject, activeWifi: Boolean) {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return
        try {
            o.put("wifi_enabled", wm.isWifiEnabled)
        } catch (_: Exception) {
        }
        val wi: WifiInfo = try {
            wm.connectionInfo
        } catch (_: Exception) {
            return
        }
        val connected = wi.supplicantState == SupplicantState.COMPLETED && wi.networkId != -1
        if (!connected && !activeWifi) return

        val w = JSONObject()
        var ssid = wi.ssid
        if (ssid != null) {
            ssid = ssid.trim()
            if (ssid.length >= 2 && ssid.startsWith("\"") && ssid.endsWith("\"")) {
                ssid = ssid.substring(1, ssid.length - 1)
            }
            // 没有定位权限时 Android 返回 "<unknown ssid>"。
            if (ssid.isNotEmpty() && ssid != "<unknown ssid>" && !ssid.startsWith("0x")) {
                w.put("ssid", ssid)
            }
        }
        val bssid = wi.bssid
        if (bssid != null && bssid.isNotEmpty() && bssid != "02:00:00:00:00:00") {
            w.put("bssid", bssid)
        }
        val rssi = wi.rssi
        w.put("rssi", rssi)
        w.put("signal_level", WifiManager.calculateSignalLevel(rssi, 5))
        w.put("frequency", wi.frequency)
        w.put("link_speed", wi.linkSpeed)
        if (Build.VERSION.SDK_INT >= 29) {
            w.put("tx_link_speed_mbps", wi.txLinkSpeedMbps)
            w.put("rx_link_speed_mbps", wi.rxLinkSpeedMbps)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            w.put("wifi_standard", wifiStandard(wi.wifiStandard))
            w.put("max_tx_link_speed_mbps", wi.maxSupportedTxLinkSpeedMbps)
            w.put("max_rx_link_speed_mbps", wi.maxSupportedRxLinkSpeedMbps)
        }
        val ip = wi.ipAddress
        if (ip != 0) w.put("ip_address", ipv4(ip))
        wi.supplicantState?.let { w.put("supplicant_state", it.toString()) }
        o.put("wifi_info", w)

        try {
            val dhcp = wm.dhcpInfo
            if (dhcp != null) {
                val d = JSONObject()
                if (dhcp.ipAddress != 0) d.put("ip_address", ipv4(dhcp.ipAddress))
                if (dhcp.gateway != 0) d.put("gateway", ipv4(dhcp.gateway))
                if (dhcp.netmask != 0) d.put("netmask", ipv4(dhcp.netmask))
                if (dhcp.dns1 != 0) d.put("dns1", ipv4(dhcp.dns1))
                if (dhcp.dns2 != 0) d.put("dns2", ipv4(dhcp.dns2))
                if (dhcp.serverAddress != 0) d.put("server", ipv4(dhcp.serverAddress))
                d.put("lease_seconds", dhcp.leaseDuration)
                o.put("dhcp", d)
            }
        } catch (_: Exception) {
        }
    }

    /** 所有网络的摘要，用来诊断 VPN、Wi-Fi 和移动数据。 */
    private fun putNetworks(cm: ConnectivityManager, o: JSONObject) {
        try {
            val networks = JSONArray()
            for (n in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(n) ?: continue
                val net = JSONObject()
                net.put("transport", transportName(caps))
                net.put("validated", caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                net.put("metered", !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
                net.put("wifi", caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))
                net.put("cellular", caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))
                net.put("vpn", caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))
                val lp = cm.getLinkProperties(n)
                if (lp != null) {
                    lp.interfaceName?.let { net.put("interface", it) }
                    for (la in lp.linkAddresses) {
                        if (la.address is Inet4Address) {
                            net.put("ipv4", la.address.hostAddress)
                            break
                        }
                    }
                }
                networks.put(net)
            }
            o.put("networks", networks)
        } catch (_: Exception) {
        }
    }

    private fun transportName(caps: NetworkCapabilities): String = when {
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "BLUETOOTH"
        else -> "OTHER"
    }

    private fun wifiStandard(standard: Int): String = when (standard) {
        ScanResult.WIFI_STANDARD_LEGACY -> "legacy"
        ScanResult.WIFI_STANDARD_11N -> "11n"
        ScanResult.WIFI_STANDARD_11AC -> "11ac"
        ScanResult.WIFI_STANDARD_11AX -> "11ax"
        ScanResult.WIFI_STANDARD_11AD -> "11ad"
        8 -> "11be"
        else -> "unknown"
    }

    /** DHCP 给的 IPv4 是小端序。 */
    private fun ipv4(value: Int): String =
        "${value and 0xff}.${(value shr 8) and 0xff}.${(value shr 16) and 0xff}.${(value shr 24) and 0xff}"

    // ------------------------------------------------------------ 传感器

    private fun sensorList(ctx: Context): String {
        val arr = JSONArray()
        try {
            val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            if (sm != null) {
                for (s in sm.getSensorList(Sensor.TYPE_ALL)) {
                    val o = JSONObject()
                    o.put("name", s.name)
                    o.put("type", s.stringType)
                    o.put("vendor", s.vendor)
                    o.put("version", s.version)
                    o.put("resolution", s.resolution)
                    o.put("power", s.power)
                    arr.put(o)
                }
            }
        } catch (_: Exception) {
        }
        return try {
            JSONObject().put("sensors", arr).toString()
        } catch (_: Exception) {
            "{\"error\":\"json\"}"
        }
    }

    /** 采样请求的传感器：type=accelerometer,gyroscope… */
    private fun sensorSample(ctx: Context, args: List<String>?): String {
        val arr = JSONArray()
        try {
            val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                ?: return JSONObject().put("error", "no sensors").toString()
            val wanted = ArrayList<Sensor>()
            val spec = arg(args, 0)
            if (spec.isEmpty()) {
                sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { wanted.add(it) }
            } else {
                for (t in spec.split(",")) {
                    val type = sensorType(t.trim())
                    if (type >= 0) sm.getDefaultSensor(type)?.let { wanted.add(it) }
                }
            }
            if (wanted.isEmpty()) return JSONObject().put("error", "no sensor").toString()
            // 等第一帧数据：latch 比 Object.wait 干净，回调线程也不需要抢锁。
            val ready = java.util.concurrent.CountDownLatch(1)
            val seen = java.util.concurrent.atomic.AtomicBoolean(false)
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    if (!seen.compareAndSet(false, true)) return
                    try {
                        val o = JSONObject()
                        o.put("name", event.sensor.name)
                        o.put("type", event.sensor.stringType)
                        val values = JSONArray()
                        for (f in event.values) values.put(f.toDouble())
                        o.put("values", values)
                        arr.put(o)
                    } catch (_: Exception) {
                    }
                    ready.countDown()
                    try {
                        sm.unregisterListener(this)
                    } catch (_: Exception) {
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                }
            }
            sm.registerListener(listener, wanted[0], SensorManager.SENSOR_DELAY_NORMAL)
            for (i in 1 until wanted.size) {
                sm.registerListener(listener, wanted[i], SensorManager.SENSOR_DELAY_NORMAL)
            }
            try {
                ready.await(3, java.util.concurrent.TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
            try {
                sm.unregisterListener(listener)
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            return try {
                JSONObject().put("error", e.message ?: "").toString()
            } catch (_: Exception) {
                "{\"error\":\"json\"}"
            }
        }
        return try {
            JSONObject().put("samples", arr).toString()
        } catch (_: Exception) {
            "{\"error\":\"json\"}"
        }
    }

    private fun sensorType(name: String): Int {
        val n = name.lowercase(Locale.US)
        return when {
            n.startsWith("accel") -> Sensor.TYPE_ACCELEROMETER
            n.startsWith("gyro") -> Sensor.TYPE_GYROSCOPE
            n.startsWith("mag") -> Sensor.TYPE_MAGNETIC_FIELD
            n.startsWith("light") -> Sensor.TYPE_LIGHT
            n.startsWith("prox") -> Sensor.TYPE_PROXIMITY
            n.startsWith("press") -> Sensor.TYPE_PRESSURE
            n.startsWith("humid") -> Sensor.TYPE_RELATIVE_HUMIDITY
            n.startsWith("temp") -> Sensor.TYPE_AMBIENT_TEMPERATURE
            n.startsWith("step") -> Sensor.TYPE_STEP_COUNTER
            n.startsWith("grav") -> Sensor.TYPE_GRAVITY
            n.startsWith("linear") -> Sensor.TYPE_LINEAR_ACCELERATION
            else -> -1
        }
    }
}
