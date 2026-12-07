package com.creativeam.goorno.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.preferencesDataStore
import com.creativeam.goorno.model.DriverFinancialConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.launch
import java.io.IOException

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(
    name = "goorno_driver_settings",
    corruptionHandler = ReplaceFileCorruptionHandler(
        produceNewData = {
            // Em caso de corrupção física do arquivo por encerramento forçado do SO,
            // emite preferências vazias para que o sistema se auto-recupere sem travar futuros .edit()
            emptyPreferences()
        }
    )
)

/**
 * Repositório DataStore para persistência local das configurações financeiras e de privacidade do motorista.
 */
class DriverPreferencesRepository(private val context: Context) {

    private object Keys {
        val DRIVER_NAME = stringPreferencesKey("driver_name")
        val VEHICLE_MODEL = stringPreferencesKey("vehicle_model")
        val VEHICLE_PLATE = stringPreferencesKey("vehicle_plate")
        val RODIZIO_ALERT_ENABLED = booleanPreferencesKey("rodizio_alert_enabled")
        val RODIZIO_EXEMPT = booleanPreferencesKey("rodizio_exempt")
        val FUEL_KM_PER_LITER = doublePreferencesKey("fuel_km_per_liter")
        val FUEL_PRICE = doublePreferencesKey("fuel_price")
        val MAINTENANCE_PER_KM = doublePreferencesKey("maintenance_per_km")
        val FIXED_EXTRA_COST = doublePreferencesKey("fixed_extra_cost")
        val TARGET_GROSS_KM = doublePreferencesKey("target_gross_km")
        val TARGET_GROSS_HOUR = doublePreferencesKey("target_gross_hour")
        val TARGET_NET_KM = doublePreferencesKey("target_net_km")
        val TARGET_NET_HOUR = doublePreferencesKey("target_net_hour")
        val YELLOW_TOLERANCE = doublePreferencesKey("yellow_tolerance")
        val REQ_GROSS_KM = booleanPreferencesKey("req_gross_km")
        val REQ_GROSS_HOUR = booleanPreferencesKey("req_gross_hour")
        val REQ_NET_KM = booleanPreferencesKey("req_net_km")
        val REQ_NET_HOUR = booleanPreferencesKey("req_net_hour")
        val REQ_PASSENGER_RATING = booleanPreferencesKey("req_passenger_rating")
        val FORCE_RED_ON_BAD_RATING = booleanPreferencesKey("force_red_on_bad_rating")
        val TARGET_GOOD_PASSENGER_RATING = doublePreferencesKey("target_good_passenger_rating")
        val MIN_ACCEPTABLE_PASSENGER_RATING = doublePreferencesKey("min_acceptable_passenger_rating")
        val DISTANT_PICKUP_KM_THRESHOLD = doublePreferencesKey("distant_pickup_km_threshold")
        val SHORT_TRIP_KM_THRESHOLD = doublePreferencesKey("short_trip_km_threshold")
        val MIN_CONFIDENCE = doublePreferencesKey("min_confidence")
        val OVERLAY_OPACITY = intPreferencesKey("overlay_opacity")
        val OVERLAY_AUTO_MIN_SEC = intPreferencesKey("overlay_auto_min_sec")
        val OVERLAY_DISPLAY_STYLE = stringPreferencesKey("overlay_display_style")
        val OVERLAY_THEME = stringPreferencesKey("overlay_theme")
        val OVERLAY_FONT_SIZE = stringPreferencesKey("overlay_font_size")
        val OVERLAY_FONT_FAMILY = stringPreferencesKey("overlay_font_family")
        val OVERLAY_BUBBLE_POSITION = stringPreferencesKey("overlay_bubble_position")
        val OVERLAY_HORIZONTAL_POSITION = stringPreferencesKey("overlay_horizontal_position")
        val MIN_GROSS_KM = doublePreferencesKey("min_gross_km")
        val MIN_GROSS_HOUR = doublePreferencesKey("min_gross_hour")
        val SHOW_FLOATING_SHORTCUT_BUBBLE = booleanPreferencesKey("show_floating_shortcut_bubble")
        val SHOW_PROFIT_ON_OVERLAY = booleanPreferencesKey("show_profit_on_overlay")
        val SHOW_COST_ON_OVERLAY = booleanPreferencesKey("show_cost_on_overlay")
        val RISK_ALERT_ENABLED = booleanPreferencesKey("risk_alert_enabled")
        val FORCE_RED_ON_RISK_AREA = booleanPreferencesKey("force_red_on_risk_area")
        val USE_DEFAULT_RISK_KEYWORDS = booleanPreferencesKey("use_default_risk_keywords")
        val CUSTOM_RISK_ZONES = stringPreferencesKey("custom_risk_zones")
        val FAVORITE_ZONES_ENABLED = booleanPreferencesKey("favorite_zones_enabled")
        val CUSTOM_FAVORITE_ZONES = stringPreferencesKey("custom_favorite_zones")
        val COPILOT_MONITORING_ENABLED = booleanPreferencesKey("copilot_monitoring_enabled")
        val SAVE_HISTORY = booleanPreferencesKey("save_history")
        val CLOUD_BACKUP_CONSENT = booleanPreferencesKey("cloud_backup_consent")
        val DRIVER_RECOVERY_CODE = stringPreferencesKey("driver_recovery_code")
        val SECRET_CAMERA_ENABLED = booleanPreferencesKey("secret_camera_enabled")
        val SECRET_CAMERA_QUALITY = stringPreferencesKey("secret_camera_quality")
        val SECRET_CAMERA_LENS = stringPreferencesKey("secret_camera_lens")
        val SECRET_CAMERA_CUT_MINUTES = intPreferencesKey("secret_camera_cut_minutes")
        val SECRET_CAMERA_MAX_STORAGE_GB = intPreferencesKey("secret_camera_max_storage_gb")
    }

    private val backupPrefs by lazy {
        context.getSharedPreferences("goorno_local_prefs_backup", Context.MODE_PRIVATE)
    }

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Snapshot em memória RAM (Single Source of Truth) para leitura com 0ms de latência
    @Volatile
    private var inMemoryConfigSnapshot: DriverFinancialConfig = DriverFinancialConfig()

    private val _configStateFlow = MutableStateFlow<DriverFinancialConfig>(DriverFinancialConfig())
    val configStateFlow: StateFlow<DriverFinancialConfig> = _configStateFlow.asStateFlow()

    init {
        // 1. Carrega imediatamente o snapshot local para garantir que a RAM nunca inicie com zeros
        try {
            val b = backupPrefs
            if (b.contains("fuel_km_per_liter") || b.contains("target_gross_km")) {
                inMemoryConfigSnapshot = DriverFinancialConfig(
                    driverName = b.getString("driver_name", null) ?: "Motorista",
                    vehicleModel = b.getString("vehicle_model", null) ?: "Carro Padrão",
                    vehiclePlate = b.getString("vehicle_plate", null) ?: "",
                    rodizioAlertEnabled = b.getBoolean("rodizio_alert_enabled", true),
                rodizioExempt = b.getBoolean("rodizio_exempt", false),
                    fuelConsumptionKmPerLiter = if (b.contains("fuel_km_per_liter")) b.getFloat("fuel_km_per_liter", 10.5f).toDouble() else 10.5,
                    fuelPricePerLiter = if (b.contains("fuel_price")) b.getFloat("fuel_price", 5.89f).toDouble() else 5.89,
                    maintenanceCostPerKm = if (b.contains("maintenance_per_km")) b.getFloat("maintenance_per_km", 0.25f).toDouble() else 0.25,
                    fixedExtraCostPerRide = if (b.contains("fixed_extra_cost")) b.getFloat("fixed_extra_cost", 0.0f).toDouble() else 0.0,
                    targetGrossPerKm = if (b.contains("target_gross_km")) b.getFloat("target_gross_km", 2.50f).toDouble() else 2.50,
                    targetGrossPerHour = if (b.contains("target_gross_hour")) b.getFloat("target_gross_hour", 50.00f).toDouble() else 50.00,
                    minGrossPerKm = if (b.contains("min_gross_km")) b.getFloat("min_gross_km", 1.80f).toDouble() else 1.80,
                    minGrossPerHour = if (b.contains("min_gross_hour")) b.getFloat("min_gross_hour", 35.00f).toDouble() else 35.00,
                    targetNetPerKm = if (b.contains("target_net_km")) b.getFloat("target_net_km", 1.30f).toDouble() else 1.30,
                    targetNetPerHour = if (b.contains("target_net_hour")) b.getFloat("target_net_hour", 28.00f).toDouble() else 28.00,
                    yellowToleranceRatio = if (b.contains("yellow_tolerance")) b.getFloat("yellow_tolerance", 0.80f).toDouble() else 0.80,
                    requireGrossPerKm = b.getBoolean("req_gross_km", true),
                    requireGrossPerHour = b.getBoolean("req_gross_hour", true),
                    requireNetPerKm = b.getBoolean("req_net_km", false),
                    requireNetPerHour = b.getBoolean("req_net_hour", false),
                    requirePassengerRating = b.getBoolean("req_passenger_rating", true),
                    forceRedOnBadPassengerRating = b.getBoolean("force_red_on_bad_rating", true),
                    targetGoodPassengerRating = if (b.contains("target_good_passenger_rating")) b.getFloat("target_good_passenger_rating", 4.85f).toDouble() else 4.85,
                    minAcceptablePassengerRating = if (b.contains("min_acceptable_passenger_rating")) b.getFloat("min_acceptable_passenger_rating", 4.70f).toDouble() else 4.70,
                    distantPickupKmThreshold = if (b.contains("distant_pickup_km_threshold")) b.getFloat("distant_pickup_km_threshold", 2.5f).toDouble() else 2.5,
                    shortTripKmThreshold = if (b.contains("short_trip_km_threshold")) b.getFloat("short_trip_km_threshold", 5.0f).toDouble() else 5.0,
                    minConfidenceThreshold = if (b.contains("min_confidence")) b.getFloat("min_confidence", 0.65f).toDouble() else 0.65,
                    overlayOpacityPercent = b.getInt("overlay_opacity", 92),
                    overlayAutoMinimizeSec = b.getInt("overlay_auto_min_sec", 5).coerceIn(3, 7),
                    overlayDisplayStyle = b.getString("overlay_display_style", null) ?: "BANNER_PRO_STREETVIEW",
                    overlayTheme = b.getString("overlay_theme", null) ?: "DARK",
                    overlayFontSize = b.getString("overlay_font_size", null) ?: "G",
                    overlayFontFamily = b.getString("overlay_font_family", null) ?: "SPACE_GROTESK",
                    overlayBubblePosition = b.getString("overlay_bubble_position", null) ?: "BELOW",
                    overlayHorizontalPosition = b.getString("overlay_horizontal_position", null) ?: "RIGHT",
                    showFloatingShortcutBubble = b.getBoolean("show_floating_shortcut_bubble", false),
                    showProfitOnOverlay = b.getBoolean("show_profit_on_overlay", false),
                    showCostOnOverlay = b.getBoolean("show_cost_on_overlay", false),
                    riskAlertEnabled = b.getBoolean("risk_alert_enabled", true),
                    forceRedOnRiskArea = b.getBoolean("force_red_on_risk_area", true),
                    useDefaultRiskKeywords = b.getBoolean("use_default_risk_keywords", true),
                    customRiskZones = b.getString("custom_risk_zones", null) ?: "",
                    favoriteZonesEnabled = b.getBoolean("favorite_zones_enabled", true),
                    customFavoriteZones = b.getString("custom_favorite_zones", null) ?: "",
                    copilotMonitoringEnabled = b.getBoolean("copilot_monitoring_enabled", true),
                    saveHistoryEnabled = b.getBoolean("save_history", true),
                    cloudBackupConsent = b.getBoolean("cloud_backup_consent", false),
                    driverRecoveryCode = b.getString("driver_recovery_code", null) ?: "",
                    secretCameraEnabled = b.getBoolean("secret_camera_enabled", false),
                    secretCameraQuality = b.getString("secret_camera_quality", null) ?: "BAIXA",
                    secretCameraLens = b.getString("secret_camera_lens", null) ?: "FRONTAL",
                    secretCameraCutMinutes = b.getInt("secret_camera_cut_minutes", 5),
                    secretCameraMaxStorageGb = b.getInt("secret_camera_max_storage_gb", 64)
                )
                _configStateFlow.value = inMemoryConfigSnapshot
            }
        } catch (_: Throwable) {}

        // 2. Observa continuamente o DataStore oficial para manter a RAM 100% atualizada
        repositoryScope.launch {
            configFlow.collect { freshConfig ->
                inMemoryConfigSnapshot = freshConfig
                _configStateFlow.value = freshConfig
            }
        }
    }

    /**
     * Consulta ultrarrápida em memória (0ms de latência), perfeita para o AccessibilityService.
     */
    fun getInMemoryConfig(): DriverFinancialConfig = inMemoryConfigSnapshot

    val configFlow: Flow<DriverFinancialConfig> = context.dataStore.data
        .catch { _ ->
            // Blindagem total contra corrupção do DataStore: emite preferências vazias
            // para que o fallback automático carregue os dados das SharedPreferences (backupPrefs) sem crashar!
            emit(emptyPreferences())
        }
        .map { prefs ->
            val b = backupPrefs
            DriverFinancialConfig(
                driverName = prefs[Keys.DRIVER_NAME] ?: b.getString("driver_name", null) ?: "Motorista",
                vehicleModel = prefs[Keys.VEHICLE_MODEL] ?: b.getString("vehicle_model", null) ?: "Carro Padrão",
                vehiclePlate = prefs[Keys.VEHICLE_PLATE] ?: b.getString("vehicle_plate", null) ?: "",
                rodizioAlertEnabled = prefs[Keys.RODIZIO_ALERT_ENABLED] ?: b.getBoolean("rodizio_alert_enabled", true),
                rodizioExempt = prefs[Keys.RODIZIO_EXEMPT] ?: b.getBoolean("rodizio_exempt", false),
                fuelConsumptionKmPerLiter = prefs[Keys.FUEL_KM_PER_LITER] ?: if (b.contains("fuel_km_per_liter")) b.getFloat("fuel_km_per_liter", 10.5f).toDouble() else 10.5,
                fuelPricePerLiter = prefs[Keys.FUEL_PRICE] ?: if (b.contains("fuel_price")) b.getFloat("fuel_price", 5.89f).toDouble() else 5.89,
                maintenanceCostPerKm = prefs[Keys.MAINTENANCE_PER_KM] ?: if (b.contains("maintenance_per_km")) b.getFloat("maintenance_per_km", 0.25f).toDouble() else 0.25,
                fixedExtraCostPerRide = prefs[Keys.FIXED_EXTRA_COST] ?: if (b.contains("fixed_extra_cost")) b.getFloat("fixed_extra_cost", 0.0f).toDouble() else 0.0,
                targetGrossPerKm = prefs[Keys.TARGET_GROSS_KM] ?: if (b.contains("target_gross_km")) b.getFloat("target_gross_km", 2.50f).toDouble() else 2.50,
                targetGrossPerHour = prefs[Keys.TARGET_GROSS_HOUR] ?: if (b.contains("target_gross_hour")) b.getFloat("target_gross_hour", 50.00f).toDouble() else 50.00,
                minGrossPerKm = prefs[Keys.MIN_GROSS_KM] ?: if (b.contains("min_gross_km")) b.getFloat("min_gross_km", 1.80f).toDouble() else 1.80,
                minGrossPerHour = prefs[Keys.MIN_GROSS_HOUR] ?: if (b.contains("min_gross_hour")) b.getFloat("min_gross_hour", 35.00f).toDouble() else 35.00,
                targetNetPerKm = prefs[Keys.TARGET_NET_KM] ?: if (b.contains("target_net_km")) b.getFloat("target_net_km", 1.30f).toDouble() else 1.30,
                targetNetPerHour = prefs[Keys.TARGET_NET_HOUR] ?: if (b.contains("target_net_hour")) b.getFloat("target_net_hour", 28.00f).toDouble() else 28.00,
                yellowToleranceRatio = prefs[Keys.YELLOW_TOLERANCE] ?: if (b.contains("yellow_tolerance")) b.getFloat("yellow_tolerance", 0.80f).toDouble() else 0.80,
                requireGrossPerKm = prefs[Keys.REQ_GROSS_KM] ?: b.getBoolean("req_gross_km", true),
                requireGrossPerHour = prefs[Keys.REQ_GROSS_HOUR] ?: b.getBoolean("req_gross_hour", true),
                requireNetPerKm = prefs[Keys.REQ_NET_KM] ?: b.getBoolean("req_net_km", false),
                requireNetPerHour = prefs[Keys.REQ_NET_HOUR] ?: b.getBoolean("req_net_hour", false),
                requirePassengerRating = prefs[Keys.REQ_PASSENGER_RATING] ?: b.getBoolean("req_passenger_rating", true),
                forceRedOnBadPassengerRating = prefs[Keys.FORCE_RED_ON_BAD_RATING] ?: b.getBoolean("force_red_on_bad_rating", true),
                targetGoodPassengerRating = prefs[Keys.TARGET_GOOD_PASSENGER_RATING] ?: if (b.contains("target_good_passenger_rating")) b.getFloat("target_good_passenger_rating", 4.85f).toDouble() else 4.85,
                minAcceptablePassengerRating = prefs[Keys.MIN_ACCEPTABLE_PASSENGER_RATING] ?: if (b.contains("min_acceptable_passenger_rating")) b.getFloat("min_acceptable_passenger_rating", 4.70f).toDouble() else 4.70,
                distantPickupKmThreshold = prefs[Keys.DISTANT_PICKUP_KM_THRESHOLD] ?: if (b.contains("distant_pickup_km_threshold")) b.getFloat("distant_pickup_km_threshold", 2.5f).toDouble() else 2.5,
                shortTripKmThreshold = prefs[Keys.SHORT_TRIP_KM_THRESHOLD] ?: if (b.contains("short_trip_km_threshold")) b.getFloat("short_trip_km_threshold", 5.0f).toDouble() else 5.0,
                minConfidenceThreshold = prefs[Keys.MIN_CONFIDENCE] ?: if (b.contains("min_confidence")) b.getFloat("min_confidence", 0.65f).toDouble() else 0.65,
                overlayOpacityPercent = prefs[Keys.OVERLAY_OPACITY] ?: b.getInt("overlay_opacity", 92),
                overlayAutoMinimizeSec = (prefs[Keys.OVERLAY_AUTO_MIN_SEC] ?: b.getInt("overlay_auto_min_sec", 5)).coerceIn(3, 7),
                overlayDisplayStyle = prefs[Keys.OVERLAY_DISPLAY_STYLE] ?: b.getString("overlay_display_style", null) ?: "BANNER_PRO_STREETVIEW",
                overlayTheme = prefs[Keys.OVERLAY_THEME] ?: b.getString("overlay_theme", null) ?: "DARK",
                overlayFontSize = prefs[Keys.OVERLAY_FONT_SIZE] ?: b.getString("overlay_font_size", null) ?: "G",
                overlayFontFamily = prefs[Keys.OVERLAY_FONT_FAMILY] ?: b.getString("overlay_font_family", null) ?: "SPACE_GROTESK",
                overlayBubblePosition = prefs[Keys.OVERLAY_BUBBLE_POSITION] ?: b.getString("overlay_bubble_position", null) ?: "BELOW",
                overlayHorizontalPosition = prefs[Keys.OVERLAY_HORIZONTAL_POSITION] ?: b.getString("overlay_horizontal_position", null) ?: "RIGHT",
                showFloatingShortcutBubble = prefs[Keys.SHOW_FLOATING_SHORTCUT_BUBBLE] ?: b.getBoolean("show_floating_shortcut_bubble", true),
                showProfitOnOverlay = prefs[Keys.SHOW_PROFIT_ON_OVERLAY] ?: b.getBoolean("show_profit_on_overlay", false),
                showCostOnOverlay = prefs[Keys.SHOW_COST_ON_OVERLAY] ?: b.getBoolean("show_cost_on_overlay", false),
                riskAlertEnabled = prefs[Keys.RISK_ALERT_ENABLED] ?: b.getBoolean("risk_alert_enabled", true),
                forceRedOnRiskArea = prefs[Keys.FORCE_RED_ON_RISK_AREA] ?: b.getBoolean("force_red_on_risk_area", true),
                useDefaultRiskKeywords = prefs[Keys.USE_DEFAULT_RISK_KEYWORDS] ?: b.getBoolean("use_default_risk_keywords", true),
                customRiskZones = prefs[Keys.CUSTOM_RISK_ZONES] ?: b.getString("custom_risk_zones", null) ?: "",
                favoriteZonesEnabled = prefs[Keys.FAVORITE_ZONES_ENABLED] ?: b.getBoolean("favorite_zones_enabled", true),
                customFavoriteZones = prefs[Keys.CUSTOM_FAVORITE_ZONES] ?: b.getString("custom_favorite_zones", null) ?: "",
                copilotMonitoringEnabled = prefs[Keys.COPILOT_MONITORING_ENABLED] ?: b.getBoolean("copilot_monitoring_enabled", true),
                saveHistoryEnabled = prefs[Keys.SAVE_HISTORY] ?: b.getBoolean("save_history", true),
                cloudBackupConsent = prefs[Keys.CLOUD_BACKUP_CONSENT] ?: b.getBoolean("cloud_backup_consent", false),
                driverRecoveryCode = prefs[Keys.DRIVER_RECOVERY_CODE] ?: b.getString("driver_recovery_code", null) ?: "",
                secretCameraEnabled = prefs[Keys.SECRET_CAMERA_ENABLED] ?: b.getBoolean("secret_camera_enabled", false),
                secretCameraQuality = prefs[Keys.SECRET_CAMERA_QUALITY] ?: b.getString("secret_camera_quality", null) ?: "BAIXA",
                secretCameraLens = prefs[Keys.SECRET_CAMERA_LENS] ?: b.getString("secret_camera_lens", null) ?: "FRONTAL",
                secretCameraCutMinutes = prefs[Keys.SECRET_CAMERA_CUT_MINUTES] ?: b.getInt("secret_camera_cut_minutes", 5),
                secretCameraMaxStorageGb = prefs[Keys.SECRET_CAMERA_MAX_STORAGE_GB] ?: b.getInt("secret_camera_max_storage_gb", 64)
            )
        }

    suspend fun getConfigOnce(): DriverFinancialConfig {
        return inMemoryConfigSnapshot
    }

    suspend fun saveConfig(config: DriverFinancialConfig) {
        inMemoryConfigSnapshot = config
        _configStateFlow.value = config
        try {
            context.dataStore.edit { prefs ->
                prefs[Keys.DRIVER_NAME] = config.driverName
                prefs[Keys.VEHICLE_MODEL] = config.vehicleModel
                prefs[Keys.VEHICLE_PLATE] = config.vehiclePlate
                prefs[Keys.RODIZIO_ALERT_ENABLED] = config.rodizioAlertEnabled
            prefs[Keys.RODIZIO_EXEMPT] = config.rodizioExempt
                prefs[Keys.FUEL_KM_PER_LITER] = config.fuelConsumptionKmPerLiter
                prefs[Keys.FUEL_PRICE] = config.fuelPricePerLiter
                prefs[Keys.MAINTENANCE_PER_KM] = config.maintenanceCostPerKm
                prefs[Keys.FIXED_EXTRA_COST] = config.fixedExtraCostPerRide
                prefs[Keys.TARGET_GROSS_KM] = config.targetGrossPerKm
                prefs[Keys.TARGET_GROSS_HOUR] = config.targetGrossPerHour
                prefs[Keys.MIN_GROSS_KM] = config.minGrossPerKm
                prefs[Keys.MIN_GROSS_HOUR] = config.minGrossPerHour
                prefs[Keys.TARGET_NET_KM] = config.targetNetPerKm
                prefs[Keys.TARGET_NET_HOUR] = config.targetNetPerHour
                prefs[Keys.YELLOW_TOLERANCE] = config.yellowToleranceRatio
                prefs[Keys.REQ_GROSS_KM] = config.requireGrossPerKm
                prefs[Keys.REQ_GROSS_HOUR] = config.requireGrossPerHour
                prefs[Keys.REQ_NET_KM] = config.requireNetPerKm
                prefs[Keys.REQ_NET_HOUR] = config.requireNetPerHour
                prefs[Keys.REQ_PASSENGER_RATING] = config.requirePassengerRating
                prefs[Keys.FORCE_RED_ON_BAD_RATING] = config.forceRedOnBadPassengerRating
                prefs[Keys.TARGET_GOOD_PASSENGER_RATING] = config.targetGoodPassengerRating.coerceIn(3.0, 5.0)
                prefs[Keys.MIN_ACCEPTABLE_PASSENGER_RATING] = config.minAcceptablePassengerRating.coerceIn(3.0, 5.0)
                prefs[Keys.DISTANT_PICKUP_KM_THRESHOLD] = config.distantPickupKmThreshold.coerceIn(0.5, 10.0)
                prefs[Keys.SHORT_TRIP_KM_THRESHOLD] = config.shortTripKmThreshold.coerceIn(1.0, 10.0)
                prefs[Keys.MIN_CONFIDENCE] = config.minConfidenceThreshold
                prefs[Keys.OVERLAY_OPACITY] = config.overlayOpacityPercent.coerceIn(25, 100)
                prefs[Keys.OVERLAY_AUTO_MIN_SEC] = config.overlayAutoMinimizeSec.coerceIn(3, 60)
                prefs[Keys.OVERLAY_DISPLAY_STYLE] = config.overlayDisplayStyle
                prefs[Keys.OVERLAY_THEME] = config.overlayTheme
                prefs[Keys.OVERLAY_FONT_SIZE] = config.overlayFontSize
                prefs[Keys.OVERLAY_FONT_FAMILY] = config.overlayFontFamily
                prefs[Keys.OVERLAY_BUBBLE_POSITION] = config.overlayBubblePosition
                prefs[Keys.OVERLAY_HORIZONTAL_POSITION] = config.overlayHorizontalPosition
                prefs[Keys.SHOW_FLOATING_SHORTCUT_BUBBLE] = config.showFloatingShortcutBubble
                prefs[Keys.SHOW_PROFIT_ON_OVERLAY] = config.showProfitOnOverlay
                prefs[Keys.SHOW_COST_ON_OVERLAY] = config.showCostOnOverlay
                prefs[Keys.RISK_ALERT_ENABLED] = config.riskAlertEnabled
                prefs[Keys.FORCE_RED_ON_RISK_AREA] = config.forceRedOnRiskArea
                prefs[Keys.USE_DEFAULT_RISK_KEYWORDS] = config.useDefaultRiskKeywords
                prefs[Keys.CUSTOM_RISK_ZONES] = config.customRiskZones
                prefs[Keys.FAVORITE_ZONES_ENABLED] = config.favoriteZonesEnabled
                prefs[Keys.CUSTOM_FAVORITE_ZONES] = config.customFavoriteZones
                prefs[Keys.COPILOT_MONITORING_ENABLED] = config.copilotMonitoringEnabled
                prefs[Keys.SAVE_HISTORY] = config.saveHistoryEnabled
                prefs[Keys.CLOUD_BACKUP_CONSENT] = config.cloudBackupConsent
                prefs[Keys.DRIVER_RECOVERY_CODE] = config.driverRecoveryCode.trim()
                prefs[Keys.SECRET_CAMERA_ENABLED] = config.secretCameraEnabled
                prefs[Keys.SECRET_CAMERA_QUALITY] = config.secretCameraQuality
                prefs[Keys.SECRET_CAMERA_LENS] = config.secretCameraLens
                prefs[Keys.SECRET_CAMERA_CUT_MINUTES] = config.secretCameraCutMinutes
                prefs[Keys.SECRET_CAMERA_MAX_STORAGE_GB] = config.secretCameraMaxStorageGb
            }
        } catch (_: Throwable) {
            // Se o DataStore estiver bloqueado, o espelho em SharedPreferences abaixo garante a persistência imediata
        }

        // Blindagem Local Dupla: espelho imediato em SharedPreferences para imunidade a atualizações de APK
        try {
            backupPrefs.edit().apply {
                putString("driver_name", config.driverName)
                putString("vehicle_model", config.vehicleModel)
                putString("vehicle_plate", config.vehiclePlate)
                putBoolean("rodizio_alert_enabled", config.rodizioAlertEnabled)
            putBoolean("rodizio_exempt", config.rodizioExempt)
                putFloat("fuel_km_per_liter", config.fuelConsumptionKmPerLiter.toFloat())
                putFloat("fuel_price", config.fuelPricePerLiter.toFloat())
                putFloat("maintenance_per_km", config.maintenanceCostPerKm.toFloat())
                putFloat("fixed_extra_cost", config.fixedExtraCostPerRide.toFloat())
                putFloat("target_gross_km", config.targetGrossPerKm.toFloat())
                putFloat("target_gross_hour", config.targetGrossPerHour.toFloat())
                putFloat("min_gross_km", config.minGrossPerKm.toFloat())
                putFloat("min_gross_hour", config.minGrossPerHour.toFloat())
                putFloat("target_net_km", config.targetNetPerKm.toFloat())
                putFloat("target_net_hour", config.targetNetPerHour.toFloat())
                putFloat("yellow_tolerance", config.yellowToleranceRatio.toFloat())
                putBoolean("req_gross_km", config.requireGrossPerKm)
                putBoolean("req_gross_hour", config.requireGrossPerHour)
                putBoolean("req_net_km", config.requireNetPerKm)
                putBoolean("req_net_hour", config.requireNetPerHour)
                putBoolean("req_passenger_rating", config.requirePassengerRating)
                putBoolean("force_red_on_bad_rating", config.forceRedOnBadPassengerRating)
                putFloat("target_good_passenger_rating", config.targetGoodPassengerRating.toFloat())
                putFloat("min_acceptable_passenger_rating", config.minAcceptablePassengerRating.toFloat())
                putFloat("distant_pickup_km_threshold", config.distantPickupKmThreshold.toFloat())
                putFloat("short_trip_km_threshold", config.shortTripKmThreshold.toFloat())
                putFloat("min_confidence", config.minConfidenceThreshold.toFloat())
                putInt("overlay_opacity", config.overlayOpacityPercent)
                putInt("overlay_auto_min_sec", config.overlayAutoMinimizeSec)
                putString("overlay_display_style", config.overlayDisplayStyle)
                putString("overlay_theme", config.overlayTheme)
                putString("overlay_font_size", config.overlayFontSize)
                putString("overlay_font_family", config.overlayFontFamily)
                putString("overlay_bubble_position", config.overlayBubblePosition)
                putString("overlay_horizontal_position", config.overlayHorizontalPosition)
                putBoolean("show_floating_shortcut_bubble", config.showFloatingShortcutBubble)
                putBoolean("show_profit_on_overlay", config.showProfitOnOverlay)
                putBoolean("show_cost_on_overlay", config.showCostOnOverlay)
                putBoolean("risk_alert_enabled", config.riskAlertEnabled)
                putBoolean("force_red_on_risk_area", config.forceRedOnRiskArea)
                putBoolean("use_default_risk_keywords", config.useDefaultRiskKeywords)
                putString("custom_risk_zones", config.customRiskZones)
                putBoolean("favorite_zones_enabled", config.favoriteZonesEnabled)
                putString("custom_favorite_zones", config.customFavoriteZones)
                putBoolean("copilot_monitoring_enabled", config.copilotMonitoringEnabled)
                putBoolean("save_history", config.saveHistoryEnabled)
                putBoolean("cloud_backup_consent", config.cloudBackupConsent)
                putString("driver_recovery_code", config.driverRecoveryCode.trim())
                putBoolean("secret_camera_enabled", config.secretCameraEnabled)
                putString("secret_camera_quality", config.secretCameraQuality)
                putString("secret_camera_lens", config.secretCameraLens)
                putInt("secret_camera_cut_minutes", config.secretCameraCutMinutes)
                putInt("secret_camera_max_storage_gb", config.secretCameraMaxStorageGb)
                apply()
            }
        } catch (_: Throwable) {
        }

        // Sincronização na nuvem estritamente condicionada ao consentimento explícito do motorista (LGPD)
        if (config.cloudBackupConsent) {
            repositoryScope.launch(Dispatchers.IO) {
                try {
                    val phone = com.creativeam.goorno.data.license.LicenseManager.getSavedWhatsApp(context)
                    if (phone.length >= 10) {
                        // Preserva as ofertas já existentes na nuvem ao sincronizar alterações de configurações locais
                        val existingBackup = com.creativeam.goorno.data.cloud.CloudSyncManager.restoreBackupByDriverCode(phone).getOrNull()
                        val currentCloudOffers = existingBackup?.second ?: emptyList()
                        com.creativeam.goorno.data.cloud.CloudSyncManager.uploadBackupByDriverCode(
                            driverCode = phone,
                            config = config,
                            offers = currentCloudOffers
                        )
                    }
                } catch (_: Exception) {
                    // Silencioso se offline, garante que a persistência local nunca falhe
                }
            }
        }
    }
}
