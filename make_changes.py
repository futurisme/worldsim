import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

# 1. Haptic feedback in MapLayer
map_layer_start = content.find("fun MapLayer(viewModel: GameViewModel) {")
if map_layer_start != -1:
    box_start = content.find("Box(", map_layer_start)
    haptic_inject = """    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current

    """
    content = content[:box_start] + haptic_inject + content[box_start:]

tap_gesture = """                        val clicked = viewModel.territories.findLast { 
                            it.bounds.contains(Offset(mapX, mapY)) &&
                            it.clickRegion.contains(mapX.toInt(), mapY.toInt()) 
                        }
                        
                        viewModel.selectedTerritory = clicked"""
                        
new_tap_gesture = """                        val clicked = viewModel.territories.findLast { 
                            it.bounds.contains(Offset(mapX, mapY)) &&
                            it.clickRegion.contains(mapX.toInt(), mapY.toInt()) 
                        }
                        
                        if (clicked != null && clicked != viewModel.selectedTerritory) {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                        }
                        
                        viewModel.selectedTerritory = clicked"""
content = content.replace(tap_gesture, new_tap_gesture)

# 2. SideMenuButton update
side_menu_btn = """fun SideMenuButton(icon: String, label: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(icon, fontSize = 18.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(label, color = Color(0xFFFDE6D5), fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}"""

new_side_menu_btn = """fun SideMenuButton(icon: String, label: String, onClick: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable { 
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                    onClick() 
                }
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(icon, fontSize = 18.sp)
            Spacer(modifier = Modifier.width(12.dp))
            Text(label, color = Color(0xFFFDE6D5), fontSize = 14.sp, fontWeight = FontWeight.Medium)
        }
        HorizontalDivider(color = Color(0xFF8A6B53), thickness = 0.5.dp)
    }
}"""
content = content.replace(side_menu_btn, new_side_menu_btn)

# 3. SideMenu changes
content = content.replace('Text("DEPARTMENTS", color = Color(0xFFCD9C74), fontSize = 11.sp, fontWeight = FontWeight.Bold)\n                        HorizontalDivider(color = Color(0xFF8A6B53))', '')

# Padding changes for SideMenu
old_side_padding = 'modifier = Modifier.fillMaxHeight().padding(top = 90.dp, bottom = 90.dp)'
new_side_padding = 'modifier = Modifier.fillMaxHeight().padding(top = 60.dp, bottom = 40.dp)'
content = content.replace(old_side_padding, new_side_padding)

# 4. HudHeader height
old_hud_padding = """        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 6.dp)
        ) {"""
new_hud_padding = """        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {"""
content = content.replace(old_hud_padding, new_hud_padding)

with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)
