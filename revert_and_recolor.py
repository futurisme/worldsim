import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

# Let's see what colors are present right now.
import collections
colors = re.findall(r"Color\([^)]+\)", content)
print(collections.Counter(colors).most_common())
