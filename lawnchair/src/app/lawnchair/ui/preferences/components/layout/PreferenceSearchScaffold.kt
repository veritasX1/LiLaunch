package app.lawnchair.ui.preferences.components.layout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.lawnchair.ui.preferences.components.LiCupertino
import com.android.launcher3.R
import li.material.LiGlas
import li.material.LiMaterial
import li.material.liMaterial

/**
 * LiLaunch (c9d8ee28 A3): Seite mit Suche wie die iOS-Einstellungen – Kopfzeile mit Scroll-Kante
 * ([LiNavigationLayout]) und darunter das Suchfeld, das mit dem großen Titel wegscrollt.
 */
@Composable
fun PreferenceSearchScaffold(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    isExpandedScreen: Boolean,
    modifier: Modifier = Modifier,
    placeholder: @Composable (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    val state = rememberLiNavigationState()
    val direction = LocalLayoutDirection.current
    Scaffold(
        modifier = modifier.nestedScroll(state.nestedScrollConnection),
        bottomBar = { BottomSpacer() },
        containerColor = LiCupertino.groupedBackground(),
    ) { padding ->
        LiNavigationLayout(
            backArrowVisible = true,
            label = label,
            isExpandedScreen = isExpandedScreen,
            state = state,
            actions = actions,
            header = { LiSearchField(value, onValueChange, placeholder) },
        ) { top ->
            content(
                PaddingValues(
                    start = padding.calculateStartPadding(direction),
                    top = top,
                    end = padding.calculateEndPadding(direction),
                    bottom = padding.calculateBottomPadding(),
                ),
            )
        }
    }
}

/**
 * Suchfeld wie Kit 27 („Suchfeld in der Leiste“ 5565:33306): Kapsel 44 aus Liquid Glass Small,
 * Lupe links (Rand 11, Abstand 4), Text Medium 17, rechts ⓧ zum Leeren. Beim Tippen steht daneben
 * „Abbrechen“ (iOS-Einstellungen; im Kit an der Stelle ein Mikrofon, das LiLaunch nicht hat).
 * Platzhalterfarbe und Größe der nachgezeichneten Symbole sind Annahmen.
 */
@Composable
private fun LiSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: @Composable (() -> Unit)?,
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val secondary = LiCupertino.secondaryLabel()
    val dark = LiCupertino.isDark()
    val textStyle = TextStyle(color = LiCupertino.label(), fontSize = 17.sp, fontWeight = FontWeight.Medium)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .height(FIELD_HEIGHT)
                .liMaterial(LiMaterial.REGULAR, RoundedCornerShape(percent = 50), dunkel = dark, glas = LiGlas.KLEIN)
                .padding(start = 11.dp, end = 10.dp),
        ) {
            MagnifierGlyph(secondary)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty() && placeholder != null) {
                    CompositionLocalProvider(
                        LocalContentColor provides secondary,
                        LocalTextStyle provides textStyle.copy(color = secondary),
                    ) { placeholder() }
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = textStyle,
                    cursorBrush = SolidColor(LiCupertino.tint()),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                )
            }
            if (value.isNotEmpty()) {
                val clear = stringResource(R.string.action_delete)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                        ) { onValueChange("") }
                        .semantics { contentDescription = clear },
                ) { ClearGlyph(secondary) }
            }
        }
        if (focused) {
            Text(
                text = stringResource(android.R.string.cancel),
                fontSize = 17.sp,
                color = LiCupertino.tint(),
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clickable(role = Role.Button) {
                        onValueChange("")
                        focusManager.clearFocus()
                    },
            )
        }
    }
}

/** SF „magnifyingglass“ nachgezeichnet. */
@Composable
private fun MagnifierGlyph(color: Color) {
    Canvas(Modifier.size(18.dp)) {
        val stroke = 2.dp.toPx()
        val r = size.width * 0.33f
        val c = Offset(r + stroke / 2, r + stroke / 2)
        drawCircle(color, r, c, style = Stroke(stroke))
        val d = r * 0.7071f
        drawLine(color, Offset(c.x + d, c.y + d), Offset(size.width - stroke / 2, size.height - stroke / 2), stroke, StrokeCap.Round)
    }
}

/** SF „xmark.circle.fill“ nachgezeichnet. */
@Composable
private fun ClearGlyph(color: Color) {
    Canvas(Modifier.size(17.dp)) {
        drawCircle(color.copy(alpha = 0.6f))
        val s = size.width * 0.3f
        val stroke = 1.6.dp.toPx()
        drawLine(Color.White, Offset(s, s), Offset(size.width - s, size.height - s), stroke, StrokeCap.Round)
        drawLine(Color.White, Offset(size.width - s, s), Offset(s, size.height - s), stroke, StrokeCap.Round)
    }
}

private val FIELD_HEIGHT = 44.dp
