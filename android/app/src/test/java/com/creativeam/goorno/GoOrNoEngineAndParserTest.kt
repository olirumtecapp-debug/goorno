package com.creativeam.goorno

import com.creativeam.goorno.engine.FinancialEngine
import com.creativeam.goorno.model.*
import com.creativeam.goorno.reader.BrazilianOfferParser
import com.creativeam.goorno.reader.ninetynine.NinetyNineOfferReader
import com.creativeam.goorno.reader.uber.UberOfferReader
import org.junit.Assert.*
import org.junit.Test

/**
 * Suíte completa de Testes Automatizados JUnit 4 exigida nas Seções 5.4 e 10,
 * incluindo o teste exato do print real da 99 Motorista e leitura de múltiplas viagens simultâneas.
 */
class GoOrNoEngineAndParserTest {

    // 1. EXEMPLO DE REFERÊNCIA OBRIGATÓRIO DA SEÇÃO 5.4:
    // Oferta: R$ 18,00 | Distância: 8 km | Duração: 24 minutos
    // Esperado: Ganho bruto/km = R$ 2,25/km | Ganho bruto/hora = R$ 45,00/h
    @Test
    fun `test section 5_4 reference example 18 reais 8 km 24 min`() {
        val offer = StandardRideOffer(
            offerId = "ref-5-4",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(18.00),
            totalDistanceKmField = ExtractedField.Present(8.0),
            totalDurationMinField = ExtractedField.Present(24),
            confidenceScore = 0.95
        )

        val config = DriverFinancialConfig(
            fuelConsumptionKmPerLiter = 10.0,
            fuelPricePerLiter = 6.00,
            maintenanceCostPerKm = 0.25,
            fixedExtraCostPerRide = 0.0,
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00
        )

        val result = FinancialEngine.evaluate(offer, config)

        assertEquals(2.25, result.grossPerKm!!, 0.001)
        assertEquals(45.00, result.grossPerHour!!, 0.001)
        assertEquals(6.80, result.estimatedTotalCost!!, 0.001)
        assertEquals(11.20, result.estimatedNetProfit!!, 0.001)
        assertEquals(TrafficLightVerdict.GREEN, result.verdict)
    }

    // 2. TESTE EXATO DO PRINT REAL DA 99 MOTORISTA ENVIADO PELO USUÁRIO
    @Test
    fun `test real 99 screenshot format with R8_10 R2_18_per_km and displacement bonus`() {
        val real99ScreenNodes = listOf(
            "Pgto. no app",
            "R$8,10 ⚡1,1x R$2,18/km",
            "R$1,16 por deslocamento incl.",
            "4,82 · 211 corridas",
            "Perfil Essencial",
            "5 min (1,2 km)",
            "Rua Antônio Zanetti, 84, Jardim Las Vegas",
            "6 min (2,5 km)",
            "Rua Solimões, 534, Vila Cecilia Maria"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(real99ScreenNodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(8.10, offer.offeredPrice!!, 0.001)
        assertEquals(1.2, offer.pickupDistanceKm!!, 0.001)
        assertEquals(2.5, offer.tripDistanceKm!!, 0.001)
        assertEquals(3.7, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(11, eval.totalConsideredDurationMin)
        assertEquals(2.19, eval.grossPerKm!!, 0.01)
        assertEquals("Rua Antônio Zanetti, 84, Jardim Las Vegas", offer.originAddress)
        assertEquals("Rua Solimões, 534, Vila Cecilia Maria", offer.destinationAddress)
    }

    // 3. TESTE DE MÚLTIPLAS VIAGENS SIMULTÂNEAS NA TELA DA 99 (LISTA DE OFERTAS)
    @Test
    fun `test multiple simultaneous offers on 99 screen`() {
        val multiOfferNodes = listOf(
            "Pgto. no app",
            "R$8,10 ⚡1,1x",
            "R$2,18/km",
            "R$1,16 por deslocamento incl.",
            "5 min (1,2 km)",
            "Rua Antônio Zanetti, 84, Jardim Las Vegas",
            "6 min (2,5 km)",
            "Rua Solimões, 534, Vila Cecilia Maria",
            "Pgto. no app",
            "R$15,40",
            "R$1,54/km",
            "4 min (1,5 km)",
            "Av. Goiás, 1200, São Caetano do Sul",
            "16 min (8,5 km)",
            "Terminal Sacomã, São Paulo"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(multiOfferNodes)
        assertEquals(2, offers.size)

        assertEquals(8.10, offers[0].offeredPrice!!, 0.001)
        assertEquals("Rua Antônio Zanetti, 84, Jardim Las Vegas", offers[0].originAddress)
        assertEquals("Rua Solimões, 534, Vila Cecilia Maria", offers[0].destinationAddress)

        assertEquals(15.40, offers[1].offeredPrice!!, 0.001)
        assertEquals("Av. Goiás, 1200, São Caetano do Sul", offers[1].originAddress)
        assertEquals("Terminal Sacomã, São Paulo", offers[1].destinationAddress)
    }

    // 4. CONVERSÃO DE MOEDA BRASILEIRA
    @Test
    fun `test brazilian currency parsing`() {
        assertEquals(12.50, BrazilianOfferParser.parseCurrencyBr("R$ 12,50").valueOrNull()!!, 0.001)
        assertEquals(1250.00, BrazilianOfferParser.parseCurrencyBr("R$ 1.250,00").valueOrNull()!!, 0.001)
        assertEquals(18.00, BrazilianOfferParser.parseCurrencyBr("R$18,00").valueOrNull()!!, 0.001)
        assertTrue(BrazilianOfferParser.parseCurrencyBr("Texto sem valor").isMissing)
    }

    // 5. INTERPRETAÇÃO DE QUILÔMETROS E MINUTOS
    @Test
    fun `test distance km and duration minutes parsing`() {
        assertEquals(3.8, BrazilianOfferParser.parseDistanceKm("3,8 km até o local").valueOrNull()!!, 0.001)
        assertEquals(12.0, BrazilianOfferParser.parseDistanceKm("Viagem de 12 km").valueOrNull()!!, 0.001)
        assertEquals(14, BrazilianOfferParser.parseDurationMinutes("14 min").valueOrNull())
        assertEquals(75, BrazilianOfferParser.parseDurationMinutes("1 h 15 min").valueOrNull())
        assertEquals(79, BrazilianOfferParser.parseDurationMinutes("1 h e 19 min").valueOrNull())
        assertEquals(60, BrazilianOfferParser.parseDurationMinutes("1 h").valueOrNull())
    }

    // 5b. TESTE DO CENÁRIO REAL DA IMAGEM 3 (99: 9 MIN 3,2 KM + 14 MIN 5 KM = 23 MIN E 8,2 KM)
    @Test
    fun `test real image 3 99 scenario R12_40 with 9 min 3_2 km and 14 min 5 km`() {
        val image3Nodes = listOf(
            "Pgto. no app",
            "R$ 12,40",
            "99Pop",
            "(9 min 3,2 km) Rua Ingá, 15, Jardim Las Vegas",
            "(14 min 5 km) Rua Gen. Glicério, 200, Centro",
            "Escolher"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(image3Nodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(12.40, offer.offeredPrice!!, 0.001)
        assertEquals(3.2, offer.pickupDistanceKm!!, 0.001)
        assertEquals(5.0, offer.tripDistanceKm!!, 0.001)
        assertEquals(8.2, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(23, eval.totalConsideredDurationMin)
        // R$ 12.40 / 8.2 km = R$ 1.51/km
        assertEquals(1.51, eval.grossPerKm!!, 0.01)
        // R$ 12.40 / (23/60 h) = R$ 32.35/h (NUNCA R$ 83/h!)
        assertEquals(32.35, eval.grossPerHour!!, 0.05)
    }

    // 5c. TESTE DO CENÁRIO REAL DA IMAGEM 4 (UBER: 5 MIN 1,5 KM + 1 H E 19 MIN 28,3 KM = 84 MIN E 29,8 KM)
    @Test
    fun `test real image 4 uber scenario R52_32 with 5 min 1_5 km and 1 h e 19 min 28_3 km`() {
        val image4Nodes = listOf(
            "UberX",
            "R$ 52,32",
            "5 min (1.5 km)",
            "1 h",
            "e",
            "19 min (28.3 km)",
            "Av. Dom Pedro I, 500",
            "Rodovia dos Imigrantes, km 30",
            "Aceitar"
        )

        val offer = UberOfferReader.parseScreenNodes(image4Nodes)
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(52.32, offer.offeredPrice!!, 0.001)
        assertEquals(1.5, offer.pickupDistanceKm!!, 0.001)
        assertEquals(28.3, offer.tripDistanceKm!!, 0.001)
        assertEquals(29.8, eval.totalConsideredDistanceKm!!, 0.001)
        // 5 min + 79 min (1 h e 19 min) = 84 min (NUNCA 24 min!)
        assertEquals(84, eval.totalConsideredDurationMin)
        // R$ 52.32 / 29.8 km = R$ 1.76/km
        assertEquals(1.76, eval.grossPerKm!!, 0.01)
        // R$ 52.32 / (84/60 h = 1.4h) = R$ 37.37/h (NUNCA R$ 131/h!)
        assertEquals(37.37, eval.grossPerHour!!, 0.05)
    }

    // 6. SOMA DE EMBARQUE + VIAGEM SEM DUPLICAR E EXTRAÇÃO DE ORIGEM/DESTINO
    @Test
    fun `test uber reader pickup plus trip distance and street view addresses`() {
        val nodes = listOf(
            "UberX",
            "R$ 25,00",
            "2,0 km",
            "8,0 km",
            "5 min",
            "15 min",
            "Origem: Av. Paulista, 1000 - São Paulo",
            "Destino: Rua Augusta, 500 - São Paulo",
            "Aceitar"
        )
        val offer = UberOfferReader.parseScreenNodes(nodes)
        val result = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(10.0, result.totalConsideredDistanceKm!!, 0.001)
        assertEquals(20, result.totalConsideredDurationMin)
        assertEquals(2.50, result.grossPerKm!!, 0.001)
        assertEquals(75.00, result.grossPerHour!!, 0.001)
        assertEquals("Av. Paulista, 1000 - São Paulo", offer.originAddress)
        assertEquals("Rua Augusta, 500 - São Paulo", offer.destinationAddress)
    }

    // 7. CLASSIFICAÇÃO POR SEMÁFORO (VERDE, AMARELO, VERMELHO)
    @Test
    fun `test traffic light green yellow and red classifications`() {
        val config = DriverFinancialConfig(
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00,
            yellowToleranceRatio = 0.80,
            requireGrossPerKm = true,
            requireGrossPerHour = true
        )

        val yellowOffer = StandardRideOffer(
            offerId = "y1",
            sourceApp = SourceApp.NINETY_NINE_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(17.00),
            totalDistanceKmField = ExtractedField.Present(10.0),
            totalDurationMinField = ExtractedField.Present(20),
            confidenceScore = 0.95
        )
        assertEquals(TrafficLightVerdict.YELLOW, FinancialEngine.evaluate(yellowOffer, config).verdict)

        val redOffer = yellowOffer.copy(
            offerId = "r1",
            offeredPriceField = ExtractedField.Present(12.00),
            totalDurationMinField = ExtractedField.Present(30)
        )
        assertEquals(TrafficLightVerdict.RED, FinancialEngine.evaluate(redOffer, config).verdict)
    }

    // 8. CAMPOS AUSENTES E VALORES INVÁLIDOS (DIVISÃO POR ZERO)
    @Test
    fun `test missing fields and zero division protection return gray neutral`() {
        val config = DriverFinancialConfig()

        val missingPriceOffer = StandardRideOffer(
            offerId = "m1",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Missing,
            totalDistanceKmField = ExtractedField.Present(5.0),
            totalDurationMinField = ExtractedField.Present(12)
        )
        assertEquals(TrafficLightVerdict.GRAY_NEUTRAL, FinancialEngine.evaluate(missingPriceOffer, config).verdict)

        val zeroDistanceOffer = missingPriceOffer.copy(
            offerId = "z1",
            offeredPriceField = ExtractedField.Present(15.0),
            totalDistanceKmField = ExtractedField.Present(0.0),
            totalDurationMinField = ExtractedField.Present(0)
        )
        assertEquals(TrafficLightVerdict.GRAY_NEUTRAL, FinancialEngine.evaluate(zeroDistanceOffer, config).verdict)
    }

    // 9. CONFIANÇA INSUFICIENTE E DISTÂNCIAS INCONSISTENTES
    @Test
    fun `test low confidence and inconsistent distance duration return gray neutral`() {
        val config = DriverFinancialConfig(minConfidenceThreshold = 0.70)

        val lowConfidenceOffer = StandardRideOffer(
            offerId = "lc1",
            sourceApp = SourceApp.NINETY_NINE_DRIVER,
            captureMethod = CaptureMethod.OCR,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(22.0),
            totalDistanceKmField = ExtractedField.Present(8.0),
            totalDurationMinField = ExtractedField.Present(18),
            confidenceScore = 0.45
        )
        assertEquals(TrafficLightVerdict.GRAY_NEUTRAL, FinancialEngine.evaluate(lowConfidenceOffer, config).verdict)

        val inconsistentNodes = listOf("99Pop", "R$ 30,00", "95,0 km", "4 min", "Aceitar")
        val inconsistentOffer = NinetyNineOfferReader.parseScreenNodes(inconsistentNodes)
        assertTrue(inconsistentOffer.hasFieldConflict)
        assertEquals(TrafficLightVerdict.GRAY_NEUTRAL, FinancialEngine.evaluate(inconsistentOffer, config).verdict)
    }

    // 10. LEITURAS DUPLICADAS E ATUALIZAÇÃO DE OFERTA
    @Test
    fun `test duplicate offer detection and dynamic price update`() {
        val nodes1 = listOf("UberX", "R$ 20,00", "2,0 km", "6,0 km", "5 min", "15 min", "Aceitar")
        val offer1 = UberOfferReader.parseScreenNodes(nodes1, timestampMillis = 10_000L)
        val offer1Duplicate = UberOfferReader.parseScreenNodes(nodes1, timestampMillis = 11_000L)

        assertEquals(
            BrazilianOfferParser.DuplicateCheckResult.EXACT_DUPLICATE,
            BrazilianOfferParser.isSameOrUpdatedOffer(offer1, offer1Duplicate)
        )

        val nodesUpdated = listOf("UberX", "R$ 24,50", "2,0 km", "6,0 km", "5 min", "15 min", "Aceitar")
        val offerUpdated = UberOfferReader.parseScreenNodes(nodesUpdated, timestampMillis = 13_000L)
        assertEquals(
            BrazilianOfferParser.DuplicateCheckResult.UPDATED_OFFER,
            BrazilianOfferParser.isSameOrUpdatedOffer(offer1, offerUpdated)
        )
    }

    // 11. TESTE DE NÓS FRAGMENTADOS DA ÁRVORE DE ACESSIBILIDADE DA 99 ("R$" separado de "8,10")
    @Test
    fun `test fragmented 99 accessibility nodes with standalone R_dollar and split km min`() {
        val fragmentedNodes = listOf(
            "Pgto. no app",
            "R$",
            "8,10",
            "⚡1,1x",
            "R$2,18/km",
            "R$1,16 por deslocamento incl.",
            "5",
            "min",
            "(1,2",
            "km)",
            "Rua Antônio Zanetti, 84, Jardim Las Vegas",
            "6",
            "min",
            "(2,5",
            "km)",
            "Rua Solimões, 534, Vila Cecilia Maria"
        )
        val normalized = BrazilianOfferParser.normalizeFragmentedNodes(fragmentedNodes)
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(normalized)
        assertEquals(1, offers.size)
        val offer = offers.first()
        assertEquals(8.10, offer.offeredPrice!!, 0.001)
        assertEquals(1.2, offer.pickupDistanceKm!!, 0.001)
        assertEquals(2.5, offer.tripDistanceKm!!, 0.001)
        assertEquals(5, offer.pickupDurationMin)
        assertEquals(6, offer.tripDurationMin)
        assertEquals("Rua Antônio Zanetti, 84, Jardim Las Vegas", offer.originAddress)
        assertEquals("Rua Solimões, 534, Vila Cecilia Maria", offer.destinationAddress)
    }

    // 12. TESTE EXATO DO PRINT 1 ENVIADO PELO MOTORISTA: TELA "SOLICITAÇÕES" DA 99 ("Pop Nova", "(6 min 1,3 km) Rua dos Vianas...")
    @Test
    fun `test 99 solicitacoes list card with inline parentheses duration km and wrapped street`() {
        val solicitacoesLines = listOf(
            "Solicitações",
            "Escolha uma",
            "Km até o embarque",
            "Pop Nova",
            "R$11,50 x1,5 R$3,18/km",
            "4,88 · 33 corridas · Perfil Essencial",
            "(6 min 1,3 km) Rua dos Vianas, 1545,",
            "Baeta Neves",
            "(7 min 2,3 km) Rua Américo Vieira",
            "de Souza, 72, Vila Industrial",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(solicitacoesLines)
        assertEquals(1, offers.size)
        val offer = offers.first()
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(11.50, offer.offeredPrice!!, 0.001)
        assertEquals(1.3, offer.pickupDistanceKm!!, 0.001)
        assertEquals(2.3, offer.tripDistanceKm!!, 0.001)
        assertEquals(3.6, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(13, eval.totalConsideredDurationMin)
        assertEquals("Rua dos Vianas, 1545, Baeta Neves", offer.originAddress)
        assertEquals("Rua Américo Vieira de Souza, 72, Vila Industrial", offer.destinationAddress)
    }

    // 13. TESTE EXATO DO PRINT 2 ENVIADO PELO MOTORISTA: TELA DE MAPA/CHAMADA COM METROS ("3 min (459 m)" + "9 min (3 km)")
    @Test
    fun `test 99 map detail and ringing screen with meters 459m plus 3km`() {
        val mapDetailLines = listOf(
            "R$11,50 ⚡1,5x",
            "R$3,37/km",
            "Alta demanda no destino",
            "R$1,16 por deslocamento incl.",
            "4,89 · 925 corridas",
            "Perfil Premium",
            "3 min (459 m)",
            "Rua Itapiruna, 193, Jardim Petroni",
            "9 min (3 km)",
            "Rua Estr. dos Vianas, 321 , Sítio dos",
            "Vianas"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(mapDetailLines)
        assertEquals(1, offers.size)
        val offer = offers.first()
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(11.50, offer.offeredPrice!!, 0.001)
        assertEquals(0.459, offer.pickupDistanceKm!!, 0.001)
        assertEquals(3.0, offer.tripDistanceKm!!, 0.001)
        assertEquals(3.459, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(12, eval.totalConsideredDurationMin)
        assertEquals("Rua Itapiruna, 193, Jardim Petroni", offer.originAddress)
        assertEquals("Rua Estr. dos Vianas, 321 , Sítio dos Vianas", offer.destinationAddress)
    }

    // 14. TESTE EXATO DO PRINT REAL DO "RADAR DE VIAGENS" DA UBER ENVIADO PELO MOTORISTA
    @Test
    fun `test uber radar de viagens screenshot with map noise surge included and dot decimals`() {
        val uberRadarNodes = listOf(
            "R$ 6,25",
            "5 min",
            "Radar de viagens",
            "UberX",
            "R$ 15,84",
            "R$1,44/km aprox.",
            "★ 4,97 (595)",
            "Verificado",
            "+R$ 1,00 incluído",
            "8 min (3.2 km)",
            "Av. Armando Ítalo Setti, Baeta",
            "Neves, São Bernardo do Campo",
            "20 minutos (7.8 km)",
            "Travessa Salvador, 40, Canhema,",
            "Diadema",
            "Selecionar"
        )

        val offers = UberOfferReader.parseMultipleOffersFromScreen(uberRadarNodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        assertEquals(15.84, offer.offeredPrice!!, 0.001)
        assertEquals(3.2, offer.pickupDistanceKm!!, 0.001)
        assertEquals(7.8, offer.tripDistanceKm!!, 0.001)
        assertEquals(11.0, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(28, eval.totalConsideredDurationMin)
        assertEquals(1.44, eval.grossPerKm!!, 0.01)
        assertEquals(4.97, offer.passengerRating!!, 0.001)
        assertEquals(PassengerRatingVerdict.GOOD, eval.passengerRatingVerdict)
        assertEquals("Av. Armando Ítalo Setti, Baeta Neves, São Bernardo do Campo", offer.originAddress)
        assertEquals("Travessa Salvador, 40, Canhema, Diadema", offer.destinationAddress)
        assertNotEquals(TrafficLightVerdict.GRAY_NEUTRAL, eval.verdict)
    }

    // 15. TESTE DO PRINT 1 ENVIADO PELO MOTORISTA: R$ 7,70 COM NAVEGAÇÃO "61 m" NO TOPO E CORRIDA CURTA
    @Test
    fun `test user screenshot 1 with top navigation arrow 61m noise and short ride R7_70`() {
        val screenNodes = listOf(
            "61 m",
            "Av. Armando Ítalo Setti",
            "Não afeta a TA",
            "Pgto. no app",
            "Prioritário",
            "R$7,70 ⚡1,1x",
            "R$2,14/km",
            "R$1,41 Tarifa base dinâmica incl.",
            "★ 4,96 · 287 corridas",
            "Perfil Premium",
            "5 min (1,2 km)",
            "Rua Miguel Rubino, 139, Vila Vianas",
            "10 min (2,4 km)",
            "AmorSaúde são Bernardo, Rua Santa Filomena, 856 - Centro"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val config = DriverFinancialConfig(
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00,
            requireGrossPerKm = true,
            requireGrossPerHour = false
        )
        val eval = FinancialEngine.evaluate(offer, config)

        // Deve ignorar completamente os 61m da barra de navegação!
        assertEquals(7.70, offer.offeredPrice!!, 0.001)
        assertEquals(1.2, offer.pickupDistanceKm!!, 0.001)
        assertEquals(2.4, offer.tripDistanceKm!!, 0.001)
        assertEquals(3.6, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(15, eval.totalConsideredDurationMin)
        assertEquals(2.14, eval.grossPerKm!!, 0.01)
        assertEquals("Rua Miguel Rubino, 139, Vila Vianas", offer.originAddress)
        assertTrue(offer.destinationAddress!!.startsWith("AmorSaúde são Bernardo"))
        // Como paga R$ 2,14/km (acima da meta de R$ 2,00), deve classificar como Aceitar!
        assertEquals(TrafficLightVerdict.GREEN, eval.verdict)
    }

    // 16. TESTE DO PRINT 2 ENVIADO PELO MOTORISTA: R$ 9,60 COM NOTA 4,69 QUE NÃO DEVE FORÇAR RECUSAR
    @Test
    fun `test user screenshot 2 with R9_60 passenger rating 4_69 does not reject good financial offer`() {
        val screenNodes = listOf(
            "Pgto. no app",
            "R$9,60 ⚡1,1x",
            "R$2,72/km",
            "R$1,97 por embarque distante in...",
            "★ 4,69 · 67 corridas",
            "Perfil Essencial",
            "9 min (2,4 km)",
            "Tv. Púrpura, 18, Jardim Las Vegas",
            "3 min (1,1 km)",
            "EMEB Professora Maria Therezinha Besana, Rua dos Vianas, 2897 - ..."
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val config = DriverFinancialConfig(
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00,
            minAcceptablePassengerRating = 4.70,
            requireGrossPerKm = true,
            requireGrossPerHour = false,
            forceRedOnBadPassengerRating = false
        )
        val eval = FinancialEngine.evaluate(offer, config)

        assertEquals(9.60, offer.offeredPrice!!, 0.001)
        assertEquals(2.4, offer.pickupDistanceKm!!, 0.001)
        assertEquals(1.1, offer.tripDistanceKm!!, 0.001)
        assertEquals(3.5, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(12, eval.totalConsideredDurationMin)
        assertEquals(2.74, eval.grossPerKm!!, 0.01)
        assertEquals(4.69, offer.passengerRating!!, 0.001)
        assertEquals("Tv. Púrpura, 18, Jardim Las Vegas", offer.originAddress)
        assertTrue(offer.destinationAddress!!.startsWith("EMEB Professora Maria Therezinha Besana"))

        // O semáforo financeiro é bom (R$ 2,74/km). Com a nota do passageiro em 4,69, deve ser Avaliar (Amarelo) e NUNCA Recusar!
        assertEquals(TrafficLightVerdict.YELLOW, eval.verdict)
        assertEquals(PassengerRatingVerdict.BAD, eval.passengerRatingVerdict)
    }

    // 17. TESTE DO PRINT 3: LIMPEZA DE SUJEIRA DE BOTÕES E TEXTOS ALEATÓRIOS DE NOTIFICAÇÃO
    @Test
    fun `test user screenshot 3 address cleaning discards action buttons and system garbage`() {
        val dirtyOrigin = "Zanela, 90, Centro Escolher R$9,60 1k"
        val dirtyDest = "s.E os empos das cardes s af. F os empos dos cardes t R$9,60"
        val systemNoise = "silencioso está ativado"

        val cleanedOrigin = BrazilianOfferParser.cleanAddressCandidate(dirtyOrigin)
        val cleanedDest = BrazilianOfferParser.cleanAddressCandidate(dirtyDest)
        val cleanedNoise = BrazilianOfferParser.cleanAddressCandidate(systemNoise)

        // Origem deve ser limpa preservando apenas o endereço real
        assertEquals("Zanela, 90, Centro", cleanedOrigin)
        // Destino com sujeira de cardes deve ser descartado
        assertNull(cleanedDest)
        // Linha de notificação de sistema deve ser descartada
        assertNull(cleanedNoise)
    }

    // 18. TESTE DO PRINT 1 DO USUÁRIO: BLOQUEIO DE PROPAGANDA DE COMBUSTÍVEL / 99 ABASTECE
    @Test
    fun `test fuel station ad 99 abastece is strictly ignored as non-offer`() {
        val fuelAdNodes = listOf(
            "99 Abastece",
            "Mais >",
            "Auto Posto Malu dos Vianas",
            "R$3,39",
            "R$3,59",
            "R. dos Vianas, 3397 - Baeta ...",
            "1.3km",
            "Buscando"
        )

        // Verifica função central de detecção de anúncio
        assertTrue(BrazilianOfferParser.isNonRideAdOrService(fuelAdNodes))

        // Verifica que o leitor da 99 descarta o anúncio como NON_OFFER
        val singleResult = NinetyNineOfferReader.parseScreenNodes(fuelAdNodes)
        assertEquals(ScreenClassification.NON_OFFER, singleResult.screenClassification)

        val multipleOffers = NinetyNineOfferReader.parseMultipleOffersFromScreen(fuelAdNodes)
        assertTrue(multipleOffers.isEmpty())
    }

    // 19. TESTE DO PRINT 2 DO USUÁRIO: VEREDITOS INDIVIDUAIS DE KM E HORA
    @Test
    fun `test user screenshot 2 individual km and hour verdicts`() {
        val popRideNodes = listOf(
            "Pop Nova",
            "R$9,48",
            "R$2,46/km",
            "4,85 · 470 corridas · Perfil Premium",
            "(5 min 1 km) Rua dos Vianas, 241, Baeta Neves",
            "(10 min 2,9 km) Rua Diretora Maria Cleuza, 87, Jardim Nascimento",
            "Escolher"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(popRideNodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val config = DriverFinancialConfig(
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00,
            yellowToleranceRatio = 0.80, // amarelo entre 32.00 e 39.99/h
            requireGrossPerKm = true,
            requireGrossPerHour = true
        )
        val eval = FinancialEngine.evaluate(offer, config)

        // 3.9 km e 15 min -> R$ 2,43/km e R$ 37,92/h
        assertEquals(9.48, offer.offeredPrice!!, 0.001)
        assertEquals(3.9, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(15, eval.totalConsideredDurationMin)
        assertEquals(2.43, eval.grossPerKm!!, 0.01)
        assertEquals(37.92, eval.grossPerHour!!, 0.01)

        // R$/km (2,43 >= 2,00) -> VERDE
        assertEquals(TrafficLightVerdict.GREEN, eval.kmVerdict)

        // R$/h (37,92 >= 32,00 e < 40,00) -> AMARELO
        assertEquals(TrafficLightVerdict.YELLOW, eval.hourVerdict)

        // Veredito geral com meta combinada -> AVALIAR (AMARELO)
        assertEquals(TrafficLightVerdict.YELLOW, eval.verdict)
    }

    // 25. TESTE DO CASO REAL DA 99: PREÇO TOTAL R$10,80 COM "R$3,06 Tarifa base dinâmica incl." E R$2,18/km
    @Test
    fun `test 99 real screenshot with dynamic fare ignores 3_06 subfare and captures 10_80 main fare`() {
        val real99DynamicNodes = listOf(
            "Pgto. no app",
            "R$10,80",
            "R$3,06 Tarifa base dinâmica incl.",
            "R$2,18/km",
            "5,0 ★ • 49 corridas",
            "7 min (1,6 km)",
            "Rua Barão de Ladário, 770 - Brás",
            "5 min (1,6 km)",
            "Rua da Cantareira, 306 - Centro",
            "99Pop",
            "Recusar",
            "Aceitar"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(real99DynamicNodes)
        assertEquals(1, offers.size)

        val offer = offers.first()
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())

        // Preço principal capturado DEVE SER R$ 10,80 e NUNCA a sub-tarifa R$ 3,06!
        assertEquals(10.80, offer.offeredPrice!!, 0.001)
        assertEquals(1.6, offer.pickupDistanceKm!!, 0.001)
        assertEquals(1.6, offer.tripDistanceKm!!, 0.001)
        assertEquals(3.2, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(12, eval.totalConsideredDurationMin)
        assertEquals(3.375, eval.grossPerKm!!, 0.01)
        assertEquals("Rua Barão de Ladário, 770 - Brás", offer.originAddress)
        assertEquals("Rua da Cantareira, 306 - Centro", offer.destinationAddress)
    }
    // 26. TESTE DE BLOQUEIO RIGOROSO DE PACOTES:
    // Garante que o app de passageiros da DiDi (com.didiglobal.passenger) e apps aleatórios com '99' sejam 100% REJEITADOS
    @Test
    fun `test package filtering strictly blocks DiDi passenger and non-driver packages`() {
        // App de passageiro DiDi / 99
        assertEquals(SourceApp.UNKNOWN, SourceApp.fromPackageName("com.didiglobal.passenger"))
        assertFalse(SourceApp.isAllowedDriverPackage("com.didiglobal.passenger"))

        // Apps genéricos que possuem '99' ou 'didi' no pacote (não devem ser reconhecidos como motorista)
        assertEquals(SourceApp.UNKNOWN, SourceApp.fromPackageName("com.sec.android.app.calculator99"))
        assertFalse(SourceApp.isAllowedDriverPackage("com.sec.android.app.calculator99"))
        assertEquals(SourceApp.UNKNOWN, SourceApp.fromPackageName("com.whatsapp"))
        assertFalse(SourceApp.isAllowedDriverPackage("com.whatsapp"))
        assertEquals(SourceApp.UNKNOWN, SourceApp.fromPackageName("com.android.chrome"))
        assertFalse(SourceApp.isAllowedDriverPackage("com.android.chrome"))

        // Pacotes Oficiais e Legítimos de Motorista
        assertEquals(SourceApp.UBER_DRIVER, SourceApp.fromPackageName("com.ubercab.driver"))
        assertTrue(SourceApp.isAllowedDriverPackage("com.ubercab.driver"))

        assertEquals(SourceApp.NINETY_NINE_DRIVER, SourceApp.fromPackageName("com.taxis99"))
        assertTrue(SourceApp.isAllowedDriverPackage("com.taxis99"))

        assertEquals(SourceApp.NINETY_NINE_DRIVER, SourceApp.fromPackageName("com.taxis99.driver"))
        assertTrue(SourceApp.isAllowedDriverPackage("com.taxis99.driver"))

        assertEquals(SourceApp.NINETY_NINE_DRIVER, SourceApp.fromPackageName("com.app99.driver"))
        assertTrue(SourceApp.isAllowedDriverPackage("com.app99.driver"))

        assertEquals(SourceApp.NINETY_NINE_DRIVER, SourceApp.fromPackageName("com.didiglobal.driver"))
        assertTrue(SourceApp.isAllowedDriverPackage("com.didiglobal.driver"))
    }

    // 27. TESTE DE BLINDAGEM DE CONTEÚDO FORA DE APPS PERMITIDOS:
    // Se o pacote for do WhatsApp ou navegador, NUNCA tenta adivinhar pelo conteúdo da tela mesmo se houver palavras de corrida
    @Test
    fun `test inferSourceAppFromScreenContent rejects non-driver packages even if text contains ride keywords`() {
        val whatsappChatWithRideText = listOf(
            "Oi fulano, peguei um 99Pop ontem",
            "Foi R$ 15,00",
            "Escolher motorista",
            "Rua das Flores, 100"
        )
        val inferred = BrazilianOfferParser.inferSourceAppFromScreenContent("com.whatsapp", whatsappChatWithRideText)
        assertEquals(SourceApp.UNKNOWN, inferred)

        val chromeScreen = BrazilianOfferParser.inferSourceAppFromScreenContent("com.android.chrome", whatsappChatWithRideText)
        assertEquals(SourceApp.UNKNOWN, chromeScreen)
    }

    // 28. TESTE DE TELA OCIOSA DA 99 E UBER:
    // Telas de busca ("Ainda buscando solicitações") sem botões de corrida devem retornar 0 ofertas
    @Test
    fun `test idle screen without action buttons produces 0 offers`() {
        val idle99Screen = listOf(
            "Ainda buscando solicitações...",
            "Aguarde ou veja o mapa de chamadas",
            "Você está online",
            "Saldo R$ 180,50"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(idle99Screen)
        assertEquals(0, offers.size)
    }

    // 29. TESTE DE ISOLAMENTO DE CARTÃO CONTRA SALDO DA CARTEIRA DO MOTORISTA:
    // Se a tela contiver saldo no topo (ex: R$ 254,00) e uma corrida de R$ 12,00, a corrida deve capturar R$ 12,00
    @Test
    fun `test multi-offer separation does not leak driver balance or adjacent cards`() {
        val screenWithBalanceAndOffer = listOf(
            "Saldo R$ 254,00",
            "Ganhos de hoje",
            "Pgto. no app",
            "99Pop",
            "R$ 12,00",
            "5 min (1,5 km)",
            "Rua Amazonas, 50, São Caetano",
            "8 min (3,2 km)",
            "Rua Alegre, 200, Santa Paula",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenWithBalanceAndOffer)
        assertEquals(1, offers.size)

        val offer = offers.first()
        assertEquals(12.00, offer.offeredPrice!!, 0.001)
        assertEquals(1.5, offer.pickupDistanceKm!!, 0.001)
        assertEquals(3.2, offer.tripDistanceKm!!, 0.001)
    }

    // 30. TESTE DA MÁQUINA DE ESTADOS (OfferLifecycleState):
    @Test
    fun `test offer lifecycle state integrity`() {
        assertEquals("Fora dos Apps Permitidos", OfferLifecycleState.OUTSIDE_ALLOWED_APP.label)
        assertEquals("No App Permitido (Sem Oferta / Ocioso)", OfferLifecycleState.ALLOWED_NO_OFFER.label)
        assertEquals("Candidato de Oferta Detectado", OfferLifecycleState.OFFER_CANDIDATE.label)
        assertEquals("Validando Estabilidade e Campos", OfferLifecycleState.VALIDATING_OFFER.label)
        assertEquals("Oferta Ativa e Confirmada", OfferLifecycleState.OFFER_ACTIVE.label)
        assertEquals("Oferta Encerrada ou Rejeitada", OfferLifecycleState.OFFER_DISMISSED.label)
    }

    // 31. TESTE DAS OFERTAS REAIS DA UBER ENVIADAS PELO USUÁRIO (R$ 7,88 a R$ 56,47):
    @Test
    fun `test real user uber screenshots suite from field device`() {
        val testCases = listOf(
            Triple(listOf("UberX", "R$ 7,88", "1,2 km", "3,1 km", "4 min", "9 min", "Rua das Palmeiras, 100", "Av. Brasil, 250", "Aceitar"), 7.88, 4.3),
            Triple(listOf("UberX", "R$ 9,14", "2,0 km", "4,5 km", "5 min", "12 min", "Rua da Paz, 50", "Rua do Sol, 300", "Aceitar"), 9.14, 6.5),
            Triple(listOf("Exclusivo", "UberX", "R$ 11,96", "1,5 km", "5,2 km", "4 min", "14 min", "Rua A", "Rua B", "Aceitar"), 11.96, 6.7),
            Triple(listOf("UberX", "R$ 13,34", "3,0 km", "6,0 km", "6 min", "15 min", "Rua X", "Rua Y", "Aceitar"), 13.34, 9.0),
            Triple(listOf("Comfort", "R$ 14,90", "2,5 km", "7,0 km", "5 min", "18 min", "Rua 1", "Rua 2", "Aceitar"), 14.90, 9.5),
            Triple(listOf("UberX", "R$ 18,02", "+R$ 2,50 incluído", "2,0 km", "8,5 km", "5 min", "20 min", "Rua Central", "Av. Norte", "Aceitar"), 18.02, 10.5),
            Triple(listOf("Viagem longa", "UberX", "R$ 56,47", "5,0 km", "32,0 km", "10 min", "45 min", "Rua Alfa", "Rodovia dos Imigrantes", "Aceitar"), 56.47, 37.0)
        )

        for ((nodes, expectedPrice, expectedKm) in testCases) {
            val offer = UberOfferReader.parseScreenNodes(nodes)
            assertEquals(ScreenClassification.NEW_OFFER, offer.screenClassification)
            assertEquals(expectedPrice, offer.offeredPrice!!, 0.01)
            assertEquals(expectedKm, offer.totalDistanceKmExplicit!!, 0.01)
        }
    }

    // 32. TESTE DE DETERMINISMO DE PREÇO COM BÔNUS E SEPARADORES DECIMAIS (PONTO E VÍRGULA):
    @Test
    fun `test uber deterministic price selection with bonus and period decimal separator`() {
        val nodesWithPeriod = listOf(
            "Prioridade",
            "R$ 14.90",
            "+R$ 3.00 incluído",
            "2.1 km",
            "5.4 km",
            "6 min",
            "14 min",
            "Origem: Rua Teste, 10",
            "Destino: Av Teste, 20",
            "Aceitar"
        )
        val offer = UberOfferReader.parseScreenNodes(nodesWithPeriod)
        assertEquals(14.90, offer.offeredPrice!!, 0.01)
        assertEquals(7.5, offer.totalDistanceKmExplicit!!, 0.01)
        assertEquals(20, offer.totalDurationMinExplicit)
    }

    // 33. TESTE DE ISOLAMENTO CONTRA NÚMEROS DE MAPA E REJEIÇÃO DE OFERTA INCOMPLETA:
    @Test
    fun `test rejection of incomplete screens or idle map numbers without ride trigger`() {
        val mapWithRandomNumbers = listOf(
            "12 min",
            "50",
            "80",
            "Rua Vergueiro",
            "Você está online"
        )
        val offer = UberOfferReader.parseScreenNodes(mapWithRandomNumbers)
        assertEquals(ScreenClassification.NON_OFFER, offer.screenClassification)
        assertNull(offer.offeredPrice)
    }

    // 34. TESTE DE DETECÇÃO DE PARADAS NO TRAJETO (99 E UBER):
    @Test
    fun `test ride stops detection for 99 and uber offers`() {
        // 99 com 1 parada(s)
        val nodes99 = listOf(
            "Dinheiro",
            "R$ 16,20",
            "Taxa de deslocamento R$1,11",
            "8min (3,3km)",
            "Terceira Rua, Rio do Ouro",
            "1 parada(s)",
            "22min (9,2km)",
            "Rua Maj. Bezerra",
            "Aceitar"
        )
        val offer99 = NinetyNineOfferReader.parseScreenNodes(nodes99)
        assertEquals("1 Parada", offer99.stopsDescription)

        // Uber com 2 paradas
        val nodesUber2 = listOf(
            "UberX",
            "R$ 25,61",
            "+R$ 2,50 incluído",
            "4 minutos (0.7 km) de distância",
            "Avenida Osvaldo Aranha",
            "2 paradas",
            "Viagem de 18 min (5.5 km)",
            "Rua Teste, 100",
            "Aceitar"
        )
        val offerUber2 = UberOfferReader.parseScreenNodes(nodesUber2)
        assertEquals("2 Paradas", offerUber2.stopsDescription)

        // Uber com Várias paradas
        val nodesUberVarias = listOf(
            "UberX",
            "R$ 35,00",
            "Várias paradas",
            "3 min (0.6 km)",
            "Av Paulista",
            "15 min (4.0 km)",
            "Rua Augusta",
            "Aceitar"
        )
        val offerUberVarias = UberOfferReader.parseScreenNodes(nodesUberVarias)
        assertEquals("Várias Paradas", offerUberVarias.stopsDescription)
    }

    // 35. TESTE DE DETECÇÃO DE SUPERMERCADOS E ATACADISTAS:
    @Test
    fun `test supermarket and wholesale detection in ride addresses`() {
        val coopNodes = listOf(
            "Pgto. no app",
            "R$ 7,50",
            "6 min (1,3 km)",
            "Rua Demétrio Ghirardello, 530",
            "4 min (1,8 km)",
            "Supermercado Coop, Rua Carijós, 1843",
            "Aceitar"
        )
        val offerCoop = NinetyNineOfferReader.parseScreenNodes(coopNodes)
        assertTrue(offerCoop.isSupermarket)
        assertEquals("Coop", offerCoop.supermarketName)

        val carrefourNodes = listOf(
            "UberX",
            "R$ 11,60",
            "10 min (3 km)",
            "Carrefour Express, Shopping Metrópole",
            "15 min (2,3 km)",
            "Instituto Polígono de Ensino",
            "Aceitar"
        )
        val offerCarrefour = UberOfferReader.parseScreenNodes(carrefourNodes)
        assertTrue(offerCarrefour.isSupermarket)
        assertEquals("Carrefour", offerCarrefour.supermarketName)
    }

    // 36. TESTE DE ALERTAS OPERACIONAIS NO MOTOR FINANCEIRO (EMBARQUE LONGE, VIAGEM LONGA, PARADAS):
    @Test
    fun `test operational badges for distant pickup long trip and stops`() {
        val config = DriverFinancialConfig(targetGrossPerKm = 2.00, targetGrossPerHour = 40.00)

        // Caso com parada e embarque distante (> 2.5 km)
        val distantPickupOffer = StandardRideOffer(
            offerId = "op1",
            sourceApp = SourceApp.NINETY_NINE_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(16.20),
            pickupDistanceKmField = ExtractedField.Present(3.3),
            tripDistanceKmField = ExtractedField.Present(9.2),
            pickupDurationMinField = ExtractedField.Present(8),
            tripDurationMinField = ExtractedField.Present(22),
            stopsDescription = "1 Parada"
        )
        val eval1 = FinancialEngine.evaluate(distantPickupOffer, config)
        assertTrue(eval1.isDistantPickup)
        assertNotNull(eval1.operationalBadge)
        assertTrue(eval1.operationalBadge!!.contains("1 Parada"))
        assertTrue(eval1.operationalBadge!!.contains("Emb. Longe"))

        // Verifica que o limiar de embarque distante é customizável pelo motorista (ex: 4.0 km tolerante vs 1.0 km rígido)
        val configLenientPickup = config.copy(distantPickupKmThreshold = 4.0)
        val evalLenient = FinancialEngine.evaluate(distantPickupOffer.copy(pickupDurationMinField = ExtractedField.Present(4)), configLenientPickup)
        assertFalse(evalLenient.isDistantPickup)

        val configStrictPickup = config.copy(distantPickupKmThreshold = 1.0)
        val shortPickupOffer = distantPickupOffer.copy(
            pickupDistanceKmField = ExtractedField.Present(1.2),
            pickupDurationMinField = ExtractedField.Present(3)
        )
        val evalStrict = FinancialEngine.evaluate(shortPickupOffer, configStrictPickup)
        assertTrue(evalStrict.isDistantPickup)

        // Teste de chamado repetido
        val repOffer = distantPickupOffer.copy(isRepeatedOffer = true)
        val evalRep = FinancialEngine.evaluate(repOffer, config)
        assertTrue(evalRep.isRepeatedOffer)
        assertTrue(evalRep.operationalBadge?.contains("Chamado Repetido") == true)
        assertTrue(evalRep.reasons.any { it.contains("Chamado repetido", ignoreCase = true) })

        // Caso com viagem longa (> 45 min)
        val longTripOffer = StandardRideOffer(
            offerId = "op2",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(74.23),
            pickupDistanceKmField = ExtractedField.Present(2.4),
            tripDistanceKmField = ExtractedField.Present(30.7),
            pickupDurationMinField = ExtractedField.Present(7),
            tripDurationMinField = ExtractedField.Present(83)
        )
        val eval2 = FinancialEngine.evaluate(longTripOffer, config)
        assertTrue(eval2.isLongTrip)
        assertNotNull(eval2.operationalBadge)
        assertTrue(eval2.operationalBadge!!.contains("Viagem Longa"))
    }
    // 37. TESTE DE SELEÇÃO EXATA DE PREÇO NA UBER (IGNORA META DIÁRIA OU GANHOS NO CABEÇALHO):
    @Test
    fun `test uber price extraction ignores daily goal and gains in header`() {
        val uberScreenWithDailyGoal = listOf(
            "Ganhos de hoje: R$ 180,50",
            "Meta diária: R$ 250,00",
            "UberX",
            "R$ 14,01",
            "6,3 km · 17 min",
            "5 min (1,8 km)",
            "Rua Jurubatuba, Centro",
            "12 min (4,5 km)",
            "Av Kennedy, Parque São Diogo",
            "Aceitar"
        )
        val offer = UberOfferReader.parseScreenNodes(uberScreenWithDailyGoal)
        assertEquals(14.01, offer.offeredPrice!!, 0.001)
    }

    // 38. TESTE DE CONFIGURAÇÃO PADRÃO DE POSIÇÃO (RIGHT) E PRESERVAÇÃO:
    @Test
    fun `test default overlay horizontal position is RIGHT and bubble is BELOW`() {
        val config = DriverFinancialConfig()
        assertEquals("RIGHT", config.overlayHorizontalPosition)
        assertEquals("BELOW", config.overlayBubblePosition)
    }

    // 39. TESTE DE PARADAS NO NOVO FORMATO COM PARENTESES:
    @Test
    fun `test stops regex with 1 parada parenteses`() {
        val nodes = listOf(
            "99Pop",
            "R$ 12,50",
            "1 parada(s)",
            "2 km · 6 min",
            "Rua das Flores, 100",
            "Aceitar"
        )
        val offer = NinetyNineOfferReader.parseScreenNodes(nodes)
        assertEquals("1 Parada", offer.stopsDescription)
    }
    // 40. TESTE COMPLETO DOS 7 PRINTS REAIS DA UBER ENVIADOS PELO USU�RIO (v3.3.39/v3.3.40):
    @Test
    fun `test verification of seven user field screenshots p1 to p7`() {
        // Print 1: R$ 9,14 - Jardim Santo André (Área de Risco Crítica)
        val p1 = listOf(
            "UberX", "Exclusivo", "R$ 9,14", "Est. de R$1,25/km", "4,97 (1172)", "+R$ 2,75 incluído",
            "12 min (5.3 km)", "R. Beth Carvalho, Jardim Santo André CDHU, Santo André",
            "6 minutos (2.0 km)", "Rua Diogo Álvares, 23A, Jardim João Ramalho, Santo André", "Aceitar"
        )
        val o1 = UberOfferReader.parseScreenNodes(p1)
        assertEquals(9.14, o1.offeredPrice!!, 0.001)
        assertEquals(5.3, o1.pickupDistanceKm!!, 0.001)
        assertEquals(2.0, o1.tripDistanceKm!!, 0.001)
        assertEquals(4.97, o1.passengerRating!!, 0.001)
        val eval1 = FinancialEngine.evaluate(o1, DriverFinancialConfig())
        assertTrue(eval1.hasRiskAlert)
        assertTrue(eval1.riskAlertBadge?.contains("RISCO", ignoreCase = true) == true)

        // Print 2: R$ 13,34 - Priority - Botão Viagem
        val p2 = listOf(
            "Priority", "R$ 13,34", "Est. de R$1,76/km", "4,85 (341)", "Verificado",
            "+R$ 2,00 incluído", "+R$ 1,70 incluída para retirada",
            "10 min (4.4 km)", "Rua Marcondes Machado, Vila Junqueira, Santo André",
            "9 minutos (3.2 km)", "R. Monteiro Lobato, Vila Humaita, Santo André", "Viagem"
        )
        val o2 = UberOfferReader.parseScreenNodes(p2)
        assertEquals(13.34, o2.offeredPrice!!, 0.001)
        assertEquals(4.4, o2.pickupDistanceKm!!, 0.001)
        assertEquals(3.2, o2.tripDistanceKm!!, 0.001)
        assertEquals("Priority", o2.rideCategory)

        // Print 3: R$ 7,88 - Vila Luzita para Jardim Guarará
        val p3 = listOf(
            "UberX", "Exclusivo", "R$ 7,88", "Est. de R$1,83/km", "4,99 (71)", "Verificado", "+R$ 2,00 incluído",
            "7 min (3.2 km)", "R. Calecute, Vila Luzita, Santo André",
            "4 minutos (1.1 km)", "Rua dos Jacintos, 594, Jardim Guarará, Santo André", "Aceitar"
        )
        val o3 = UberOfferReader.parseScreenNodes(p3)
        assertEquals(7.88, o3.offeredPrice!!, 0.001)
        assertEquals(3.2, o3.pickupDistanceKm!!, 0.001)
        assertEquals(1.1, o3.tripDistanceKm!!, 0.001)

        // Print 4: R$ 11,96 - Cata Preta (Área de Risco Crítica)
        val p4 = listOf(
            "UberX", "Exclusivo", "R$ 11,96", "Est. de R$1,96/km", "4,67 (27)", "+R$ 2,25 incluído",
            "9 min (4.4 km)", "Est. Do Pedroso, São Paulo",
            "5 minutos (1.7 km)", "Rua da Maré, 116, Cata Preta, Santo André", "Aceitar"
        )
        val o4 = UberOfferReader.parseScreenNodes(p4)
        assertEquals(11.96, o4.offeredPrice!!, 0.001)
        val eval4 = FinancialEngine.evaluate(o4, DriverFinancialConfig())
        assertTrue(eval4.hasRiskAlert)
        assertTrue(eval4.riskAlertBadge!!.contains("Área de risco", ignoreCase = true))
        assertTrue(eval4.warnings.any { it.contains("Cata Preta", ignoreCase = true) })
        assertTrue(eval4.reasons.any { it.contains("Cata Preta", ignoreCase = true) })

        // Print 5: R$ 18,02 - Capuava
        val p5 = listOf(
            "UberX", "R$ 18,02", "Est. de R$1,24/km", "4,78 (50)", "Verificado",
            "18 min (9.2 km)", "Avenida Antônio Cardoso, Bangú, Santo André",
            "11 minutos (5.3 km)", "Rua Carinhos, 16, Capuava, Santo André", "Viagem"
        )
        val o5 = UberOfferReader.parseScreenNodes(p5)
        assertEquals(18.02, o5.offeredPrice!!, 0.001)
        assertEquals(9.2, o5.pickupDistanceKm!!, 0.001)
        assertEquals(5.3, o5.tripDistanceKm!!, 0.001)

        // Print 6: R$ 16,16 - Rua das Hortências para Bangú
        val p6 = listOf(
            "UberX", "R$ 16,16", "Est. de R$1,50/km", "4,96 (208)", "Verificado", "+R$ 1,25 incluído",
            "9 min (3.9 km)", "Rua das Hortênsias, Santo André, Santo André",
            "13 minutos (6.9 km)", "Avenida Antônio Cardoso, 319, Bangú, Santo André", "Viagem"
        )
        val o6 = UberOfferReader.parseScreenNodes(p6)
        assertEquals(16.16, o6.offeredPrice!!, 0.001)
        assertEquals(3.9, o6.pickupDistanceKm!!, 0.001)
        assertEquals(6.9, o6.tripDistanceKm!!, 0.001)

        // Print 7: R$ 11,31 - Ferrazópolis
        val p7 = listOf(
            "UberX", "R$ 11,31", "Est. de R$1,24/km", "4,91 (167)", "Verificado",
            "14 min (7.2 km)", "R. Tanger, Ferrazópolis, São Bernardo do Campo",
            "6 minutos (1.9 km)", "Rua Paulino de Abreu, 71, Ferrazópolis, São Bernardo do Campo", "Viagem"
        )
        val o7 = UberOfferReader.parseScreenNodes(p7)
        assertEquals(11.31, o7.offeredPrice!!, 0.001)
        assertEquals(7.2, o7.pickupDistanceKm!!, 0.001)
        assertEquals(1.9, o7.tripDistanceKm!!, 0.001)
    }

    

    // 42. TESTE DE FEEDBACK DO USUÁRIO: EMBARQUE DISTANTE RESPEITA ESTRITAMENTE LIMIAR DO MOTORISTA (1.2 km NÃO é distante com meta de 2.0 km)
    @Test
    fun `test user feedback distant pickup strictly adheres to configured km threshold`() {
        val config = DriverFinancialConfig(
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00,
            distantPickupKmThreshold = 2.0
        )

        // Caso real enviado pelo motorista no print 2: 1.2 km de embarque com 8 min
        val offer12km = StandardRideOffer(
            offerId = "user_fb_1",
            sourceApp = SourceApp.NINETY_NINE_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(18.00),
            pickupDistanceKmField = ExtractedField.Present(1.2),
            pickupDurationMinField = ExtractedField.Present(8),
            tripDistanceKmField = ExtractedField.Present(6.0),
            tripDurationMinField = ExtractedField.Present(15)
        )

        val eval12 = FinancialEngine.evaluate(offer12km, config)
        assertFalse("1.2 km nunca deve acionar Emb. Longe quando o motorista configurou 2.0 km", eval12.isDistantPickup)
        assertFalse(eval12.warnings.any { it.contains("Embarque distante", ignoreCase = true) })

        // Caso com 1.9 km (ainda menor que o limiar de 2.0 km configurado)
        val offer19km = offer12km.copy(pickupDistanceKmField = ExtractedField.Present(1.9))
        val eval19 = FinancialEngine.evaluate(offer19km, config)
        assertFalse("1.9 km nunca deve acionar Emb. Longe quando o motorista configurou 2.0 km", eval19.isDistantPickup)

        // Caso com 2.1 km (acima do limiar de 2.0 km)
        val offer21km = offer12km.copy(pickupDistanceKmField = ExtractedField.Present(2.1))
        val eval21 = FinancialEngine.evaluate(offer21km, config)
        assertTrue("2.1 km deve acionar Emb. Longe com limiar de 2.0 km", eval21.isDistantPickup)
        assertTrue(eval21.warnings.any { it.contains("Embarque distante", ignoreCase = true) })
    }

    // 43. TESTE DE FEEDBACK DO USUÁRIO: ÁREA DE RISCO É ESTRITAMENTE INFORMATIVA E NUNCA FORÇA CARD VERMELHO
    @Test
    fun `test user feedback risk area is strictly informational and does not force red card`() {
        // Viagem financeiramente muito boa: R$ 2,06/km e R$ 45,00/h
        val config = DriverFinancialConfig(
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 30.00
        )

        val profitableRiskOffer = StandardRideOffer(
            offerId = "user_risk_fb",
            sourceApp = SourceApp.NINETY_NINE_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(25.00),
            pickupDistanceKmField = ExtractedField.Present(1.0),
            pickupDurationMinField = ExtractedField.Present(3),
            tripDistanceKmField = ExtractedField.Present(10.0),
            tripDurationMinField = ExtractedField.Present(20),
            originAddress = "Rua Marechal Deodoro, 100 - Centro, São Bernardo do Campo",
            destinationAddress = "Estrada do Montanhão, 500 - Montanhão, São Bernardo do Campo" // Área de Risco conhecida
        )

        val eval = FinancialEngine.evaluate(profitableRiskOffer, config)

        // 1. O alerta de risco DEVE existir para informar o motorista
        assertTrue("Deve sinalizar risco para proteção do motorista", eval.hasRiskAlert)
        assertNotNull("Deve conter badge de risco", eval.riskAlertBadge)
        assertTrue("Deve mencionar área de risco", eval.riskAlertBadge!!.contains("Área de risco", ignoreCase = true))

        // 2. O semáforo/veredito DEVE continuar VERDE (financeiro positivo) porque quem decide é o motorista!
        assertEquals("Área de risco NÃO deve forçar card vermelho; quem decide é o motorista", TrafficLightVerdict.GREEN, eval.verdict)
    }

    // 44. TESTE EXATO DO PRINT ENVIADO PELO USUÁRIO (SBC COOPERATIVA x OGGI SORVETES)
    // Tela 99: R$21,90 | R$1,68/km | (7 min 1,3 km) Av. Luiz Pequini -> (20 min 11,8 km) OGGI SORVETES Makita Brasil, Cooperativa
    @Test
    fun `test real 99 sbc cooperativa oggi sorvetes parses full 13km and avoids coop false positive`() {
        val sbcNodes = listOf(
            "Pop Nova",
            "R$21,90",
            "R$1,68/km",
            "4,96 • 27 corridas • Perfil Premium",
            "(7 min 1,3 km) Avenida Luiz Pequini, 1454, Nova Petrópolis",
            "(20 min 11,8 km) OGGI SORVETES",
            "Makita Brasil, 201 - Cooperativa",
            "Escolher"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(sbcNodes)
        assertEquals("Não deve fatiar oferta única em múltiplas ofertas", 1, offers.size)

        val offer = offers.first()
        val config = DriverFinancialConfig()
        val eval = FinancialEngine.evaluate(offer, config)

        // 1. Preço e Distâncias Corretas
        assertEquals(21.90, offer.offeredPrice!!, 0.01)
        assertEquals(1.3, offer.pickupDistanceKm!!, 0.1)
        assertEquals(11.8, offer.tripDistanceKm!!, 0.1)
        assertEquals(13.1, eval.totalConsideredDistanceKm!!, 0.1)

        // 2. R$/km e R$/h Coerentes com a Realidade (e NUNCA R$ 188/h distorcido)
        assertEquals(1.67, eval.grossPerKm!!, 0.05)
        assertTrue("R$/hora deve estar entre R$ 40/h e R$ 55/h, nunca R$ 188/h", eval.grossPerHour!! in 40.0..55.0)

        // 3. O bairro 'Cooperativa' NÃO pode acionar supermercado 'Coop'
        val (isSupermarket, supermarketName) = BrazilianOfferParser.extractSupermarketInfo(
            sbcNodes,
            offer.originAddress,
            offer.destinationAddress
        )
        assertFalse("Bairro Cooperativa de SBC não deve ser classificado como supermercado Coop", isSupermarket)
        assertNull("supermarketName deve ser nulo para bairro Cooperativa", supermarketName)
    }

    // 45. TESTE DE AUDITORIA: PALAVRA COOPERATIVA E COOPERADO ISOLADAS NUNCA CASAM COM COOP
    @Test
    fun `test word cooperativa never matches supermarket coop`() {
        val testLines = listOf(
            "Makita Brasil, 201 - Cooperativa, São Bernardo do Campo",
            "Cooperativa de Habitação dos Bancários",
            "Médico Cooperado Unimed"
        )
        val (isSupermarket, name) = BrazilianOfferParser.extractSupermarketInfo(testLines, "Rua Cooperativa, 100", "Bairro Cooperativa")
        assertFalse("Não deve detectar supermercado em nomes derivados de cooperativa", isSupermarket)
        assertNull(name)

        // Mas se a palavra 'Coop' legítima aparecer isolada, deve reconhecer!
        val legitCoopLines = listOf("Supermercado Coop - Drogaria e Alimentos", "Avenida Pereira Barreto")
        val (isLegitSuper, legitName) = BrazilianOfferParser.extractSupermarketInfo(legitCoopLines, "Coop Pereira Barreto", null)
        assertTrue("Coop isolado legítimo deve ser reconhecido", isLegitSuper)
        assertEquals("Coop", legitName)
    }

    // 46. TESTE DE AVALIAÇÃO DO PASSAGEIRO NA 99 (4,95 e 5,00 COM MIDDLE DOT E CORRIDAS)
    @Test
    fun `test 99 passenger rating extraction with middle dot and corridas`() {
        val lines1 = listOf("4,95 · 736 corridas · Perfil Premium")
        val rating1 = BrazilianOfferParser.extractPassengerRating(lines1)
        assertEquals(4.95, rating1!!, 0.01)

        val lines2 = listOf("5,00 · 105 corridas · Perfil Premium")
        val rating2 = BrazilianOfferParser.extractPassengerRating(lines2)
        assertEquals(5.00, rating2!!, 0.01)

        val fragmentedNodes = listOf("4,95", "·", "736 corridas", "Perfil Premium")
        val ratingFrag = BrazilianOfferParser.extractPassengerRating(fragmentedNodes)
        assertEquals(4.95, ratingFrag!!, 0.01)
    }

    // 47. TESTE DE FILTRAGEM DE RESÍDUO DE LISTA DA 99 E PREVENÇÃO DE PREÇO POR KM ABSURDO (0,22)
    @Test
    fun `test 99 list parsing discards orphan previous offer and prevents absurd rate`() {
        val rawNodes = listOf(
            "R$17,00", // Resíduo anterior de scroll sem Escolher
            "75 km",   // Distância residual
            "Pgto. no app",
            "Pop Nova",
            "R$9,10",
            "4,95 · 736 corridas · Perfil Premium",
            "5 min (1,2 km)",
            "Rua Pereira Barreto, 100",
            "10 min (2,6 km)",
            "Vencedor Atacadista",
            "Escolher",
            "Pgto. no app",
            "Pop",
            "R$13,90",
            "5,00 · 105 corridas · Perfil Premium",
            "6 min (2,0 km)",
            "Av Kennedy, 500",
            "8 min (3,5 km)",
            "Centro",
            "Escolher"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(rawNodes)
        assertEquals(2, offers.size)

        val offer1 = offers[0]
        assertEquals(9.10, offer1.offeredPrice!!, 0.01)
        assertEquals(4.95, offer1.passengerRating!!, 0.01)
        assertEquals("Vencedor Atacadista", offer1.supermarketName)
        assertTrue(offer1.isSupermarket)

        val offer2 = offers[1]
        assertEquals(13.90, offer2.offeredPrice!!, 0.01)
        assertEquals(5.00, offer2.passengerRating!!, 0.01)
    }

    // TESTE DE BLOQUEIO DE MISTURA DE OFERTAS AO ROLAR TELA COM 3 OFERTAS (CHECKPOINT #028)
    @Test
    fun `test 99 multiple offers when scrolled - prevent mixing of second and third offer`() {
        val scrolledScreenNodes = listOf(
            "< Solicitações",
            "Escolha uma corrida",
            "Km até o embarque",
            "R$ 37,80 x1,4 R$1,32/km",
            "👤 4,65 • 17 corridas • Cartão verif.",
            "(6 min 1,6 km) Rua Itagibá de Almeida, 42, Jardim São Paulo",
            "(51 min 28,4 km) Apcd - Associação Paulista de Cirurgiões-Dentistas, Rua Voluntários da Pátria, 547",
            "Escolher",
            "Pop",
            "R$15,90 x1,7 R$2,19/km",
            "👤 4,95 • 387 corridas • Cartão verif.",
            "(8 min 2,1 km) Rua Vinte e Seis de Março, 150, Parque Sao Bernardo",
            "(14 min 5,1 km) Sonda Supermercados, Avenida Pereira Barreto, 1500 - Baeta Neves",
            "Escolher",
            "Isso é tudo por enquanto"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(scrolledScreenNodes)
        assertEquals("Devem ser identificadas exatamente 2 ofertas distintas", 2, offers.size)

        val offer1 = offers[0]
        assertEquals("Preço da oferta 1 deve ser 37.80", 37.80, offer1.offeredPrice!!, 0.01)
        assertEquals("Distância pickup oferta 1 deve ser 1.6 km", 1.6, offer1.pickupDistanceKm!!, 0.01)
        assertEquals("Distância viagem oferta 1 deve ser 28.4 km", 28.4, offer1.tripDistanceKm!!, 0.01)
        assertEquals("Distância total oferta 1 deve ser 30.0 km", 30.0, offer1.totalDistanceKmExplicit!!, 0.01)
        assertEquals("Duração total oferta 1 deve ser 57 min", 57, offer1.totalDurationMinExplicit)
        assertEquals("Nota do passageiro oferta 1 deve ser 4.65", 4.65, offer1.passengerRating!!, 0.01)

        val offer2 = offers[1]
        assertEquals("Preço da oferta 2 deve ser 15.90", 15.90, offer2.offeredPrice!!, 0.01)
        assertEquals("Distância pickup oferta 2 deve ser 2.1 km", 2.1, offer2.pickupDistanceKm!!, 0.01)
        assertEquals("Distância viagem oferta 2 deve ser 5.1 km", 5.1, offer2.tripDistanceKm!!, 0.01)
        assertEquals("Distância total oferta 2 deve ser 7.2 km (NÃO 30 km)", 7.2, offer2.totalDistanceKmExplicit!!, 0.01)
        assertEquals("Duração total oferta 2 deve ser 22 min (NÃO 57 min)", 22, offer2.totalDurationMinExplicit)
        assertEquals("Nota do passageiro oferta 2 deve ser 4.95", 4.95, offer2.passengerRating!!, 0.01)
    }

    // TESTE DE ROBUSTEZ DA NOTA DO PASSAGEIRO (CHECKPOINT #028)
    @Test
    fun `test 99 passenger rating extraction with user icon and isolated rating numbers`() {
        assertEquals(4.95, BrazilianOfferParser.extractPassengerRating(listOf("👤 4,95 • 387 corridas • Cartão verif."))!!, 0.01)
        assertEquals(4.65, BrazilianOfferParser.extractPassengerRating(listOf("👤 4,65 • 17 corridas"))!!, 0.01)
        assertEquals(4.95, BrazilianOfferParser.extractPassengerRating(listOf("👤 4,95 • Cartão verif."))!!, 0.01)
        assertEquals(4.95, BrazilianOfferParser.extractPassengerRating(listOf("👤 4,95"))!!, 0.01)
        assertEquals(4.88, BrazilianOfferParser.extractPassengerRating(listOf("4,88"))!!, 0.01)
        assertEquals(5.00, BrazilianOfferParser.extractPassengerRating(listOf("👤 5,00 • Novo passageiro"))!!, 0.01)
    }
// TESTES DO CHECKPOINT #029 (v3.3.62)
    @Test
    fun `test 99 passenger rating 5_00 with circled star and perfil premium`() {
        val nodes = listOf(
            "Pop Nova",
            "R$ 7,60 R$ 2,10/km",
            "✪ 5,00 • 17 corridas • Perfil Premium",
            "8 min 2,8 km) Rua Rolando Júlio Duclos, 147, Jardim Palermo",
            "31 min 10,9 km) Avenida Itamarati, 161 Vila Curucá",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(nodes)
        assertEquals(1, offers.size)
        val offer = offers.first()

        assertEquals(7.60, offer.offeredPrice!!, 0.01)
        assertEquals(5.00, offer.passengerRating!!, 0.01)
        assertEquals("Rua Rolando Júlio Duclos, 147, Jardim Palermo", offer.originAddress)
        assertEquals("Avenida Itamarati, 161 Vila Curucá", offer.destinationAddress)
    }

    @Test
    fun `test address cleaning strips leading duration and distance prefix from establishment and street`() {
        val rawOrigin = "7 min 1,5 km) Império Açaí e Tapioca, Rua Marechal Deodoro, Centro, São Bernardo do Campo"
        val cleanedOrigin = BrazilianOfferParser.cleanAddressCandidate(rawOrigin)
        assertEquals("Império Açaí e Tapioca, Rua Marechal Deodoro, Centro, São Bernardo do Campo", cleanedOrigin)

        val rawDest = "8 min 2,8 km) Rua Rolando Júlio Duclos, 147, Jardim Palermo"
        val cleanedDest = BrazilianOfferParser.cleanAddressCandidate(rawDest)
        assertEquals("Rua Rolando Júlio Duclos, 147, Jardim Palermo", cleanedDest)
    }

    @Test
    fun `test address cleaning preserves valid geographic locations and stops at one continuation line`() {
        // Rio Grande, Pedágio e Rodovia são locais reais legítimos e NUNCA devem ser censurados por blacklist
        val validRioGrande = "Rua Rio Grande, 120, Bairro Rio Grande"
        assertEquals("Rua Rio Grande, 120, Bairro Rio Grande", BrazilianOfferParser.cleanAddressCandidate(validRioGrande))

        val validRioGrandeSerra = "Avenida Dom Pedro I, 50, Rio Grande da Serra"
        assertEquals("Avenida Dom Pedro I, 50, Rio Grande da Serra", BrazilianOfferParser.cleanAddressCandidate(validRioGrandeSerra))

        // No isolamento de trechos, o acumulador pega no máximo 1 linha de continuação e não invade a próxima viagem
        val multiLineLegs = listOf(
            "10 min (3,5 km)",
            "Hospital da Mulher de São Bernardo do Campo",
            "Jardim Novo Horizonte",
            "Rio Grande da Serra", // texto da próxima viagem abaixo na tela
            "Escolher"
        )
        val legs = BrazilianOfferParser.extractRideLegs(multiLineLegs)
        assertEquals(1, legs.size)
        assertEquals("Hospital da Mulher de São Bernardo do Campo Jardim Novo Horizonte", legs.first().address)

        val rawWithAccepted = "Avenida Itamarati, 161 Vila Curucá Esta corrida foi aceita por outro motorista Isso é tudo por enquanto"
        val cleanedAccepted = BrazilianOfferParser.cleanAddressCandidate(rawWithAccepted)
        assertEquals("Avenida Itamarati, 161 Vila Curucá", cleanedAccepted)
    }

    @Test
    fun `test 99 rejection of accepted by another driver offer and exclusion from list`() {
        val screenWithDeadOffer = listOf(
            "Esta corrida foi aceita por outro motorista",
            "Isso é tudo por enquanto"
        )
        val offer = NinetyNineOfferReader.parseScreenNodes(screenWithDeadOffer)
        assertEquals(ScreenClassification.NON_OFFER, offer.screenClassification)

        val multiScreenWithDeadAndValid = listOf(
            "Pop",
            "R$ 12,00",
            "8 min 2,0 km) Rua A, 100",
            "10 min 3,0 km) Rua B, 200",
            "Esta corrida foi aceita por outro motorista",
            "Pop Nova",
            "R$ 18,50",
            "✪ 4,90 • 50 corridas",
            "5 min 1,5 km) Rua C, 300",
            "12 min 4,0 km) Rua D, 400",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(multiScreenWithDeadAndValid)
        assertEquals(1, offers.size)
        assertEquals(18.50, offers.first().offeredPrice!!, 0.01)
        assertEquals(4.90, offers.first().passengerRating!!, 0.01)
        assertEquals("Rua C, 300", offers.first().originAddress)
        assertEquals("Rua D, 400", offers.first().destinationAddress)
    }

    // -------------------------------------------------------------
    // CALIBRAÇÃO V3.3.63: PRECISÃO CIRÚRGICA DE LEITURA (IMAGENS DO USUÁRIO)
    // -------------------------------------------------------------

    @Test
    fun `test real user screenshot image 1 - 3_66 per km must not be read as rating 4_93`() {
        val screenNodes = listOf(
            "Pop Nova",
            "R$ 18,50",
            "x2,0",
            "3,66/km",
            "4,93 · 409 corridas · Cartão verif.",
            "(9 min 2,3 km) Av. Paulista, 1000",
            "(30 min 12,8 km) Rua Domingos de Morais, 500",
            "Escolher"
        )
        val offer = NinetyNineOfferReader.parseScreenNodes(screenNodes)
        assertEquals(18.50, offer.offeredPrice!!, 0.01)
        assertEquals(4.93, offer.passengerRating!!, 0.01)
        assertNotEquals(3.66, offer.passengerRating!!, 0.01)
        assertEquals(15.1, offer.totalDistanceKmExplicit!!, 0.1)
        assertEquals(39, offer.totalDurationMinExplicit!!)
    }

    @Test
    fun `test real user screenshot image 2 - 3_65 per km must not be read as rating 4_96`() {
        val screenNodes = listOf(
            "Pop Nova",
            "R$ 14,60",
            "1,7x",
            "3,65/km",
            "4,96 · 1.250 corridas",
            "(5 min 1,2 km) Rua Augusta, 200",
            "(15 min 4,8 km) Rua Oscar Freire, 300",
            "Escolher"
        )
        val offer = NinetyNineOfferReader.parseScreenNodes(screenNodes)
        assertEquals(14.60, offer.offeredPrice!!, 0.01)
        assertEquals(4.96, offer.passengerRating!!, 0.01)
        assertNotEquals(3.65, offer.passengerRating!!, 0.01)
        assertEquals(6.0, offer.totalDistanceKmExplicit!!, 0.1)
        assertEquals(20, offer.totalDurationMinExplicit!!)
    }

    @Test
    fun `test screen without passenger rating does not read per km rate as rating`() {
        val screenNodes = listOf(
            "R$ 12,10 · 14 min · 4,0 km",
            "3,04/km",
            "Rua das Flores, 120",
            "Av. Brasil, 450",
            "Escolher"
        )
        val offer = NinetyNineOfferReader.parseScreenNodes(screenNodes)
        assertEquals(12.10, offer.offeredPrice!!, 0.01)
        assertNull(offer.passengerRating)
    }

    @Test
    fun `test uber hour and minute parsing with bullet and circle prefixes`() {
        val uberScreenNodes = listOf(
            "UberX",
            "R$ 48,90",
            "★ 4,89 (1.420)",
            "o 1 h e 23 min (45,2 km)",
            "Av. Ibirapuera, 100",
            "Rua Voluntários da Pátria, 500"
        )
        val offer = UberOfferReader.parseScreenNodes(uberScreenNodes)
        assertEquals(48.90, offer.offeredPrice!!, 0.01)
        assertEquals(4.89, offer.passengerRating!!, 0.01)
        assertEquals(83, offer.totalDurationMinExplicit!!)
        assertEquals(45.2, offer.totalDistanceKmExplicit!!, 0.1)
    }

    @Test
    fun `test uber radar list splitting with Selecionar delimiter`() {
        val radarScreenNodes = listOf(
            "Radar de viagens",
            "UberX",
            "R$ 15,30",
            "★ 4,92 (230)",
            "5 min (1,5 km)",
            "12 min (4,0 km)",
            "Selecionar",
            "Comfort",
            "R$ 28,50",
            "★ 4,88 (650)",
            "8 min (2,5 km)",
            "20 min (8,0 km)",
            "Selecionar"
        )
        val clusters = BrazilianOfferParser.splitIntoMultipleOfferClusters(radarScreenNodes)
        assertEquals(2, clusters.size)
    }

    @Test
    fun `test preservation of stops and long trip and financial engine integration`() {
        val offerWithStop = StandardRideOffer(
            offerId = "test-stop",
            sourceApp = SourceApp.NINETY_NINE_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(25.00),
            totalDistanceKmField = ExtractedField.Present(10.0),
            totalDurationMinField = ExtractedField.Present(25),
            stopsDescription = "1 parada",
            confidenceScore = 0.95
        )
        val config = DriverFinancialConfig(
            fuelConsumptionKmPerLiter = 10.0,
            fuelPricePerLiter = 6.00,
            maintenanceCostPerKm = 0.25,
            targetGrossPerKm = 2.00,
            targetGrossPerHour = 40.00
        )
        val result = FinancialEngine.evaluate(offerWithStop, config)
        assertEquals("1 parada", result.stopsDescription)
        assertTrue(result.reasons.any { it.contains("1 parada") })
    }

    // 46. TESTES DO RODÍZIO SP (CET-SP):
    @Test
    fun testRodizioSpPlateExtractionAndEvaluation() {
        assertEquals(9, com.creativeam.goorno.engine.RodizioEvaluator.extractFinalPlateDigit("BRA2E19"))
        assertEquals(4, com.creativeam.goorno.engine.RodizioEvaluator.extractFinalPlateDigit("ABC-1234"))
        assertEquals(0, com.creativeam.goorno.engine.RodizioEvaluator.extractFinalPlateDigit("XYZ-9990"))

        val spZone = java.util.TimeZone.getTimeZone("America/Sao_Paulo")
        val calFridayMorning = java.util.Calendar.getInstance(spZone).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 4, 8, 30, 0)
        }

        val configFridayPlate = DriverFinancialConfig(
            vehiclePlate = "BRA2E19",
            rodizioAlertEnabled = true
        )

        val result = com.creativeam.goorno.engine.RodizioEvaluator.evaluate(
            originAddress = "Av. Kennedy, 500, São Bernardo do Campo",
            destinationAddress = "Avenida Paulista, 1000, Bela Vista, São Paulo",
            config = configFridayPlate,
            calendar = calFridayMorning
        )

        assertTrue(result.isRodizio)
        assertEquals("RODÍZIO NO DESTINO", result.badge)
        assertEquals(com.creativeam.goorno.engine.RodizioMatchType.DESTINATION, result.matchType)

        val calFridayAfternoonNoRodizio = (calFridayMorning.clone() as java.util.Calendar).apply {
            set(java.util.Calendar.HOUR_OF_DAY, 13)
            set(java.util.Calendar.MINUTE, 0)
        }
        val resultOutside = com.creativeam.goorno.engine.RodizioEvaluator.evaluate(
            originAddress = "Av. Kennedy, 500, São Bernardo do Campo",
            destinationAddress = "Avenida Paulista, 1000, Bela Vista, São Paulo",
            config = configFridayPlate,
            calendar = calFridayAfternoonNoRodizio
        )
        assertFalse(resultOutside.isRodizio)

        // Santo André (Centro, Paraíso, etc.) NÃO tem rodízio municipal!
        val resultSantoAndre = com.creativeam.goorno.engine.RodizioEvaluator.evaluate(
            originAddress = "Estação Prefeito Celso Daniel, Centro, Santo André",
            destinationAddress = "Rua Paraíso, 200, Paraíso, Santo André",
            config = configFridayPlate,
            calendar = calFridayMorning
        )
        assertFalse(resultSantoAndre.isRodizio)

        // Caso real do print 99Pop (sem nome da cidade na string: Baeta Neves -> Av. Pereira Barreto, Paraíso)
        val resultRealAbcSemCidade = com.creativeam.goorno.engine.RodizioEvaluator.evaluate(
            originAddress = "Rua Giacinto Tognato, 1767, Baeta Neves",
            destinationAddress = "Avenida Pereira Barreto, 2380, Paraíso",
            config = configFridayPlate,
            calendar = calFridayMorning
        )
        assertFalse(resultRealAbcSemCidade.isRodizio)

        // Horários limite: 06:59 (livre), 07:00 (bloqueado), 09:59 (bloqueado), 10:00 (livre), 16:59 (livre), 17:00 (bloqueado), 19:59 (bloqueado), 20:00 (livre)
        fun spCal(dayOfWeek: Int, hour: Int, minute: Int) = java.util.Calendar.getInstance(spZone).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 4, hour, minute, 0) // 04/12/2026 é sexta-feira
            timeInMillis
            if (dayOfWeek != java.util.Calendar.FRIDAY) {
                set(java.util.Calendar.DAY_OF_WEEK, dayOfWeek)
            }
        }
        val destSp = "Avenida Paulista, 1000, Bela Vista, São Paulo"
        val origSbc = "Av. Kennedy, 500, São Bernardo do Campo"
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 6, 59)).isRodizio)
        assertTrue(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 7, 0)).isRodizio)
        assertTrue(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 9, 59)).isRodizio)
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 10, 0)).isRodizio)
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 16, 59)).isRodizio)
        assertTrue(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 17, 0)).isRodizio)
        assertTrue(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 19, 59)).isRodizio)
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configFridayPlate, spCal(java.util.Calendar.FRIDAY, 20, 0)).isRodizio)

        // Feriado na segunda-feira (07/09/2026) libera placa final 1
        val calMondayHoliday = java.util.Calendar.getInstance(spZone).apply {
            set(2026, java.util.Calendar.SEPTEMBER, 7, 8, 30, 0)
        }
        val configMon = DriverFinancialConfig(vehiclePlate = "ABC-1231", rodizioAlertEnabled = true)
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configMon, calMondayHoliday).isRodizio)

        // Isenção cadastrada libera sempre
        val configExempt = configFridayPlate.copy(rodizioExempt = true)
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.evaluate(origSbc, destSp, configExempt, calFridayMorning).isRodizio)

        // Sábado e Domingo liberados + Mercosul BRA1E23 = final 3 (Terça)
        assertEquals(3, com.creativeam.goorno.engine.RodizioEvaluator.extractFinalPlateDigit("BRA1E23"))
        assertFalse(com.creativeam.goorno.engine.RodizioEvaluator.isValidPlate("1234"))
    }

    @Test
    fun testRodizioSpWithIncompleteAddressesFromDriverOffers() {
        val time = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("America/Sao_Paulo")).apply {
            clear()
            set(2026, java.util.Calendar.DECEMBER, 7, 17, 18, 0)
        }
        val config = DriverFinancialConfig(vehiclePlate = "ABC-1231", rodizioAlertEnabled = true)
        val origin = "Emeb Geraldo de Melo Ferreira, Rua Almeida Leme, 151 - Parque Sao Bernardo"
        val destination = "Rua Alto da Bela Vista, 93, Jardim Nascimento"
        fun evaluate(from: String?, to: String?) =
            com.creativeam.goorno.engine.RodizioEvaluator.evaluate(from, to, config, time)

        assertFalse(evaluate(origin, destination).isRodizio)
        assertFalse(evaluate("Rua Giacinto Tognato, 1767, Baeta Neves", "Avenida Pereira Barreto, 2380, Paraíso").isRodizio)
        assertFalse(evaluate(origin, "Rua Bela Vista, Santo André, São Paulo").isRodizio)
        assertFalse(evaluate(null, "Rua Paraíso, 200, Paraíso - SP").isRodizio)
        assertEquals(
            com.creativeam.goorno.engine.RodizioRuleApplied.LOCALIZACAO_INDETERMINADA,
            evaluate(null, "Bela Vista").regraAplicada
        )
        assertEquals("RODÍZIO NO DESTINO", evaluate(origin, "Av. Paulista, 1000, Bela Vista").badge)
        assertEquals("RODÍZIO NA ORIGEM", evaluate("Avenida Paulista 1000 - Bela Vista", destination).badge)
        assertEquals("RODÍZIO NO DESTINO", evaluate(origin, "Rua Vergueiro, 1000, Vila Mariana, São Paulo - SP").badge)
    }

    // 47. TESTE DA EXTRAÇÃO SEPARADA DE RUA E BAIRRO:
    @Test
    fun testExtractionOfStreetAndDistrictSeparately() {
        val s1 = com.creativeam.goorno.engine.RiskAreaEvaluator.extractStreetAndDistrict("Rua Geralda Valeriano, 32, Baeta Neves")
        assertEquals("Rua Geralda Valeriano", s1.street)
        assertEquals("Baeta Neves", s1.district)

        val s2 = com.creativeam.goorno.engine.RiskAreaEvaluator.extractStreetAndDistrict("14 min (791 m) D'avó, Avenida Pery Ronchet")
        assertEquals("Avenida Pery Ronchet", s2.street)
    }

    // 48. TESTES DE REFINAMENTO DA NOTA DO PASSAGEIRO:
    @Test
    fun testPassengerRatingRefinementForComplexRealNodeFormats() {
        val r1 = BrazilianOfferParser.extractPassengerRating(listOf("★ 4,96 (Boa)"))
        assertEquals(4.96, r1!!, 0.01)

        val r2 = BrazilianOfferParser.extractPassengerRating(listOf("4.92 ★"))
        assertEquals(4.92, r2!!, 0.01)

        val r3 = BrazilianOfferParser.extractPassengerRating(listOf("5.00"))
        assertEquals(5.00, r3!!, 0.01)

        val r4 = BrazilianOfferParser.extractPassengerRating(listOf("4.85 · 42 viagens"))
        assertEquals(4.85, r4!!, 0.01)
    }

    // 49. TESTE DE CORRIDA CURTA E ISOLAMENTO DE EMBARQUE PARCIAL:
    @Test
    fun testShortTripDetectionAndPartialPickupIsolation() {
        val shortOffer = StandardRideOffer(
            offerId = "short-1",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(9.50),
            totalDistanceKmField = ExtractedField.Present(2.5),
            totalDurationMinField = ExtractedField.Present(8),
            confidenceScore = 0.95
        )
        val result = FinancialEngine.evaluate(shortOffer, DriverFinancialConfig())
        assertTrue(result.isShortTrip)
        assertFalse(result.isSlowTraffic)

        // Teste de Corrida Curta com Trânsito Lento (3 km em 20 min) -> NÃO deve ser corrida curta, deve ser TRÂNSITO LENTO / CORRIDA TRAVADA!
        val stuckOffer = StandardRideOffer(
            offerId = "stuck-1",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(10.00),
            totalDistanceKmField = ExtractedField.Present(3.0),
            totalDurationMinField = ExtractedField.Present(20),
            confidenceScore = 0.95
        )
        val stuckResult = FinancialEngine.evaluate(stuckOffer, DriverFinancialConfig())
        assertFalse(stuckResult.isShortTrip)
        assertTrue(stuckResult.isSlowTraffic)
        assertTrue(stuckResult.isSeverelyStuck)

        // Teste de Corrida de 6.8 km -> NÃO é corrida curta
        val normalOffer = StandardRideOffer(
            offerId = "normal-1",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(22.00),
            totalDistanceKmField = ExtractedField.Present(6.8),
            totalDurationMinField = ExtractedField.Present(18),
            confidenceScore = 0.95
        )
        val normalResult = FinancialEngine.evaluate(normalOffer, DriverFinancialConfig())
        assertFalse(normalResult.isShortTrip)

        val partialOffer = StandardRideOffer(
            offerId = "partial-1",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = 1000L,
            offeredPriceField = ExtractedField.Present(25.00),
            pickupDistanceKmField = ExtractedField.Present(1.2),
            pickupDurationMinField = ExtractedField.Present(4),
            confidenceScore = 0.95
        )
        val partialResult = FinancialEngine.evaluate(partialOffer, DriverFinancialConfig())
        assertTrue(partialResult.isDistancePartial)
        assertFalse(partialResult.isShortTrip)
        assertNotNull(partialResult.grossPerKm)
    }
    @Test
    fun testCustomShortTripKmThresholdConfiguration() {
        val offer4Km = StandardRideOffer(
            offerId = "short-custom-1",
            sourceApp = SourceApp.UBER_DRIVER,
            captureMethod = CaptureMethod.ACCESSIBILITY,
            screenClassification = ScreenClassification.NEW_OFFER,
            timestampMillis = System.currentTimeMillis(),
            offeredPriceField = ExtractedField.Present(12.0),
            pickupDistanceKmField = ExtractedField.Present(1.0),
            tripDistanceKmField = ExtractedField.Present(3.0),
            pickupDurationMinField = ExtractedField.Present(3),
            tripDurationMinField = ExtractedField.Present(8),
            confidenceScore = 0.95
        )

        // Com limite padrao de 5.0km: corrida de 4.0km e CURTA
        val evalDefault = FinancialEngine.evaluate(offer4Km, DriverFinancialConfig(shortTripKmThreshold = 5.0))
        assertTrue(evalDefault.isShortTrip)

        // Com limite configurado para 3.5km pelo motorista: corrida de 4.0km NAO e curta
        val evalStrict = FinancialEngine.evaluate(offer4Km, DriverFinancialConfig(shortTripKmThreshold = 3.5))
        assertFalse(evalStrict.isShortTrip)

        // Com limite configurado para 6.0km: corrida de 5.5km se torna curta
        val offer55Km = offer4Km.copy(
            pickupDistanceKmField = ExtractedField.Present(1.5),
            tripDistanceKmField = ExtractedField.Present(4.0)
        )
        val evalLenient = FinancialEngine.evaluate(offer55Km, DriverFinancialConfig(shortTripKmThreshold = 6.0))
        assertTrue(evalLenient.isShortTrip)
    }
    @Test
    fun testRealImageUserScreenshotsRatingParsing() {
        val screen1 = listOf(
            "< Solicitações",
            "Escolha uma corrida",
            "Km até o embarque",
            "Pop",
            "R$ 37,30 R$1,85/km",
            "4,97 · 432 corridas · Cartão verif.",
            "(8 min 2 km) Rua Ruth Pinto de Camargo, 130, Nova Petrópolis",
            "(41 min 18,2 km) Rua Archângelo Archiná, 365, Cidade São Mateus",
            "Escolher",
            "Isso é tudo por enquanto"
        )
        val offers1 = NinetyNineOfferReader.parseMultipleOffersFromScreen(screen1)
        assertEquals(1, offers1.size)
        assertEquals(4.97, offers1[0].passengerRating!!, 0.001)

        val screen2 = listOf(
            "< Solicitações",
            "Escolha uma corrida",
            "Km até o embarque",
            "Pop",
            "R$ 12,10 R$2,28/km",
            "4,93 · 127 corridas · Cartão verif.",
            "(5 min 688 m) Rua Mozart da Silva, 490, Jardim Farina",
            "(13 min 4,6 km) Rua Vinte e Cinco de Janeiro, 2, Jardim Santo André CDHU",
            "Escolher",
            "Isso é tudo por enquanto"
        )
        val offers2 = NinetyNineOfferReader.parseMultipleOffersFromScreen(screen2)
        assertEquals(1, offers2.size)
        assertEquals(4.93, offers2[0].passengerRating!!, 0.001)
    }

    // =========================================================================
    // TESTES REGRESSIVOS DAS 4 FOTOS REAIS DO USUÁRIO (V3.3.69 - BUILD 90)
    // =========================================================================

    @Test
    fun testScreenshot1RealUserPopNova44_80WithSplitNodesAndRating4_99() {
        // Foto 1: Pop Nova com R$44,80 (e nós fragmentados "R$ 44" + ",80") e nota de passageiro 4,99
        val screenNodes = listOf(
            "< Solicitações",
            "Escolha uma corrida",
            "Pop Nova",
            "R$ 44",
            ",80",
            "R$2,10/km",
            "EMBARQUE DISTANTE",
            "VIAGEM LONGA",
            "👤 4,99 · 211 corridas · Cartão verif.",
            "(8 min 2 km) Rua Emílio Ribas, 355 , Vila Apiai",
            "(1 h e 7 min 19,3 km) Rua das Carnaubeiras, 168 , Jabaquara",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(1, offers.size)
        val offer = offers[0]
        assertEquals(44.80, offer.offeredPrice!!, 0.001)
        assertEquals(4.99, offer.passengerRating!!, 0.001)
        assertEquals(2.0, offer.pickupDistanceKm!!, 0.001)
        assertEquals(19.3, offer.tripDistanceKm!!, 0.001)
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())
        assertEquals(21.3, eval.totalConsideredDistanceKm!!, 0.001)
        assertEquals(75, eval.totalConsideredDurationMin)
    }

    @Test
    fun testScreenshot2PopExpresso33_42DoesNotPickTarifaExpressoInclusa() {
        // Foto 2: Pop Expresso de R$ 33,42 com linha de subtarifa "R$7,42 Tarifa Expresso inclusa"
        val screenNodes = listOf(
            "Pop Expresso",
            "R$33,42",
            "⚡1,1x",
            "R$3,17/km",
            "R$7,42 Tarifa Expresso inclusa",
            "R$2,68 Tarifa base dinâmica incl.",
            "★ 4,90 · 184 corridas",
            "Perfil Premium",
            "(3 min 630 m) Rua Jacob Piatto, 270, Baeta Neves",
            "(27 min 9,9 km) Avenida João Ramalho, 1504, Parque Sao Vicente",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(1, offers.size)
        val offer = offers[0]
        // NUNCA pode pegar R$ 7,42 da Tarifa Expresso! O valor real da oferta é R$ 33,42!
        assertEquals(33.42, offer.offeredPrice!!, 0.001)
        assertEquals(4.90, offer.passengerRating!!, 0.001)
        assertEquals(0.630, offer.pickupDistanceKm!!, 0.001)
        assertEquals(9.9, offer.tripDistanceKm!!, 0.001)
    }

    @Test
    fun testScreenshot3MultipleOffers7_70And12_00PreservesRatingsAndDecimal() {
        // Foto 3: Lista com 2 solicitações. Card 1 tem R$ 7,70 (fragmentado "R$ 7" + ",70") e nota 4,85
        val screenNodes = listOf(
            "< Solicitações",
            "Escolha uma",
            "Km até o embarque",
            "Pop Nova",
            "R$ 7",
            ",70",
            "R$2,78/km",
            "TRÂNSITO LENTO (14M · 2,8KM)",
            "👤 4,85 · 54 corridas · Perfil Premium",
            "(3 min 764 m) Rua Maria de Fátima, 631, Baeta Neves",
            "(11 min 2 km) Terminal Rodoviário São Bernardo do Campo, Praça Samuel Sabatini, 50 - Centro",
            "Escolher",
            "Pop Nova",
            "R$12,00 R$2,20/km",
            "👤 4,94 · 566 corridas · Perfil Premium",
            "(3 min 799 m) Rua Dr. Amâncio de Carvalho, 349, Baeta Neves",
            "(19 min 4,7 km) Drogaria Poupa Centro – Farmácia Presencial",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(2, offers.size)

        // Card 1: R$ 7,70 (NÃO 7,00) e nota 4,85 (NÃO null)
        val offer1 = offers[0]
        assertEquals(7.70, offer1.offeredPrice!!, 0.001)
        assertEquals(4.85, offer1.passengerRating!!, 0.001)
        assertEquals(0.764, offer1.pickupDistanceKm!!, 0.001)
        assertEquals(2.0, offer1.tripDistanceKm!!, 0.001)

        // Card 2: R$ 12,00 e nota 4,94
        val offer2 = offers[1]
        assertEquals(12.00, offer2.offeredPrice!!, 0.001)
        assertEquals(4.94, offer2.passengerRating!!, 0.001)
    }

    @Test
    fun testScreenshot4Pop11_10WithRating4_93AndPerfilPremium() {
        // Foto 4: Oferta de R$ 11,10 com nota de passageiro 4,93 e "+999 corridas"
        val screenNodes = listOf(
            "< Solicitações",
            "Pop Nova",
            "R$11,10 R$1,66/km",
            "EMBARQUE DISTANTE",
            "👤 4,93 · +999 corridas · Perfil Premium",
            "(8 min 2,1 km) Rua Carlos Gomes, 263, Centro",
            "(13 min 4,6 km) Avenida Índico, 964, Jardim do Mar",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(1, offers.size)
        val offer = offers[0]
        assertEquals(11.10, offer.offeredPrice!!, 0.001)
        assertEquals(4.93, offer.passengerRating!!, 0.001)
        assertEquals(2.1, offer.pickupDistanceKm!!, 0.001)
        assertEquals(4.6, offer.tripDistanceKm!!, 0.001)
    }

    @Test
    fun testScreenshotPopExpresso43_01WithDynamicSurge10_01AndRating4_86() {
        // Foto 5 enviada pelo motorista: Pop Expresso R$ 43,01 com selo de dinâmica ⚡ R$ 10,01 que NÃO deve substituir o valor cheio!
        val screenNodes = listOf(
            "< Solicitações",
            "Escolha uma",
            "Km até o embarque",
            "Pop Expresso",
            "Tarifa mais alta",
            "R$43,01",
            "⚡ R$10,01 R$2,55/km",
            "ÁREA DE RISCO - EMBARQUE",
            "VIAGEM LONGA",
            "4,86 · 94 corridas · Cartão verif.",
            "(9 min 1,6 km) Rua Sete de Setembro, 14 , Vila Sao Pedro",
            "(44 min 15,3 km) Rua Cesarina Ferreira, 127, Vila Emilio",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(screenNodes)
        assertEquals(1, offers.size)
        val offer = offers[0]
        assertEquals(43.01, offer.offeredPrice!!, 0.001)
        assertEquals(4.86, offer.passengerRating!!, 0.001)
        assertEquals(1.6, offer.pickupDistanceKm!!, 0.001)
        assertEquals(15.3, offer.tripDistanceKm!!, 0.001)
        assertEquals(16.9, offer.totalDistanceKmExplicit!!, 0.001)
    }

    @Test
    fun testUberOfferWithAnchoredLegsIgnores14_2KmMapNoise() {
        // Teste 5: Oferta Uber com embarque de 3,2 km e viagem de 1,1 km. Total deve ser 4,3 km (não 14,2 km de ruído)
        val uberNodes = listOf(
            "UberX",
            "R$ 18,50",
            "★ 4,89 (1128)",
            "(6 min 3,2 km) Rua Alegre, 200, Santa Paula",
            "(4 min 1,1 km) Av. Goiás, 100, Centro",
            "14,2 km mapa",
            "Escolher"
        )
        val offer = UberOfferReader.parseScreenNodes(uberNodes)
        assertEquals(18.50, offer.offeredPrice!!, 0.001)
        assertEquals(4.89, offer.passengerRating!!, 0.001)
        assertEquals(3.2, offer.pickupDistanceKm!!, 0.001)
        assertEquals(1.1, offer.tripDistanceKm!!, 0.001)
        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())
        assertEquals(4.3, eval.totalConsideredDistanceKm!!, 0.001)
    }

    @Test
    fun testCardWithoutRatingReturnsNullWithoutLeakingFromSecondCard() {
        // Teste 6: Primeiro card sem nota de passageiro retorna null e NÃO vaza nota do segundo card
        val multiNodes = listOf(
            "Pop Nova",
            "R$ 15,00",
            "(5 min 1,2 km) Rua A",
            "(10 min 3,0 km) Rua B",
            "Escolher",
            "Pop Nova",
            "R$ 22,00",
            "👤 4,94 · 566 corridas · Perfil Premium",
            "(4 min 1,0 km) Rua C",
            "(15 min 5,0 km) Rua D",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(multiNodes)
        assertEquals(2, offers.size)
        assertNull(offers[0].passengerRating)
        assertEquals(4.94, offers[1].passengerRating!!, 0.001)
    }

    // =========================================================================
    // TESTES DE VALIDAÇÃO DAS TELAS REPORTADAS PELO USUÁRIO (V3.3.76)
    // =========================================================================

    @Test
    fun testPainel99RecompensasAndAbasteceReturnsZeroOffers() {
        // Cenário exato dos prints enviados pelo motorista:
        // Tela ociosa do app 99 com painel de ganhos, recompensas e postos 99 Abastece.
        val painel99Nodes = listOf(
            "R$40,90",
            "Painel",
            "R$12,61",
            "Valor da última corrida",
            "25,00%",
            "Taxa de aceitação",
            "R$577,81",
            "Ganhos desta semana",
            "R$10,70",
            "/ (solicitação) semana",
            "3",
            "Solicitações",
            "Ver Central de ganhos",
            "Recompensas (2)",
            "Ganhe até R$20",
            "R$1,9/km garantidos",
            "Começa às 16:00",
            "+R$10 por solicitação",
            "Concluído",
            "Rota 99",
            "99 Abastece",
            "Auto Posto Malu dos Vianas",
            "R$3,54 R$3,79",
            "R. dos Vianas, 3397 - Baeta ... 0,7km",
            "Conectar"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(painel99Nodes)
        // Deve ser ESTRITAMENTE VAZIO! Nenhuma oferta falsa deve ser gerada!
        assertTrue("Tela de painel da 99 deve produzir ZERO ofertas", offers.isEmpty())
    }

    @Test
    fun testPassageiroNovoWithDoubleDashDetectedCorrectly() {
        // Cenário com passageiro novo sem avaliação anterior
        val novoPassageiroNodes = listOf(
            "99Pop",
            "R$ 22,50",
            "--",
            "Passageiro Novo",
            "5 min (1,2 km)",
            "Rua das Palmeiras, 100",
            "18 min (7,5 km)",
            "Av. Paulista, 1500",
            "Aceitar"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(novoPassageiroNodes)
        assertEquals(1, offers.size)
        val offer = offers.first()
        assertEquals(22.50, offer.offeredPrice!!, 0.001)
        assertTrue("Deve identificar como Passageiro Novo", offer.passengerIsNew)
        assertNull("Nota numérica deve ser nula para não sujar com --", offer.passengerRating)

        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())
        assertEquals("Novo", eval.passengerRatingBadge)
        assertEquals(PassengerRatingVerdict.MEDIUM, eval.passengerRatingVerdict)
    }

    @Test
    fun test99UserPhoto_PassageiroNovoWithStarAndCPF_ParsedCorrectlyAndEvaluatesToNovoBadge() {
        // Foto real do usuário media_1794598815021_e4ed1ba0.jpg:
        val lines = listOf(
            "Pgto. no app",
            "R$8,22",
            "R$2,15/km",
            "R$1,38 Tarifa base dinâmica incl.",
            "★ Passageiro novo • CPF verif.",
            "7 min (1,7 km)",
            "Rua Flor de Maio, 3, Vila Sao Pedro",
            "7 min (2,1 km)",
            "Centro Estético Silvia Helena's - Unidade Center Castilho, Avenida..."
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(lines)
        assertEquals(1, offers.size)
        val offer = offers.first()
        assertEquals(8.22, offer.offeredPrice!!, 0.001)
        assertTrue("Deve identificar como Passageiro Novo", offer.passengerIsNew)
        assertNull("Nota numérica deve ser nula para não sujar com --", offer.passengerRating)

        val eval = FinancialEngine.evaluate(offer, DriverFinancialConfig())
        assertEquals("Novo", eval.passengerRatingBadge)
        assertEquals(PassengerRatingVerdict.MEDIUM, eval.passengerRatingVerdict)
        assertTrue(eval.reasons.any { it.contains("Passageiro Novo") })
    }

    @Test
    fun testLegitimatePassengerRatingNumericCapture() {
        // Cenários reais com notas 4.85, 4.92 e 5.00
        val ratingNodes = listOf(
            "99Pop",
            "R$ 19,80",
            "★ 4,88 · 312 corridas",
            "4 min (0,9 km)",
            "Rua Augusta, 200",
            "12 min (4,3 km)",
            "Rua da Consolação, 1000",
            "Aceitar"
        )

        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(ratingNodes)
        assertEquals(1, offers.size)
        val offer = offers.first()
        assertEquals(4.88, offer.passengerRating!!, 0.001)
        assertFalse(offer.passengerIsNew)
    }

    // =========================================================================
    // TESTES DE REGRESSÃO ESPECÍFICOS PARA OS 4 PRINTS DO USUÁRIO (v3.3.78)
    // =========================================================================

    @Test
    fun testUserPrint1UberPassengerRating4_93WithStarAndCorridas() {
        val print1Nodes = listOf(
            "Pgto. no app",
            "Prioritário",
            "R$8,00",
            "⚡1,1x",
            "R$2,37/km",
            "R$1,04 Tarifa base dinâmica incl.",
            "★ 4,93 · 787 corridas",
            "Perfil Premium",
            "8 min (1,9 km)",
            "Rua dos Amigos, 158 , Vila Sao Pedro",
            "5 min (1,4 km)",
            "Rua das Estrelas, 400, Montanhão",
            "Aceitar"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(print1Nodes)
        assertEquals(1, offers.size)
        val offer = offers.first()

        assertEquals(8.00, offer.offeredPrice!!, 0.001)
        assertEquals(4.93, offer.passengerRating!!, 0.001)
        assertEquals(1.9, offer.pickupDistanceKm!!, 0.001)
        assertEquals(1.4, offer.tripDistanceKm!!, 0.001)
    }

    @Test
    fun testUserPrint299PassengerRating5_00WithPerfilEssencial() {
        val print2Nodes = listOf(
            "Solicitações",
            "Escolha uma",
            "Km até o embarque",
            "Pop",
            "R$34,60",
            "x2.0",
            "R$2,83/km",
            "5,00 · 22 corridas · Perfil Essencial",
            "(8 min 2,3 km) Rua São Geraldo, 49, Montanhão",
            "(26 min 9,9 km) Rua Dom Marcos de Noronha, 407, Vila Nogueira",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(print2Nodes)
        assertEquals(1, offers.size)
        val offer = offers.first()

        assertEquals(34.60, offer.offeredPrice!!, 0.001)
        assertEquals(5.00, offer.passengerRating!!, 0.001)
        assertEquals(2.3, offer.pickupDistanceKm!!, 0.001)
        assertEquals(9.9, offer.tripDistanceKm!!, 0.001)
    }

    @Test
    fun testUserPrint399MultipleOffersPreservesCardsAndRatings() {
        val print3Nodes = listOf(
            "Solicitações",
            "Escolha uma",
            "Km até o embarque",
            "Pop Nova",
            "R$14,80",
            "x1,6",
            "R$3,95/km",
            "CHAMADO REPETIDO",
            "4,87 · 747 corridas · Perfil Essencial",
            "(5 min 1,4 km) Rua Giacinto Tognato, 2344, Baeta Neves",
            "(9 min 2,4 km) Rua Vinte e Seis de Março, 312, Jardim Nascimento",
            "Escolher",
            "Pop",
            "R$12,10",
            "x1,7",
            "R$3,58/km",
            "5,00 · 17 corridas · Cartão verif.",
            "(4 min 1,2 km) D'avó - São Bernardo do Campo, Avenida Pery Ronchetti, 1800",
            "(8 min 2,2 km) Rua Américo Vieira de Souza, 196, Baeta Neves",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(print3Nodes)
        assertEquals(2, offers.size)

        // Card 1
        assertEquals(14.80, offers[0].offeredPrice!!, 0.001)
        assertEquals(4.87, offers[0].passengerRating!!, 0.001)
        assertEquals(1.4, offers[0].pickupDistanceKm!!, 0.001)
        assertEquals(2.4, offers[0].tripDistanceKm!!, 0.001)

        // Card 2
        assertEquals(12.10, offers[1].offeredPrice!!, 0.001)
        assertEquals(5.00, offers[1].passengerRating!!, 0.001)
        assertEquals(1.2, offers[1].pickupDistanceKm!!, 0.001)
        assertEquals(2.2, offers[1].tripDistanceKm!!, 0.001)
    }

    @Test
    fun testUserPrint499RejectsSpurious133PriceAndSelectsSane15_80() {
        val print4Nodes = listOf(
            "18:56",
            "Solicitações",
            "Escolha uma",
            "Km até o embarque",
            "Pop",
            "R$15,80",
            "x1,4",
            "R$2,81/km",
            "BEM BARATO",
            "4,70 · 642 corridas · Perfil Premium",
            "(5 min 1,3 km) Fort Atacadista, Avenida Pery Ronchetti, 500 - Nova Petrópolis",
            "(14 min 4,3 km) Rua Vasco da Gama, 506 , Vila Sao Pedro",
            "Escolher"
        )
        val offers = NinetyNineOfferReader.parseMultipleOffersFromScreen(print4Nodes)
        assertEquals(1, offers.size)
        val offer = offers.first()

        assertEquals("Deve selecionar R$ 15,80 e rejeitar anomalias", 15.80, offer.offeredPrice!!, 0.001)
        assertEquals(4.70, offer.passengerRating!!, 0.001)
        assertEquals(1.3, offer.pickupDistanceKm!!, 0.001)
        assertEquals(4.3, offer.tripDistanceKm!!, 0.001)
    }
}
