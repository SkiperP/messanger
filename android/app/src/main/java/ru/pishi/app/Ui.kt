package ru.pishi.app

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Bg = Color(0xFF0B0B0B)
val Panel = Color(0xFF141413)
val Gold = Color(0xFFC98432)
val Cream = Color(0xFFF3EEE6)
val Mute = Color(0xFF9A9186)
val Line = Color(0xFF3A342C)
val Danger = Color(0xFFE0B4A4)

private val FieldShape = RoundedCornerShape(4.dp)
private val ButtonShape = RoundedCornerShape(4.dp)

@Composable
fun BrandHeader(trailing: String) {
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_pishi_logo),
                contentDescription = "Пиши",
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)),
                contentScale = ContentScale.Crop,
            )
            Spacer(Modifier.width(10.dp))
            Text("Пиши", color = Cream, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Text(trailing, color = Mute, fontSize = 11.sp, letterSpacing = 1.2.sp)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Line))
        Box(Modifier.width(42.dp).height(2.dp).background(Gold))
    }
}

@Composable
fun Eyebrow(text: String) {
    Text(text, color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.4.sp)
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
) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = Cream, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Spacer(Modifier.height(8.dp))
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = true,
            textStyle = TextStyle(color = Cream, fontSize = 16.sp),
            cursorBrush = SolidColor(Gold),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = if (password) KeyboardType.Password else keyboard),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Line, FieldShape)
                .background(Panel, FieldShape)
                .padding(horizontal = 14.dp, vertical = 14.dp),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty() && placeholder.isNotBlank()) {
                        Text(placeholder, color = Mute, fontSize = 16.sp)
                    }
                    inner()
                }
            },
        )
    }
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
        Checkbox(checked = checked, onCheckedChange = onChange, colors = CheckboxDefaults.colors(checkedColor = Gold, uncheckedColor = Mute))
        Text("Запомнить пароль", color = Cream)
    }
}

@Composable
fun NoticeCard(text: String, listed: Boolean = false) {
    if (text.isBlank()) return
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, if (listed) Gold else Line, FieldShape)
            .background(Panel, FieldShape)
            .padding(14.dp)
    ) {
        Text(text, color = if (listed) Cream else Danger, fontSize = 15.sp, lineHeight = 22.sp)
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
