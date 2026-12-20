package ru.pishi.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0A0908)
val Panel = Color(0xFF141210)
val PanelRaised = Color(0xFF1C1A18)
val Gold = Color(0xFFD4922A)
val GoldDim = Color(0xFF8A6230)
val Cream = Color(0xFFF3EEE6)
val Mute = Color(0xFF9A9186)
val Line = Color(0xFF2E2A26)
val Danger = Color(0xFFE0B4A4)
val Incoming = Color(0xFF1A1816)
val Outgoing = Color(0xFF3A2A18)
val FieldFill = Color(0xFF12100E)

private val FieldShape = RoundedCornerShape(2.dp)
private val ButtonShape = RoundedCornerShape(2.dp)

@Composable
fun BrandHeader(trailing: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_pishi_logo),
                contentDescription = "Пиши",
                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(10.dp))
            Text("Пиши", color = Cream, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(trailing, color = Mute, fontSize = 11.sp, letterSpacing = 1.4.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Box(Modifier.width(36.dp).height(2.dp).background(Gold))
    }
}

@Composable
fun Eyebrow(text: String) {
    Text(text, color = Gold, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.6.sp)
}

@Composable
fun ScreenTitle(text: String) {
    Text(text, color = Cream, fontSize = 34.sp, fontWeight = FontWeight.Bold, lineHeight = 38.sp)
}

@Composable
fun ScreenLead(text: String) {
    Text(text, color = Mute, fontSize = 15.sp, lineHeight = 22.sp)
}

@Composable
fun LineField(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    placeholder: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    error: Boolean = false,
) {
    var visible by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        if (label.isNotBlank()) {
            Text(label, color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(8.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(color = Cream, fontSize = 16.sp),
            cursorBrush = SolidColor(Gold),
            visualTransformation = if (password && !visible) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, if (error) Gold else Line, FieldShape)
                .background(FieldFill, FieldShape)
                .padding(horizontal = 14.dp, vertical = 15.dp),
            decorationBox = { inner ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty() && placeholder.isNotBlank()) {
                            Text(placeholder, color = Mute, fontSize = 16.sp)
                        }
                        inner()
                    }
                    if (password) {
                        Spacer(Modifier.width(8.dp))
                        EyeToggle(visible) { visible = !visible }
                    }
                }
            },
        )
    }
}

@Composable
fun ComposerField(value: String, onValue: (String) -> Unit, placeholder: String = "Сообщение") {
    BasicTextField(
        value = value,
        onValueChange = onValue,
        singleLine = true,
        textStyle = TextStyle(color = Cream, fontSize = 16.sp),
        cursorBrush = SolidColor(Gold),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, Line, FieldShape)
            .background(FieldFill, FieldShape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, color = Mute, fontSize = 16.sp)
                inner()
            }
        },
    )
}

@Composable
fun GoldAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(ButtonShape)
            .background(if (enabled) Gold else Gold.copy(alpha = 0.45f), ButtonShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text, color = Bg, fontWeight = FontWeight.Bold, fontSize = 16.sp)
        Text("→", color = Bg, fontWeight = FontWeight.Bold, fontSize = 20.sp)
    }
}

@Composable
fun GhostAction(text: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Line, ButtonShape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Cream, fontSize = 15.sp)
    }
}

@Composable
fun FooterSwitch(prefix: String, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(prefix, color = Mute, fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        Text(
            action,
            color = Gold,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clickable(onClick = onClick),
        )
    }
}

@Composable
fun RememberRow(checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
        Checkbox(
            checked = checked,
            onCheckedChange = onChange,
            colors = CheckboxDefaults.colors(checkedColor = Gold, uncheckedColor = Mute),
        )
        Text("Запомнить пароль", color = Cream)
    }
}

@Composable
fun NoticeCard(text: String, listed: Boolean = false) {
    if (text.isBlank()) return
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .border(1.dp, if (listed) Gold else Line, FieldShape)
            .background(Panel, FieldShape),
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(if (listed) Gold else Gold.copy(alpha = 0.85f)))
        Text(
            text,
            color = if (listed) Cream else Danger,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
        )
    }
}

@Composable
fun OutlinePanel(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .border(1.dp, Line, FieldShape)
            .background(Panel, FieldShape)
            .padding(14.dp)
    ) { content() }
}

@Composable
fun SquareAvatar(name: String, size: Dp = 48.dp, accent: Boolean = false) {
    Box(
        Modifier
            .size(size)
            .border(1.dp, if (accent) Gold else Line, RoundedCornerShape(2.dp))
            .background(PanelRaised, RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initialsOf(name), color = if (accent) Gold else Cream, fontWeight = FontWeight.SemiBold, fontSize = (size.value * 0.32f).sp)
    }
}

@Composable
fun IconSquare(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .border(1.dp, Line, RoundedCornerShape(2.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
fun SearchGlyph() {
    Canvas(Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(Cream, radius = size.minDimension * 0.32f, style = stroke)
        drawLine(
            Cream,
            Offset(size.width * 0.68f, size.height * 0.68f),
            Offset(size.width * 0.9f, size.height * 0.9f),
            strokeWidth = 1.6.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun PlusGlyph(color: Color = Cream) {
    Canvas(Modifier.size(16.dp)) {
        val w = 1.8.dp.toPx()
        drawLine(color, Offset(size.width / 2, size.height * 0.18f), Offset(size.width / 2, size.height * 0.82f), w, StrokeCap.Round)
        drawLine(color, Offset(size.width * 0.18f, size.height / 2), Offset(size.width * 0.82f, size.height / 2), w, StrokeCap.Round)
    }
}

@Composable
fun BackGlyph() {
    Canvas(Modifier.size(18.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.62f, size.height * 0.18f)
            lineTo(size.width * 0.28f, size.height * 0.5f)
            lineTo(size.width * 0.62f, size.height * 0.82f)
        }
        drawPath(path, Cream, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable
fun ClipGlyph() {
    Canvas(Modifier.size(18.dp)) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(
            color = Mute,
            topLeft = Offset(size.width * 0.28f, size.height * 0.12f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.36f, size.height * 0.7f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx(), 6.dp.toPx()),
            style = stroke,
        )
    }
}

@Composable
fun MicGlyph(color: Color = Gold) {
    Canvas(Modifier.size(16.dp)) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        drawRoundRect(
            color = color,
            topLeft = Offset(size.width * 0.36f, size.height * 0.12f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.28f, size.height * 0.46f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
            style = stroke,
        )
        drawArc(
            color = color,
            startAngle = 10f,
            sweepAngle = 160f,
            useCenter = false,
            topLeft = Offset(size.width * 0.24f, size.height * 0.28f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.52f, size.height * 0.42f),
            style = stroke,
        )
        drawLine(color, Offset(size.width / 2, size.height * 0.7f), Offset(size.width / 2, size.height * 0.86f), 1.6.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
fun PlayGlyph() {
    Canvas(Modifier.size(14.dp)) {
        val path = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.18f)
            lineTo(size.width * 0.82f, size.height * 0.5f)
            lineTo(size.width * 0.28f, size.height * 0.82f)
            close()
        }
        drawPath(path, Bg)
    }
}

@Composable
fun EyeToggle(visible: Boolean, onClick: () -> Unit) {
    Canvas(Modifier.size(20.dp).clickable(onClick = onClick)) {
        val stroke = Stroke(width = 1.5.dp.toPx())
        drawOval(
            color = Mute,
            topLeft = Offset(size.width * 0.08f, size.height * 0.28f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.84f, size.height * 0.44f),
            style = stroke,
        )
        drawCircle(if (visible) Gold else Mute, radius = size.minDimension * 0.12f)
        if (!visible) {
            drawLine(Mute, Offset(size.width * 0.18f, size.height * 0.78f), Offset(size.width * 0.82f, size.height * 0.22f), 1.5.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
fun LoginArt() {
    Box(Modifier.fillMaxWidth().height(168.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = Stroke(width = 1.4.dp.toPx())
            drawCircle(Line, radius = size.minDimension * 0.46f, style = stroke)
            drawCircle(Gold.copy(alpha = 0.8f), radius = 3.dp.toPx(), center = Offset(size.width * 0.72f, size.height * 0.28f))
            drawLine(Gold, Offset(size.width * 0.62f, size.height * 0.3f), Offset(size.width * 0.78f, size.height * 0.3f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(Gold, Offset(size.width * 0.78f, size.height * 0.3f), Offset(size.width * 0.78f, size.height * 0.46f), 2.dp.toPx(), StrokeCap.Round)
            val bubble = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        left = size.width * 0.28f,
                        top = size.height * 0.32f,
                        right = size.width * 0.68f,
                        bottom = size.height * 0.62f,
                        radiusX = 28.dp.toPx(),
                        radiusY = 28.dp.toPx(),
                    )
                )
            }
            drawPath(bubble, Cream, style = Stroke(width = 1.8.dp.toPx()))
            drawLine(Cream, Offset(size.width * 0.38f, size.height * 0.44f), Offset(size.width * 0.5f, size.height * 0.44f), 2.dp.toPx(), StrokeCap.Round)
            drawLine(Cream, Offset(size.width * 0.38f, size.height * 0.52f), Offset(size.width * 0.56f, size.height * 0.52f), 2.dp.toPx(), StrokeCap.Round)
        }
        Text(
            "СООБЩЕНИЕ НАЙДЕНО",
            color = Mute,
            fontSize = 10.sp,
            letterSpacing = 1.2.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 4.dp),
        )
    }
}

@Composable
fun ChatGlyph(selected: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val color = if (selected) Gold else Mute
        val stroke = Stroke(width = 1.6.dp.toPx())
        drawRoundRect(
            color,
            topLeft = Offset(size.width * 0.08f, size.height * 0.12f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.58f, size.height * 0.48f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
            style = stroke,
        )
        drawRoundRect(
            color,
            topLeft = Offset(size.width * 0.34f, size.height * 0.38f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.58f, size.height * 0.48f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(8.dp.toPx(), 8.dp.toPx()),
            style = stroke,
        )
    }
}

@Composable
fun PersonGlyph() {
    Canvas(Modifier.size(22.dp)) {
        val stroke = Stroke(width = 1.6.dp.toPx())
        drawCircle(Gold, radius = size.minDimension * 0.16f, center = Offset(size.width / 2, size.height * 0.32f), style = stroke)
        drawArc(
            Gold,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(size.width * 0.18f, size.height * 0.48f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.64f, size.height * 0.5f),
            style = stroke,
        )
    }
}

@Composable
fun ProfileGlyph(selected: Boolean) {
    Canvas(Modifier.size(22.dp)) {
        val color = if (selected) Gold else Mute
        val stroke = Stroke(width = 1.6.dp.toPx())
        drawCircle(color, radius = size.minDimension * 0.16f, center = Offset(size.width / 2, size.height * 0.32f), style = stroke)
        drawArc(
            color,
            startAngle = 200f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(size.width * 0.18f, size.height * 0.48f),
            size = androidx.compose.ui.geometry.Size(size.width * 0.64f, size.height * 0.5f),
            style = stroke,
        )
    }
}

@Composable
fun BottomTabs(chatsSelected: Boolean, onChats: () -> Unit, onProfile: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Bg)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onChats).padding(8.dp)) {
                ChatGlyph(chatsSelected)
                Spacer(Modifier.height(4.dp))
                Text("Чаты", color = if (chatsSelected) Gold else Mute, fontSize = 12.sp)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onProfile).padding(8.dp)) {
                ProfileGlyph(!chatsSelected)
                Spacer(Modifier.height(4.dp))
                Text("Профиль", color = if (!chatsSelected) Gold else Mute, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun FilterTab(text: String, selected: Boolean, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick).padding(end = 18.dp, bottom = 8.dp)) {
        Text(text, color = if (selected) Cream else Mute, fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.width(28.dp).height(2.dp).background(if (selected) Gold else Color.Transparent))
    }
}

@Composable
fun UnreadBadge(count: Int) {
    if (count <= 0) return
    Box(
        Modifier.size(22.dp).clip(CircleShape).background(Gold),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 9) "9+" else count.toString(), color = Bg, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SectionLabel(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp)) {
        Text(text, color = Mute, fontSize = 11.sp, letterSpacing = 1.4.sp)
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f).height(1.dp).background(Line))
    }
}

@Composable
fun ChatRow(
    title: String,
    preview: String,
    stamp: String,
    unread: Int,
    onClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            SquareAvatar(title, accent = unread > 0)
            if (unread > 0) {
                Box(Modifier.width(3.dp).height(48.dp).background(Gold).align(Alignment.CenterStart))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Cream, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(preview, color = Mute, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(stamp, color = Mute, fontSize = 12.sp)
            Spacer(Modifier.height(6.dp))
            UnreadBadge(unread)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Line.copy(alpha = 0.7f)))
}
