package com.mahmoud.cardoctor.diag

/** ما أمكن معرفته عن السيارة من رقم الهيكل: الشركة، وأحياناً سنة تقديرية */
data class CarInfo(val brand: String, val familyPetrol: String, val familyDiesel: String, val year: Int?)

object Vin {
    private class M(val brand: String, val petrol: String, val diesel: String = petrol)

    private val renault = M("رينو Renault", "renault_symbol", "renault_dci")
    private val dacia = M("داسيا Dacia", "renault_dci")
    private val psaP = M("بيجو Peugeot", "peugeot_hdi")
    private val psaC = M("سيتروين Citroen", "peugeot_hdi")
    private val vw = M("فولكسفاغن Volkswagen", "vag")
    private val audi = M("أودي Audi", "vag")
    private val seat = M("سيات Seat", "vag")
    private val skoda = M("سكودا Skoda", "vag")
    private val hyundai = M("هيونداي Hyundai", "hyundai_kia")
    private val kia = M("كيا Kia", "hyundai_kia")
    private val toyota = M("تويوتا Toyota", "toyota")
    private val fiat = M("فيات Fiat", "fiat")
    private val ford = M("فورد Ford", "ford_opel")
    private val opel = M("أوبل Opel", "ford_opel")
    private val nissan = M("نيسان Nissan", "nissan_suzuki")
    private val suzuki = M("سوزوكي Suzuki", "nissan_suzuki")
    private val mercedes = M("مرسيدس Mercedes", "german")
    private val bmw = M("بي إم دبليو BMW", "german")
    private val other = ""

    // أول 3 خانات من رقم الهيكل تحدد الصانع
    private val wmi: Map<String, M> = mapOf(
        "VF1" to renault, "VF2" to renault, "VNV" to renault, "UU1" to dacia, "VF3" to psaP, "VF7" to psaC, "VR3" to psaP, "VR7" to psaC,
        "WVW" to vw, "WV1" to vw, "WV2" to vw, "WVG" to vw, "WAU" to audi, "TRU" to audi, "VSS" to seat, "TMB" to skoda,
        "KMH" to hyundai, "TMA" to hyundai, "NLH" to hyundai, "MAL" to hyundai,
        "KNA" to kia, "KNB" to kia, "KNC" to kia, "KND" to kia, "KNE" to kia, "U5Y" to kia,
        "SB1" to toyota, "NMT" to toyota, "VNK" to toyota, "AHT" to toyota, "MR0" to toyota,
        "ZFA" to fiat, "NM4" to fiat, "WF0" to ford, "NM0" to ford, "W0L" to opel, "W0V" to opel,
        "SJN" to nissan, "VSK" to nissan, "MDH" to nissan, "TSM" to suzuki, "MA3" to suzuki,
        "WDB" to mercedes, "WDC" to mercedes, "WDD" to mercedes, "WDF" to mercedes, "W1K" to mercedes, "W1N" to mercedes,
        "WBA" to bmw, "WBS" to bmw, "WBY" to bmw,
    )

    // صانعون لهم أكثر من رمز يبدأ بالحرفين نفسهما
    private val prefix: Map<String, M> = mapOf("JT" to toyota, "JN" to nissan, "JS" to suzuki)

    private const val YEARS = "ABCDEFGHJKLMNPRSTVWXY123456789"

    fun decode(vin: String, currentYear: Int): CarInfo? {
        if (vin.length != 17) return null
        val m = wmi[vin.substring(0, 3)] ?: prefix[vin.substring(0, 2)] ?: return null
        // الخانة العاشرة لا تعني السنة دائماً في السيارات الأوروبية، لذلك نعرضها للآسيوية فقط
        var year: Int? = null
        if (vin[0] == 'K') {
            val i = YEARS.indexOf(vin[9])
            if (i >= 0) {
                var y = 1980 + i
                while (y + 30 <= currentYear + 1) y += 30
                year = y
            }
        }
        return CarInfo(m.brand + other, m.petrol, m.diesel, year)
    }
}
