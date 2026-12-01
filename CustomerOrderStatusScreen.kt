package com.example.project_pfc

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OrderItemData(
    val menuId: String = "",
    val name: String = "",
    val price: Double = 0.0,
    val quantity: Int = 0,
    val imageUrl: String = ""
)

data class OrderModel(
    val orderId: String = "",
    val userId: String = "",
    val customerName: String = "",
    val address: String = "",
    val phone: String = "",
    val items: List<OrderItemData> = emptyList(),
    val subtotal: Double = 0.0,
    val deliveryFee: Double = 0.0,
    val totalPrice: Double = 0.0,
    val deliveryOption: String = "STANDARD",
    val paymentOption: String = "PROMPTPAY",
    val status: String = "PAID",
    val driverId: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val createdAt: Long = System.currentTimeMillis()
)

data class DriverProfileData(
    val uid: String = "",
    val fullName: String = "พนักงานจัดส่ง",
    val phone: String = "",
    val vehicleModel: String = "",
    val vehiclePlate: String = ""
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerOrderStatusScreen(
    onNavigateToMenu: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {}
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    var orderList by remember { mutableStateOf<List<OrderModel>>(emptyList()) }
    val driversMap = remember { mutableStateMapOf<String, DriverProfileData>() }
    var isLoading by remember { mutableStateOf(true) }

    var selectedOrderForDriver by remember { mutableStateOf<OrderModel?>(null) }
    var showDriverSheet by remember { mutableStateOf(false) }

    var selectedOrderForReceipt by remember { mutableStateOf<OrderModel?>(null) }
    var showReceiptModal by remember { mutableStateOf(false) }

    // State สำหรับ Modal รีวิว
    var showReviewModal by remember { mutableStateOf(false) }
    var reviewOrderTarget by remember { mutableStateOf<OrderModel?>(null) }
    var reviewComment by remember { mutableStateOf("") }

    var customerName by remember { mutableStateOf("ลูกค้า") }

    // 🟢 ฟังก์ชันยืนยันคำสั่งซื้อ: ย้ายไป orderSuccessful และลบออกจาก orders
    fun confirmAndArchiveOrder(order: OrderModel) {
        val successData = hashMapOf(
            "orderId" to order.orderId,
            "userId" to order.userId,
            "customerName" to order.customerName,
            "address" to order.address,
            "phone" to order.phone,
            "items" to order.items.map {
                hashMapOf(
                    "menuId" to it.menuId,
                    "name" to it.name,
                    "price" to it.price,
                    "quantity" to it.quantity,
                    "imageUrl" to it.imageUrl
                )
            },
            "subtotal" to order.subtotal,
            "deliveryFee" to order.deliveryFee,
            "totalPrice" to order.totalPrice,
            "deliveryOption" to order.deliveryOption,
            "paymentOption" to order.paymentOption,
            "status" to "SUCCESSFUL",
            "driverId" to order.driverId,
            "latitude" to order.latitude,
            "longitude" to order.longitude,
            "createdAt" to order.createdAt,
            "archivedAt" to System.currentTimeMillis()
        )

        firestore.collection("orderSuccessful").document(order.orderId)
            .set(successData)
            .addOnSuccessListener {
                firestore.collection("orders").document(order.orderId)
                    .delete()
                    .addOnSuccessListener {
                        Toast.makeText(context, "ยืนยันคำสั่งซื้อสำเร็จ บันทึกเข้าประวัติแล้ว", Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(context, "ลบออเดอร์เดิมไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(context, "บันทึกข้อมูลไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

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

            firestore.collection("orders")
                .whereEqualTo("userId", uid)
                .addSnapshotListener { snapshot, error ->
                    isLoading = false
                    if (error != null) return@addSnapshotListener

                    if (snapshot != null && !snapshot.isEmpty) {
                        val sortedOrders = snapshot.documents.mapNotNull { doc ->
                            try {
                                val orderId = doc.getString("orderId") ?: doc.id
                                val userId = doc.getString("userId") ?: ""
                                val name = doc.getString("customerName") ?: ""
                                val address = doc.getString("address") ?: ""
                                val phone = doc.getString("phone") ?: ""
                                val subtotal = doc.getDouble("subtotal") ?: 0.0
                                val deliveryFee = doc.getDouble("deliveryFee") ?: 0.0
                                val totalPrice = doc.getDouble("totalPrice") ?: 0.0
                                val deliveryOption = doc.getString("deliveryOption") ?: "STANDARD"
                                val paymentOption = doc.getString("paymentOption") ?: "PROMPTPAY"
                                val status = doc.getString("status") ?: "PAID"
                                val driverId = doc.getString("driverId")
                                val latitude = doc.getDouble("latitude")
                                val longitude = doc.getDouble("longitude")

                                val createdAt = when (val timeObj = doc.get("createdAt")) {
                                    is Long -> timeObj
                                    is com.google.firebase.Timestamp -> timeObj.toDate().time
                                    else -> System.currentTimeMillis()
                                }

                                val itemsList = mutableListOf<OrderItemData>()
                                val rawItems = doc.get("items") as? List<*>
                                rawItems?.forEach { rawItem ->
                                    if (rawItem is Map<*, *>) {
                                        itemsList.add(
                                            OrderItemData(
                                                menuId = rawItem["menuId"] as? String ?: "",
                                                name = rawItem["name"] as? String ?: "",
                                                price = (rawItem["price"] as? Number)?.toDouble() ?: 0.0,
                                                quantity = (rawItem["quantity"] as? Number)?.toInt() ?: 0,
                                                imageUrl = rawItem["imageUrl"] as? String ?: ""
                                            )
                                        )
                                    }
                                }

                                OrderModel(
                                    orderId = orderId,
                                    userId = userId,
                                    customerName = name,
                                    address = address,
                                    phone = phone,
                                    items = itemsList,
                                    subtotal = subtotal,
                                    deliveryFee = deliveryFee,
                                    totalPrice = totalPrice,
                                    deliveryOption = deliveryOption,
                                    paymentOption = paymentOption,
                                    status = status,
                                    driverId = driverId,
                                    latitude = latitude,
                                    longitude = longitude,
                                    createdAt = createdAt
                                )
                            } catch (e: Exception) {
                                null
                            }
                        }.sortedByDescending { it.createdAt }

                        orderList = sortedOrders

                        sortedOrders.forEach { order ->
                            if (!order.driverId.isNullOrBlank() && !driversMap.containsKey(order.driverId)) {
                                firestore.collection("users").document(order.driverId!!)
                                    .get()
                                    .addOnSuccessListener { driverDoc ->
                                        if (driverDoc.exists()) {
                                            driversMap[order.driverId!!] = DriverProfileData(
                                                uid = driverDoc.id,
                                                fullName = driverDoc.getString("fullName") ?: "พนักงานจัดส่ง",
                                                phone = driverDoc.getString("phone") ?: "",
                                                vehicleModel = driverDoc.getString("vehicleModel") ?: "มอเตอร์ไซค์",
                                                vehiclePlate = driverDoc.getString("vehiclePlate") ?: ""
                                            )
                                        }
                                    }
                            }
                        }
                    } else {
                        orderList = emptyList()
                    }
                }
        } else {
            isLoading = false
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
                            Text(text = "สถานะคำสั่งซื้อ", fontSize = 11.sp, color = Color.Gray)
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
                            modifier = Modifier.size(18.dp),
                            tint = Color(0xFFDC2626)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "ติดต่อเจ้าหน้าที่",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color(0xFF1F2937)
                        )
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = false,
                    onClick = { onNavigateToMenu() },
                    icon = { Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null, tint = Color.Gray) },
                    label = { Text("เมนู", color = Color.Gray, fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = true,
                    onClick = { },
                    icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                    label = { Text("สถานะการสั่งซื้อ", color = Color(0xFFDC2626), fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = false,
                    onClick = { onNavigateToProfile() },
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
            if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFFDC2626))
                }
            } else if (orderList.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = "📦", fontSize = 48.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(text = "ยังไม่มีคำสั่งซื้อที่กำลังดำเนินอยู่", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        Spacer(modifier = Modifier.height(16.dp))
                        Button(
                            onClick = { onNavigateToMenu() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "ไปที่หน้าสั่งอาหาร", color = Color.White)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    item {
                        Text(
                            text = "คำสั่งซื้อทั้งหมดของคุณ (${orderList.size} รายการ)",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111827)
                        )
                    }

                    items(orderList, key = { it.orderId }) { order ->
                        val isDriverAssigned = order.status == "OUT_FOR_DELIVERY" || order.status == "DELIVERED"
                        val isCancelled = order.status == "CANCELLED"
                        val isDelivered = order.status == "DELIVERED"
                        val timeFormat = SimpleDateFormat("HH:mm", Locale.getDefault())
                        val orderTimeStr = timeFormat.format(Date(order.createdAt)) + " น."

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(text = "#${order.orderId}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                                        Text(text = "สั่งเมื่อ: $orderTimeStr", fontSize = 12.sp, color = Color.Gray)
                                    }

                                    Surface(
                                        color = when (order.status) {
                                            "PAID" -> Color(0xFFEEF2FF)
                                            "COOKING", "READY" -> Color(0xFFFEF3C7)
                                            "OUT_FOR_DELIVERY" -> Color(0xFFE0E7FF)
                                            "DELIVERED" -> Color(0xFFDCFCE7)
                                            "CANCELLED" -> Color(0xFFDC2626)
                                            else -> Color(0xFFF3F4F6)
                                        },
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text(
                                            text = when (order.status) {
                                                "PAID" -> "ได้รับออเดอร์แล้ว"
                                                "COOKING" -> "กำลังทำอาหาร"
                                                "READY" -> "พร้อมส่ง"
                                                "OUT_FOR_DELIVERY" -> "กำลังนำส่ง"
                                                "DELIVERED" -> "จัดส่งสำเร็จ"
                                                "CANCELLED" -> "ยกเลิกแล้ว"
                                                else -> order.status
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = when (order.status) {
                                                "PAID" -> Color(0xFF4F46E5)
                                                "COOKING", "READY" -> Color(0xFFD97706)
                                                "OUT_FOR_DELIVERY" -> Color(0xFF4338CA)
                                                "DELIVERED" -> Color(0xFF16A34A)
                                                "CANCELLED" -> Color.White
                                                else -> Color.Gray
                                            },
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Divider(color = Color(0xFFF1F5F9))
                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(text = "🚚", fontSize = 16.sp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = "สถานะจัดส่ง", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    }

                                    if (isDriverAssigned) {
                                        TextButton(
                                            onClick = {
                                                selectedOrderForDriver = order
                                                showDriverSheet = true
                                            },
                                            contentPadding = PaddingValues(0.dp)
                                        ) {
                                            Text(text = "ดูข้อมูลไรเดอร์ 👤", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                Column(modifier = Modifier.fillMaxWidth()) {
                                    if (isCancelled) {
                                        TimelineStepItem(
                                            isCompleted = true,
                                            isActive = false,
                                            stepTitle = "ได้รับคำสั่งซื้อแล้ว",
                                            stepDesc = "ครัวรับออเดอร์และเตรียมวัตถุดิบสดใหม่",
                                            iconText = "✓"
                                        )
                                        TimelineStepItem(
                                            isCompleted = true,
                                            isActive = true,
                                            stepTitle = "คำสั่งซื้อถูกยกเลิก",
                                            stepDesc = "ติดต่อเจ้าหน้าที่เพื่อตรวจสอบข้อมูล",
                                            isLast = true,
                                            iconText = "✕"
                                        )
                                    } else {
                                        TimelineStepItem(
                                            isCompleted = true,
                                            isActive = order.status == "PAID",
                                            stepTitle = "ได้รับคำสั่งซื้อแล้ว",
                                            stepDesc = "ครัวรับออเดอร์และเตรียมวัตถุดิบสดใหม่",
                                            iconText = "✓"
                                        )
                                        TimelineStepItem(
                                            isCompleted = order.status in listOf("COOKING", "READY", "OUT_FOR_DELIVERY", "DELIVERED"),
                                            isActive = order.status == "COOKING" || order.status == "READY",
                                            stepTitle = "กำลังทอดไก่ร้อนๆ ในครัว",
                                            stepDesc = "ทอดใหม่สด กรอบอร่อย",
                                            iconText = "🍳"
                                        )
                                        TimelineStepItem(
                                            isCompleted = order.status in listOf("OUT_FOR_DELIVERY", "DELIVERED"),
                                            isActive = order.status == "OUT_FOR_DELIVERY",
                                            stepTitle = "ไรเดอร์กำลังนำส่ง",
                                            stepDesc = "กำลังเดินทางไปส่งที่อยู่คุณ",
                                            iconText = "🛵"
                                        )
                                        TimelineStepItem(
                                            isCompleted = order.status == "DELIVERED",
                                            isActive = order.status == "DELIVERED",
                                            stepTitle = "จัดส่งสำเร็จ",
                                            stepDesc = "เรียบร้อย",
                                            isLast = true,
                                            iconText = "🏠"
                                        )
                                    }
                                }

                                // 🟢 เพิ่ม 3 ปุ่มทำงานพิเศษเมื่อจัดส่งสำเร็จ (DELIVERED)
                                if (isDelivered) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // 1. ปุ่มรีวิว
                                        OutlinedButton(
                                            onClick = {
                                                reviewOrderTarget = order
                                                showReviewModal = true
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF4F46E5)),
                                            border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                                        ) {
                                            Text(text = "⭐ รีวิว", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }

                                        // 2. ปุ่มคำร้อง (onClick ว่างไว้ตามที่ขอ)
                                        OutlinedButton(
                                            onClick = { onNavigateToContact() },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFD97706)),
                                            border = BorderStroke(1.dp, Color(0xFFFDE68A))
                                        ) {
                                            Text(text = "📝 คำร้อง", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }

                                        // 3. ปุ่มยืนยันคำสั่งซื้อ (ย้ายไป orderSuccessful และลบออกจาก orders ทั้ง 3 หน้า)
                                        Button(
                                            onClick = {
                                                confirmAndArchiveOrder(order)
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                            contentPadding = PaddingValues(vertical = 6.dp)
                                        ) {
                                            Text(text = "✓ ยืนยัน", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))
                                Divider(color = Color(0xFFF1F5F9))
                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(text = "🍴 รายการอาหาร (${order.items.sumOf { it.quantity }} รายการ)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                    Text(text = "฿${order.totalPrice.toInt()}", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                order.items.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(text = "• ${item.name}", fontSize = 13.sp, color = Color(0xFF111827), modifier = Modifier.weight(1f))
                                        Text(text = "x${item.quantity}", fontSize = 13.sp, color = Color.Gray)
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(text = "฿${(item.price * item.quantity).toInt()}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Button(
                                    onClick = {
                                        selectedOrderForReceipt = order
                                        showReceiptModal = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEEF2FF)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(40.dp)
                                ) {
                                    Text(text = "🧾 ดูใบเสร็จฉบับเต็ม", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                                }
                            }
                        }
                    }
                }
            }
        }


        // 🟢 ModalBottomSheet เขียนรีวิว (บันทึกลง Firestore แล้ว)
        if (showReviewModal && reviewOrderTarget != null) {
            var isSubmittingReview by remember { mutableStateOf(false) }

            ModalBottomSheet(
                onDismissRequest = { if (!isSubmittingReview) showReviewModal = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "⭐ เขียนรีวิวคำสั่งซื้อ", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(text = "ออเดอร์ #${reviewOrderTarget!!.orderId}", fontSize = 13.sp, color = Color.Gray)

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedTextField(
                        value = reviewComment,
                        onValueChange = { reviewComment = it },
                        placeholder = { Text("พิมพ์รีวิวรสชาติอาหารหรือการบริการ...", color = Color.LightGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        shape = RoundedCornerShape(12.dp)
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            if (reviewComment.isBlank()) {
                                Toast.makeText(context, "กรุณากรอกข้อความรีวิวก่อนส่ง", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            isSubmittingReview = true
                            val reviewId = "REV-${(1000..9999).random()}"
                            val reviewData = hashMapOf(
                                "reviewId" to reviewId,
                                "orderId" to reviewOrderTarget!!.orderId,
                                "userId" to (auth.currentUser?.uid ?: ""),
                                "customerName" to customerName,
                                "comment" to reviewComment.trim(),
                                "createdAt" to System.currentTimeMillis()
                            )

                            // 🟢 บันทึกลง Firestore ใน Collection ชื่อ "reviews"
                            firestore.collection("reviews").document(reviewId)
                                .set(reviewData)
                                .addOnSuccessListener {
                                    isSubmittingReview = false
                                    Toast.makeText(context, "บันทึกรีวิวลงฐานข้อมูลสำเร็จ!", Toast.LENGTH_SHORT).show()
                                    showReviewModal = false
                                    reviewComment = ""
                                }
                                .addOnFailureListener { e ->
                                    isSubmittingReview = false
                                    Toast.makeText(context, "เกิดข้อผิดพลาด: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                }
                        },
                        enabled = !isSubmittingReview,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (isSubmittingReview) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                        } else {
                            Text(text = "ส่งรีวิว", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }

        if (showDriverSheet && selectedOrderForDriver != null) {
            val order = selectedOrderForDriver!!
            val driver = driversMap[order.driverId]

            ModalBottomSheet(
                onDismissRequest = { showDriverSheet = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "🚚", fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "ข้อมูลการจัดส่ง (#${order.orderId})", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { showDriverSheet = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFFFEE2E2),
                            modifier = Modifier.size(60.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = "🛵", fontSize = 28.sp)
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column {
                            Text(
                                text = driver?.fullName ?: "พนักงานจัดส่ง",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF111827)
                            )
                            val vehicleText = if (!driver?.vehicleModel.isNullOrBlank()) {
                                "${driver?.vehicleModel} • ทะเบียน ${driver?.vehiclePlate}"
                            } else "มอเตอร์ไซค์ • ทะเบียน -"
                            Text(text = vehicleText, fontSize = 12.sp, color = Color.Gray)
                            Text(text = "PFC Express Delivery", fontSize = 12.sp, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val phone = driver?.phone?.takeIf { it.isNotBlank() } ?: "0825027156"
                            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                            context.startActivity(intent)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(text = "📞 โทรหาไรเดอร์", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF8FAFC)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(text = "📍", fontSize = 18.sp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(text = "ที่อยู่จัดส่ง", fontSize = 12.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                                Text(
                                    text = order.address,
                                    fontSize = 13.sp,
                                    color = Color(0xFF111827),
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        if (showReceiptModal && selectedOrderForReceipt != null) {
            val order = selectedOrderForReceipt!!
            ModalBottomSheet(
                onDismissRequest = { showReceiptModal = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "🧾 ใบเสร็จรับเงิน / ใบกำกับภาษี", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { showReceiptModal = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Image(
                        painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                        contentDescription = null,
                        modifier = Modifier.size(50.dp)
                    )

                    Text(text = "PFC Official Restaurant", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text(text = "รหัสคำสั่งซื้อ: #${order.orderId}", fontSize = 13.sp, color = Color.Gray)

                    Spacer(modifier = Modifier.height(16.dp))
                    Divider(color = Color(0xFFE5E7EB))
                    Spacer(modifier = Modifier.height(12.dp))

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(text = "ชื่อผู้รับ: ${order.customerName}", fontSize = 13.sp)
                        Text(text = "เบอร์โทร: ${order.phone}", fontSize = 13.sp)
                        Text(text = "ที่อยู่: ${order.address}", fontSize = 13.sp, color = Color.Gray)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Divider(color = Color(0xFFE5E7EB))
                    Spacer(modifier = Modifier.height(12.dp))

                    order.items.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(text = "${item.name} x${item.quantity}", fontSize = 13.sp)
                            Text(text = "฿${(item.price * item.quantity).toInt()}", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Divider(color = Color(0xFFE5E7EB))
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "ยอดรวมอาหาร", fontSize = 13.sp, color = Color.Gray)
                        Text(text = "฿${order.subtotal.toInt()}", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "ค่าจัดส่ง", fontSize = 13.sp, color = Color.Gray)
                        Text(text = "฿${order.deliveryFee.toInt()}", fontSize = 13.sp)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = "ยอดสุทธิทั้งสิ้น", fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(text = "฿${order.totalPrice.toInt()}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = { showReceiptModal = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(text = "ปิดหน้าต่าง", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
fun TimelineStepItem(
    isCompleted: Boolean,
    isActive: Boolean,
    stepTitle: String,
    stepDesc: String,
    isLast: Boolean = false,
    iconText: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = when {
                    isCompleted -> Color(0xFFDC2626)
                    isActive -> Color(0xFFFEE2E2)
                    else -> Color(0xFFF1F5F9)
                },
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = iconText,
                        fontSize = 12.sp,
                        color = if (isCompleted) Color.White else Color.Gray,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!isLast) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .height(36.dp)
                        .background(if (isCompleted) Color(0xFFDC2626) else Color(0xFFCBD5E1))
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 16.dp)
        ) {
            Text(
                text = stepTitle,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (isCompleted || isActive) Color(0xFF111827) else Color(0xFF9CA3AF)
            )
            Text(text = stepDesc, fontSize = 11.sp, color = Color.Gray)
        }
    }
}