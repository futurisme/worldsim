import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

# Fix loading screen gradient
content = content.replace("Color(0xFF1E293B)", "Color(0xFF3B0918)")

with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)
