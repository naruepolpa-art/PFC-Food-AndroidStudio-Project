package com.example.project_pfc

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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

// 📍 Data Class สำหรับเก็บข้อมูลที่อยู่
data class AddressItem(
    val addressId: String = "",
    val title: String = "",         // เช่น คอนโดสุขุมวิท, บ้านคุณแม่
    val fullAddress: String = "",   // รายละเอียดที่อยู่
    val receiverName: String = "",  // ชื่อผู้รับ
    val phone: String = "",         // เบอร์โทรศัพท์ติดต่อ
    val latitude: Double? = null,
    val longitude: Double? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerHomeScreen(
    onNavigateToOrders: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {}
) {

    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }


    var showMapPicker by remember { mutableStateOf(false) }
    var selectedLat by remember { mutableStateOf<Double?>(null) }
    var selectedLng by remember { mutableStateOf<Double?>(null) }

    var isWaitingForPayment by remember { mutableStateOf(false) }
    var paymentCountdownSeconds by remember { mutableIntStateOf(300) } // 5 นาที
    var pendingOrderIdForPayment by remember { mutableStateOf("") }

    // 🟢 โค้ดนับถอยหลัง 5 นาที (ถ้าหมดเวลาจะปิดหน้าจอ QR โดยไม่สร้างออเดอร์ขยะ)
    LaunchedEffect(isWaitingForPayment) {
        if (isWaitingForPayment) {
            paymentCountdownSeconds = 300
            while (paymentCountdownSeconds > 0 && isWaitingForPayment) {
                delay(1000L)
                paymentCountdownSeconds--
            }
            if (paymentCountdownSeconds <= 0 && isWaitingForPayment) {
                isWaitingForPayment = false
                Toast.makeText(context, "หมดเวลาชำระเงิน กรุณาสั่งซื้อใหม่อีกครั้ง", Toast.LENGTH_LONG).show()
            }
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var customerName by remember { mutableStateOf("ลูกค้า") }
    var menuList by remember { mutableStateOf<List<MenuItem>>(emptyList()) }
    var isFetching by remember { mutableStateOf(true) }

    // State ควบคุม ModalBottomSheet
    var showCheckoutBottomSheet by remember { mutableStateOf(false) }
    var showAddressSelectionModal by remember { mutableStateOf(false) }
    var showAddAddressModal by remember { mutableStateOf(false) }

    // State รายการที่อยู่
    var addressList by remember { mutableStateOf<List<AddressItem>>(emptyList()) }
    var selectedAddress by remember { mutableStateOf<AddressItem?>(null) }

    // State ฟอร์มเพิ่มที่อยู่ใหม่ (ตรงตามรูปภาพ 100%)
    var newAddressTitle by remember { mutableStateOf("") }
    var newAddressDetail by remember { mutableStateOf("") }
    var newReceiverName by remember { mutableStateOf("") }
    var newAddressPhone by remember { mutableStateOf("") }
    var currentGpsLocationText by remember { mutableStateOf("") }
    var isSavingAddress by remember { mutableStateOf(false) }

    // State ตัวเลือกหน้าชำระเงิน
    var deliveryOption by remember { mutableStateOf("DRONE") } // DRONE, STANDARD
    var paymentOption by remember { mutableStateOf("PROMPTPAY") } // PROMPTPAY, COD
    var noteToRestaurant by remember { mutableStateOf("") }
    var isSubmittingOrder by remember { mutableStateOf(false) }

    // State ตะกร้าสินค้า
    val cartItems = remember { mutableStateMapOf<String, Int>() }

    // ดึงข้อมูลชื่อลูกค้าและรายการที่อยู่จาก Firestore
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName")
                    if (!name.isNullOrBlank()) {
                        customerName = name
                        newReceiverName = name // ค่าเริ่มต้นเป็นชื่อผู้ใช้
                    }
                    val phone = doc.getString("phone")
                    if (!phone.isNullOrBlank()) {
                        newAddressPhone = phone
                    }
                }

            // ดึงรายการที่อยู่ของผู้ใช้แบบ Realtime
            firestore.collection("users").document(uid).collection("addresses")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val addresses = snapshot.documents.mapNotNull { it.toObject(AddressItem::class.java) }
                        addressList = addresses
                        if (selectedAddress == null && addresses.isNotEmpty()) {
                            selectedAddress = addresses.first()
                        }
                    }
                }
        }

        // ดึงรายการเมนูแบบ Realtime
        firestore.collection("menus")
            .addSnapshotListener { snapshot, error ->
                isFetching = false
                if (error != null) {
                    Toast.makeText(context, "โหลดข้อมูลเมนูล้มเหลว: ${error.localizedMessage}", Toast.LENGTH_SHORT).show()
                    return@addSnapshotListener
                }

                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        doc.toObject(MenuItem::class.java)
                    }.filter { it.status != "HIDDEN" }
                    menuList = items
                }
            }
    }

    // ฟังก์ชันบันทึกที่อยู่ใหม่ลง Firestore
    fun saveNewAddress() {
        if (newAddressTitle.isBlank() || newAddressDetail.isBlank() || newAddressPhone.isBlank()) {
            Toast.makeText(context, "กรุณากรอกข้อมูลสำคัญที่มีเครื่องหมาย * ให้ครบถ้วน", Toast.LENGTH_SHORT).show()
            return
        }

        val uid = auth.currentUser?.uid ?: return
        isSavingAddress = true
        val addressId = "ADDR-${(1000..9999).random()}"

        val addressData = AddressItem(
            addressId = addressId,
            title = newAddressTitle.trim(),
            fullAddress = newAddressDetail.trim(),
            receiverName = newReceiverName.trim().ifBlank { customerName },
            phone = newAddressPhone.trim(),
            latitude = selectedLat,   // 🟢 บันทึกพิกัด Latitude ที่เลือกจากแผนที่
            longitude = selectedLng,  // 🟢 บันทึกพิกัด Longitude ที่เลือกจากแผนที่
            createdAt = System.currentTimeMillis()
        )

        firestore.collection("users").document(uid).collection("addresses").document(addressId)
            .set(addressData)
            .addOnSuccessListener {
                isSavingAddress = false
                showAddAddressModal = false
                // ล้างค่าฟอร์ม
                newAddressTitle = ""
                newAddressDetail = ""
                currentGpsLocationText = ""
                Toast.makeText(context, "บันทึกที่อยู่สำเร็จ!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                isSavingAddress = false
                Toast.makeText(context, "บันทึกไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    // คำนวณราคารวม
    val totalItemCount = cartItems.values.sum()
    val foodTotalPrice = cartItems.entries.sumOf { (mId, count) ->
        val item = menuList.find { it.menuId == mId }
        (item?.price ?: 0.0) * count
    }

// 🟢 คำนวณค่าบริการจัดส่ง: ส่งโดรน 25 บาท, ส่งมาตรฐาน 15 บาท
    val deliveryFee = if (deliveryOption == "DRONE") 0 else 0
    val grandTotalPrice = foodTotalPrice + deliveryFee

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
                            Text(text = "เมนู", fontSize = 11.sp, color = Color.Gray)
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
                    icon = { Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null, tint = if (selectedTab == 0) Color(0xFFDC2626) else Color.Gray) },
                    label = { Text("เมนู", color = if (selectedTab == 0) Color(0xFFDC2626) else Color.Gray, fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1; onNavigateToOrders() },
                    icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = if (selectedTab == 1) Color(0xFFDC2626) else Color.Gray) },
                    label = { Text("สถานะการสั่งซื้อ", color = if (selectedTab == 1) Color(0xFFDC2626) else Color.Gray, fontSize = 12.sp) }
                )

                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        onNavigateToProfile() // 👈 ใส่คำสั่งเรียกใช้งานตรงนี้ครับ!
                    },
                    icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = if (selectedTab == 2) Color(0xFFDC2626) else Color.Gray) },
                    label = { Text("โปรไฟล์", color = if (selectedTab == 2) Color(0xFFDC2626) else Color.Gray, fontSize = 12.sp) }
                )
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF9FAFB))
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "เมนูทั้งหมด", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                    Text(text = "${menuList.size} รายการ", fontSize = 13.sp, color = Color.Gray)
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (isFetching) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.Red)
                    }
                } else if (menuList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = "ยังไม่มีรายการอาหารเปิดขายขณะนี้", color = Color.Gray)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = if (totalItemCount > 0) 70.dp else 0.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(menuList, key = { it.menuId }) { item ->
                            val isOutOfStock = item.status == "OUT_OF_STOCK"
                            val count = cartItems[item.menuId] ?: 0

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(90.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFFE5E7EB)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (item.imageUrl.isNotBlank()) {
                                            Image(
                                                painter = rememberAsyncImagePainter(item.imageUrl),
                                                contentDescription = item.name,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Image(
                                                painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                                                contentDescription = null,
                                                modifier = Modifier.size(50.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = item.name, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                                        if (item.description.isNotBlank()) {
                                            Text(text = item.description, fontSize = 12.sp, color = Color.Gray, maxLines = 2)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = "฿${item.price.toInt()}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))

                                            if (isOutOfStock) {
                                                Surface(color = Color(0xFFFEE2E2), shape = RoundedCornerShape(8.dp)) {
                                                    Text(text = "หมดชั่วคราว", color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                                }
                                            } else {
                                                Surface(shape = RoundedCornerShape(8.dp), color = Color(0xFFF3F4F6)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        IconButton(onClick = {
                                                            if (count > 0) {
                                                                if (count == 1) cartItems.remove(item.menuId) else cartItems[item.menuId] = count - 1
                                                            }
                                                        }, modifier = Modifier.size(32.dp)) { Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold) }

                                                        Text(text = "$count", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))

                                                        IconButton(onClick = {
                                                            cartItems[item.menuId] = count + 1
                                                        }, modifier = Modifier.size(32.dp)) { Text("+", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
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

            // 🟢 แถบตะกร้าสินค้าลอยด้านล่าง
            if (totalItemCount > 0) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(16.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                Icon(
                                    painter = painterResource(R.drawable.shopping_cart_checkout_24px),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(28.dp)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = Color.Red,
                                    modifier = Modifier.size(18.dp).align(Alignment.TopEnd)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(text = "$totalItemCount", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(text = "ตะกร้าของคุณ", fontSize = 11.sp, color = Color.Gray)
                                Text(text = "฿${foodTotalPrice.toInt()}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }

                        Button(
                            onClick = { showCheckoutBottomSheet = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "ชำระเงิน  ➔", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        // 🟢 ModalBottomSheet หน้าชำระเงิน (Checkout)
        if (showCheckoutBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { if (!isSubmittingOrder) showCheckoutBottomSheet = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color(0xFFF9FAFB)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painter = painterResource(id = R.drawable.cehcg_removebg_preview), contentDescription = null, modifier = Modifier.size(36.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(text = "หน้าชำระเงิน (Checkout)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(text = "ยินดีต้อนรับ คุณ$customerName", fontSize = 12.sp, color = Color.Gray)
                            }
                        }
                        IconButton(onClick = { if (!isSubmittingOrder) showCheckoutBottomSheet = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 1. ที่อยู่จัดส่ง (คลิกเพื่อเปลี่ยน/เลือกที่อยู่)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddressSelectionModal = true },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "📍 ที่อยู่จัดส่ง", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                Text(text = "เปลี่ยน ➔", fontSize = 12.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            if (selectedAddress != null) {
                                Text(text = selectedAddress!!.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                                Text(text = selectedAddress!!.fullAddress, fontSize = 12.sp, color = Color.Gray)
                                Text(text = "👤 ผู้รับ: ${selectedAddress!!.receiverName}  |  📞 ${selectedAddress!!.phone}", fontSize = 12.sp, color = Color.Gray)
                            } else {
                                Text(text = "ยังไม่มีที่อยู่จัดส่ง (คลิกเพื่อเลือก/เพิ่มที่อยู่)", fontSize = 13.sp, color = Color.Red, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // 2. ตัวเลือกการจัดส่ง
                    Text(text = "🚚 ตัวเลือกการจัดส่ง", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

// 🟢 ตัวเลือก 1: ส่งด้วยโดรน (25 บาท)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deliveryOption = "DRONE" },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = if (deliveryOption == "DRONE") BorderStroke(2.dp, Color(0xFFDC2626)) else BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(text = "ส่งด้วยโดรน (Drone Delivery)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(text = "เวลาโดยประมาณ 15-20 นาที", fontSize = 12.sp, color = Color.Gray)
                            }
                            Text(text = "฿0", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (deliveryOption == "DRONE") Color(0xFFDC2626) else Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

// 🟢 ตัวเลือก 2: จัดส่งมาตรฐาน (15 บาท)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { deliveryOption = "STANDARD" },
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = if (deliveryOption == "STANDARD") BorderStroke(2.dp, Color(0xFFDC2626)) else BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(text = "จัดส่งมาตรฐาน (Standard Delivery)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Text(text = "เวลาโดยประมาณ 45-50 นาที", fontSize = 12.sp, color = Color.Gray)
                            }
                            Text(text = "฿0", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (deliveryOption == "STANDARD") Color(0xFFDC2626) else Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 3. รายการอาหารสรุป
                    Text(text = "🍱 รายการอาหาร ($totalItemCount รายการ)", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

                    cartItems.forEach { (mId, count) ->
                        val item = menuList.find { it.menuId == mId }
                        if (item != null && count > 0) {
                            Card(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White)
                            ) {
                                Row(modifier = Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = item.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    Text(text = "x$count  ฿${(item.price * count).toInt()}", fontSize = 13.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 5. ปุ่มยืนยันสั่งซื้อ
                    // 5. ปุ่มยืนยันสั่งซื้อ
                    Button(
                        onClick = {
                            if (selectedAddress == null) {
                                Toast.makeText(context, "กรุณาเลือกที่อยู่จัดส่งก่อน", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            // 🟢 สุ่มเลขออเดอร์เตรียมไว้ แล้วเปิดหน้าจอ QR Code ทันที (ยังไม่เซฟลง Firestore)
                            val randomNum = (10000..99999).random()
                            pendingOrderIdForPayment = "PFC-$randomNum"
                            showCheckoutBottomSheet = false
                            isWaitingForPayment = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(52.dp)
                    ) {
                        Text(
                            text = "ไปหน้าชำระเงิน QR Code  ฿${grandTotalPrice.toInt()} ➔",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }
        }

        // 🟢 ModalBottomSheet เลือกที่อยู่
        if (showAddressSelectionModal) {
            ModalBottomSheet(
                onDismissRequest = { showAddressSelectionModal = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color(0xFFF9FAFB)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "เปลี่ยนที่อยู่จัดส่ง (Select Address)", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { showAddressSelectionModal = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // ปุ่มเพิ่มที่อยู่ใหม่
                    Button(
                        onClick = { showAddAddressModal = true },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(text = "+ เพิ่มที่อยู่ใหม่", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "ที่อยู่ที่เคยบันทึกไว้ (${addressList.size} รายการ)", fontSize = 13.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

                    if (addressList.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "ยังไม่มีที่อยู่การจัดส่ง กรุณาเพิ่มที่อยู่ใหม่",
                                fontSize = 14.sp,
                                color = Color.Gray,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        addressList.forEach { addr ->
                            val isSelected = selectedAddress?.addressId == addr.addressId
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 8.dp)
                                    .clickable { selectedAddress = addr },
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = if (isSelected) BorderStroke(1.5.dp, Color(0xFFDC2626)) else null
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { selectedAddress = addr }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = addr.title, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(text = addr.fullAddress, fontSize = 12.sp, color = Color.Gray)
                                        Text(text = "📞 ${addr.phone}", fontSize = 12.sp, color = Color.Gray)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Button(
                        onClick = { showAddressSelectionModal = false },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(text = "ยืนยันที่อยู่จัดส่ง", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        // 🟢 ModalBottomSheet ฟอร์มเพิ่มที่อยู่ใหม่ (ตรงตามภาพตัวอย่างที่คุณส่งมาเป๊ะๆ)
        if (showAddAddressModal) {
            ModalBottomSheet(
                onDismissRequest = { if (!isSavingAddress) showAddAddressModal = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(text = "📍 ", fontSize = 18.sp)
                            Text(text = "เพิ่มที่อยู่จัดส่งใหม่", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { if (!isSavingAddress) showAddAddressModal = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showMapPicker = true },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFFEE2E2)
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = "🎯", fontSize = 18.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "ตำแหน่งปัจจุบันของคุณ", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "•", fontSize = 14.sp, color = Color.Red, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = if (selectedLat == null) "แตะเพื่อเลือกตำแหน่งบนแผนที่" else "ปักหมุดแล้ว: ${String.format("%.4f", selectedLat)}, ${String.format("%.4f", selectedLng)}",
                                    fontSize = 12.sp,
                                    color = if (selectedLat == null) Color.Gray else Color(0xFFDC2626)
                                )
                            }
                            Text(text = "❯", fontSize = 14.sp, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // 2. ชื่อสถานที่ / ป้ายกำกับ *
                    Text(text = "ชื่อสถานที่ / ป้ายกำกับ *", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newAddressTitle,
                        onValueChange = { newAddressTitle = it },
                        placeholder = { Text("เช่น คอนโดสุขุมวิท, บ้านคุณแม่", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 3. รายละเอียดที่อยู่จัดส่ง *
                    Text(text = "รายละเอียดที่อยู่จัดส่ง *", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newAddressDetail,
                        onValueChange = { newAddressDetail = it },
                        placeholder = { Text("เลขที่บ้าน, อาคาร, ชั้น, ซอย, ถนน, แขวง/ตำบล, เขต/อำเภอ, รหัสไปรษณีย์", color = Color.LightGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(85.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 4. ชื่อผู้รับ
                    Text(text = "ชื่อผู้รับ", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newReceiverName,
                        onValueChange = { newReceiverName = it },
                        placeholder = { Text("คุณสมชาย", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // 5. เบอร์โทรศัพท์ติดต่อ *
                    Text(text = "เบอร์โทรศัพท์ติดต่อ *", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = newAddressPhone,
                        onValueChange = { newAddressPhone = it },
                        placeholder = { Text("เช่น 081-234-5678", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // ปุ่มยกเลิก / บันทึกที่อยู่
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showAddAddressModal = false },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "ยกเลิก", color = Color(0xFF1F2937), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { saveNewAddress() },
                            enabled = !isSavingAddress,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isSavingAddress) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                            } else {
                                Text(text = "💾 บันทึกที่อยู่", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }

    if (showMapPicker) {
        LocationPickerMapDialog(
            initialLat = selectedLat ?: 13.114902,   // 🟢 ถ้าเป็น null ให้ใช้ 13.7563 แทน
            initialLng = selectedLng ?: 100.923423, // 🟢 ถ้าเป็น null ให้ใช้ 100.5018 แทน
            onDismissRequest = { showMapPicker = false },
            onLocationSelected = { lat, lng ->
                selectedLat = lat
                selectedLng = lng
                currentGpsLocationText = "พิกัด: ${String.format("%.4f", lat)}, ${String.format("%.4f", lng)}"
            }
        )
    }

    // ==========================================
    // 🟢 หน้าจอคั่น: QR Code พร้อมเพย์ (5 นาที)
    // ==========================================
    if (isWaitingForPayment) {
        val minutes = paymentCountdownSeconds / 60
        val seconds = paymentCountdownSeconds % 60
        val timeFormatted = String.format("%02d:%02d", minutes, seconds)

        // 🟢 [ใส่เบอร์พร้อมเพย์ของคุณตรงนี้เพื่อรับเงินทดสอบ]
        val merchantPromptPay = "0825027156"
        val qrPayload = remember(grandTotalPrice) { PromptPayUtils.generatePayload(merchantPromptPay, grandTotalPrice) }
        val qrBitmap = remember(qrPayload) { PromptPayUtils.generateQRCode(qrPayload, 512, 512) }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(40.dp))

            Image(
                painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                contentDescription = "Logo",
                modifier = Modifier.size(100.dp)
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "สแกนเพื่อชำระเงิน", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
            Text(text = "รหัสออเดอร์: #$pendingOrderIdForPayment", fontSize = 14.sp, color = Color.Gray)

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                border = BorderStroke(1.dp, Color(0xFFE5E7EB))
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (qrBitmap != null) {
                        Image(
                            bitmap = qrBitmap.asImageBitmap(),
                            contentDescription = "PromptPay QR",
                            modifier = Modifier.size(200.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = "ยอดที่ต้องชำระ: ฿${grandTotalPrice.toInt()} บาท", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    Text(text = "พร้อมเพย์: $merchantPromptPay", fontSize = 12.sp, color = Color.Gray)
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ⏳ กล่องนับถอยหลัง 5 นาที
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(text = "กรุณาชำระเงินภายในเวลา", fontSize = 13.sp, color = Color(0xFF991B1B))
                    Text(text = timeFormatted, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "⚠️ หากไม่ชำระเงินภายใน 5 นาทีนี้ หรือโอนยอดไม่ตรง \nทางร้านจะไม่รับผิดชอบทุกกรณี",
                        fontSize = 15.sp,
                        color = Color(0xFF7F1D1D),
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // ปุ่มยืนยันการโอน -> อัปเดตสถานะเป็น "PAID" เพื่อส่งข้อมูลเข้า KitchenHomeScreen
            // 🔻 โค้ดเดิมที่เป็น update("status", "PAID") ให้แทนที่ด้วยชุดนี้ครับ:
            // 🟢 ปุ่มยืนยันการโอน (สีแดงปกติ ไม่เปลี่ยนสี แต่ถ้ากด 10 วิแรกจะขึ้น Toast หลอกว่ากำลังเช็กยอด)
            Button(
                onClick = {
                    val secondsPassed = 300 - paymentCountdownSeconds
                    if (secondsPassed < 10) {
                        Toast.makeText(context, "ไม่พบรายการโอนเงินในระบบ\nกรุณารอสักครู่แล้วลองใหม่อีกครั้ง!", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val itemsList = cartItems.mapNotNull { (mId, count) ->
                        val menuItem = menuList.find { it.menuId == mId }
                        if (menuItem != null && count > 0) {
                            hashMapOf("menuId" to menuItem.menuId, "name" to menuItem.name, "price" to menuItem.price, "quantity" to count, "imageUrl" to menuItem.imageUrl)
                        } else null
                    }

                    val orderData = hashMapOf(
                        "orderId" to pendingOrderIdForPayment,
                        "userId" to (auth.currentUser?.uid ?: ""),
                        "customerName" to selectedAddress!!.receiverName,
                        "address" to "${selectedAddress!!.title} - ${selectedAddress!!.fullAddress}",
                        "phone" to selectedAddress!!.phone,
                        "items" to itemsList,
                        "subtotal" to foodTotalPrice,
                        "deliveryFee" to deliveryFee,
                        "totalPrice" to grandTotalPrice,
                        "deliveryOption" to deliveryOption,
                        "paymentOption" to paymentOption,
                        "status" to "PAID",
                        "latitude" to (selectedAddress?.latitude ?: 0.0),   // 👈 บันทึกพิกัดจริง
                        "longitude" to (selectedAddress?.longitude ?: 0.0), // 👈 บันทึกพิกัดจริง
                        "createdAt" to System.currentTimeMillis()
                    )

                    firestore.collection("orders").document(pendingOrderIdForPayment).set(orderData)
                        .addOnSuccessListener {
                            isWaitingForPayment = false
                            Toast.makeText(context, "ชำระเงินสำเร็จ! ส่งออเดอร์ไปที่ห้องครัวแล้ว", Toast.LENGTH_LONG).show()
                            cartItems.clear()
                            onNavigateToOrders()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(context, "เกิดข้อผิดพลาด: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                        }
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)), // 👈 สีแดงสดปกติ ไม่เปลี่ยนสี
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(text = "✓ ฉันโอนเงินเรียบร้อยแล้ว", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedButton(
                onClick = {
                    isWaitingForPayment = false
                    firestore.collection("orders").document(pendingOrderIdForPayment).delete()
                    Toast.makeText(context, "ยกเลิกคำสั่งซื้อเรียบร้อย", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFEF4444)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text(text = "✕ ยกเลิกออเดอร์", fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        }
    }

}