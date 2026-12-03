package com.miopet.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miopet.app.core.Pet
import com.miopet.app.core.ReminderTime
import com.miopet.app.core.Species
import com.miopet.app.util.PhotoStore
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** A screen with a custom top bar (back arrow + title) and scrolling content. */
@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    scroll: Boolean = true,
    actions: @Composable RowScope.() -> Unit = {},
    bottomBar: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            } else Spacer(Modifier.width(12.dp))
            Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f), maxLines = 1)
            actions()
        }
        if (scroll) {
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp)) {
                content()
                Spacer(Modifier.height(24.dp))
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth()) { content() }
        }
        if (bottomBar != null) {
            // Always visible (outside the scroll area), so Save can never be hidden below the fold.
            Surface(color = Color.White, shadowElevation = 8.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), content = bottomBar)
            }
        }
    }
}

@Composable
fun MioCard(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    val m = if (onClick != null) modifier.clip(shape).clickable(onClick = onClick) else modifier
    Surface(modifier = m.fillMaxWidth(), shape = shape, color = color, shadowElevation = 1.dp) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false
) {
    Button(
        onClick = onClick,
        enabled = enabled && !loading,
        modifier = modifier.fillMaxWidth().height(52.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MioColors.Green, contentColor = Color.White)
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.5.dp)
        else Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, danger: Boolean = false) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().height(50.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = if (danger) MioColors.PinkDark else MioColors.GreenDark)
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboard: KeyboardType = KeyboardType.Text,
    singleLine: Boolean = true,
    password: Boolean = false,
    showPassword: Boolean = false,
    error: String? = null,
    placeholder: String? = null,
    minLines: Int = 1,
    /** Shows a microphone button: speak and the English text is added to the field. */
    dictate: Boolean = false
) {
    val speak: (() -> Unit)? = if (dictate) rememberDictation { spoken -> onChange(com.miopet.app.core.Dictation.append(value, spoken)) } else null
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        trailingIcon = speak?.let { f -> { IconButton(onClick = f) { Text("🎤") } } },
        singleLine = singleLine,
        minLines = minLines,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        visualTransformation = if (password && !showPassword) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MioColors.Green,
            focusedLabelColor = MioColors.GreenDark,
            cursorColor = MioColors.Green,
            unfocusedContainerColor = Color.White,
            focusedContainerColor = Color.White
        ),
        modifier = modifier.fillMaxWidth()
    )
}

/** Decimal number input. Keeps only digits and a single dot. */
@Composable
fun NumField(value: String, onChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, suffix: String? = null, error: String? = null) {
    OutlinedTextField(
        value = value,
        onValueChange = { s ->
            val clean = s.replace(',', '.').filter { it.isDigit() || it == '.' }
            if (clean.count { it == '.' } <= 1 && clean.length <= 9) onChange(clean)
        },
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MioColors.Green,
            focusedLabelColor = MioColors.GreenDark,
            cursorColor = MioColors.Green,
            unfocusedContainerColor = Color.White,
            focusedContainerColor = Color.White
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .padding(end = 8.dp)
            .clip(shape)
            .background(if (selected) MioColors.Green else Color.White)
            .border(1.dp, if (selected) MioColors.Green else MioColors.Line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(text, color = if (selected) Color.White else MioColors.Ink, style = MaterialTheme.typography.labelLarge)
    }
}

/** Single-choice chips in a horizontally scrolling row. Tapping the selected chip again clears it when [allowClear]. */
@Composable
fun ChipRow(options: List<String>, selected: String?, onSelect: (String?) -> Unit, allowClear: Boolean = false) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        options.forEach { o ->
            Chip(o, o == selected) { if (allowClear && o == selected) onSelect(null) else onSelect(o) }
        }
    }
}

@Composable
fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MioColors.Muted, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
}

@Composable
fun SectionHeader(title: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = MioColors.Green, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clickable(onClick = onAction).padding(4.dp))
    }
}

/** 1 to 5 score selector. */
@Composable
fun ScoreRow(value: Int?, onChange: (Int?) -> Unit, low: String, high: String) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (1..5).forEach { n ->
                val sel = value == n
                Box(
                    Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (sel) MioColors.Green else Color.White)
                        .border(1.dp, if (sel) MioColors.Green else MioColors.Line, RoundedCornerShape(14.dp))
                        .clickable { onChange(if (sel) null else n) },
                    contentAlignment = Alignment.Center
                ) { Text(n.toString(), color = if (sel) Color.White else MioColors.Ink, fontWeight = FontWeight.SemiBold) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(low, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
            Text(high, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
        }
    }
}

@Composable
fun PetAvatar(pet: Pet?, size: Dp, photoVersion: Int = 0, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val bmp = remember(pet?.id, photoVersion) { pet?.let { PhotoStore.load(ctx, it.id)?.asImageBitmap() } }
    Box(
        modifier.size(size).clip(CircleShape).background(MioColors.MintCard),
        contentAlignment = Alignment.Center
    ) {
        if (bmp != null) Image(bmp, contentDescription = pet?.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        else Text((pet?.species ?: Species.DOG).emoji, fontSize = (size.value * 0.5f).sp)
    }
}

@Composable
fun EmojiBadge(emoji: String, bg: Color, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
        Text(emoji, fontSize = (size.value * 0.5f).sp)
    }
}

@Composable
fun Tile(label: String, value: String, unit: String, emoji: String, bg: Color, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    MioCard(modifier = modifier, color = bg, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 18.sp)
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = MioColors.Muted)
        }
        Spacer(Modifier.height(8.dp))
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(unit, style = MaterialTheme.typography.bodySmall, color = MioColors.Muted)
    }
}

@Composable
fun EmptyState(emoji: String, title: String, text: String, actionText: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 44.sp)
        Spacer(Modifier.height(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MioColors.Muted, textAlign = TextAlign.Center)
        if (actionText != null) {
            Spacer(Modifier.height(16.dp))
            PrimaryButton(actionText, onAction, Modifier.width(220.dp))
        }
    }
}

@Composable
fun Banner(text: String, bg: Color = MioColors.Warn, fg: Color = MioColors.WarnDark, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), color = bg) {
        Text(text, color = fg, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirmText: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    danger: Boolean = false
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmText, color = if (danger) MioColors.PinkDark else MioColors.GreenDark, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel", color = MioColors.Muted) } }
    )
}

@Composable
fun DropdownField(label: String, options: List<String>, selected: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .border(1.dp, MioColors.Line, RoundedCornerShape(12.dp))
                .clickable { open = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(if (label.isBlank()) selected else "$label: $selected", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { o -> DropdownMenuItem(text = { Text(o) }, onClick = { open = false; onSelect(o) }) }
        }
    }
}

@Composable
fun TimeField(hour: Int, minute: Int, onChange: (Int, Int) -> Unit, label: String = "Time") {
    val ctx = LocalContext.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .border(1.dp, MioColors.Line, RoundedCornerShape(14.dp))
            .clickable { TimePickerDialog(ctx, { _, h, m -> onChange(h, m) }, hour, minute, false).show() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = MioColors.Muted, modifier = Modifier.weight(1f))
        Text(ReminderTime.timeText(hour, minute), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun DateField(epochMillis: Long, onChange: (Long) -> Unit, label: String = "Date") {
    val ctx = LocalContext.current
    val zone = ZoneId.systemDefault()
    val d = Instant.ofEpochMilli(epochMillis).atZone(zone).toLocalDate()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .border(1.dp, MioColors.Line, RoundedCornerShape(14.dp))
            .clickable {
                DatePickerDialog(ctx, { _, y, m, day ->
                    onChange(LocalDate.of(y, m + 1, day).atStartOfDay(zone).toInstant().toEpochMilli())
                }, d.year, d.monthValue - 1, d.dayOfMonth).show()
            }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = MioColors.Muted, modifier = Modifier.weight(1f))
        Text(d.toString(), style = MaterialTheme.typography.titleMedium)
    }
}

/** Simple bar chart. [values] and [labels] must have the same size. Draws an optional dashed average line. */
@Composable
fun BarChart(values: List<Double>, labels: List<String>, modifier: Modifier = Modifier, average: Double? = null, color: Color = MioColors.Green) {
    val maxV = (values.maxOrNull() ?: 0.0).coerceAtLeast(1.0) * 1.15
    Column(modifier.fillMaxWidth()) {
        Canvas(Modifier.fillMaxWidth().height(130.dp)) {
            val w = size.width
            val h = size.height
            // grid
            for (i in 0..3) {
                val y = h - h * i / 3f
                drawLine(MioColors.Line, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
            }
            if (values.isNotEmpty()) {
                val slot = w / values.size
                val barW = slot * 0.5f
                values.forEachIndexed { i, v ->
                    val bh = (v / maxV * h).toFloat()
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(i * slot + (slot - barW) / 2f, h - bh),
                        size = Size(barW, bh.coerceAtLeast(2f)),
                        cornerRadius = CornerRadius(8f, 8f)
                    )
                }
                if (average != null && average > 0) {
                    val y = h - (average / maxV * h).toFloat()
                    drawLine(MioColors.BlueDark, Offset(0f, y), Offset(w, y), strokeWidth = 3f, cap = StrokeCap.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEach { l ->
                Text(l, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MioColors.Muted, maxLines = 1)
            }
        }
    }
}

@Composable
fun Sparkline(values: List<Double>, modifier: Modifier = Modifier, color: Color = MioColors.Green) {
    Canvas(modifier.height(36.dp).width(110.dp)) {
        if (values.size < 2) return@Canvas
        val mn = values.minOrNull()!!
        val mx = values.maxOrNull()!!
        val range = (mx - mn).takeIf { it > 1e-9 } ?: 1.0
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = (size.height - ((v - mn) / range * (size.height - 8f) + 4f)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 4f, cap = StrokeCap.Round))
    }
}

fun fmtNum(s: String): Double? = s.trim().takeIf { it.isNotEmpty() && it != "." }?.toDoubleOrNull()
