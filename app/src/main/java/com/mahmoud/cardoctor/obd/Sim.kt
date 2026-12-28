package com.mahmoud.cardoctor.obd

import kotlinx.coroutines.delay
import kotlin.math.sin

/** سيارة وهمية لتجربة التطبيق بلا قطعة ولا سيارة. */
class SimTransport : Transport {
    private var t0 = 0L
    private var cleared = false

    override suspend fun open() { t0 = System.currentTimeMillis(); delay(500) }

    override suspend fun send(cmd: String): String {
        delay(40)
        val s = (System.currentTimeMillis() - t0) / 1000.0
        val c = cmd.trim().uppercase()
        fun hex2(v: Int) = "%02X".format(v.coerceIn(0, 255))
        fun hex4(v: Int) = "%04X".format(v.coerceIn(0, 65535))
        return when {
            c == "ATZ" -> "ELM327 v1.5"
            c.startsWith("AT") && c != "ATDPN" -> "OK"
            c == "ATDPN" -> "A6"
            c == "0100" -> "41 00 BE 3F A8 13"
            c == "010C" -> "41 0C " + hex4((2400 + 900 * sin(s / 3)).toInt() * 4).chunked(2).joinToString(" ")
            c == "010D" -> "41 0D " + hex2((52 + 20 * sin(s / 5)).toInt())
            c == "0105" -> "41 05 " + hex2(90 + 40)
            c == "010F" -> "41 0F " + hex2(35 + 40)
            c == "0104" -> "41 04 " + hex2((30 + 15 * sin(s / 2)).toInt() * 255 / 100)
            c == "0111" -> "41 11 " + hex2((18 + 8 * sin(s / 2)).toInt() * 255 / 100)
            c == "010B" -> "41 0B " + hex2(36)
            c == "0110" -> "41 10 " + hex4((650 + 200 * sin(s / 3)).toInt()).chunked(2).joinToString(" ")
            c == "0142" -> "41 42 " + hex4(13800).chunked(2).joinToString(" ")
            c == "0106" -> "41 06 " + hex2((128 + 6 * sin(s)).toInt())
            c == "0107" -> "41 07 " + hex2(143)
            c == "010E" -> "41 0E " + hex2(148)
            c == "0114" -> "41 14 " + hex2((90 + 8 * sin(s / 4)).toInt()) + " FF"
            c == "0115" -> "41 15 " + hex2(130) + " FF"
            c == "0151" -> "41 51 01"
            c == "0101" -> if (cleared) "41 01 00 07 E5 E5" else "41 01 82 07 E5 00"
            c == "0902" -> "014\r0: 49 02 01 56 46 31\r1: 4C 42 30 44 30 35 33\r2: 34 35 36 37 38 39 30"
            c == "0A" -> "4A 00"
            c == "020200" -> if (cleared) "42 02 00 00 00" else "42 02 00 03 01"
            c == "020C00" -> "42 0C 00 0C 80"
            c == "020D00" -> "42 0D 00 00"
            c == "020500" -> "42 05 00 82"
            c == "020400" -> "42 04 00 50"
            c == "020600" -> "42 06 00 8A"
            c == "020700" -> "42 07 00 8F"
            c == "012F" -> "41 2F " + hex2(255 * 62 / 100)
            c == "03" -> if (cleared) "43 00" else "43 02 01 33 03 01"
            c == "07" -> if (cleared) "47 00" else "47 01 01 71"
            c == "04" -> { cleared = true; "44" }
            else -> "NO DATA"
        }
    }

    override fun close() {}
}
