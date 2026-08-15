package com.example

import android.content.Context
import android.graphics.Region
import android.os.Bundle
import android.util.JsonReader
import android.util.JsonToken
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.verticalScroll
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream

// --- GAME DATA MODEL ---
enum class PersonalityType { AGGRESSIVE, DEFENSIVE, ECONOMIC, DIPLOMATIC }

data class NPCLeader(
    val name: String,
    val personality: PersonalityType,
    var money: Int = (1000..5000).random(),
    var power: Int = (500..2000).random(),
    var relationWithPlayer: Int = (0..50).random() // 0 to 100, >75 is Ally, <25 is Hostile
)

fun generateLeaderName(): String {
    val names = listOf("Date", "Takeda", "Uesugi", "Oda", "Tokugawa", "Hojo", "Imagawa", "Mori", "Shimazu", "Otomo", "Chosokabe", "Miyoshi", "Ryuzoji", "Satake", "Asakura", "Azai")
    val given = listOf("Masamune", "Shingen", "Kenshin", "Nobunaga", "Ieyasu", "Ujiyasu", "Yoshimoto", "Motonari", "Yoshihiro", "Sorin", "Motochika", "Nagayoshi", "Takanobu", "Yoshishige", "Yoshikage", "Nagamasa")
    return "${names.random()} ${given.random()}"
}

data class Territory(
    val id: String,
    val name: String,
    val path: Path,
    val bounds: Rect,
    val clickRegion: Region,
    val costMoney: Int,
    val costPower: Int,
    val income: Int,
    val defenseLevel: Int = (1..5).random(),
    var isControlled: Boolean = false,
    val regionName: String = "Unknown",
    val leader: NPCLeader = NPCLeader(
        name = generateLeaderName(),
        personality = PersonalityType.entries.random()
    )
)

enum class MapFilter { STRATEGIC, PREFECTURE, REGION }
enum class GameState { SELECTION, PLAYING, MINISTRIES, MILITARY, CONSTRUCTION }

class GameViewModel : ViewModel() {
    var money by mutableStateOf(1500)
    var power by mutableStateOf(100)
    var influence by mutableStateOf(25)
    var day by mutableStateOf(1)
    var gameSpeed by mutableFloatStateOf(1.0f) // 0 = Paused, 1x, 2x, 5x
    var showGrid by mutableStateOf(true)
    var mapFilter by mutableStateOf(MapFilter.STRATEGIC)
    var gameState by mutableStateOf(GameState.SELECTION)
    var isSidePanelExpanded by mutableStateOf(false)
    var isBottomBarExpanded by mutableStateOf(true)
    var homeTerritory by mutableStateOf<Territory?>(null)

    var territories = mutableStateListOf<Territory>()
    var selectedTerritory by mutableStateOf<Territory?>(null)
    var isLoading by mutableStateOf(true)
    var progressMessage by mutableStateOf("Initializing Proprietary Standalone Japan Engine - Ultra-Lightweight Mode...")
    var parseProgressPercent by mutableFloatStateOf(0f)

    fun initMap(context: Context) {
        if (!isLoading && territories.isNotEmpty()) return
        if (territories.isNotEmpty()) return
        viewModelScope.launch {
            loadMap(context)
            startGameLoop()
        }
    }

    private suspend fun loadMap(context: Context) {
        withContext(Dispatchers.IO) {
            try {
                val internalMapFile = java.io.File(context.filesDir, "map_v1.json")
                if (!internalMapFile.exists()) {
                    withContext(Dispatchers.Main) { 
                        progressMessage = "Unpacking high-precision vector map asset... (First Launch)" 
                        parseProgressPercent = 0.05f
                    }
                    val tempFile = java.io.File(context.filesDir, "map_temp.json")
                    try {
                        context.assets.open("map_data.bin").use { assetStream ->
                            java.util.zip.GZIPInputStream(assetStream).use { gzipStream ->
                                java.io.FileOutputStream(tempFile).use { outStream ->
                                    val buffer = ByteArray(16384)
                                    var read: Int
                                    var totalRead = 0L
                                    while (gzipStream.read(buffer).also { read = it } != -1) {
                                        outStream.write(buffer, 0, read)
                                        totalRead += read
                                        if (totalRead % (1024 * 1024) < 16384) { // update UI occasionally
                                            withContext(Dispatchers.Main) {
                                                parseProgressPercent = 0.05f + (totalRead / 13050092f) * 0.25f // roughly 13MB max progress
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (tempFile.exists()) {
                            tempFile.renameTo(internalMapFile)
                        }
                    } catch (e: Exception) {
                        if (tempFile.exists()) tempFile.delete()
                        throw java.io.IOException("Failed to safely extract map data: ${e.message}", e)
                    }
                }
                
                withContext(Dispatchers.Main) { 
                    progressMessage = "Loading local map cache..." 
                    parseProgressPercent = 0.30f
                }
                
                val inputStream = java.io.FileInputStream(internalMapFile)
                val reader = JsonReader(InputStreamReader(inputStream, "UTF-8"))
                
                withContext(Dispatchers.Main) { 
                    progressMessage = "Parsing geographic shapes into GPU path cache..." 
                    parseProgressPercent = 0.35f
                }
                
                val parsed = parseGeoJsonStream(reader) { count, totalEst ->
                    if (count % 15 == 0) {
                        viewModelScope.launch(Dispatchers.Main) {
                            progressMessage = "Optimizing $count territories..."
                            parseProgressPercent = 0.3f + (count.toFloat() / totalEst) * 0.65f
                        }
                    }
                }
                
                withContext(Dispatchers.Main) {
                    territories.clear()
                    territories.addAll(parsed)
                    parseProgressPercent = 1.0f
                    progressMessage = "Engine Ready!"
                    delay(200)
                    isLoading = false
                }
            } catch (e: Exception) {
                e.printStackTrace()
                val stackTrace = e.stackTraceToString()
                withContext(Dispatchers.Main) { 
                    progressMessage = "Error initializing map:\n${e.message}" 
                }
            }
        }
    }

    private suspend fun parseGeoJsonStream(
        reader: JsonReader, 
        onProgress: (Int, Int) -> Unit
    ): List<Territory> {
        val list = mutableListOf<Territory>()
        val estimatedTotal = 180
        
        try {
            reader.beginObject()
            while (reader.hasNext()) {
                val name = reader.nextName()
                if (name == "features") {
                    reader.beginArray()
                    var index = 0
                    while (reader.hasNext()) {
                        try {
                            val territory = parseFeature(reader, index++)
                            if (territory != null) {
                                list.add(territory)
                                onProgress(list.size, estimatedTotal)
                                kotlinx.coroutines.yield()
                            }
                        } catch (e: Exception) {
                            // Truncated feature or EOF, break out
                            break
                        }
                    }
                    try { reader.endArray() } catch (e: Exception) {}
                } else {
                    reader.skipValue()
                }
            }
            try { reader.endObject() } catch (e: Exception) {}
        } catch (e: Exception) {
            // Log or ignore EOFException from truncated map.json
            e.printStackTrace()
        }
        
        // Add major cities as distinct interactable entities
        list.add(addCityTerritory("C-TKY", "Tokyo Metropolis", 139.6917f, 35.6895f))
        list.add(addCityTerritory("C-YOK", "Yokohama City", 139.6380f, 35.4437f))
        list.add(addCityTerritory("C-OSA", "Osaka City", 135.5023f, 34.6937f))
        list.add(addCityTerritory("C-NAG", "Nagoya City", 136.9066f, 35.1815f))
        
        return list
    }
    
    private fun parseFeature(reader: JsonReader, index: Int): Territory? {
        var id = "ISO-$index"
        var nameStr = id
        var geometryType = ""
        val composePath = Path()
        var hasGeometry = false
        
        reader.beginObject()
        while (reader.hasNext()) {
            when (reader.nextName()) {
                "id" -> id = reader.nextString()
                "properties" -> {
                    reader.beginObject()
                    while (reader.hasNext()) {
                        when (reader.nextName()) {
                            "nam" -> nameStr = reader.nextString()
                            "nam_ja" -> reader.skipValue() // Ignore Japanese name to enforce Latin/English
                            "id" -> id = reader.nextInt().toString()
                            else -> reader.skipValue()
                        }
                    }
                    reader.endObject()
                }
                "geometry" -> {
                    if (reader.peek() == JsonToken.NULL) {
                        reader.nextNull()
                    } else {
                        hasGeometry = true
                        reader.beginObject()
                        while (reader.hasNext()) {
                            when (reader.nextName()) {
                                "type" -> geometryType = reader.nextString()
                                "coordinates" -> {
                                    if (geometryType == "Polygon") {
                                        parsePolygonArray(reader, composePath)
                                    } else if (geometryType == "MultiPolygon") {
                                        reader.beginArray()
                                        while (reader.hasNext()) {
                                            parsePolygonArray(reader, composePath)
                                        }
                                        reader.endArray()
                                    } else {
                                        reader.skipValue()
                                    }
                                }
                                else -> reader.skipValue()
                            }
                        }
                        reader.endObject()
                    }
                }
                else -> reader.skipValue()
            }
        }
        reader.endObject()
        
        if (!hasGeometry) return null
        
        val bounds = composePath.getBounds()
        if (bounds.width > 0 && bounds.height > 0) {
            val androidPath = composePath.asAndroidPath()
            val rectF = android.graphics.RectF()
            androidPath.computeBounds(rectF, true)
            val region = Region()
            region.setPath(
                androidPath,
                Region(rectF.left.toInt(), rectF.top.toInt(), rectF.right.toInt(), rectF.bottom.toInt())
            )
            
            // Assign regions based on prefecture names/IDs
            val regionName = getRegionForPrefecture(nameStr, id)
            val finalName = "$nameStr ($regionName)"
            
            return Territory(
                id = id,
                name = finalName,
                path = composePath,
                bounds = Rect(rectF.left, rectF.top, rectF.right, rectF.bottom),
                clickRegion = region,
                costMoney = (1200..4500).random(),
                costPower = (300..1500).random(),
                income = (120..650).random(),
                regionName = regionName
            )
        }
        
        return null
    }

    private fun getRegionForPrefecture(name: String, id: String): String {
        val pid = id.toIntOrNull() ?: return "Unknown"
        return when (pid) {
            1 -> "Hokkaido"
            in 2..7 -> "Tohoku"
            in 8..14 -> "Kanto"
            in 15..23 -> "Chubu"
            in 24..30 -> "Kansai"
            in 31..35 -> "Chugoku"
            in 36..39 -> "Shikoku"
            in 40..47 -> "Kyushu"
            else -> "Unknown"
        }
    }

    private fun addCityTerritory(id: String, name: String, lon: Float, lat: Float): Territory {
        val composePath = Path()
        val x = (lon - 122f) * 80f
        val y = (46f - lat) * 100f
        // Make the city click radius large enough to tap easily
        val r = 16f
        composePath.addOval(Rect(x - r, y - r, x + r, y + r))
        
        val androidPath = composePath.asAndroidPath()
        val rectF = android.graphics.RectF()
        androidPath.computeBounds(rectF, true)
        val region = Region()
        region.setPath(
            androidPath,
            Region(rectF.left.toInt(), rectF.top.toInt(), rectF.right.toInt(), rectF.bottom.toInt())
        )
        return Territory(
            id = id,
            name = name,
            path = composePath,
            bounds = Rect(rectF.left, rectF.top, rectF.right, rectF.bottom),
            clickRegion = region,
            costMoney = (8000..12000).random(),
            costPower = (3000..5000).random(),
            income = (1000..2500).random(),
            defenseLevel = 5,
            regionName = "City"
        )
    }

    private fun parsePolygonArray(reader: JsonReader, path: Path) {
        reader.beginArray()
        while (reader.hasNext()) {
            reader.beginArray()
            var isFirst = true
            while (reader.hasNext()) {
                reader.beginArray()
                val lon = reader.nextDouble().toFloat()
                val lat = reader.nextDouble().toFloat()
                
                // Japan Local Projection
                val x = (lon - 122f) * 80f
                val y = (46f - lat) * 100f
                
                if (isFirst) {
                    path.moveTo(x, y)
                    isFirst = false
                } else {
                    path.lineTo(x, y)
                }
                while (reader.hasNext()) reader.skipValue()
                reader.endArray()
            }
            path.close()
            reader.endArray()
        }
        reader.endArray()
    }

    private suspend fun startGameLoop() {
        while (true) {
            if (gameSpeed > 0f) {
                delay((1800f / gameSpeed).toLong().coerceAtLeast(200L))
                if (!isLoading) {
                    day++
                    money += 60
                    power += 8
                    influence += 2
                    
                    val updatedTerritories = territories.toMutableList()
                    
                    updatedTerritories.forEachIndexed { index, territory ->
                        if (territory.isControlled) {
                            money += territory.income
                            power += (territory.income * 0.15f).toInt()
                        } else {
                            // NPC Logic
                            val leader = territory.leader
                            leader.money += territory.income
                            leader.power += (territory.income * 0.15f).toInt()
                            
                            // NPC decision making
                            when (leader.personality) {
                                PersonalityType.AGGRESSIVE -> {
                                    leader.power += 20 // Build up power faster
                                    if (leader.relationWithPlayer < 30 && leader.power > power * 1.5f && (1..100).random() < 5) {
                                        // NPC declares war / attacks player (abstracted as power drain for now)
                                        if (power > 500) { power -= 300 }
                                    }
                                }
                                PersonalityType.ECONOMIC -> {
                                    leader.money += 150
                                }
                                PersonalityType.DIPLOMATIC -> {
                                    if (leader.relationWithPlayer in 40..80 && (1..100).random() < 5) {
                                        leader.relationWithPlayer += 5
                                    }
                                }
                                PersonalityType.DEFENSIVE -> {
                                    if ((1..100).random() < 10) leader.power += 10
                                }
                            }
                            
                            // Random relation drift
                            if ((1..100).random() < 10) {
                                leader.relationWithPlayer = (leader.relationWithPlayer + (-2..2).random()).coerceIn(0, 100)
                            }
                        }
                    }
                }
            } else {
                delay(500)
            }
        }
    }

    fun conquer(territory: Territory) {
        if (money >= territory.costMoney && power >= territory.costPower) {
            money -= territory.costMoney
            power -= territory.costPower
            val index = territories.indexOfFirst { it.id == territory.id }
            if (index != -1) {
                territories[index] = territory.copy(isControlled = true)
                if (selectedTerritory?.id == territory.id) {
                    selectedTerritory = territories[index]
                }
            }
        }
    }

    fun controlledTerritoriesCount(): Int = territories.count { it.isControlled }
    fun totalTerritoriesCount(): Int = territories.size
    fun dominationPercentage(): Float {
        val total = totalTerritoriesCount()
        return if (total == 0) 0f else (controlledTerritoriesCount().toFloat() / total) * 100f
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101C2B)) {
                    JapanSimApp()
                }
            }
        }
    }
}

@Composable
fun JapanSimApp(viewModel: GameViewModel = viewModel()) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.initMap(context)
    }

    if (viewModel.isLoading) {
        LoadingScreen(viewModel)
        return
    }

    when (viewModel.gameState) {
        GameState.SELECTION, GameState.PLAYING -> {
            Box(modifier = Modifier.fillMaxSize()) {
                MapLayer(viewModel)
                
                if (viewModel.gameState == GameState.PLAYING) {
                    HudHeader(viewModel)
                    SideMenu(viewModel)
                } else {
                    SelectionHeader(viewModel)
                }

                AnimatedVisibility(
                    visible = viewModel.selectedTerritory != null,
                    enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                    exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                    modifier = Modifier.align(Alignment.CenterEnd)
                ) {
                    viewModel.selectedTerritory?.let { territory ->
                        if (viewModel.gameState == GameState.PLAYING) {
                            CountryPanel(territory, viewModel) {
                                viewModel.selectedTerritory = null
                            }
                        } else {
                            SelectionPanel(territory, viewModel) {
                                viewModel.selectedTerritory = null
                            }
                        }
                    }
                }
            }
        }
        GameState.MINISTRIES -> FullScreenMenu("Ministries", viewModel)
        GameState.MILITARY -> FullScreenMenu("Military", viewModel)
        GameState.CONSTRUCTION -> FullScreenMenu("Construction", viewModel)
    }
}

@Composable
fun LoadingScreen(viewModel: GameViewModel) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF3B0918), Color(0xFF8A6B53), Color(0xFF101C2B))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .padding(24.dp)
                .fillMaxWidth(0.85f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xEAFFFFFF)),
            elevation = CardDefaults.cardElevation(defaultElevation = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "JAPAN SIM 2026",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    color = Color(0xFFFFD700),
                    letterSpacing = 2.sp
                )
                Text(
                    text = "PROPRIETARY RENDER ENGINE v5.0 (AUG 2026) - HYPER-FAST ULTRA-LIGHTWEIGHT",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFCD9C74),
                    modifier = Modifier.padding(top = 4.dp, bottom = 24.dp)
                )

                LinearProgressIndicator(
                    progress = { viewModel.parseProgressPercent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = Color(0xFF4CAF50),
                    trackColor = Color(0xFF8A6B53)
                )

                Spacer(modifier = Modifier.height(16.dp))

                Text(
                    text = viewModel.progressMessage,
                    color = Color(0xFF3B0918),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
fun MapLayer(viewModel: GameViewModel) {
    var scale by remember { mutableFloatStateOf(1.0f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF101C2B), Color(0xFF1B2A47), Color(0xFF23365C)),
                    radius = 1800f
                )
            )
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(0.3f, 15f)
                    val zoomFactor = newScale / scale
                    
                    val centerOffsetX = centroid.x - size.width / 2f
                    val centerOffsetY = centroid.y - size.height / 2f
                    
                    offsetX = offsetX + (centerOffsetX - offsetX) * (1f - zoomFactor) + pan.x
                    offsetY = offsetY + (centerOffsetY - offsetY) * (1f - zoomFactor) + pan.y
                    
                    scale = newScale
                }
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offsetX
                    translationY = offsetY
                }
                .requiredSize(1920.dp, 2200.dp)
                .pointerInput(Unit) {
                    detectTapGestures { tapOffset ->
                        val boxWidthPx = size.width.toFloat()
                        val boxHeightPx = size.height.toFloat()
                        val mapX = (tapOffset.x / boxWidthPx) * 1920f
                        val mapY = (tapOffset.y / boxHeightPx) * 2200f
                        
                        // Fast O(1) bounding box check before full region test
                        val clicked = viewModel.territories.findLast { 
                            it.bounds.contains(Offset(mapX, mapY)) &&
                            it.clickRegion.contains(mapX.toInt(), mapY.toInt()) 
                        }
                        
                        if (clicked != null && clicked != viewModel.selectedTerritory) {
                            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                        }
                        
                        viewModel.selectedTerritory = clicked
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val scaleX = size.width / 1920f
                val scaleY = size.height / 2200f
                
                drawContext.canvas.save()
                drawContext.canvas.scale(scaleX, scaleY)

                // Optional Tactical Lat/Lon Grid Lines
                if (viewModel.showGrid) {
                    val gridColor = Color(0x66CD7F32)
                    val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                    // Latitude lines (Japan is roughly 24 to 46)
                    for (lat in 24..46 step 2) {
                        val y = (46f - lat.toFloat()) * 100f
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(1920f, y),
                            strokeWidth = 2f,
                            pathEffect = dashEffect
                        )
                    }
                    // Longitude lines (Japan is roughly 122 to 146)
                    for (lon in 122..146 step 2) {
                        val x = (lon.toFloat() - 122f) * 80f
                        drawLine(
                            color = gridColor,
                            start = Offset(x, 0f),
                            end = Offset(x, 2200f),
                            strokeWidth = 2f,
                            pathEffect = dashEffect
                        )
                    }
                }

                // Compute visible viewport bounds in map space for frustum culling
                val visibleLeft = (1920f / 2f) - (size.width / (2f * scale)) - (offsetX / scale)
                val visibleTop = (2200f / 2f) - (size.height / (2f * scale)) - (offsetY / scale)
                val visibleRight = (1920f / 2f) + (size.width / (2f * scale)) - (offsetX / scale)
                val visibleBottom = (2200f / 2f) + (size.height / (2f * scale)) - (offsetY / scale)
                val viewportRect = Rect(visibleLeft, visibleTop, visibleRight, visibleBottom)

                val selectedId = viewModel.selectedTerritory?.id

                val regionColors = mapOf(
                    "Hokkaido" to Color(0xFF3B82F6),
                    "Tohoku" to Color(0xFF4CAF50),
                    "Kanto" to Color(0xFFF59E0B),
                    "Chubu" to Color(0xFF8B5CF6),
                    "Kansai" to Color(0xFFFF5722),
                    "Chugoku" to Color(0xFF06B6D4),
                    "Shikoku" to Color(0xFFF97316),
                    "Kyushu" to Color(0xFFEC4899),
                    "City" to Color(0xFFFFC107)
                )

                fun getPrefectureColor(id: String): Color {
                    val colors = listOf(
                        Color(0xFFFF5722), Color(0xFF3B82F6), Color(0xFF4CAF50),
                        Color(0xFFF59E0B), Color(0xFF8B5CF6), Color(0xFF06B6D4)
                    )
                    val pid = id.toIntOrNull() ?: return Color.Gray
                    val index = when (pid) {
                        1 -> 1; 2 -> 0; 3 -> 1; 4 -> 2; 5 -> 3; 6 -> 0; 7 -> 4
                        8 -> 0; 9 -> 1; 10 -> 2; 11 -> 3; 12 -> 2; 13 -> 0; 14 -> 1
                        15 -> 1; 16 -> 0; 17 -> 2; 18 -> 1; 19 -> 4; 20 -> 5; 21 -> 3; 22 -> 0; 23 -> 1
                        24 -> 2; 25 -> 0; 26 -> 1; 27 -> 3; 28 -> 0; 29 -> 4; 30 -> 1
                        31 -> 1; 32 -> 3; 33 -> 2; 34 -> 0; 35 -> 1
                        36 -> 0; 37 -> 1; 38 -> 3; 39 -> 2
                        40 -> 0; 41 -> 1; 42 -> 2; 43 -> 3; 44 -> 4; 45 -> 1; 46 -> 0; 47 -> 1
                        else -> 0
                    }
                    return colors[index]
                }

                // Render territories with frustum culling
                viewModel.territories.forEach { t ->
                    if (viewportRect.overlaps(t.bounds)) {
                        val isSelected = t.id == selectedId
                        val isCity = t.id.startsWith("C-")
                        
                        val landColor = when (viewModel.mapFilter) {
                            MapFilter.STRATEGIC -> when {
                                t.isControlled -> Color(0xFF4CAF50)
                                isSelected -> Color(0xFFFFD700)
                                isCity -> Color(0xFFF59E0B)
                                else -> Color(0xFFB87333)
                            }
                            MapFilter.PREFECTURE -> {
                                if (isCity) Color(0xFFFFC107) else getPrefectureColor(t.id)
                            }
                            MapFilter.REGION -> {
                                if (isCity) Color(0xFFFFC107) else (regionColors[t.regionName] ?: Color.Gray)
                            }
                        }

                        drawPath(path = t.path, color = landColor)

                        val strokeColor = when (viewModel.mapFilter) {
                            MapFilter.STRATEGIC -> when {
                                isSelected -> Color(0xFFFFD700)
                                isCity -> Color(0xFFFDE6D5)
                                else -> Color(0xFF5A1423)
                            }
                            MapFilter.PREFECTURE -> when {
                                isSelected -> Color(0xFFFDE6D5)
                                isCity -> Color(0xFFFDE6D5)
                                else -> Color(0x60FDE6D5)
                            }
                            MapFilter.REGION -> when {
                                isSelected -> Color(0xFFFDE6D5)
                                isCity -> Color(0xFFFDE6D5)
                                else -> landColor
                            }
                        }
                        val strokeWidth = if (isSelected || isCity) 3f else 1f
                        
                        drawPath(
                            path = t.path,
                            color = strokeColor,
                            style = Stroke(width = strokeWidth)
                        )
                    }
                }

                drawContext.canvas.restore()
            }
        }

        // Collapsible Bottom Navigation Bar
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
        }
    }
}

@Composable
fun HudHeader(viewModel: GameViewModel) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val view = androidx.compose.ui.platform.LocalView.current
    Surface(
        modifier = Modifier.fillMaxWidth()
            .background(Color(0xE62A0815)),
        color = Color(0xE62A0815),
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 2.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Day ${viewModel.day}",
                        color = Color(0xFFFDE6D5),
                        fontWeight = FontWeight.Black,
                        fontSize = 14.sp
                    )

                    // Game Speed Toggle Buttons
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF5A1423))
                            .padding(2.dp)
                    ) {
                        val speeds = listOf(0f to "⏸", 1f to "1x", 2f to "2x", 5f to "5x")
                        speeds.forEach { (sp, label) ->
                            val isSelected = viewModel.gameSpeed == sp
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (isSelected) Color(0xFFFFD700) else Color.Transparent)
                                    .clickable { 
                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                                    view.playSoundEffect(android.view.SoundEffectConstants.CLICK)
                                    viewModel.gameSpeed = sp 
                                }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    color = if (isSelected) Color(0xFFFDE6D5) else Color(0xFFCD9C74),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Resource Chips
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ResourceChip(label = "${viewModel.money}", color = Color(0xFF4CAF50), icon = "💵")
                    ResourceChip(label = "${viewModel.power}", color = Color(0xFFFF5722), icon = "⚡")
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Domination Progress Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "JAPAN CONTROL: ${"%.1f".format(viewModel.dominationPercentage())}% (${viewModel.controlledTerritoriesCount()}/${viewModel.totalTerritoriesCount()})",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFFD700)
                )
            }
            Spacer(modifier = Modifier.height(2.dp))
            LinearProgressIndicator(
                progress = { viewModel.dominationPercentage() / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(CircleShape),
                color = Color(0xFF4CAF50),
                trackColor = Color(0xFF8A6B53)
            )
        }
    }
}

@Composable
fun ResourceChip(label: String, color: Color, icon: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.15f),
        border = androidx.compose.foundation.BorderStroke(1.dp, color.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(icon, fontSize = 10.sp)
            Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 11.sp)
        }
    }
}

@Composable
fun CountryPanel(territory: Territory, viewModel: GameViewModel, onClose: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 64.dp, bottom = 12.dp, end = 12.dp), // Clear the header
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            modifier = Modifier
                .width(260.dp)
                .fillMaxHeight()
                .navigationBarsPadding(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xF54A0C1A),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = territory.name,
                            color = Color(0xFFFDE6D5),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Black,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                        )
                        Text(
                            text = "REGION ID: ${territory.id}",
                            color = Color(0xFF334155),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(26.dp)
                            .background(Color(0xFF5A1423), CircleShape)
                    ) {
                        Text("✕", color = Color(0xFFFDE6D5), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }

                HorizontalDivider(
                    color = Color(0xFF8A6B53),
                    modifier = Modifier.padding(vertical = 10.dp)
                )

                // Status Badge
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (territory.isControlled) Color(0x224CAF50) else Color(0x22FF5722),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (territory.isControlled) Color(0xFF4CAF50) else Color(0xFFFF5722)
                    )
                ) {
                    Text(
                        text = if (territory.isControlled) "✔ CONTROLLED" else "🔒 INDEPENDENT",
                        color = if (territory.isControlled) Color(0xFF4CAF50) else Color(0xFFFF5722),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Stats Metrics
                MetricRow(label = "Economic Yield", value = "+${territory.income}/d", color = Color(0xFF4CAF50))
                Spacer(modifier = Modifier.height(4.dp))
                MetricRow(label = "Defense Rating", value = "${"★".repeat(territory.defenseLevel)}", color = Color(0xFFF59E0B))

                Spacer(modifier = Modifier.height(12.dp))

                if (!territory.isControlled) {
                    val leader = territory.leader
                    Text(
                        text = "LEADER: ${leader.name}",
                        color = Color(0xFFCD9C74),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    MetricRow(label = "Personality", value = leader.personality.name, color = Color(0xFFFFD700))
                    
                    // Relation Progress Bar
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Relations: ${leader.relationWithPlayer}%", color = Color(0xFF8A6B53), fontSize = 10.sp)
                    LinearProgressIndicator(
                        progress = { leader.relationWithPlayer / 100f },
                        modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                        color = if (leader.relationWithPlayer > 75) Color(0xFF4CAF50) else if (leader.relationWithPlayer < 25) Color(0xFFFF5722) else Color(0xFFF59E0B),
                        trackColor = Color(0xFF8A6B53)
                    )
                    
                    Spacer(modifier = Modifier.height(12.dp))

                    CostCard(label = "Capital", cost = "${territory.costMoney}", current = viewModel.money, color = Color(0xFF4CAF50))
                    Spacer(modifier = Modifier.height(4.dp))
                    CostCard(label = "Military", cost = "${territory.costPower}", current = viewModel.power, color = Color(0xFFFF5722))

                    Spacer(modifier = Modifier.weight(1f))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val canAfford = viewModel.money >= territory.costMoney && viewModel.power >= territory.costPower
                        Button(
                            onClick = { viewModel.conquer(territory) },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (canAfford) Color(0xFF4CAF50) else Color(0xFF8A6B53),
                                contentColor = Color(0xFFFDE6D5)
                            ),
                            enabled = canAfford
                        ) {
                            Text(
                                text = if (canAfford) "INFILTRATE" else "NO FUNDS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                        
                        Button(
                            onClick = {
                                if (viewModel.money >= 500) {
                                    viewModel.money -= 500
                                    territory.leader.relationWithPlayer = (territory.leader.relationWithPlayer + 10).coerceAtMost(100)
                                }
                            },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (viewModel.money >= 500) Color(0xFFFFD700) else Color(0xFF8A6B53),
                                contentColor = Color(0xFFFDE6D5)
                            ),
                            enabled = viewModel.money >= 500
                        ) {
                            Text(
                                text = "GIFT (500)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Black
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF4CAF50).copy(alpha = 0.1f), RoundedCornerShape(10.dp))
                            .border(1.dp, Color(0xFF4CAF50).copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Yielding revenues to your empire.",
                            color = Color(0xFF6EE7B7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MetricRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = Color(0xFF8A6B53), fontSize = 13.sp)
        Text(value, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

@Composable
fun CostCard(label: String, cost: String, current: Int, color: Color) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF5A1423))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color(0xFFCD9C74), fontSize = 12.sp)
            Text(cost, color = color, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
    }
}

@Composable
fun SelectionHeader(viewModel: GameViewModel) {
    Surface(
        modifier = Modifier.fillMaxWidth().background(Color(0xE62A0815)),
        color = Color(0xE62A0815),
        shadowElevation = 8.dp
    ) {
        Column(modifier = Modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)) {
            Text("Select Your Starting Faction", color = Color(0xFFFDE6D5), fontWeight = FontWeight.Black, fontSize = 18.sp)
            Text("Tap on any region to view details and begin your campaign.", color = Color(0xFFCD9C74), fontSize = 12.sp)
        }
    }
}

@Composable
fun SelectionPanel(territory: Territory, viewModel: GameViewModel, onClose: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().padding(top = 72.dp, bottom = 12.dp, end = 12.dp),
        contentAlignment = Alignment.CenterEnd
    ) {
        Surface(
            modifier = Modifier.width(260.dp).wrapContentHeight().heightIn(max = 500.dp).navigationBarsPadding(),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xF54A0C1A),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
            shadowElevation = 16.dp
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(territory.name, color = Color(0xFFFDE6D5), fontSize = 18.sp, fontWeight = FontWeight.Black, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        Text("REGION: ${territory.regionName}", color = Color(0xFFFFD700), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onClose, modifier = Modifier.size(26.dp).background(Color(0xFF5A1423), CircleShape)) {
                        Text("✕", color = Color(0xFFFDE6D5), fontWeight = FontWeight.Bold, fontSize = 10.sp)
                    }
                }
                HorizontalDivider(color = Color(0xFF8A6B53), modifier = Modifier.padding(vertical = 10.dp))
                
                MetricRow("Starting Capital", "5000", Color(0xFF4CAF50))
                Spacer(modifier = Modifier.height(4.dp))
                MetricRow("Starting Power", "1000", Color(0xFFFF5722))
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Button(
                    onClick = {
                        val index = viewModel.territories.indexOfFirst { it.id == territory.id }
                        if (index != -1) {
                            val newT = territory.copy(isControlled = true)
                            viewModel.territories[index] = newT
                            viewModel.homeTerritory = newT
                        }
                        viewModel.money = 5000
                        viewModel.power = 1000
                        viewModel.day = 1
                        viewModel.gameState = GameState.PLAYING
                        viewModel.selectedTerritory = null
                    },
                    modifier = Modifier.fillMaxWidth().height(44.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFFD700), contentColor = Color(0xFFFDE6D5))
                ) {
                    Text("PLAY AS ${territory.name.uppercase()}", fontSize = 11.sp, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

@Composable
fun SideMenu(viewModel: GameViewModel) {
    Box(
        modifier = Modifier.fillMaxHeight().padding(top = 60.dp, bottom = 40.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(
                visible = viewModel.isSidePanelExpanded,
                enter = slideInHorizontally(initialOffsetX = { -it }) + fadeIn(),
                exit = slideOutHorizontally(targetOffsetX = { -it }) + fadeOut()
            ) {
                Surface(
                    shape = RoundedCornerShape(topEnd = 16.dp, bottomEnd = 16.dp),
                    color = Color(0xF02A0815),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF8A6B53)),
                    shadowElevation = 8.dp,
                    modifier = Modifier.width(180.dp).fillMaxHeight()
                ) {
                    val scrollState = androidx.compose.foundation.rememberScrollState()
                    Column(
                        modifier = Modifier
                            .padding(12.dp)
                            .verticalScroll(scrollState),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        
                        SideMenuButton("🏛️", "Ministries") { viewModel.gameState = GameState.MINISTRIES }
                        SideMenuButton("⚔️", "Military") { viewModel.gameState = GameState.MILITARY }
                        SideMenuButton("🏗️", "Construction") { viewModel.gameState = GameState.CONSTRUCTION }
                        SideMenuButton("🤝", "Diplomacy") { viewModel.gameState = GameState.MINISTRIES }
                        SideMenuButton("📊", "Trade") { viewModel.gameState = GameState.CONSTRUCTION }
                        SideMenuButton("🔬", "Research") { viewModel.gameState = GameState.MINISTRIES }
                    }
                }
            }
            
            // Toggle Button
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
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        if (viewModel.isSidePanelExpanded) "◀" else "▶", 
                        color = Color(0xFFFDE6D5), 
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun SideMenuButton(icon: String, label: String, onClick: () -> Unit) {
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
}

@Composable
fun FullScreenMenu(title: String, viewModel: GameViewModel) {
    Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF101C2B)) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { viewModel.gameState = GameState.PLAYING },
                    modifier = Modifier.background(Color(0xFF5A1423), CircleShape)
                ) {
                    Text("←", color = Color(0xFFFDE6D5), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.width(16.dp))
                Text(title, color = Color(0xFFFDE6D5), fontSize = 24.sp, fontWeight = FontWeight.Black)
            }
            
            HorizontalDivider(color = Color(0xFF8A6B53))
            
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "$title Management\n(Strategic overview currently active in main command)",
                    color = Color(0xFFCD9C74),
                    fontSize = 14.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )
            }
        }
    }
}

