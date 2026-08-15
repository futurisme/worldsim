import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

# SideMenu toggle button
old_toggle = """            // Toggle Button
            Surface(
                shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                color = Color(0xFF5A1423),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
                modifier = Modifier
                    .height(48.dp)
                    .width(24.dp)
                    .clickable { viewModel.isSidePanelExpanded = !viewModel.isSidePanelExpanded }
            )"""

new_toggle = """            // Toggle Button
            val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
            val view = androidx.compose.ui.platform.LocalView.current
            Surface(
                shape = RoundedCornerShape(topEnd = 12.dp, bottomEnd = 12.dp),
                color = Color(0xFF5A1423),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
                modifier = Modifier
                    .height(48.dp)
                    .width(24.dp)
                    .clickable { 
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                        viewModel.isSidePanelExpanded = !viewModel.isSidePanelExpanded 
                    }
            )"""
content = content.replace(old_toggle, new_toggle)

# HudHeader buttons
old_speed = """.clickable { viewModel.gameSpeed = sp }"""
new_speed = """.clickable { 
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                                    viewModel.gameSpeed = sp 
                                }"""
content = content.replace(old_speed, new_speed)

hud_header_def = """fun HudHeader(viewModel: GameViewModel) {"""
hud_header_new = """fun HudHeader(viewModel: GameViewModel) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current"""
content = content.replace(hud_header_def, hud_header_new)

with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)
