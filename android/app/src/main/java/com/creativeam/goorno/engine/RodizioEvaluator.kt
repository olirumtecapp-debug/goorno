package com.creativeam.goorno.engine

import com.creativeam.goorno.model.DriverFinancialConfig
import java.text.Normalizer
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class RodizioMatchType {
    NONE,
    DESTINATION,
    ORIGIN,
    BOTH
}

enum class RodizioRuleApplied {
    RODIZIO_CENTRO_EXPANDIDO,
    LIBERADO_FORA_DA_AREA,
    LIBERADO_FORA_DO_HORARIO,
    LIBERADO_FERIADO_FDS,
    ISENTO,
    DESATIVADO
}

data class RodizioAssessment(
    val isRodizio: Boolean,
    val matchType: RodizioMatchType = RodizioMatchType.NONE,
    val badge: String? = null,
    val message: String? = null,
    val finalDigit: Int? = null,
    val restrictedDayName: String? = null,
    val regraAplicada: RodizioRuleApplied = RodizioRuleApplied.LIBERADO_FORA_DA_AREA,
    val proximoHorarioLiberado: String = "Livre agora",
    val countdownText: String? = null
)

data class RodizioDecision(
    val podeCircular: Boolean,
    val motivo: String,
    val regraAplicada: RodizioRuleApplied,
    val proximoHorarioLiberado: String
)

/**
 * Avaliador Oficial do Rodízio Municipal de Veículos de São Paulo - SP (Capital / CET-SP).
 *
 * Regras oficiais:
 * - Cidade: EXCLUSIVAMENTE São Paulo capital (Centro Expandido / Minianel Viário).
 * - Dias: Segunda a Sexta-feira, EXCETO feriados nacionais e municipais de São Paulo.
 * - Sábado, Domingo e feriados: LIBERADO.
 * - Horários: 07h00 às 10h00 (libera às 10h00) e 17h00 às 20h00 (libera às 20h00).
 * - Finais de placa (último dígito numérico, incluindo Mercosul AAA1B23):
 *   Segunda: 1 e 2 | Terça: 3 e 4 | Quarta: 5 e 6 | Quinta: 7 e 8 | Sexta: 9 e 0.
 * - Multa de referência: R$ 130,16 + 4 pontos na CNH (infração média).
 */
object RodizioEvaluator {

    const val VALOR_MULTA_RODIZIO: Double = 130.16
    const val PONTOS_MULTA_RODIZIO: Int = 4

    private val SP_TIMEZONE: TimeZone = TimeZone.getTimeZone("America/Sao_Paulo")
    private val LEGACY_PLATE_REGEX = Regex("""^[A-Z]{3}-?\d{4}$""")
    private val MERCOSUL_PLATE_REGEX = Regex("""^[A-Z]{3}\d[A-Z]\d{2}$""")

    // Municípios fora de São Paulo capital onde NÃO existe rodízio municipal
    private val NON_SP_CITIES = listOf(
        "santo andre", "sao bernardo", "sao bernardo do campo", "sao caetano", "sao caetano do sul",
        "diadema", "maua", "ribeirao pires", "rio grande da serra", "guarulhos", "osasco",
        "barueri", "carapicuiba", "cotia", "taboao da serra", "embu das artes", "itapecerica da serra",
        "mogi das cruzes", "suzano", "poa", "ferraz de vasconcelos", "itaquaquecetuba", "aruja",
        "santana de parnaiba", "cajamar", "caieiras", "franco da rocha", "francisco morato", "mairipora",
        "campinas", "santos", "sao vicente", "praia grande", "guaruja", "cubatao",
        "jundiai", "sorocaba", "sao jose dos campos", "taubate", "sao paulo" // tratado abaixo via explicitlySaoPaulo
    ).filter { it != "sao paulo" }

    // Bairros e vias exclusivas do ABC / RMSP que a 99/Uber costuma mostrar sem o nome da cidade
    private val EXCLUSIVE_OUTSIDE_SP_MARKERS = listOf(
        "pereira barreto", "baeta neves", "rudge ramos", "jardim do mar", "campestre",
        "ferrazopolis", "demarchi", "alvarenga", "montanhao", "riacho grande",
        "piraporinha", "serraria", "canhema", "jordanopolis", "jardim silvina",
        "santa paula", "ceramica", "barcelona", "utinga", "vila bastos", "vila gilda",
        "vila assuncao", "parque das nacoes", "jd santo andre", "jardim santo andre",
        "cumbica", "gopouva", "pimentas", "pauliceia"
    )

    // Bairros da capital FORA do Centro Expandido / Minianel Viário
    private val OUTSIDE_CENTRO_EXPANDIDO_SP_MARKERS = listOf(
        "itaquera", "aricanduva", "sao mateus", "sao miguel paulista", "itaquim", "grajau",
        "capao redondo", "campo limpo", "tucuruvi", "jacana", "freguesia do o",
        "pirituba", "jaragua", "perus", "cidade tiradentes", "guaianases", "sapopemba",
        "vila matilde", "penha", "cangaiba", "ermelino matarazzo", "artur alvim",
        "parelheiros", "pedreira", "socorro", "interlagos", "cidade dutra",
        "casa verde", "cachoeirinha", "brasilandia", "limao", "santana", "mandaqui",
        "vila maria", "vila guilherme", "jabaquara", "cursino", "sacoma", "saude"
    )

    // Vias oficiais do limite (Minianel Viário) e bairros inequívocos do Centro Expandido de São Paulo
    private val SP_CENTRO_EXPANDIDO_UNAMBIGUOUS = listOf(
        "marginal tiete", "marginal pinheiros",
        "avenida dos bandeirantes", "av dos bandeirantes",
        "afonso d escragnolle taunay", "afonso taunay",
        "maria maluf", "complexo viario maria maluf",
        "presidente tancredo neves", "av presidente tancredo neves", "tancredo neves",
        "juntas provisorias", "rua das juntas provisorias",
        "viaduto grande sao paulo",
        "anhaia mello", "luis inacio de anhaia mello", "luiz inacio de anhaia mello",
        "salim farah maluf", "av salim farah maluf",
        "cipriano siqueira", "aliomar baleeiro", "malvina ferrara samarone",
        "avenida paulista", "av paulista", "23 de maio", "vinte e tres de maio",
        "rubem berta", "roberto marinho", "jornalista roberto marinho",
        "avenida do estado", "av do estado", "radial leste",
        "praca da se", "estacao se", "metro se", "largo da se",
        "bela vista", "consolacao", "republica", "aclimacao", "cambuci", "bom retiro",
        "itaim bibi", "vila olimpia", "cerqueira cesar", "vila madalena", "perdizes",
        "barra funda", "higienopolis", "brooklin", "campo belo", "vila leopoldina",
        "pacaembu", "jardim europa", "jardim america", "jardim paulista",
        "jardim paulistano", "chacara santo antonio", "vila nova conceicao",
        "parque ibirapuera", "ibirapuera"
    )

    // Nomes que existem em várias cidades (ex.: Centro/Paraíso em Santo André) — exigem menção a São Paulo/SP
    private val SP_AMBIGUOUS_CENTER_NAMES = listOf(
        "centro", "paraiso", "ipiranga", "mooca", "lapa", "liberdade", "bras", "pari",
        "santa cecilia", "vila mariana", "santo amaro", "butanta", "sumare",
        "moema", "paulista", "bandeirantes", "santos dumont", "tiradentes",
        "cruzeiro do sul", "jardins", "itaim"
    )

    fun isValidPlate(rawPlate: String?): Boolean {
        if (rawPlate.isNullOrBlank()) return false
        val clean = rawPlate.trim().uppercase(Locale.ROOT).replace(" ", "")
        return LEGACY_PLATE_REGEX.matches(clean) || MERCOSUL_PLATE_REGEX.matches(clean)
    }

    fun extractFinalPlateDigit(rawPlate: String?): Int? {
        if (rawPlate.isNullOrBlank()) return null
        val clean = rawPlate.trim().uppercase(Locale.ROOT).replace(" ", "")
        if (clean.length < 7) return null
        val lastDigitChar = clean.reversed().firstOrNull { it.isDigit() }
        return lastDigitChar?.digitToIntOrNull()
    }

    fun getDayRestrictedDigits(dayOfWeek: Int): List<Int> {
        return when (dayOfWeek) {
            Calendar.MONDAY -> listOf(1, 2)
            Calendar.TUESDAY -> listOf(3, 4)
            Calendar.WEDNESDAY -> listOf(5, 6)
            Calendar.THURSDAY -> listOf(7, 8)
            Calendar.FRIDAY -> listOf(9, 0)
            else -> emptyList()
        }
    }

    fun getDayNameForDigit(digit: Int): String {
        return when (digit) {
            1, 2 -> "Segunda-feira"
            3, 4 -> "Terça-feira"
            5, 6 -> "Quarta-feira"
            7, 8 -> "Quinta-feira"
            9, 0 -> "Sexta-feira"
            else -> ""
        }
    }

    fun isRestrictedHour(calendar: Calendar = nowInSaoPaulo()): Boolean {
        val spCal = toSaoPauloCalendar(calendar)
        val totalMinutes = spCal.get(Calendar.HOUR_OF_DAY) * 60 + spCal.get(Calendar.MINUTE)
        val morningRestricted = totalMinutes in (7 * 60) until (10 * 60)
        val eveningRestricted = totalMinutes in (17 * 60) until (20 * 60)
        return morningRestricted || eveningRestricted
    }

    fun isHolidayInSaoPaulo(calendar: Calendar): Boolean {
        val spCal = toSaoPauloCalendar(calendar)
        val year = spCal.get(Calendar.YEAR)
        val month = spCal.get(Calendar.MONTH) + 1 // 1..12
        val day = spCal.get(Calendar.DAY_OF_MONTH)

        val fixedHolidays = setOf(
            1 to 1,   // Confraternização Universal
            1 to 25,  // Aniversário de São Paulo (Municipal)
            4 to 21,  // Tiradentes
            5 to 1,   // Dia do Trabalho
            7 to 9,   // Revolução Constitucionalista (Estadual SP)
            9 to 7,   // Independência do Brasil
            10 to 12, // Nossa Senhora Aparecida
            11 to 2,  // Finados
            11 to 15, // Proclamação da República
            11 to 20, // Consciência Negra (Nacional / Municipal SP)
            12 to 25  // Natal
        )
        if ((month to day) in fixedHolidays) return true

        // Feriados móveis baseados na Páscoa (Carnaval Seg/Ter, Sexta-Feira Santa, Corpus Christi)
        val easter = computeEasterSunday(year)
        val offsets = listOf(-48, -47, -2, 60)
        for (offset in offsets) {
            val holiday = (easter.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
            if (holiday.get(Calendar.MONTH) + 1 == month && holiday.get(Calendar.DAY_OF_MONTH) == day) {
                return true
            }
        }
        return false
    }

    fun podeCircular(
        placa: String?,
        dataHora: Calendar = nowInSaoPaulo(),
        origem: String? = null,
        destino: String? = null,
        isento: Boolean = false,
        isMoto: Boolean = false
    ): RodizioDecision {
        val config = DriverFinancialConfig(
            vehiclePlate = placa.orEmpty(),
            rodizioAlertEnabled = true,
            rodizioExempt = isento
        )
        if (isMoto) {
            return RodizioDecision(
                podeCircular = true,
                motivo = "Motos são isentas do rodízio municipal de SP.",
                regraAplicada = RodizioRuleApplied.ISENTO,
                proximoHorarioLiberado = "Livre agora"
            )
        }
        val assessment = evaluate(origem, destino, config, dataHora)
        return RodizioDecision(
            podeCircular = !assessment.isRodizio,
            motivo = assessment.message ?: "Você está fora do Centro Expandido — rodízio não se aplica.",
            regraAplicada = assessment.regraAplicada,
            proximoHorarioLiberado = assessment.proximoHorarioLiberado
        )
    }

    fun evaluate(
        originAddress: String?,
        destinationAddress: String?,
        config: DriverFinancialConfig,
        calendar: Calendar = nowInSaoPaulo()
    ): RodizioAssessment {
        if (!config.rodizioAlertEnabled) {
            return RodizioAssessment(
                isRodizio = false,
                regraAplicada = RodizioRuleApplied.DESATIVADO,
                proximoHorarioLiberado = "Livre agora"
            )
        }

        val plateDigit = extractFinalPlateDigit(config.vehiclePlate)
            ?: return RodizioAssessment(
                isRodizio = false,
                regraAplicada = RodizioRuleApplied.LIBERADO_FORA_DA_AREA,
                proximoHorarioLiberado = "Livre agora"
            )

        val dayName = getDayNameForDigit(plateDigit)

        if (config.rodizioExempt) {
            return RodizioAssessment(
                isRodizio = false,
                finalDigit = plateDigit,
                restrictedDayName = dayName,
                regraAplicada = RodizioRuleApplied.ISENTO,
                message = "Isento — leve o comprovante",
                proximoHorarioLiberado = "Livre agora"
            )
        }

        val spCal = toSaoPauloCalendar(calendar)
        val dayOfWeek = spCal.get(Calendar.DAY_OF_WEEK)
        val restrictedDigitsToday = getDayRestrictedDigits(dayOfWeek)

        if (dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY || isHolidayInSaoPaulo(spCal)) {
            return RodizioAssessment(
                isRodizio = false,
                finalDigit = plateDigit,
                restrictedDayName = dayName,
                regraAplicada = RodizioRuleApplied.LIBERADO_FERIADO_FDS,
                message = "Liberado — fim de semana ou feriado.",
                proximoHorarioLiberado = "Livre agora"
            )
        }

        if (!restrictedDigitsToday.contains(plateDigit)) {
            return RodizioAssessment(
                isRodizio = false,
                finalDigit = plateDigit,
                restrictedDayName = dayName,
                regraAplicada = RodizioRuleApplied.LIBERADO_FORA_DO_HORARIO,
                proximoHorarioLiberado = "Livre agora"
            )
        }

        if (!isRestrictedHour(spCal)) {
            return RodizioAssessment(
                isRodizio = false,
                finalDigit = plateDigit,
                restrictedDayName = dayName,
                regraAplicada = RodizioRuleApplied.LIBERADO_FORA_DO_HORARIO,
                message = "Liberado — fora do horário de rodízio (07h-10h e 17h-20h).",
                proximoHorarioLiberado = "Livre agora"
            )
        }

        val normOrigin = normalizeText(originAddress.orEmpty())
        val normDest = normalizeText(destinationAddress.orEmpty())

        val originOutsideMarker = hasExternalCityOrAbcMarker(normOrigin)
        val destOutsideMarker = hasExternalCityOrAbcMarker(normDest)

        val destInZone = isLocationInSpRodizioZone(normDest, companionHasOutsideMarker = originOutsideMarker)
        val originInZone = isLocationInSpRodizioZone(normOrigin, companionHasOutsideMarker = destOutsideMarker)

        if (!destInZone && !originInZone) {
            return RodizioAssessment(
                isRodizio = false,
                finalDigit = plateDigit,
                restrictedDayName = dayName,
                regraAplicada = RodizioRuleApplied.LIBERADO_FORA_DA_AREA,
                message = "Você está fora do Centro Expandido — rodízio não se aplica.",
                proximoHorarioLiberado = "Livre agora"
            )
        }

        val matchType = when {
            destInZone && originInZone -> RodizioMatchType.BOTH
            destInZone -> RodizioMatchType.DESTINATION
            else -> RodizioMatchType.ORIGIN
        }

        val badge = when (matchType) {
            RodizioMatchType.DESTINATION -> "RODÍZIO NO DESTINO"
            RodizioMatchType.ORIGIN -> "RODÍZIO NA ORIGEM"
            RodizioMatchType.BOTH -> "RODÍZIO SP"
            RodizioMatchType.NONE -> null
        }

        val totalMinutes = spCal.get(Calendar.HOUR_OF_DAY) * 60 + spCal.get(Calendar.MINUTE)
        val endMinutes = if (totalMinutes < 10 * 60) 10 * 60 else 20 * 60
        val nextFree = if (totalMinutes < 10 * 60) "10:00" else "20:00"
        val remainingMin = (endMinutes - totalMinutes).coerceAtLeast(1)
        val remH = remainingMin / 60
        val remM = remainingMin % 60
        val countdown = if (remH > 0) "Falta ${remH}h ${remM}min para liberar" else "Falta ${remM}min para liberar"
        val multaStr = String.format(Locale.forLanguageTag("pt-BR"), "%.2f", VALOR_MULTA_RODIZIO)

        val whereText = when (matchType) {
            RodizioMatchType.DESTINATION -> "Destino no Centro Expandido de SP"
            RodizioMatchType.ORIGIN -> "Embarque no Centro Expandido de SP"
            RodizioMatchType.BOTH -> "Origem e Destino no Centro Expandido de SP"
            RodizioMatchType.NONE -> ""
        }

        val message = "⚠️ Você não pode circular no Centro Expandido agora ($whereText, placa final $plateDigit). $countdown (libera às $nextFree). Multa: R$ $multaStr (${PONTOS_MULTA_RODIZIO} pts CNH)."

        return RodizioAssessment(
            isRodizio = true,
            matchType = matchType,
            badge = badge,
            message = message,
            finalDigit = plateDigit,
            restrictedDayName = dayName,
            regraAplicada = RodizioRuleApplied.RODIZIO_CENTRO_EXPANDIDO,
            proximoHorarioLiberado = nextFree,
            countdownText = countdown
        )
    }

    private fun hasExternalCityOrAbcMarker(normalizedAddress: String): Boolean {
        if (normalizedAddress.isBlank()) return false
        if (Regex("""\bsao paulo\b""").containsMatchIn(normalizedAddress)) return false
        for (city in NON_SP_CITIES) {
            if (Regex("""\b${Regex.escape(city)}\b""").containsMatchIn(normalizedAddress)) return true
        }
        for (marker in EXCLUSIVE_OUTSIDE_SP_MARKERS) {
            if (Regex("""\b${Regex.escape(marker)}\b""").containsMatchIn(normalizedAddress)) return true
        }
        return false
    }

    private fun isLocationInSpRodizioZone(
        normalizedAddress: String,
        companionHasOutsideMarker: Boolean = false
    ): Boolean {
        if (normalizedAddress.length < 3) return false

        val explicitlySaoPaulo = Regex("""\bsao paulo\b""").containsMatchIn(normalizedAddress) ||
            Regex("""\bsp\b""").containsMatchIn(normalizedAddress)

        // 1. Se cita município diferente de São Paulo (Santo André, São Bernardo, etc.) sem ser São Paulo capital: nunca é rodízio.
        if (!Regex("""\bsao paulo\b""").containsMatchIn(normalizedAddress)) {
            for (city in NON_SP_CITIES) {
                if (Regex("""\b${Regex.escape(city)}\b""").containsMatchIn(normalizedAddress)) {
                    return false
                }
            }
            for (marker in EXCLUSIVE_OUTSIDE_SP_MARKERS) {
                if (Regex("""\b${Regex.escape(marker)}\b""").containsMatchIn(normalizedAddress)) {
                    return false
                }
            }
        }

        // 2. Se for um bairro claramente FORA do Centro Expandido na capital (ex: Itaquera, Santana, Jabaquara, etc.)
        val hasUnambiguousMinianel = SP_CENTRO_EXPANDIDO_UNAMBIGUOUS.any { kw ->
            val normKw = normalizeText(kw)
            Regex("""\b${Regex.escape(normKw)}\b""").containsMatchIn(normalizedAddress)
        }
        if (hasUnambiguousMinianel) return true

        for (outsideSp in OUTSIDE_CENTRO_EXPANDIDO_SP_MARKERS) {
            if (Regex("""\b${Regex.escape(outsideSp)}\b""").containsMatchIn(normalizedAddress)) {
                return false
            }
        }

        // 3. Nomes ambíguos (ex: "Centro", "Paraíso", "Ipiranga", "Paulista") só disparam se o endereço mencionar São Paulo/SP
        // E o endereço parceiro da mesma corrida não indicar que a corrida é local no ABC/RMSP.
        if (explicitlySaoPaulo && !companionHasOutsideMarker) {
            for (amb in SP_AMBIGUOUS_CENTER_NAMES) {
                if (Regex("""\b${Regex.escape(amb)}\b""").containsMatchIn(normalizedAddress)) {
                    return true
                }
            }
        }

        return false
    }

    private fun nowInSaoPaulo(): Calendar = Calendar.getInstance(SP_TIMEZONE)

    private fun toSaoPauloCalendar(calendar: Calendar): Calendar {
        if (calendar.timeZone.id == SP_TIMEZONE.id) return calendar
        return (calendar.clone() as Calendar).apply { timeZone = SP_TIMEZONE }
    }

    private fun computeEasterSunday(year: Int): Calendar {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31 // 3=Mar, 4=Apr
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return Calendar.getInstance(SP_TIMEZONE).apply {
            set(year, month - 1, day, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    private fun normalizeText(input: String): String {
        val nfd = Normalizer.normalize(input.lowercase(Locale.getDefault()), Normalizer.Form.NFD)
        return nfd.replace(Regex("""\p{InCombiningDiacriticalMarks}+"""), "")
            .replace(Regex("""[^a-z0-9\s]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
