package com.example.project_pfc

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriverHomeScreen(
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {}
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    var orderList by remember { mutableStateOf<List<OrderModel>>(emptyList()) }
    var menusMap by remember { mutableStateOf<Map<String, MenuItem>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var driverName by remember { mutableStateOf("พนักงานขนส่ง") }

    // ดึงข้อมูลออเดอร์ และ เมนูแบบ Realtime
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName")
                    if (!name.isNullOrBlank()) {
                        driverName = name
                    }
                }
        }

        // ดึงข้อมูลเมนูเพื่อดึง description จริงมาแสดง
        firestore.collection("menus")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot != null) {
                    val map = snapshot.documents.associate { doc ->
                        val menu = doc.toObject(MenuItem::class.java)
                        (menu?.menuId ?: doc.id) to (menu ?: MenuItem())
                    }
                    menusMap = map
                }
            }

        // ดึงออเดอร์ที่พร้อมส่ง (READY) หรือกำลังนำส่ง (OUT_FOR_DELIVERY)
        firestore.collection("orders")
            .whereIn("status", listOf("READY", "OUT_FOR_DELIVERY", "DELIVERED"))
            .addSnapshotListener { snapshot, error ->
                isLoading = false
                if (error != null) {
                    Toast.makeText(context, "โหลดออเดอร์ล้มเหลว: ${error.localizedMessage}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val orders = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(OrderModel::class.java)
                    }.sortedBy { it.createdAt }
                    orderList = orders
                }
            }
    }

    // ฟังก์ชันอัปเดตสถานะออเดอร์
    fun updateOrderStatus(orderId: String, newStatus: String, successMessage: String) {
        val currentDriverId = auth.currentUser?.uid ?: ""
        val updateData = mutableMapOf<String, Any>("status" to newStatus)
        if (newStatus == "OUT_FOR_DELIVERY") {
            updateData["driverId"] = currentDriverId
        }

        firestore.collection("orders").document(orderId)
            .update(updateData)
            .addOnSuccessListener {
                Toast.makeText(context, successMessage, Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "อัปเดตสถานะไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    // ฟังก์ชันยกเลิกออเดอร์
    fun cancelOrder(orderId: String) {
        firestore.collection("orders").document(orderId)
            .update("status", "CANCELLED")
            .addOnSuccessListener {
                Toast.makeText(context, "ยกเลิกออเดอร์ #$orderId เรียบร้อย", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "ยกเลิกไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    Scaffold(
        topBar = {
            Surface(color = Color.White, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Image(
                            painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                            contentDescription = "PFC Logo",
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(text = "ออเดอร์ขนส่ง", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = driverName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF111827)
                            )
                        }
                    }

                    // ปุ่มติดต่อแอดมิน (มุมขวาบนตามแบบมาตรฐานหน้าครัว)
                    OutlinedButton(
                        onClick = { onNavigateToContact() },
                        shape = RoundedCornerShape(20.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFF9FAFB))
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.support_agent_24px),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "ติดต่อเจ้าหน้าที่", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1F2937))
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                    label = { Text("ออเดอร์", color = Color(0xFFDC2626), fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        onNavigateToProfile() // 👈 กดไปหน้าโปรไฟล์ได้ถูกต้องแล้ว
                    },
                    icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = Color.Gray) },
                    label = { Text("โปรไฟล์", color = Color.Gray, fontSize = 12.sp) }
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF8FAFC))
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                // ส่วนหัวข้อรายการออเดอร์
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ออเดอร์พร้อมจัดส่ง",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Text(
                        text = "${orderList.size} งานที่ต้องส่ง",
                        fontSize = 13.sp,
                        color = Color.Gray,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFDC2626))
                    }
                } else if (orderList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "🛵", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "ไม่มีงานจัดส่งในขณะนี้", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(orderList, key = { it.orderId }) { order ->
                            val isDelivering = order.status == "OUT_FOR_DELIVERY"
                            val isCompleted = order.status == "DELIVERED"
                            val totalQty = order.items.sumOf { it.quantity }

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    // หัวการ์ดออเดอร์
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "#${order.orderId}",
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF111827)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = when (order.status) {
                                                "OUT_FOR_DELIVERY" -> Color(0xFFFEF3C7)
                                                "DELIVERED" -> Color(0xFFDCFCE7)
                                                else -> Color(0xFFF3F4F6)
                                            }
                                        ) {
                                            Text(
                                                text = when (order.status) {
                                                    "OUT_FOR_DELIVERY" -> "กำลังนำส่ง..."
                                                    "DELIVERED" -> "จัดส่งสำเร็จแล้วรอลูกค้ากดยืนยัน"
                                                    else -> "พร้อมจัดส่ง"
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = when (order.status) {
                                                    "OUT_FOR_DELIVERY" -> Color(0xFFD97706)
                                                    "DELIVERED" -> Color(0xFF16A34A)
                                                    else -> Color(0xFF4B5563)
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // กล่องข้อมูลลูกค้า & ที่อยู่ & ปุ่มแผนที่ Google Maps (รองรับพิกัดจริง)
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF8FAFC)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(text = "👤", fontSize = 14.sp)
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(text = order.customerName, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                                                }

                                                // ปุ่มโทรหาลูกค้า
                                                OutlinedButton(
                                                    onClick = {
                                                        val phone = order.phone.ifBlank { "0825027156" }
                                                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                                                        context.startActivity(intent)
                                                    },
                                                    shape = RoundedCornerShape(20.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White),
                                                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                                                ) {
                                                    Text(text = "📞 โทรหาลูกค้า", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(8.dp))

                                            Row(verticalAlignment = Alignment.Top) {
                                                Text(text = "📍", fontSize = 14.sp)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(text = order.address, fontSize = 12.sp, color = Color(0xFF374151), modifier = Modifier.weight(1f))
                                            }

                                            Spacer(modifier = Modifier.height(10.dp))

                                            // ปุ่มเปิดแผนที่นำทาง (Google Maps)
                                            Button(
                                                onClick = {
                                                    val lat = order.latitude
                                                    val lng = order.longitude
                                                    val gmmIntentUri = if (lat != null && lng != null && lat != 0.0 && lng != 0.0) {
                                                        Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(order.address)})")
                                                    } else {
                                                        Uri.parse("geo:0,0?q=${Uri.encode(order.address)}")
                                                    }
                                                    val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
                                                    mapIntent.setPackage("com.google.android.apps.maps")
                                                    try {
                                                        context.startActivity(mapIntent)
                                                    } catch (e: Exception) {
                                                        val webUri = if (lat != null && lng != null && lat != 0.0 && lng != 0.0) {
                                                            Uri.parse("https://www.google.com/maps/search/?api=1&query=$lat,$lng")
                                                        } else {
                                                            Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(order.address)}")
                                                        }
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, webUri))
                                                    }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                                border = BorderStroke(1.dp, Color(0xFFFECDD3)),
                                                modifier = Modifier.fillMaxWidth().height(36.dp)
                                            ) {
                                                Text(text = "🧭 เปิดแผนที่นำทาง (Google Maps)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // รายการอาหารในออเดอร์
                                    order.items.forEach { item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(50.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFFF1F5F9)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (item.imageUrl.isNotBlank()) {
                                                    Image(
                                                        painter = rememberAsyncImagePainter(item.imageUrl),
                                                        contentDescription = null,
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                } else {
                                                    Image(painter = painterResource(id = R.drawable.cehcg_removebg_preview), contentDescription = null, modifier = Modifier.size(30.dp))
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(10.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(text = item.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                                    Text(text = "x${item.quantity}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                                }
                                                val desc = menusMap[item.menuId]?.description ?: ""
                                                if (desc.isNotBlank()) {
                                                    Text(text = desc, fontSize = 11.sp, color = Color.Gray, maxLines = 1)
                                                }
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // ข้อมูลยอดชำระ & รูปแบบการจ่าย
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = "ยอดชำระ:", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                                        val paymentText = if (order.paymentOption == "COD") "เก็บเงินปลายทาง ฿${order.totalPrice.toInt()}" else "ชำระแล้ว (PromptPay) ฿${order.totalPrice.toInt()}"
                                        Text(text = paymentText, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (order.paymentOption == "COD") Color(0xFFD97706) else Color(0xFF16A34A))
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))
                                    Divider(color = Color(0xFFF1F5F9))
                                    Spacer(modifier = Modifier.height(12.dp))

                                    // 3 ปุ่มการทำงาน: [X] ยกเลิก | [📋] รับเรื่อง | [🚚] ส่งสำเร็จ
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { cancelOrder(order.orderId) },
                                            enabled = !isCompleted,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(text = "❌ ยกเลิก", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }

                                        Button(
                                            onClick = {
                                                updateOrderStatus(order.orderId, "OUT_FOR_DELIVERY", "รับงานออเดอร์ #${order.orderId} แล้ว กำลังเดินทาง!")
                                            },
                                            enabled = !isDelivering && !isCompleted,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF2563EB),
                                                disabledContainerColor = Color(0xFFE2E8F0)
                                            ),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = if (isDelivering) "รับเรื่องแล้ว" else "📋 รับเรื่อง",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDelivering) Color.Gray else Color.White
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                updateOrderStatus(order.orderId, "DELIVERED", "ออเดอร์ #${order.orderId} จัดส่งสำเร็จเรียบร้อย!")
                                            },
                                            enabled = isDelivering,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF16A34A),
                                                disabledContainerColor = Color(0xFFE2E8F0)
                                            ),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "🚚 ส่งสำเร็จ",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isDelivering) Color.White else Color(0xFF9CA3AF)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}