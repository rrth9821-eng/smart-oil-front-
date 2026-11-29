package com.example.smartoil.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 프로토타입의 SVG 아이콘 경로 (24×24 기준) */
object Icons24 {
    val home = listOf("M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6H9v6H5a1 1 0 0 1-1-1z")
    val chart = listOf("M5 20V10M12 20V4M19 20v-7")
    val clock = listOf("M20 12a8 8 0 1 1-16 0a8 8 0 1 1 16 0", "M12 8v4l3 2")
    val car = listOf("M5 16l1.5-5.5A2 2 0 0 1 8.4 9h7.2a2 2 0 0 1 1.9 1.5L19 16", "M4 16h16v3H4z")
    val pin = listOf("M12 21s7-6.2 7-11.5A7 7 0 0 0 5 9.5C5 14.8 12 21 12 21z", "M14.5 9.5a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0")
    val back = listOf("M15 5l-7 7 7 7")
    val close = listOf("M6 6l12 12M18 6L6 18")
    val check = listOf("M5 12.5l4.5 4.5L19 7.5")
    val user = listOf("M15.5 8.5a3.5 3.5 0 1 1-7 0a3.5 3.5 0 1 1 7 0", "M5 20c0-3.6 3.1-6 7-6s7 2.4 7 6")
    val search = listOf("M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0", "M15.5 15.5L20 20")
    val plus = listOf("M12 5v14M5 12h14")
    val drop = listOf("M12 3s-6 6.8-6 11a6 6 0 0 0 12 0c0-4.2-6-11-6-11z")
    val nav = listOf("M12 3l7 18-7-4-7 4z")
}

@Composable
fun SvgIcon(
    paths: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    strokeWidth: Float = 2f,
    filled: Boolean = false,
) {
    val parsed = remember(paths) { paths.map { PathParser().parsePathString(it).toPath() } }
    Canvas(modifier.size(size)) {
        scale(this.size.minDimension / 24f, pivot = Offset.Zero) {
            parsed.forEach { p ->
                if (filled) drawPath(p, color)
                else drawPath(p, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/** 스마트 오일 마크: 물방울 안에 경로 */
@Composable
fun SmartOilLogo(size: Dp = 132.dp, withRing: Boolean = true) {
    val drop = remember { PathParser().parsePathString("M66 22 C 66 22 36 56 36 78 a 30 30 0 0 0 60 0 C 96 56 66 22 66 22 Z").toPath() }
    val route = remember { PathParser().parsePathString("M54 90 C 54 78 78 82 78 68").toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.minDimension / 132f, pivot = Offset.Zero) {
            if (withRing) {
                drawCircle(SO.surface, radius = 65f, center = Offset(66f, 66f))
                drawCircle(SO.border, radius = 65f, center = Offset(66f, 66f), style = Stroke(2f))
            }
            drawPath(drop, SO.yellow)
            drawPath(route, SO.bg, style = Stroke(5f, cap = StrokeCap.Round))
            drawCircle(SO.bg, radius = 5f, center = Offset(54f, 91f))
            drawCircle(SO.bg, radius = 6.5f, center = Offset(78f, 66f))
            drawCircle(SO.yellow, radius = 2.5f, center = Offset(78f, 66f))
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    enabled: Boolean = true,
    loading: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = SO.yellow, contentColor = SO.onYellow,
            disabledContainerColor = SO.yellowDim, disabledContentColor = SO.onYellow,
        ),
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = SO.onYellow, strokeWidth = 2.5.dp)
        else Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 56.dp) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, SO.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = SO.surfaceLow, contentColor = SO.text),
    ) { Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
}

@Composable
fun SoTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = { Text(placeholder, color = SO.placeholder) },
        singleLine = true,
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = SO.text, unfocusedTextColor = SO.text,
            focusedContainerColor = SO.surface, unfocusedContainerColor = SO.surface,
            focusedBorderColor = SO.yellow, unfocusedBorderColor = SO.border,
            focusedLabelColor = SO.yellow, unfocusedLabelColor = SO.sub,
            cursorColor = SO.yellow,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    highlight: Boolean = false,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(SO.surface)
            .border(if (highlight) 1.5.dp else 1.dp, if (highlight) SO.yellow else SO.border, RoundedCornerShape(20.dp))
            .padding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content,
    )
}

@Composable
fun Tag(text: String, background: Color = SO.yellowTint, color: Color = SO.yellowSoft) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(background).padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

@Composable
fun ScreenTitle(title: String, subtitle: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, color = SO.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = SO.sub, fontSize = 14.sp)
    }
}

@Composable
fun SectionTitle(text: String) = Text(text, color = SO.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, sub: String? = null, enabled: Boolean = true) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = if (enabled) SO.text else SO.placeholder, fontSize = 15.sp)
            if (sub != null) Text(sub, color = SO.sub, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SO.onYellow, checkedTrackColor = SO.yellow,
                uncheckedThumbColor = SO.sub, uncheckedTrackColor = SO.border, uncheckedBorderColor = SO.border,
            ),
        )
    }
}

@Composable
fun BackRow(onBack: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "뒤로", onClick = onBack),
        contentAlignment = Alignment.Center,
    ) { SvgIcon(Icons24.back, SO.text) }
}

/** 막대그래프 (값 목록과 라벨, 마지막 막대 강조) */
@Composable
fun MiniBars(values: List<Double>, labels: List<String>, color: Color, activeColor: Color, labelsOnTop: Boolean) {
    if (values.isEmpty()) return
    val max = values.max()
    val min = if (labelsOnTop) values.min() - (max - values.min()).coerceAtLeast(0.1) else 0.0
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { i, v ->
            val active = i == values.lastIndex
            val h = (if (max - min <= 0) 1.0 else (v - min) / (max - min)).coerceIn(0.15, 1.0)
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (labelsOnTop) Text(labels[i], color = if (active) SO.text else SO.sub, fontSize = 10.sp)
                Box(Modifier.width(22.dp).height((56 * h).dp).clip(RoundedCornerShape(6.dp)).background(if (active) activeColor else color))
                if (!labelsOnTop) Text(labels[i], color = if (active) SO.text else SO.sub, fontSize = 10.sp)
            }
        }
    }
}
