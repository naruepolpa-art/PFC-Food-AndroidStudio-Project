package com.example.project_pfc

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.rememberAsyncImagePainter
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

import com.google.firebase.auth.FirebaseAuth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerHomeScreen(
    onNavigateToComplaints: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {}
) {
    var customerName by remember { mutableStateOf("ผู้จัดการ") }
    val auth = remember { FirebaseAuth.getInstance() }

    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val coroutineScope = rememberCoroutineScope()

    // 🔑 ใส่ ImgBB API Key ของคุณที่นี่
    val imgBbApiKey = "4a87bb189bfa4951f24b974ce2c0497a"

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddMenuBottomSheet by remember { mutableStateOf(false) }
    var showAddEmpCodeBottomSheet by remember { mutableStateOf(false) } // 👈 State เปิด Modal สร้างรหัสพนักงาน
    var isEditMode by remember { mutableStateOf(false) }

    var menuList by remember { mutableStateOf<List<MenuItem>>(emptyList()) }
    var isFetching by remember { mutableStateOf(true) }

    // State สำหรับฟอร์มเมนู
    var menuId by remember { mutableStateOf("") }
    var menuName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var imageUri by remember { mutableStateOf<Uri?>(null) }
    var existingImageUrl by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("AVAILABLE") }
    var isPromotion by remember { mutableStateOf(false) }
    var currentPriceText by remember { mutableStateOf("") }
    var originalPriceText by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }

    // State สำหรับฟอร์มสร้างรหัสพนักงาน
    var inputEmpCode by remember { mutableStateOf("") }
    var selectedEmpRole by remember { mutableStateOf("STAFF") }
    var isSavingEmpCode by remember { mutableStateOf(false) }

    // ดึงข้อมูล Realtime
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
                .addSnapshotListener { snapshot, error ->
                    isFetching = false
                    if (error != null) {
                        Toast.makeText(
                            context,
                            "โหลดข้อมูลล้มเหลว: ${error.localizedMessage}",
                            Toast.LENGTH_SHORT
                        ).show()
                        return@addSnapshotListener
                    }

                    if (snapshot != null) {
                        val items = snapshot.documents.mapNotNull { doc ->
                            doc.toObject(MenuItem::class.java)
                        }
                        menuList = items
                    }
                }
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        imageUri = uri
    }

    fun generateRandomMenuId(): String {
        val randomNum = (1000..9999).random()
        return "MNU-$randomNum"
    }

    fun openEditMenuBottomSheet(item: MenuItem) {
        isEditMode = true
        menuId = item.menuId
        menuName = item.name
        description = item.description
        existingImageUrl = item.imageUrl
        imageUri = null
        status = item.status
        isPromotion = item.isPromotion
        currentPriceText = if (item.price > 0) item.price.toInt().toString() else ""
        originalPriceText = if (item.originalPrice != null && item.originalPrice > 0) item.originalPrice.toInt().toString() else ""
        showAddMenuBottomSheet = true
    }

    fun openAddMenuBottomSheet() {
        isEditMode = false
        menuId = generateRandomMenuId()
        menuName = ""
        description = ""
        existingImageUrl = ""
        imageUri = null
        status = "AVAILABLE"
        isPromotion = false
        currentPriceText = ""
        originalPriceText = ""
        showAddMenuBottomSheet = true
    }

    // 🟢 ฟังก์ชันบันทึกรหัสพนักงานลง Firestore (employee_codes)
    fun saveEmpCodeToFirestore() {
        val code = inputEmpCode.trim().uppercase()
        if (code.isBlank()) {
            Toast.makeText(context, "กรุณากรอกรหัสพนักงาน/รหัสยืนยัน", Toast.LENGTH_SHORT).show()
            return
        }

        isSavingEmpCode = true
        val empData = hashMapOf(
            "isUsed" to false,
            "role" to selectedEmpRole
        )

        firestore.collection("employee_codes").document(code)
            .set(empData)
            .addOnSuccessListener {
                isSavingEmpCode = false
                showAddEmpCodeBottomSheet = false
                inputEmpCode = ""
                Toast.makeText(context, "สร้างรหัสพนักงาน $code สำเร็จ!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                isSavingEmpCode = false
                Toast.makeText(context, "สร้างรหัสไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    // ฟังก์ชันอัปโหลดรูปภาพไปยัง ImgBB API (ฟรี)
    suspend fun uploadImageToImgBB(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val bytes = inputStream?.readBytes() ?: return@withContext null

            val client = OkHttpClient()
            val requestBody = MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("key", imgBbApiKey)
                .addFormDataPart("image", "image.jpg", bytes.toRequestBody())
                .build()

            val request = Request.Builder()
                .url("https://api.imgbb.com/1/upload")
                .post(requestBody)
                .build()

            val response = client.newCall(request).execute()
            val responseData = response.body?.string() ?: return@withContext null

            val json = JSONObject(responseData)
            if (json.getBoolean("success")) {
                json.getJSONObject("data").getString("url")
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // ฟังก์ชันบันทึกข้อมูลเมนู
    fun saveMenuToFirestore() {
        if (menuName.isBlank() || currentPriceText.isBlank()) {
            Toast.makeText(context, "กรุณากรอกชื่อเมนูและราคาขายปัจจุบัน", Toast.LENGTH_SHORT).show()
            return
        }

        isLoading = true

        coroutineScope.launch {
            var finalImageUrl = existingImageUrl

            if (imageUri != null) {
                val uploadedUrl = uploadImageToImgBB(imageUri!!)
                if (uploadedUrl != null) {
                    finalImageUrl = uploadedUrl
                } else {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "อัปโหลดรูปไปยัง ImgBB ไม่สำเร็จ จะใช้ข้อมูลอื่นบันทึกก่อน", Toast.LENGTH_SHORT).show()
                    }
                }
            }

            val currentPrice = currentPriceText.toDoubleOrNull() ?: 0.0
            val originalPrice = originalPriceText.toDoubleOrNull()

            val menuData = hashMapOf(
                "menuId" to menuId,
                "name" to menuName.trim(),
                "description" to description.trim(),
                "price" to currentPrice,
                "originalPrice" to originalPrice,
                "imageUrl" to finalImageUrl,
                "status" to status,
                "isPromotion" to isPromotion,
                "updatedAt" to System.currentTimeMillis()
            )

            if (!isEditMode) {
                menuData["createdAt"] = System.currentTimeMillis()
            }

            firestore.collection("menus").document(menuId)
                .set(menuData, com.google.firebase.firestore.SetOptions.merge())
                .addOnSuccessListener {
                    isLoading = false
                    showAddMenuBottomSheet = false
                    Toast.makeText(context, if (isEditMode) "แก้ไขเมนูสำเร็จ!" else "เพิ่มเมนูสำเร็จ!", Toast.LENGTH_SHORT).show()
                }
                .addOnFailureListener { e ->
                    isLoading = false
                    Toast.makeText(context, "บันทึกข้อมูลล้มเหลว: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
        }
    }

    fun updateMenuStatus(item: MenuItem, newStatus: String) {
        firestore.collection("menus").document(item.menuId)
            .update("status", newStatus, "updatedAt", System.currentTimeMillis())
    }

    fun deleteMenu(item: MenuItem) {
        firestore.collection("menus").document(item.menuId).delete()
            .addOnSuccessListener {
                Toast.makeText(context, "ลบเมนูเรียบร้อยแล้ว", Toast.LENGTH_SHORT).show()
            }
    }

    Scaffold(
        topBar = {
            Surface(
                color = Color.White,
                shadowElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.width(8.dp))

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
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = {
                        Icon(
                            painter = painterResource(id = R.drawable.person_24px),
                            contentDescription = "แก้ไขเมนู",
                            tint = if (selectedTab == 0) Color(0xFFDC2626) else Color.Gray
                        )
                    },
                    label = {
                        Text(
                            text = "แก้ไขเมนู",
                            color = if (selectedTab == 0) Color(0xFFDC2626) else Color.Gray,
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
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
                            contentDescription = "รับเรื่องร้องเรียน",
                            tint = if (selectedTab == 1) Color(0xFFDC2626) else Color.Gray
                        )
                    },
                    label = {
                        Text(
                            text = "รับเรื่องร้องเรียน",
                            color = if (selectedTab == 1) Color(0xFFDC2626) else Color.Gray,
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal
                        )
                    }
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
                            contentDescription = "โปรไฟล์",
                            tint = if (selectedTab == 2) Color(0xFFDC2626) else Color.Gray
                        )
                    },
                    label = {
                        Text(
                            text = "โปรไฟล์",
                            color = if (selectedTab == 2) Color(0xFFDC2626) else Color.Gray,
                            fontSize = 12.sp,
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFFF9FAFB))
                .padding(paddingValues)
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            // Header ส่วนหัว + ปุ่มจัดการ
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "จัดการและแก้ไขราคาเมนู",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "รายการเมนูหน้าร้านทั้งหมด (${menuList.size} รายการ)",
                        fontSize = 13.sp,
                        color = Color(0xFF6B7280)
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                // 🟢 ปุ่มสร้างรหัสพนักงาน + ปุ่มเพิ่มเมนูใหม่
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { showAddEmpCodeBottomSheet = true },
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                        border = BorderStroke(1.dp, Color(0xFFDC2626)),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFFEF2F2))
                    ) {
                        Text(
                            text = "+ รหัสพนักงาน",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
                    }

                    Button(
                        onClick = { openAddMenuBottomSheet() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "+ เมนูใหม่",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (isFetching) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.Red)
                }
            } else if (menuList.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "ยังไม่มีเมนูวางขาย",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF9CA3AF)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "กดปุ่ม '+ เมนูใหม่' ด้านบนเพื่อสร้างเมนูแรกของคุณ",
                            fontSize = 13.sp,
                            color = Color(0xFF9CA3AF)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(menuList, key = { it.menuId }) { item ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = when (item.status) {
                                    "HIDDEN" -> Color(0xFFE5E7EB)
                                    "OUT_OF_STOCK" -> Color(0xFFFCE7F3)
                                    else -> Color.White
                                }
                            ),
                            border = when (item.status) {
                                "HIDDEN" -> BorderStroke(1.5.dp, Color(0xFF9CA3AF))
                                "OUT_OF_STOCK" -> BorderStroke(1.5.dp, Color(0xFFF43F5E))
                                else -> BorderStroke(1.dp, Color(0xFFE5E7EB))
                            },
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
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
                                                contentDescription = "No Image",
                                                modifier = Modifier.size(50.dp)
                                            )
                                        }

                                        if (item.isPromotion) {
                                            Surface(
                                                color = Color(0xFFDC2626),
                                                shape = RoundedCornerShape(bottomEnd = 8.dp),
                                                modifier = Modifier.align(Alignment.TopStart)
                                            ) {
                                                Text(
                                                    text = "โปร",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(12.dp))

                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF111827)
                                        )

                                        if (item.description.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = item.description,
                                                fontSize = 12.sp,
                                                color = Color.Gray,
                                                maxLines = 2
                                            )
                                        }

                                        Spacer(modifier = Modifier.height(6.dp))

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "฿${item.price.toInt()}",
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626)
                                            )

                                            if (item.originalPrice != null && item.originalPrice > 0) {
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "฿${item.originalPrice.toInt()}",
                                                    fontSize = 13.sp,
                                                    color = Color.Gray,
                                                    textDecoration = TextDecoration.LineThrough
                                                )
                                            }
                                        }
                                    }
                                }

                                Divider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFE5E7EB))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { updateMenuStatus(item, "AVAILABLE") },
                                            color = if (item.status == "AVAILABLE") Color(0xFFDBEAFE) else Color.White,
                                            border = if (item.status == "AVAILABLE") BorderStroke(1.5.dp, Color(0xFF2563EB)) else BorderStroke(1.dp, Color(0xFFD1D5DB))
                                        ) {
                                            Text(
                                                text = "พร้อมขาย",
                                                fontSize = 12.sp,
                                                fontWeight = if (item.status == "AVAILABLE") FontWeight.Bold else FontWeight.Normal,
                                                color = if (item.status == "AVAILABLE") Color(0xFF1D4ED8) else Color(0xFF4B5563),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { updateMenuStatus(item, "OUT_OF_STOCK") },
                                            color = Color.White,
                                            border = if (item.status == "OUT_OF_STOCK") BorderStroke(2.dp, Color(0xFFE11D48)) else BorderStroke(1.dp, Color(0xFFD1D5DB))
                                        ) {
                                            Text(
                                                text = "หมด",
                                                fontSize = 12.sp,
                                                fontWeight = if (item.status == "OUT_OF_STOCK") FontWeight.Bold else FontWeight.Normal,
                                                color = if (item.status == "OUT_OF_STOCK") Color(0xFFBE123C) else Color(0xFF4B5563),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }

                                        Surface(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { updateMenuStatus(item, "HIDDEN") },
                                            color = Color.White,
                                            border = if (item.status == "HIDDEN") BorderStroke(2.dp, Color(0xFF374151)) else BorderStroke(1.dp, Color(0xFFD1D5DB))
                                        ) {
                                            Text(
                                                text = "ซ่อน",
                                                fontSize = 12.sp,
                                                fontWeight = if (item.status == "HIDDEN") FontWeight.Bold else FontWeight.Normal,
                                                color = if (item.status == "HIDDEN") Color(0xFF111827) else Color(0xFF4B5563),
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = { openEditMenuBottomSheet(item) },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.height(32.dp),
                                            border = BorderStroke(1.dp, Color(0xFF6D28D9))
                                        ) {
                                            Text(text = "แก้ไข", fontSize = 12.sp, color = Color(0xFF6D28D9), fontWeight = FontWeight.Bold)
                                        }

                                        OutlinedButton(
                                            onClick = { deleteMenu(item) },
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                            modifier = Modifier.height(32.dp),
                                            border = BorderStroke(1.dp, Color(0xFFEF4444))
                                        ) {
                                            Text(text = "ลบ", fontSize = 12.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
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
        // 🟢 ModalBottomSheet: สร้างรหัสพนักงานใหม่
        // ==========================================
        if (showAddEmpCodeBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { if (!isSavingEmpCode) showAddEmpCodeBottomSheet = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFFDC2626),
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(text = "🔑", fontSize = 16.sp)
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "สร้างรหัสพนักงาน / รหัสยืนยัน",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(text = "เพิ่มรหัสเพื่อให้พนักงานนำไปใช้ลงทะเบียน", fontSize = 12.sp, color = Color.Gray)
                            }
                        }

                        IconButton(
                            onClick = { if (!isSavingEmpCode) showAddEmpCodeBottomSheet = false },
                            modifier = Modifier.background(Color(0xFFF3F4F6), CircleShape)
                        ) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(text = "รหัสพนักงาน / Code ID *", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = inputEmpCode,
                        onValueChange = { inputEmpCode = it },
                        placeholder = { Text("เช่น EMP-101 หรือ MANAGER-02", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "กำหนดสิทธิ์ (Role) *", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(8.dp))

                    val roles = listOf("MANAGER", "DRIVER", "KITCHEN", "ADMIN")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        roles.forEach { role ->
                            val isSelected = selectedEmpRole == role
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { selectedEmpRole = role },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) Color(0xFFFEF2F2) else Color(0xFFF9FAFB),
                                border = if (isSelected) BorderStroke(1.5.dp, Color(0xFFDC2626)) else BorderStroke(1.dp, Color(0xFFE5E7EB))
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = role,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) Color(0xFFDC2626) else Color(0xFF374151)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = { saveEmpCodeToFirestore() },
                        enabled = !isSavingEmpCode,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isSavingEmpCode) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Text(
                                text = "บันทึกรหัสพนักงานลงระบบ",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // ==========================================
        // ModalBottomSheet: เพิ่ม/แก้ไขเมนู
        // ==========================================
        if (showAddMenuBottomSheet) {
            ModalBottomSheet(
                onDismissRequest = { if (!isLoading) showAddMenuBottomSheet = false },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(bottom = 24.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color.Black,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(id = R.drawable.person_24px),
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = if (isEditMode) "แก้ไขข้อมูลเมนู" else "เพิ่มเมนูใหม่",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(text = "ระบุข้อมูลเมนูและราคาขายหน้าร้าน", fontSize = 12.sp, color = Color.Gray)
                            }
                        }

                        IconButton(
                            onClick = { if (!isLoading) showAddMenuBottomSheet = false },
                            modifier = Modifier.background(Color(0xFFF3F4F6), CircleShape)
                        ) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(text = "รหัสเมนู (Menu ID)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = menuId,
                        onValueChange = { menuId = it },
                        enabled = !isEditMode,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "ชื่อเมนูอาหาร *", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = menuName,
                        onValueChange = { menuName = it },
                        placeholder = { Text("เช่น ไก่ทอดสไปซี่พ่นไฟ", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "รายละเอียดเมนู", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        placeholder = { Text("เช่น ไก่กรอบคลุกซอสเข้มข้น 4 ชิ้น", color = Color.LightGray) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(90.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "รูปภาพเมนู", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp)
                            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(12.dp))
                            .clickable { imagePickerLauncher.launch("image/*") },
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF9FAFB)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            if (imageUri != null) {
                                Image(
                                    painter = rememberAsyncImagePainter(imageUri),
                                    contentDescription = "Selected Image",
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Text(text = "เปลี่ยนรูปภาพ", fontSize = 13.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            } else if (existingImageUrl.isNotBlank()) {
                                Image(
                                    painter = rememberAsyncImagePainter(existingImageUrl),
                                    contentDescription = "Existing Image",
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )
                                Text(text = "กดเพื่อเปลี่ยนรูปใหม่", fontSize = 13.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                            } else {
                                Text(text = "กดตรงนี้เพื่อเลือกรูปภาพจากเครื่อง", fontSize = 13.sp, color = Color.Gray)
                                Icon(
                                    painter = painterResource(id = R.drawable.person_24px),
                                    contentDescription = null,
                                    tint = Color.Gray
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "สถานะการวางขาย (Status)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { status = "AVAILABLE" },
                            shape = RoundedCornerShape(12.dp),
                            color = if (status == "AVAILABLE") Color(0xFFEFF6FF) else Color(0xFFF9FAFB),
                            border = if (status == "AVAILABLE") BorderStroke(1.5.dp, Color(0xFF3B82F6)) else BorderStroke(1.dp, Color(0xFFE5E7EB))
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(text = "• พร้อมขาย", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                Text(text = "Available", fontSize = 11.sp, color = Color.Gray)
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { status = "OUT_OF_STOCK" },
                            shape = RoundedCornerShape(12.dp),
                            color = if (status == "OUT_OF_STOCK") Color(0xFFFEF2F2) else Color(0xFFF9FAFB),
                            border = if (status == "OUT_OF_STOCK") BorderStroke(1.5.dp, Color(0xFFEF4444)) else BorderStroke(1.dp, Color(0xFFE5E7EB))
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(text = "• หมดชั่วคราว", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFDC2626))
                                Text(text = "Sold Out", fontSize = 11.sp, color = Color.Gray)
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { status = "HIDDEN" },
                            shape = RoundedCornerShape(12.dp),
                            color = if (status == "HIDDEN") Color(0xFFF3F4F6) else Color(0xFFF9FAFB),
                            border = if (status == "HIDDEN") BorderStroke(1.5.dp, Color(0xFF6B7280)) else BorderStroke(1.dp, Color(0xFFE5E7EB))
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(text = "• ปิดซ่อน", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF374151))
                                Text(text = "Hidden", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F3FF))
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "กำหนดราคาและโปรโมชัน", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF5B21B6))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(text = "จัดโปรโมชัน", fontSize = 12.sp, color = Color.Gray)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Switch(
                                        checked = isPromotion,
                                        onCheckedChange = { isPromotion = it }
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = "ราคาขายปัจจุบัน (฿) *", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    OutlinedTextField(
                                        value = currentPriceText,
                                        onValueChange = { currentPriceText = it },
                                        placeholder = { Text("เช่น 129", color = Color.LightGray) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        shape = RoundedCornerShape(12.dp),
                                        singleLine = true,
                                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White)
                                    )
                                }

                                if (isPromotion) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(text = "ราคาปกติก่อนลด (฿)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        OutlinedTextField(
                                            value = originalPriceText,
                                            onValueChange = { originalPriceText = it },
                                            placeholder = { Text("เช่น 159", color = Color.LightGray) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            shape = RoundedCornerShape(12.dp),
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color.White)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = { saveMenuToFirestore() },
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                        } else {
                            Text(
                                text = if (isEditMode) "บันทึกการแก้ไข" else "บันทึกเมนูใหม่",
                                fontSize = 16.sp,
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