# Ponto de Continuidade — GoOrNo v3.3.120 (Build 141)

**Data:** 2026-12-07  
**Versão:** `3.3.120` (`versionCode: 141`)  
**Objetivo:** Corrigir definitivamente falsos positivos do Rodízio SP em Santo André / ABC / RMSP (inclusive quando Uber/99 omite o nome da cidade), implementar feriados nacionais + SP capital, fuso `America/Sao_Paulo`, multa de referência (`R$ 130,16` / `4 pts CNH`), countdown e toggle de isenção (`rodizioExempt`).

## Arquivos Alterados
1. `android/app/src/main/java/com/creativeam/goorno/engine/RodizioEvaluator.kt`
   - Bloqueia municípios fora de São Paulo capital (`NON_SP_CITIES`) e marcadores exclusivos do ABC/RMSP (`EXCLUSIVE_OUTSIDE_SP_MARKERS`, ex.: `pereira barreto`, `baeta neves`, `rudge ramos`, `jardim do mar`, `campestre`, `ferrazopolis`, etc.), inclusive cruzando origem + destino na mesma corrida.
   - Separa vias oficiais do Minianel Viário/bairros inequívocos (`SP_CENTRO_EXPANDIDO_UNAMBIGUOUS`) de nomes ambíguos presentes em outras cidades (`centro`, `paraiso`, `ipiranga`, etc.), que só disparam quando o endereço indica São Paulo/SP e não pertence ao ABC/RMSP.
   - Fuso fixo `America/Sao_Paulo`, cálculo de feriados fixos (incluindo `25/01` e `09/07`) e móveis (Carnaval, Sexta-Feira Santa, Corpus Christi), suporte a isenção (`rodizioExempt`), multa de referência `VALOR_MULTA_RODIZIO = 130.16` e função `podeCircular(...)`.
2. `android/app/src/main/java/com/creativeam/goorno/model/StandardRideOffer.kt` (`rodizioExempt: Boolean = false`)
3. `android/app/src/main/java/com/creativeam/goorno/data/preferences/DriverPreferencesRepository.kt` (persistência DataStore + SharedPreferences de `rodizio_exempt`)
4. `android/app/src/main/java/com/creativeam/goorno/ui/GoOrNoComposeApp.kt` (switch "Tenho isenção cadastrada")
5. `android/app/src/test/java/com/creativeam/goorno/GoOrNoEngineAndParserTest.kt` (testes de Santo André, caso real `Baeta Neves -> Av. Pereira Barreto, Paraíso`, horários limite `06:59/07:00/09:59/10:00/16:59/17:00/19:59/20:00`, feriado na segunda-feira, isenção, Mercosul `BRA1E23`, placa inválida).
6. `android/app/build.gradle`, `api/app-version.ts`, `client/public/api/app-version` (`3.3.120` / `141`).
