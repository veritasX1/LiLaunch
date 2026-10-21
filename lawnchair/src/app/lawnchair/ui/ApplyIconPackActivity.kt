/*
 * Copyright 2026, Lawnchair
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package app.lawnchair.ui

import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.lawnchair.icons.CustomAdaptiveIconDrawable
import app.lawnchair.preferences.PreferenceManager
import app.lawnchair.ui.preferences.iconPackIntents
import com.android.launcher3.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ApplyIconPackActivity : ComponentActivity() {

    companion object {
        const val EXTRA_PACKAGE_NAME = "packageName"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val packPackageName = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()
        if (packPackageName.isEmpty()) {
            finish()
            return
        }

        lifecycleScope.launch {
            val info = withContext(Dispatchers.IO) { resolveIconPackInfo(packPackageName) }
            if (info == null) {
                finish()
                return@launch
            }
            // LiLaunch (c9d8ee28 A1): Hinweis wie iOS statt Material-Blatt; der Name des Pakets steht
            // im Text, ein Symbol zeigen iOS-Hinweise nicht
            CupertinoAlert(this@ApplyIconPackActivity).show(
                getString(R.string.apply_icon_pack_title),
                info.first,
                listOf(
                    CupertinoAlert.Action(getText(R.string.action_apply)) {
                        PreferenceManager.getInstance(this@ApplyIconPackActivity).iconPackPackage.set(packPackageName)
                        finish()
                    },
                ),
                onCancel = { finish() },
            )
        }
    }

    private fun resolveIconPackInfo(packageName: String): Pair<String, Drawable>? {
        val pm = this.packageManager
        val resolveInfo = iconPackIntents
            .flatMap { pm.queryIntentActivities(it, 0) }
            .firstOrNull { it.activityInfo.packageName == packageName }
            ?: return null
        val name = resolveInfo.loadLabel(pm).toString()
        val icon = CustomAdaptiveIconDrawable.wrapNonNull(resolveInfo.loadIcon(pm))
        return name to icon
    }
}
