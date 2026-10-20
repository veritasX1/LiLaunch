/*
 * Copyright 2026, LiSoftware
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package app.lawnchair.applibrary

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.annotation.WorkerThread
import app.lawnchair.flowerpot.Flowerpot
import com.android.launcher3.R
import com.android.launcher3.model.data.AppInfo
import java.text.Collator

/**
 * LiLaunch (Karte 582a1950): Kategorien der App-Mediathek wie iOS 18, aber nach festen Regeln statt
 * nach Nutzung (Wertekompass, keine Auswertung des Verhaltens). Reihenfolge der Regeln je App:
 * 1. Lawnchairs Flowerpot-Listen (Paketnamen, Stand 2019, lokal in assets/flowerpot)
 * 2. die Kategorie, die die App selbst angibt (ApplicationInfo.category)
 * 3. System-Apps → Dienstprogramme, alles andere → Andere.
 * Namen nach Apples Categories.framework (Richard 20.10.), „Andere“ ist dort nicht belegt.
 * Die Reihenfolge der Kacheln ist fest ([Category.entries]); „Vorschläge“ fehlt bewusst, weil iOS
 * sie aus dem Nutzungsverhalten errechnet.
 */
enum class Category(@StringRes val title: Int) {
    RECENT(R.string.lilaunch_library_recent),
    UTILITIES(R.string.lilaunch_library_utilities),
    SOCIAL(R.string.lilaunch_library_social),
    PRODUCTIVITY(R.string.lilaunch_library_productivity),
    CREATIVITY(R.string.lilaunch_library_creativity),
    ENTERTAINMENT(R.string.lilaunch_library_entertainment),
    INFORMATION(R.string.lilaunch_library_information),
    TRAVEL(R.string.lilaunch_library_travel),
    SHOPPING(R.string.lilaunch_library_shopping),
    HEALTH(R.string.lilaunch_library_health),
    EDUCATION(R.string.lilaunch_library_education),
    LIFESTYLE(R.string.lilaunch_library_lifestyle),
    GAMES(R.string.lilaunch_library_games),
    OTHER(R.string.lilaunch_library_other),
    // Phase 5: nur über AppLibraryView (gesperrt + ausgeblendet), nie aus categorize()
    HIDDEN(R.string.lilaunch_library_hidden),
}

object AppLibraryCategories {

    /** „Kürzlich hinzugefügt“: selbst installierte Apps der letzten 30 Tage, neueste zuerst. */
    private const val RECENT_DAYS = 30L
    private const val RECENT_MAX = 8

    private val POTS = mapOf(
        "TOOLS" to Category.UTILITIES,
        "PERSONALIZATION" to Category.UTILITIES,
        "LIBRARIES_AND_DEMO" to Category.UTILITIES,
        "COMMUNICATION" to Category.SOCIAL,
        "SOCIAL" to Category.SOCIAL,
        "DATING" to Category.SOCIAL,
        "PRODUCTIVITY" to Category.PRODUCTIVITY,
        "BUSINESS" to Category.PRODUCTIVITY,
        "FINANCE" to Category.PRODUCTIVITY,
        "ART_AND_DESIGN" to Category.CREATIVITY,
        "PHOTOGRAPHY" to Category.CREATIVITY,
        "ENTERTAINMENT" to Category.ENTERTAINMENT,
        "MUSIC" to Category.ENTERTAINMENT,
        "VIDEO" to Category.ENTERTAINMENT,
        "COMICS" to Category.ENTERTAINMENT,
        "EVENTS" to Category.ENTERTAINMENT,
        "SPORTS" to Category.ENTERTAINMENT,
        "NEWS" to Category.INFORMATION,
        "BOOKS_AND_REFERENCE" to Category.INFORMATION,
        "WEATHER" to Category.INFORMATION,
        "MAPS_AND_NAVIGATION" to Category.TRAVEL,
        "AUTO_AND_VEHICLES" to Category.TRAVEL,
        "SHOPPING" to Category.SHOPPING,
        "FOOD_AND_DRINK" to Category.SHOPPING,
        "HEALTH_AND_FITNESS" to Category.HEALTH,
        "MEDICAL" to Category.HEALTH,
        "EDUCATION" to Category.EDUCATION,
        "PARENTING" to Category.EDUCATION,
        "LIFESTYLE" to Category.LIFESTYLE,
        "HOUSE_AND_HOME" to Category.LIFESTYLE,
        "BEAUTY" to Category.LIFESTYLE,
        "GAME" to Category.GAMES,
    )

    private fun fromDeclared(category: Int): Category? = when (category) {
        ApplicationInfo.CATEGORY_GAME -> Category.GAMES
        ApplicationInfo.CATEGORY_AUDIO, ApplicationInfo.CATEGORY_VIDEO -> Category.ENTERTAINMENT
        ApplicationInfo.CATEGORY_IMAGE -> Category.CREATIVITY
        ApplicationInfo.CATEGORY_SOCIAL -> Category.SOCIAL
        ApplicationInfo.CATEGORY_NEWS -> Category.INFORMATION
        ApplicationInfo.CATEGORY_MAPS -> Category.TRAVEL
        ApplicationInfo.CATEGORY_PRODUCTIVITY -> Category.PRODUCTIVITY
        ApplicationInfo.CATEGORY_ACCESSIBILITY -> Category.UTILITIES
        else -> null
    }

    /** Teilt die Apps in Kategorien; leere fallen weg, Apps je Kategorie alphabetisch. */
    @WorkerThread
    fun categorize(context: Context, apps: List<AppInfo>): List<Pair<Category, List<AppInfo>>> {
        val pm = context.packageManager
        val byKey = HashMap<String, Category>()
        runCatching {
            Flowerpot.Manager.getInstance(context).categorizeApps(apps).forEach { (pot, list) ->
                val category = POTS[pot] ?: return@forEach
                list.forEach { byKey[it.toComponentKey().toString()] = category }
            }
        }
        val result = LinkedHashMap<Category, MutableList<AppInfo>>()
        val recent = mutableListOf<Pair<Long, AppInfo>>()
        val since = System.currentTimeMillis() - RECENT_DAYS * 24 * 60 * 60 * 1000
        apps.forEach { app ->
            val info = app.targetPackage?.let { pkg ->
                runCatching { pm.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0)) }.getOrNull()
            }
            val system = info != null && info.flags and ApplicationInfo.FLAG_SYSTEM != 0
            val category = byKey[app.toComponentKey().toString()]
                ?: info?.let { fromDeclared(it.category) }
                ?: if (system) Category.UTILITIES else Category.OTHER
            result.getOrPut(category) { mutableListOf() }.add(app)
            if (!system && info != null) {
                val installed = runCatching {
                    pm.getPackageInfo(info.packageName, PackageManager.PackageInfoFlags.of(0)).firstInstallTime
                }.getOrDefault(0L)
                if (installed >= since) recent += installed to app
            }
        }
        val collator = Collator.getInstance()
        val sorted = Category.entries.filter { it != Category.HIDDEN }.mapNotNull { category ->
            val list = if (category == Category.RECENT) {
                recent.sortedByDescending { it.first }.take(RECENT_MAX).map { it.second }
            } else {
                result[category]?.sortedWith { a, b -> collator.compare(a.title.toString(), b.title.toString()) }
            }
            list?.takeIf { it.isNotEmpty() }?.let { category to it }
        }
        return sorted
    }
}
