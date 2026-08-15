import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

imports = """import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically"""

content = content.replace("import androidx.compose.animation.slideInHorizontally\nimport androidx.compose.animation.slideOutHorizontally", imports)

with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)
