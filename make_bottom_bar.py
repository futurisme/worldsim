import re

with open("app/src/main/java/com/example/MainActivity.kt", "r") as f:
    content = f.read()

old_bottom_bar = """        // Compact Pill-Shaped Map Navigation Controls (Bottom Center)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
                .background(Color(0xE64A0C1A), CircleShape)
                .border(1.dp, Color(0xFF8A6B53), CircleShape)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { scale = (scale / 1.35f).coerceAtLeast(0.3f) }) {
                Text("−", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD700))
            }
            IconButton(onClick = {
                scale = 1.0f
                offsetX = 0f
                offsetY = 0f
            }) {
                Text("🎯", fontSize = 18.sp)
            }
            IconButton(onClick = { viewModel.showGrid = !viewModel.showGrid }) {
                Text(if (viewModel.showGrid) "🌐" else "🌍", fontSize = 18.sp, color = if (viewModel.showGrid) Color(0xFFFFD700) else Color(0xFFFDE6D5))
            }
            IconButton(onClick = { 
                viewModel.mapFilter = when (viewModel.mapFilter) {
                    MapFilter.STRATEGIC -> MapFilter.PREFECTURE
                    MapFilter.PREFECTURE -> MapFilter.REGION
                    MapFilter.REGION -> MapFilter.STRATEGIC
                }
            }) {
                val filterIcon = when (viewModel.mapFilter) {
                    MapFilter.STRATEGIC -> "⚔️"
                    MapFilter.PREFECTURE -> "🗺️"
                    MapFilter.REGION -> "🧩"
                }
                Text(filterIcon, fontSize = 18.sp)
            }
            IconButton(onClick = { scale = (scale * 1.35f).coerceAtMost(15f) }) {
                Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD700))
            }
        }"""

new_bottom_bar = """        // Collapsible Bottom Navigation Bar
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                color = Color(0xFF5A1423),
                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
                modifier = Modifier
                    .width(48.dp)
                    .height(24.dp)
                    .clickable { 
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                        view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                        viewModel.isBottomBarExpanded = !viewModel.isBottomBarExpanded 
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        if (viewModel.isBottomBarExpanded) "▼" else "▲", 
                        color = Color(0xFFFDE6D5), 
                        fontSize = 12.sp
                    )
                }
            }

            AnimatedVisibility(
                visible = viewModel.isBottomBarExpanded,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Surface(
                    color = Color(0xF02A0815),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                            scale = (scale / 1.35f).coerceAtLeast(0.3f) 
                        }) {
                            Text("−", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD700))
                        }
                        IconButton(onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                            scale = 1.0f
                            offsetX = 0f
                            offsetY = 0f
                        }) {
                            Text("🎯", fontSize = 18.sp)
                        }
                        IconButton(onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                            viewModel.showGrid = !viewModel.showGrid 
                        }) {
                            Text(if (viewModel.showGrid) "🌐" else "🌍", fontSize = 18.sp, color = if (viewModel.showGrid) Color(0xFFFFD700) else Color(0xFFFDE6D5))
                        }
                        IconButton(onClick = { 
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                            viewModel.mapFilter = when (viewModel.mapFilter) {
                                MapFilter.STRATEGIC -> MapFilter.PREFECTURE
                                MapFilter.PREFECTURE -> MapFilter.REGION
                                MapFilter.REGION -> MapFilter.STRATEGIC
                            }
                        }) {
                            val filterIcon = when (viewModel.mapFilter) {
                                MapFilter.STRATEGIC -> "⚔️"
                                MapFilter.PREFECTURE -> "🗺️"
                                MapFilter.REGION -> "🧩"
                            }
                            Text(filterIcon, fontSize = 18.sp)
                        }
                        IconButton(onClick = {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                            scale = (scale * 1.35f).coerceAtMost(15f) 
                        }) {
                            Text("+", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFD700))
                        }
                    }
                }
            }
        }"""
content = content.replace(old_bottom_bar, new_bottom_bar)

with open("app/src/main/java/com/example/MainActivity.kt", "w") as f:
    f.write(content)
