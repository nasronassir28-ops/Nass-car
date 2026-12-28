package com.mahmoud.cardoctor.obd

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** قناة اتصال بقطعة ELM327: حقيقية (بلوتوث) أو محاكاة. */
interface Transport {
    suspend fun open()
    /** يرسل أمراً ويعيد الردّ كاملاً حتى علامة الجاهزية «>» (بلا العلامة). */
    suspend fun send(cmd: String): String
    fun close()
}

class BluetoothTransport(private val device: BluetoothDevice) : Transport {
    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    @SuppressLint("MissingPermission")
    override suspend fun open() = withContext(Dispatchers.IO) {
        val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
        var s: BluetoothSocket? = null
        try {
            s = device.createRfcommSocketToServiceRecord(uuid)
            s.connect()
        } catch (e: Exception) {
            // بعض القطع تحتاج المنفذ 1 مباشرة
            runCatching { s?.close() }
            val m = device.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
            s = m.invoke(device, 1) as BluetoothSocket
            s.connect()
        }
        socket = s
        input = s!!.inputStream
        output = s.outputStream
    }

    override suspend fun send(cmd: String): String = withContext(Dispatchers.IO) {
        val o = output ?: throw java.io.IOException("غير متصل")
        val i = input ?: throw java.io.IOException("غير متصل")
        // نفرغ أي بقايا قديمة قبل الإرسال
        while (i.available() > 0) i.read()
        o.write((cmd + "\r").toByteArray())
        o.flush()
        val sb = StringBuilder()
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < 12000) {
            if (i.available() > 0) {
                val c = i.read()
                if (c < 0) break
                if (c.toChar() == '>') return@withContext sb.toString()
                sb.append(c.toChar())
            } else delay(15)
        }
        throw java.io.IOException("انتهت مهلة الردّ على «$cmd»")
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }
}

/** قطعة ELM327 التي تعمل بالواي فاي (العنوان المعتاد 192.168.0.10 والمنفذ 35000). */
class WifiTransport(private val context: Context, private val host: String, private val port: Int) : Transport {
    private var socket: Socket? = null

    override suspend fun open() = withContext(Dispatchers.IO) {
        // شبكة القطعة بلا إنترنت، فنربط الاتصال بالواي فاي حتى لا يذهب عبر بيانات الهاتف
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        @Suppress("DEPRECATION")
        val wifi = cm.allNetworks.firstOrNull { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true }
        val s = wifi?.socketFactory?.createSocket() ?: Socket()
        s.connect(InetSocketAddress(host, port), 6000)
        s.soTimeout = 12000
        socket = s
    }

    override suspend fun send(cmd: String): String = withContext(Dispatchers.IO) {
        val s = socket ?: throw java.io.IOException("غير متصل")
        val i = s.getInputStream()
        while (i.available() > 0) i.read()
        s.getOutputStream().write((cmd + "\r").toByteArray())
        s.getOutputStream().flush()
        val sb = StringBuilder()
        while (true) {
            val c = i.read()
            if (c < 0) throw java.io.IOException("انقطع الاتصال بالقطعة")
            if (c.toChar() == '>') break
            sb.append(c.toChar())
        }
        sb.toString()
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }
}
