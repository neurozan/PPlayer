package io.github.pdjm.pplayer.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import io.github.pdjm.pplayer.ui.theme.AppColors

/**
 * A ring around the row the remote is on, seen from across the room: put before the row's click.
 * Only with keys (a TV remote, a keyboard); a touched screen shows nothing new. Everything else
 * focusable has the theme's stronger focus shade (PPlayerTheme).
 */
fun Modifier.focusRing(shape: Shape = RoundedCornerShape(12.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val keys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    onFocusChanged { focused = it.isFocused }
        .then(if (focused && keys) Modifier.border(3.dp, AppColors.Accent, shape) else Modifier)
}
