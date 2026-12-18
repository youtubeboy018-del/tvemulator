package com.example.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsScanner(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    suspend fun scanLaunchableApps(addedPackages: Set<String>): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val found = linkedMapOf<String, InstalledAppInfo>()

            val standardIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val leanbackIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)

            val standardResolves = queryActivitiesCompat(standardIntent)
            val leanbackResolves = queryActivitiesCompat(leanbackIntent)

            val leanbackPackages = leanbackResolves.mapNotNull { it.activityInfo?.packageName }.toSet()

            for (resolve in (standardResolves + leanbackResolves)) {
                val activityInfo = resolve.activityInfo ?: continue
                val pkg = activityInfo.packageName ?: continue
                if (pkg == context.packageName) continue
                if (found.containsKey(pkg)) continue

                val appInfo = activityInfo.applicationInfo
                val label = resolve.loadLabel(pm)?.toString()?.trim().orEmpty()
                    .ifEmpty { appInfo.loadLabel(pm)?.toString()?.trim().orEmpty() }
                    .ifEmpty { pkg }

                val isGame = isLikelyGame(pkg, label, appInfo)
                found[pkg] = InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    isGame = isGame,
                    isLeanback = leanbackPackages.contains(pkg),
                    isAlreadyAdded = addedPackages.contains(pkg)
                )
            }

            found.values.sortedWith(
                compareByDescending<InstalledAppInfo> { PresetLibrary.isFreeFireOrShooter(it.packageName, it.label) }
                    .thenByDescending { it.isGame }
                    .thenBy { it.label.lowercase() }
            )
        }

    fun loadAppIcon(packageName: String): Drawable? =
        runCatching { pm.getApplicationIcon(packageName) }.getOrNull()

    fun createLaunchIntent(packageName: String): Intent? {
        val leanback = pm.getLeanbackLaunchIntentForPackage(packageName)
        if (leanback != null) {
            leanback.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return leanback
        }
        val standard = pm.getLaunchIntentForPackage(packageName)
        return standard?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
    }

    private fun queryActivitiesCompat(intent: Intent) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

    private fun isLikelyGame(pkg: String, label: String, appInfo: ApplicationInfo): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            appInfo.category == ApplicationInfo.CATEGORY_GAME
        ) {
            return true
        }
        val lowerPkg = pkg.lowercase()
        val lowerLabel = label.lowercase()
        val keywords = listOf(
            "freefire", "free fire", "pubg", "bgmi", "cod", "call of duty",
            "roblox", "minecraft", "asphalt", "standoff", "shooter", "arena",
            "garena", "tencent", "supercell", "gameloft", "game", "racing",
            "battle", "legends", "combat", "sniper", "fortnite", "fifa", "efootball"
        )
        return keywords.any { lowerPkg.contains(it) || lowerLabel.contains(it) }
    }
}
