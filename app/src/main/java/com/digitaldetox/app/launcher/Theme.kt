package com.digitaldetox.app.launcher

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.digitaldetox.app.R

private val TextColor = Color(0xFFE6E9F0)
private val BorderColor = Color(0xFF8A94AB)

private val DetoxTypography = Typography(
    displayLarge = TextStyle(fontSize = 56.sp, lineHeight = 64.sp, fontWeight = FontWeight.Light),
    bodyLarge = TextStyle(fontSize = 22.sp, lineHeight = 30.sp),
)

@Composable
fun DetoxTheme(content: @Composable () -> Unit) {
    val background = colorResource(R.color.background)
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = TextColor,
            onPrimary = background,
            background = background,
            onBackground = TextColor,
            surface = background,
            onSurface = TextColor,
            outline = BorderColor,
        ),
        typography = DetoxTypography,
        content = content,
    )
}

@Composable
internal fun LauncherDialog(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                content()
            }
        }
    }
}
