package com.example.project_pfc

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// DataStore Extension
private val Context.dataStore by preferencesDataStore(name = "ingredients_store")

// Model วัตถุดิบ
data class IngredientModel(
    val matId: String = "",
    val name: String = "",
    val categoryTag: String = "",
    val statusText: String = "", // เช่น "สต็อกพร้อมใช้", "ใกล้หมด"
    val isLowStock: Boolean = false,
    val stockQuantity: Int = 0,
    val unitText: String = "",
    val subDetailText: String = "",
    val storageInfoText: String = "",
    val imageUrl: String = "",
    val updatedAtText: String = " "
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminIngredientsScreen(
    onNavigateToComplaints: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {}
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }
    val coroutineScope = rememberCoroutineScope()

    var adminName by remember { mutableStateOf("แอดมิน") }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: วัตถุดิบ

    var ingredientsList by remember { mutableStateOf<List<IngredientModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // State สำหรับ Modal เบิกใช้ / เติมวัตถุดิบ
    var selectedIngredientForAction by remember { mutableStateOf<IngredientModel?>(null) }
    var actionType by remember { mutableStateOf("USE") } // "USE" หรือ "REPLENISH"
    var inputAmountText by remember { mutableStateOf("") }
    var isUpdating by remember { mutableStateOf(false) }

    // 🟢 ดึงข้อมูล Admin และวัตถุดิบเริ่มต้น
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    adminName = doc.getString("fullName") ?: "แอดมิน"
                }
        }

        // โหลดข้อมูลวัตถุดิบตั้งต้น (Mockup Data ตามภาพตัวอย่าง)
        val defaultList = listOf(
            IngredientModel(
                matId = "MAT-01",
                name = "ไก่สดหมักสูตรพิเศษ",
                categoryTag = "เนื้อส่วนสะโพก/น่อง",
                statusText = "สต็อกพร้อมใช้",
                isLowStock = false,
                stockQuantity = 45,
                unitText = "กิโลกรัม (120 ชิ้น)",
                storageInfoText = "อุณหภูมิจัดเก็บ 2-4°C (ตู้แช่หลัก 1)",
                imageUrl = "https://static.thairath.co.th/media/dFQROr7oWzulq5Fa5LTfkj0uuGzUbEAriIufYLmiVlFnwfRqR5JSj5jEq0OSKtwku35.jpg",
                updatedAtText = ""
            ),
            IngredientModel(
                matId = "MAT-02",
                name = "แป้งทอดกรอบซิกเนเจอร์",
                categoryTag = "ถุงละ 5 กก.",
                statusText = "สต็อกพร้อมใช้",
                isLowStock = false,
                stockQuantity = 12,
                unitText = "ถุง (60 กก.)",
                storageInfoText = "จัดเก็บในห้องแห้ง ชั้นวาง A2",
                imageUrl = "https://res.cloudinary.com/freshketimage001/image/upload/v1725867314/ixq1pdjxm640tmn4iv9w.png",
                updatedAtText = ""
            ),
            IngredientModel(
                matId = "MAT-03",
                name = "ผงคลุกวิงแซ่บ & ซอสการ์ลิค",
                categoryTag = "แกลลอนละ1ลิตร",
                statusText = "ใกล้หมด",
                isLowStock = true,
                stockQuantity = 5,
                unitText = "แกลลอน",
                subDetailText = "ตู้แช่รอง1",
                storageInfoText = "จัดเก็บในอุณหภูมิห้อง",
                imageUrl = "https://encrypted-tbn3.gstatic.com/shopping?q=tbn:ANd9GcSssoU9GK6mrZeZM7GiM-gbUkhuKsHXUNifw0gAZXh-m5lAHrRvkljuoItKdwM1mIKlb-oOx7qt0nZa9CrXgJqTzYDjHTKbXS3xJp32Kkx7v8oe&usqp=CAc",
                updatedAtText = ""
            )
        )

        // Sync ข้อมูลกับ DataStore
        val updatedList = defaultList.map { item ->
            val prefKey = intPreferencesKey("stock_${item.matId}")
            val savedQuantity = context.dataStore.data.map { preferences ->
                preferences[prefKey]
            }.first()

            if (savedQuantity != null) {
                item.copy(
                    stockQuantity = savedQuantity,
                    isLowStock = savedQuantity <= 5,
                    statusText = if (savedQuantity <= 5) "ใกล้หมด" else "สต็อกพร้อมใช้"
                )
            } else {
                item
            }
        }

        ingredientsList = updatedList
        isLoading = false
    }

    // 🟢 ฟังก์ชันอัปเดตสต็อกลง DataStore + Cloud Firestore
    fun updateStock(item: IngredientModel, changeAmount: Int) {
        val newQty = (item.stockQuantity + changeAmount).coerceAtLeast(0)
        isUpdating = true

        coroutineScope.launch {
            // 1. บันทึกลง DataStore (Local Storage)
            val prefKey = intPreferencesKey("stock_${item.matId}")
            context.dataStore.edit { preferences ->
                preferences[prefKey] = newQty
            }

            // 2. อัปเดตลง Cloud Firestore
            val updateData = hashMapOf<String, Any>(
                "matId" to item.matId,
                "name" to item.name,
                "stockQuantity" to newQty,
                "isLowStock" to (newQty <= 5),
                "updatedAt" to System.currentTimeMillis()
            )

            firestore.collection("ingredients").document(item.matId)
                .set(updateData, com.google.firebase.firestore.SetOptions.merge())

            // 3. อัปเดต State บน UI
            ingredientsList = ingredientsList.map {
                if (it.matId == item.matId) {
                    it.copy(
                        stockQuantity = newQty,
                        isLowStock = newQty <= 5,
                        statusText = if (newQty <= 5) "ใกล้หมด" else "สต็อกพร้อมใช้"
                    )
                } else it
            }

            isUpdating = false
            selectedIngredientForAction = null
            inputAmountText = ""
            Toast.makeText(context, "อัปเดตสต็อกวัตถุดิบเรียบร้อย!", Toast.LENGTH_SHORT).show()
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
                            Text(text = "ศูนย์จัดการคำร้องเรียน", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = adminName,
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
                        Text(text = "ติดต่อ ผจก.", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1F2937))
                    }
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.person_24px),
                            contentDescription = null,
                            tint = Color(0xFFDC2626)
                        )
                    },
                    label = { Text("วัตถุดิบ", color = Color(0xFFDC2626), fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        onNavigateToComplaints()
                    },
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.mail_24px),
                            contentDescription = null,
                            tint = Color.Gray
                        )
                    },
                    label = { Text("รับคำร้องเรียน", color = Color.Gray, fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        onNavigateToProfile()
                    },
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.account_circle_24px),
                            contentDescription = null,
                            tint = Color.Gray
                        )
                    },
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
                // Header ส่วนหัว
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "คลังวัตถุดิบ",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Surface(
                        color = Color(0xFFEEF2FF),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${ingredientsList.size} รายการวัตถุดิบหลัก",
                            fontSize = 12.sp,
                            color = Color(0xFF4F46E5),
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFDC2626))
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(ingredientsList, key = { it.matId }) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    // รหัส + สถานะ + เวลา
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "#${item.matId}",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF111827)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Surface(
                                                color = if (item.isLowStock) Color(0xFFFEE2E2) else Color(0xFFE0E7FF),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text(
                                                    text = item.statusText,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (item.isLowStock) Color(0xFFDC2626) else Color(0xFF4F46E5),
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                )
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (item.isLowStock) {
                                                Text(text = "ยังไม่ต้องสั่งเพิ่ม", fontSize = 11.sp, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                                            } else {
                                                Text(text = ": ${item.updatedAtText}", fontSize = 11.sp, color = Color.Gray)
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    // รายละเอียดวัตถุดิบ (รูป + ข้อความ)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(80.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFFF3F4F6))
                                        ) {
                                            Image(
                                                painter = rememberAsyncImagePainter(item.imageUrl),
                                                contentDescription = item.name,
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.Top
                                            ) {
                                                Text(
                                                    text = item.name,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF111827),
                                                    modifier = Modifier.weight(1f)
                                                )

                                                Surface(
                                                    color = if (item.isLowStock) Color(0xFFFEE2E2) else Color(0xFFF3F4F6),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = item.categoryTag,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = if (item.isLowStock) Color(0xFFDC2626) else Color(0xFF374151),
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }

                                            Spacer(modifier = Modifier.height(6.dp))

                                            Text(
                                                text = "คงเหลือ: ${item.stockQuantity} ${item.unitText}",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (item.isLowStock) Color(0xFFDC2626) else Color(0xFF111827)
                                            )

                                            if (item.subDetailText.isNotBlank()) {
                                                Text(
                                                    text = item.subDetailText,
                                                    fontSize = 11.sp,
                                                    color = Color.Gray
                                                )
                                            }

                                            Spacer(modifier = Modifier.height(2.dp))

                                            Text(
                                                text = item.storageInfoText,
                                                fontSize = 11.sp,
                                                color = Color.Gray
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(14.dp))

                                    // ปุ่มเบิกใช้ / แจ้งเติมของ
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                selectedIngredientForAction = item
                                                actionType = "USE"
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFF9FAFB)),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(text = "— เบิกใช้วัตถุดิบ", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                                        }

                                        Button(
                                            onClick = {
                                                selectedIngredientForAction = item
                                                actionType = "REPLENISH"
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = if (item.isLowStock) Color(0xFFB91C1C) else Color.Black
                                            ),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = if (item.isLowStock) "❗ แจ้งเติมด่วน" else "✚ แจ้งเติมของ",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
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

        // ==========================================
        // 🟢 ModalBottomSheet จัดการสต็อก (เบิกใช้ / เติมของ)
        // ==========================================
        if (selectedIngredientForAction != null) {
            val item = selectedIngredientForAction!!
            val isUseMode = actionType == "USE"

            ModalBottomSheet(
                onDismissRequest = { if (!isUpdating) selectedIngredientForAction = null },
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
                        Text(
                            text = if (isUseMode) "📦 เบิกใช้วัตถุดิบ (${item.name})" else "📥 แจ้งเติมสต็อก (${item.name})",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { if (!isUpdating) selectedIngredientForAction = null }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "จำนวนคงเหลือปัจจุบัน: ${item.stockQuantity}",
                        fontSize = 13.sp,
                        color = Color.Gray
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = inputAmountText,
                        onValueChange = { inputAmountText = it },
                        placeholder = { Text("ระบุจำนวนที่ต้องการ${if (isUseMode) "เบิกออก" else "เติมเข้า"}", fontSize = 13.sp, color = Color.LightGray) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Button(
                        onClick = {
                            val amount = inputAmountText.toIntOrNull() ?: 0
                            if (amount <= 0) {
                                Toast.makeText(context, "กรุณากรอกจำนวนให้ถูกต้อง", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val change = if (isUseMode) -amount else amount
                            updateStock(item, change)
                        },
                        enabled = !isUpdating,
                        colors = ButtonDefaults.buttonColors(containerColor = if (isUseMode) Color.Black else Color(0xFFDC2626)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        if (isUpdating) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                        } else {
                            Text(
                                text = if (isUseMode) "ยืนยันการเบิกออก" else "ยืนยันการเติมสต็อก",
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}