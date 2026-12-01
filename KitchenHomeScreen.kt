package com.example.project_pfc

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
import com.google.firebase.firestore.FirebaseFirestore

import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KitchenHomeScreen(
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {}
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }

    var orderList by remember { mutableStateOf<List<OrderModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val auth = remember { FirebaseAuth.getInstance() }

    var customerName by remember { mutableStateOf("ลูกค้า") }

    var Kitchendes by remember { mutableStateOf<Map<String, MenuItem>>(emptyMap())}

    // ดึงข้อมูลออเดอร์ที่อยู่ในสถานะ PAID หรือ COOKING แบบ Realtime
    LaunchedEffect(Unit) {

        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName")
                    if (!name.isNullOrBlank()) {
                        customerName = name
                    }
                }

            firestore.collection("menus")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val descriptions = snapshot.documents.associate { doc ->
                            val menu = doc.toObject(MenuItem::class.java)
                            (menu?.menuId ?: doc.id) to (menu ?: MenuItem())
                        }
                        Kitchendes  = descriptions
                    }
                }


            firestore.collection("orders")
                .whereIn("status", listOf("PAID", "COOKING"))
                .addSnapshotListener { snapshot, error ->
                    isLoading = false
                    if (error != null) {
                        Toast.makeText(
                            context,
                            "โหลดออเดอร์ล้มเหลว: ${error.localizedMessage}",
                            Toast.LENGTH_SHORT
                        ).show()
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
    }

    // ฟังก์ชันอัปเดตสถานะออเดอร์ใน Firestore
    fun updateOrderStatus(orderId: String, newStatus: String, successMessage: String) {
        firestore.collection("orders").document(orderId)
            .update("status", newStatus)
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
                            Text(text = "ออเดอร์", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = customerName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF111827)
                            )
                        }
                    }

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
                        onNavigateToProfile() // 👈 ใส่คำสั่งเรียกใช้งานตรงนี้ครับ!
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
                // Header ส่วนแสดงจำนวนออเดอร์
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "ออเดอร์ที่สั่งเข้ามา",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111827)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }

                    Text(
                        text = "${orderList.size} รายการที่รอทำ",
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
                            Text(text = "🎉", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "ไม่มีออเดอร์ค้างในระบบขณะนี้", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(orderList, key = { it.orderId }) { order ->
                            val isAccepted = order.status == "COOKING"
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
                                            color = if (isAccepted) Color(0xFFFEF3C7) else Color(0xFFF3F4F6)
                                        ) {
                                            Text(
                                                text = if (isAccepted) "กำลังทำอาหาร..." else "รวม $totalQty รายการย่อย",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isAccepted) Color(0xFFD97706) else Color(0xFF4B5563),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // รายการอาหารในออเดอร์
                                    order.items.forEach { item ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(60.dp)
                                                    .clip(RoundedCornerShape(12.dp))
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
                                                    Image(
                                                        painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(36.dp)
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(12.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Text(
                                                        text = item.name,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF111827),
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = Color(0xFFF3F4F6)
                                                    ) {
                                                        Text(
                                                            text = "x${item.quantity}",
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF111827),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(2.dp))

                                                val desc = Kitchendes[item.menuId]?.description ?: ""
                                                if (desc.isNotBlank()) {
                                                    Text(text = desc, fontSize = 11.sp, color = Color.Gray, maxLines = 1)
                                                }

                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))
                                    Divider(color = Color(0xFFF1F5F9))
                                    Spacer(modifier = Modifier.height(12.dp))

                                    // 3 ปุ่มการทำงาน: [X] ยกเลิก | [📋] รับเรื่อง | [✓] เตรียมเสร็จ
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // 1. ปุ่มยกเลิก
                                        OutlinedButton(
                                            onClick = { cancelOrder(order.orderId) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                                            border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(text = "❌ ยกเลิก", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                        }

                                        // 2. ปุ่มรับเรื่อง
                                        OutlinedButton(
                                            onClick = {
                                                updateOrderStatus(order.orderId, "COOKING", "รับเรื่องออเดอร์ #${order.orderId} แล้ว กำลังทำอาหาร...")
                                            },
                                            border = BorderStroke(1.dp, Color.Blue),
                                            enabled = !isAccepted,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.Blue,
                                                disabledContainerColor = Color(0xFFE2E8F0)
                                            ),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = if (isAccepted) "รับเรื่องแล้ว" else "📋 รับเรื่อง",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isAccepted) Color.DarkGray else Color.White
                                            )
                                        }

                                        // 3. ปุ่มเตรียมเสร็จ (สีเทากดไม่ได้ถ้ายังไม่กดรับเรื่อง)
                                        Button(
                                            onClick = {
                                                updateOrderStatus(order.orderId, "READY", "ออเดอร์ #${order.orderId} ทำเสร็จแล้ว พร้อมส่งต่อให้ไรเดอร์!")
                                            },
                                            enabled = isAccepted,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color(0xFF16A34A),
                                                disabledContainerColor = Color(0xFFE2E8F0)
                                            ),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "✓ เตรียมเสร็จ",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isAccepted) Color.White else Color(0xFF9CA3AF)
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