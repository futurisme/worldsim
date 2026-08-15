import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

# Fix grid color
content = content.replace("Color(0x660284C7)", "Color(0x66CD7F32)")

# Fix the random gradients if any
content = content.replace("Color(0xFFBAE6FD)", "Color(0xFF101C2B)")
content = content.replace("Color(0xFFE0F2FE)", "Color(0xFF1B2A47)")
content = content.replace("Color(0xFFF0F9FF)", "Color(0xFF23365C)")

with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)
