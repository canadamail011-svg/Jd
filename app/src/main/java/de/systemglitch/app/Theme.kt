package de.systemglitch.app

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.random.Random

object GC {
    val Red = Color(0xFFFF1A1A)
    val DarkRed = Color(0xFF3A0000)
    val Green = Color(0xFF00FF41)
    val DimGreen = Color(0xFF1F9E3C)
    val Panel = Color(0xFF0E0E0E)
    val Grey = Color(0xFFBBBBBB)
}

val Mono = FontFamily.Monospace

@Composable
fun GlitchTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = GC.Red,
            onPrimary = Color.Black,
            background = Color.Black,
            surface = GC.Panel,
            onSurface = GC.Green,
            onBackground = GC.Green
        ),
        content = content
    )
}

/** Liefert die aktuelle Frame-Zeit in ms; Lesen im Draw-Block löst nur Neuzeichnen aus. */
@Composable
fun rememberFrameMillis(): State<Long> {
    val s = remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) withFrameMillis { s.longValue = it }
    }
    return s
}

@Composable
fun GButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = GC.Green,
    enabled: Boolean = true
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier,
        border = BorderStroke(1.dp, if (enabled) color else color.copy(alpha = 0.3f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = color,
            disabledContentColor = color.copy(alpha = 0.3f)
        ),
        shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Text(text, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** Text mit gelegentlichem Chromatic-Aberration-Zucken. */
@Composable
fun GlitchText(text: String, fontSize: TextUnit, modifier: Modifier = Modifier, color: Color = GC.Red) {
    var off by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(900, 3200))
            repeat(Random.nextInt(3, 7)) {
                off = Random.nextFloat() * 14f - 7f
                delay(45)
            }
            off = 0f
        }
    }
    Box(modifier) {
        Text(
            text, color = Color(0xAA00FFFF), fontSize = fontSize, fontFamily = Mono, fontWeight = FontWeight.Bold,
            modifier = Modifier.offset { IntOffset(-off.roundToInt(), 0) }
        )
        Text(
            text, color = Color(0xAAFF00FF), fontSize = fontSize, fontFamily = Mono, fontWeight = FontWeight.Bold,
            modifier = Modifier.offset { IntOffset(off.roundToInt(), 0) }
        )
        Text(text, color = color, fontSize = fontSize, fontFamily = Mono, fontWeight = FontWeight.Bold)
    }
}
