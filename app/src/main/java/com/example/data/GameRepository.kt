package com.example.data

import kotlinx.coroutines.flow.Flow

class GameRepository(
    private val dao: GameProfileDao,
    private val scanner: InstalledAppsScanner
) {
    val addedGames: Flow<List<GameKeyProfile>> = dao.observeAllProfiles()

    suspend fun getAllProfilesSnapshot(): List<GameKeyProfile> = dao.getAllProfilesSnapshot()

    suspend fun getProfile(packageName: String): GameKeyProfile? = dao.getProfileByPackage(packageName)

    suspend fun addGameWithAutoPreset(app: InstalledAppInfo): GameKeyProfile {
        val existing = dao.getProfileByPackage(app.packageName)
        if (existing != null) return existing

        val preset = PresetLibrary.defaultPresetForGame(
            app.packageName,
            app.label,
            com.example.service.KeyMapperRuntimeBridge.activeInputMode.value
        )
        val bindings = PresetLibrary.createBindingsForPreset(preset)
        val profile = GameKeyProfile(
            packageName = app.packageName,
            gameName = app.label,
            presetStyle = preset,
            autoActivateOnLaunch = true,
            showHudOverlay = true,
            hudOpacity = 0.72f,
            aimSensitivity = 1.4f,
            bindingsJson = PresetLibrary.serializeBindings(bindings),
            lastPlayedAt = System.currentTimeMillis(),
            addedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(profile)
        return profile
    }

    suspend fun addFreeFireDemoProfile(): GameKeyProfile {
        val pkg = "com.dts.freefireth"
        val existing = dao.getProfileByPackage(pkg)
        if (existing != null) return existing

        val bindings = PresetLibrary.createBindingsForPreset(PresetStyle.FREE_FIRE_PC_EMULATOR)
        val profile = GameKeyProfile(
            packageName = pkg,
            gameName = "Free Fire (Preset Ready)",
            presetStyle = PresetStyle.FREE_FIRE_PC_EMULATOR,
            autoActivateOnLaunch = true,
            showHudOverlay = true,
            hudOpacity = 0.72f,
            aimSensitivity = 1.5f,
            bindingsJson = PresetLibrary.serializeBindings(bindings),
            lastPlayedAt = System.currentTimeMillis(),
            addedAt = System.currentTimeMillis()
        )
        dao.upsertProfile(profile)
        return profile
    }

    suspend fun saveProfile(profile: GameKeyProfile) {
        dao.upsertProfile(profile)
    }

    suspend fun removeGame(packageName: String) {
        dao.deleteByPackage(packageName)
    }

    suspend fun markPlayed(packageName: String) {
        dao.touchLastPlayed(packageName, System.currentTimeMillis())
    }

    suspend fun scanInstalledApps(addedPackages: Set<String>): List<InstalledAppInfo> =
        scanner.scanLaunchableApps(addedPackages)
}
