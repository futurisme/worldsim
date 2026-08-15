import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

# Let's map current colors back to our new scheme.
# Current Map BG:
# Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFFF8FAFC)) {
# Actually, the base Surface uses Color(0xFFF8FAFC) as Map Background.
content = content.replace("Color(0xFFF8FAFC)", "Color(0xFF101C2B)") # Map Ocean Background
content = content.replace("Color(0xE6F8FAFC)", "Color(0xE62A0815)") # HUD Header/Footer (Dark Maroon)

# Current Text (mostly 0xFF0F172A which is slate-900, we want it light since BG is dark)
content = content.replace("Color(0xFF0F172A)", "Color(0xFFFDE6D5)") # Main Text -> Warm Cream
# Muted Text (0xFF475569) -> Lighter Bronze/Tan
content = content.replace("Color(0xFF475569)", "Color(0xFFCD9C74)")
# Super muted (0xFFCBD5E1) -> Dim Bronze
content = content.replace("Color(0xFFCBD5E1)", "Color(0xFF8A6B53)")

# Borders / Dividers (0xFF334155, but we replaced it?) wait, we replaced 0xFF334155 with 0xFFCBD5E1 in prev turn.
# Oh, so we have 0xFFCBD5E1 as borders too. That becomes Dim Bronze.

# Cards / Panels (currently 0xF5FFFFFF or 0xE6FFFFFF or 0xFFF1F5F9)
content = content.replace("Color(0xF5FFFFFF)", "Color(0xF54A0C1A)") # Panel BG -> Maroon
content = content.replace("Color(0xE6FFFFFF)", "Color(0xE64A0C1A)") 
content = content.replace("Color(0xFFF1F5F9)", "Color(0xFF5A1423)") # Lighter Maroon

# Uncontrolled Land: currently 0xFFE2E8F0 -> Bronze
content = content.replace("Color(0xFFE2E8F0)", "Color(0xFFB87333)") 

# Controlled Land: currently 0xFF10B981 -> Grass Green
content = content.replace("Color(0xFF10B981)", "Color(0xFF4CAF50)")
content = content.replace("Color(0x2210B981)", "Color(0x224CAF50)")

# Selected Land: currently 0xFF0284C7 or 0xFF38BDF8 -> Bright Bronze/Gold
content = content.replace("Color(0xFF0284C7)", "Color(0xFFFFD700)")
content = content.replace("Color(0xFF38BDF8)", "Color(0xFFFFD700)")

# Enemy/Power: currently 0xFFEF4444 -> Orange Red
content = content.replace("Color(0xFFEF4444)", "Color(0xFFFF5722)")
content = content.replace("Color(0x22EF4444)", "Color(0x22FF5722)")

# Money/City: currently 0xFFF59E0B -> Bronze Gold
# Just keep it or make it slightly different.
content = content.replace("Color(0xFFFCD34D)", "Color(0xFFFFC107)")

# Other fixes:
content = content.replace("Color(0xF00F172A)", "Color(0xF02A0815)") # Sidebar

# Replace pure white stroke
content = content.replace("Color(0xFFFFFFFF)", "Color(0xFFFDE6D5)")
content = content.replace("Color(0x60FFFFFF)", "Color(0x60FDE6D5)")

# Write back
with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)

