package com.example.project_pfc

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

@Composable
fun LocationPickerMapDialog(
    initialLat: Double = 13.114902,
    initialLng: Double = 100.923423,
    onDismissRequest: () -> Unit,
    onLocationSelected: (Double, Double) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val keyboardController = LocalSoftwareKeyboardController.current

    DisposableEffect(Unit) {
        val config = Configuration.getInstance()
        config.userAgentValue = "ProjectPFC_DeliveryApp/1.0 (Student_Project_Contact: paripat.s@ku.th)"
        config.load(context, context.getSharedPreferences("osmdroid", android.content.Context.MODE_PRIVATE))
        onDispose { }
    }

    val freeTileSource = remember {
        XYTileSource(
            "OpenStreetMap_HOT",
            1,
            19,
            256,
            ".png",
            arrayOf(
                "https://a.tile.openstreetmap.fr/hot/",
                "https://b.tile.openstreetmap.fr/hot/",
                "https://c.tile.openstreetmap.fr/hot/"
            )
        )
    }

    var mapCenterPoint by remember { mutableStateOf(GeoPoint(initialLat, initialLng)) }
    var searchQuery by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var mapViewInstance by remember { mutableStateOf<MapView?>(null) }

    // 🔍 ฟังก์ชันค้นหาพิกัดจากชื่อสถานที่ด้วย Nominatim API ฟรี
    fun searchLocation(query: String) {
        if (query.isBlank()) return
        isSearching = true
        keyboardController?.hide()

        coroutineScope.launch(Dispatchers.IO) {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val urlString = "https://nominatim.openstreetmap.org/search?q=$encodedQuery&format=json&limit=1"
                val url = URL(urlString)
                val connection = url.openConnection() as HttpURLConnection
                connection.setRequestProperty("User-Agent", "ProjectPFC_DeliveryApp/1.0")

                val responseString = connection.inputStream.bufferedReader().use { it.readText() }
                val jsonArray = JSONArray(responseString)

                if (jsonArray.length() > 0) {
                    val firstResult = jsonArray.getJSONObject(0)
                    val lat = firstResult.getDouble("lat")
                    val lon = firstResult.getDouble("lon")

                    withContext(Dispatchers.Main) {
                        mapCenterPoint = GeoPoint(lat, lon)
                        mapViewInstance?.controller?.animateTo(mapCenterPoint)
                        mapViewInstance?.controller?.setZoom(17.0)
                        Toast.makeText(context, "พบสถานที่: $query", Toast.LENGTH_SHORT).show()
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "ไม่พบสถานที่นี้ กรุณาลองใหม่อีกครั้ง", Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "เกิดข้อผิดพลาดในการค้นหา: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            } finally {
                isSearching = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
        ) {
            // 🟢 แผนที่ OSMDroid
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    MapView(ctx).apply {
                        setTileSource(freeTileSource)
                        setMultiTouchControls(true)
                        controller.setZoom(16.0)
                        controller.setCenter(mapCenterPoint)
                        mapViewInstance = this

                        addMapListener(object : org.osmdroid.events.MapListener {
                            override fun onScroll(event: org.osmdroid.events.ScrollEvent?): Boolean {
                                event?.source?.mapCenter?.let { center ->
                                    mapCenterPoint = GeoPoint(center.latitude, center.longitude)
                                }
                                return true
                            }

                            override fun onZoom(event: org.osmdroid.events.ZoomEvent?): Boolean {
                                event?.source?.mapCenter?.let { center ->
                                    mapCenterPoint = GeoPoint(center.latitude, center.longitude)
                                }
                                return true
                            }
                        })
                    }
                }
            )

            // 🟢 หมุดปักตรงกลางจอ
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 36.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.location_on_24px),
                    contentDescription = "Map Pin",
                    modifier = Modifier.size(48.dp)
                )
            }

            // 🟢 แถบ Header + ช่องค้นหาสถานที่
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "ค้นหาหรือเลื่อนแผนที่ปักหมุด", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = onDismissRequest, modifier = Modifier.size(28.dp)) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 🔍 ช่องกรอกค้นหา (Search Bar)
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("ค้นหาชื่อสถานที่, ถนน, หรือร้านค้า...", fontSize = 12.sp, color = Color.Gray) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { searchLocation(searchQuery) }),
                        trailingIcon = {
                            if (isSearching) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = Color(0xFFDC2626))
                            } else {
                                IconButton(onClick = { searchLocation(searchQuery) }) {
                                    Text("🔍", fontSize = 14.sp)
                                }
                            }
                        },
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(text = "พิกัด: ${String.format("%.4f", mapCenterPoint.latitude)}, ${String.format("%.4f", mapCenterPoint.longitude)}", fontSize = 11.sp, color = Color.Gray)
                }
            }

            // 🟢 ปุ่มยืนยันตำแหน่ง
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
                shape = RoundedCornerShape(16.dp),
                color = Color.White,
                shadowElevation = 8.dp
            ) {
                Button(
                    onClick = {
                        onLocationSelected(mapCenterPoint.latitude, mapCenterPoint.longitude)
                        onDismissRequest()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 12.dp)
                ) {
                    Text(text = "📍 ยืนยันตำแหน่งนี้", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }
        }
    }
}