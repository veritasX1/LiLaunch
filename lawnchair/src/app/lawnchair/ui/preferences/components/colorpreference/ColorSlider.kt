package app.lawnchair.ui.preferences.components.colorpreference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.lawnchair.ui.preferences.components.LiCupertino
import app.lawnchair.ui.preferences.components.layout.PreferenceTemplate
import com.android.launcher3.R
import com.android.launcher3.util.MSDLPlayerWrapper
import com.google.android.msdl.data.model.MSDLToken
import kotlin.math.roundToInt
import li.ui.LiRegler

/**
 * LiLaunch (c9d8ee28, Michelle 0.2.143): Farbregler wie im iOS-Farbwähler (UIColorPickerViewController,
 * „Regler“) – der Farbverlauf ist die Spur ([LiRegler] mit farbverlauf), der Knopf zeigt die gewählte
 * Farbe; Name links, Wert rechts in Sekundärfarbe. Statt Materials Slider mit grauer Spur.
 */
@Composable
private fun ColorSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    verlauf: Brush,
    current: Color,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit,
) {
    val mMSDLPlayerWrapper = MSDLPlayerWrapper.INSTANCE.get(LocalContext.current)
    PreferenceTemplate(
        modifier = modifier,
        title = {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = label)
                Text(text = valueText, color = LiCupertino.secondaryLabel())
            }
        },
        description = {
            LiRegler(
                wert = value,
                onAendern = {
                    mMSDLPlayerWrapper.playToken(MSDLToken.DRAG_INDICATOR_CONTINUOUS)
                    onValueChange(it)
                },
                bereich = range,
                dunkel = LiCupertino.isDark(),
                farbverlauf = verlauf,
                knopfFarbe = current,
                modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
            )
        },
    )
}

@Composable
fun RgbColorSlider(
    label: String,
    colorStart: Color,
    colorEnd: Color,
    value: Int,
    current: Color,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit,
) {
    ColorSliderRow(
        label = label,
        valueText = value.toString(),
        value = value.toFloat(),
        range = 0f..255f,
        verlauf = Brush.horizontalGradient(listOf(colorStart, colorEnd)),
        current = current,
        modifier = modifier,
        // Ganze Werte wie bisher (Anzeige und Hex)
        onValueChange = { onValueChange(it.roundToInt().toFloat()) },
    )
}

/**
 * [hue] 0–359, [saturation] und [brightness] 0–1: die übrigen Werte der Farbe, damit Spur und Knopf
 * die echte Wirkung zeigen (Sättigung von Grau zur vollen Farbe, Helligkeit von Schwarz zur Farbe).
 */
@Composable
fun HsbColorSlider(
    type: HsbSliderType,
    hue: Float,
    saturation: Float,
    brightness: Float,
    modifier: Modifier = Modifier,
    onValueChange: (Float) -> Unit,
) {
    val current = Color.hsv(hue.coerceIn(0f, 359f), saturation, brightness)
    val (label, value, range) = when (type) {
        HsbSliderType.HUE -> Triple(stringResource(id = R.string.hsb_hue), hue, 0f..359f)
        HsbSliderType.SATURATION -> Triple(stringResource(id = R.string.hsb_saturation), saturation, 0f..1f)
        HsbSliderType.BRIGHTNESS -> Triple(stringResource(id = R.string.hsb_brightness), brightness, 0f..1f)
    }
    val verlauf = when (type) {
        HsbSliderType.HUE -> Brush.horizontalGradient(
            (0..360 step 30).map { Color.hsv(it.toFloat().coerceAtMost(359f), 1f, 1f) },
        )
        HsbSliderType.SATURATION -> Brush.horizontalGradient(
            listOf(Color.hsv(hue, 0f, brightness), Color.hsv(hue, 1f, brightness)),
        )
        HsbSliderType.BRIGHTNESS -> Brush.horizontalGradient(
            listOf(Color.hsv(hue, saturation, 0f), Color.hsv(hue, saturation, 1f)),
        )
    }
    val valueText = if (type == HsbSliderType.HUE) {
        "${value.roundToInt()}°"
    } else {
        stringResource(id = R.string.n_percent, (value * 100).roundToInt())
    }
    ColorSliderRow(
        label = label,
        valueText = valueText,
        value = value,
        range = range,
        verlauf = verlauf,
        current = current,
        modifier = modifier,
        onValueChange = onValueChange,
    )
}

enum class HsbSliderType {
    HUE,
    SATURATION,
    BRIGHTNESS,
}
