/*
 * Copyright 2021, Lawnchair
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

package app.lawnchair.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val base = Typography()

/**
 * LiLaunch (c9d8ee28 A4 / 9af8e6e9): Systemschrift (sans-serif, auf Pixel Roboto Flex/Google Sans je
 * nach System) statt der mitgelieferten Google Sans Flex, Größen, Zeilenhöhen und Laufweiten nach den
 * iOS-Textstilen im Kit 27 (A.4, Dynamic Type „Large“). Zuordnung der Material-Rollen:
 * display/headline Large → Large Title, Medium → Title 1, Small → Title 2; title Large → Title 3,
 * Medium → Headline, Small → Subheadline betont; body Large → Body, Medium → Subheadline, Small →
 * Footnote; label Large → Subheadline betont (Knöpfe, Annahme), Medium → Caption 1, Small → Caption 2.
 * Die *Emphasized-Rollen nehmen das betonte Gewicht des Kits (Bold bzw. Semibold).
 */
private fun TextStyle.ios(size: Int, line: Int, tracking: Double, weight: FontWeight = FontWeight.Normal) = copy(
    fontFamily = FontFamily.Default,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    fontWeight = weight,
)

// Kit 27: Semibold ist 590 – Android rundet auf 600
private val Semibold = FontWeight.SemiBold
private val Bold = FontWeight.Bold

val Typography = Typography(
    displayLarge = base.displayLarge.ios(34, 41, 0.40),
    displayMedium = base.displayMedium.ios(28, 34, 0.38),
    displaySmall = base.displaySmall.ios(22, 28, -0.26),
    headlineLarge = base.headlineLarge.ios(34, 41, 0.40),
    headlineMedium = base.headlineMedium.ios(28, 34, 0.38),
    headlineSmall = base.headlineSmall.ios(22, 28, -0.26),
    titleLarge = base.titleLarge.ios(20, 25, -0.45),
    titleMedium = base.titleMedium.ios(17, 22, -0.43, Semibold),
    titleSmall = base.titleSmall.ios(15, 20, -0.23, Semibold),
    bodyLarge = base.bodyLarge.ios(17, 22, -0.43),
    bodyMedium = base.bodyMedium.ios(15, 20, -0.23),
    bodySmall = base.bodySmall.ios(13, 18, -0.08),
    labelLarge = base.labelLarge.ios(15, 20, -0.23, Semibold),
    labelMedium = base.labelMedium.ios(12, 16, 0.0),
    labelSmall = base.labelSmall.ios(11, 13, 0.06),
    displayLargeEmphasized = base.displayLargeEmphasized.ios(34, 41, 0.40, Bold),
    displayMediumEmphasized = base.displayMediumEmphasized.ios(28, 34, 0.38, Bold),
    displaySmallEmphasized = base.displaySmallEmphasized.ios(22, 28, -0.26, Bold),
    headlineLargeEmphasized = base.headlineLargeEmphasized.ios(34, 41, 0.40, Bold),
    headlineMediumEmphasized = base.headlineMediumEmphasized.ios(28, 34, 0.38, Bold),
    headlineSmallEmphasized = base.headlineSmallEmphasized.ios(22, 28, -0.26, Bold),
    titleLargeEmphasized = base.titleLargeEmphasized.ios(20, 25, -0.45, Semibold),
    titleMediumEmphasized = base.titleMediumEmphasized.ios(17, 22, -0.43, Semibold),
    titleSmallEmphasized = base.titleSmallEmphasized.ios(15, 20, -0.23, Semibold),
    bodyLargeEmphasized = base.bodyLargeEmphasized.ios(17, 22, -0.43, Semibold),
    bodyMediumEmphasized = base.bodyMediumEmphasized.ios(15, 20, -0.23, Semibold),
    bodySmallEmphasized = base.bodySmallEmphasized.ios(13, 18, -0.08, Semibold),
    labelLargeEmphasized = base.labelLargeEmphasized.ios(15, 20, -0.23, Semibold),
    labelMediumEmphasized = base.labelMediumEmphasized.ios(12, 16, 0.0, Semibold),
    labelSmallEmphasized = base.labelSmallEmphasized.ios(11, 13, 0.06, Semibold),
)
