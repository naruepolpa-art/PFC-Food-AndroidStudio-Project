package com.example.project_pfc

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminHomeScreen(
    onNavigateToProfile: () -> Unit = {},
    onNavigateToContact: () -> Unit = {},
    onNavigateToIngredients: () -> Unit = {},
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    var adminName by remember { mutableStateOf("แอดมิน") }
    var adminRoleText by remember { mutableStateOf("ADMIN") }
    var selectedTab by remember { mutableIntStateOf(1) } // 0: วัตถุดิบ, 1: รับคำร้องเรียน, 2: โปรไฟล์

    var complaintList by remember { mutableStateOf<List<ComplaintModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // State สำหรับหน้าแช็ต
    var activeChatComplaint by remember { mutableStateOf<ComplaintModel?>(null) }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputMessageText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val chatListState = rememberLazyListState()

    LaunchedEffect(activeChatComplaint) {
        val complaint = activeChatComplaint
        if (complaint != null) {
            firestore.collection("complaints").document(complaint.complaintId)
                .collection("messages")
                .orderBy("timestamp")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val messages = snapshot.documents.mapNotNull { it.toObject(ChatMessage::class.java) }
                        chatMessages = messages
                    }
                }
        }
    }

    // 🟢 เพิ่มบล็อกนี้เข้าไปใน AdminHomeScreen.kt เพื่อให้แชทอัปเดตแบบ Realtime
    LaunchedEffect(activeChatComplaint) {
        val complaint = activeChatComplaint
        if (complaint != null) {
            firestore.collection("complaints").document(complaint.complaintId)
                .collection("messages")
                .orderBy("timestamp")
                .addSnapshotListener { snapshot, _ ->
                    if (snapshot != null) {
                        val messages = snapshot.documents.mapNotNull { it.toObject(ChatMessage::class.java) }
                        chatMessages = messages
                    }
                }
        }
    }

    // 🟢 ดึงข้อมูล Admin ปัจจุบันจาก Firestore
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName") ?: "แอดมิน"
                    val role = doc.getString("role") ?: "ADMIN"
                    adminName = name
                    adminRoleText = role
                }
        }

        // 🟢 ดึงรายการคำร้องเรียนจริง (กรองเฉพาะที่สถานะไม่ใช่ CLOSED เพื่อให้ซ่อนเมื่อปิดเคส)[cite: 23]
        firestore.collection("complaints")
            .addSnapshotListener { snapshot, error ->
                isLoading = false
                if (error != null) return@addSnapshotListener

                if (snapshot != null) {
                    val list = snapshot.documents.mapNotNull { doc ->
                        try {
                            val complaint = doc.toObject(ComplaintModel::class.java)
                            // กรองเฉพาะเคสที่ยังไม่ปิดเคส (!= "CLOSED")
                            if (complaint != null && complaint.status != "CLOSED") {
                                complaint
                            } else {
                                null
                            }
                        } catch (e: Exception) {
                            null
                        }
                    }.sortedByDescending { it.createdAt }
                    complaintList = list
                }
            }
    }

    // 🟢 ฟังข้อความแชตจริงจาก Firestore[cite: 23]
// 🟢 ดึงข้อมูล Admin ปัจจุบันและกรองซ่อนเคสที่แอดมินสร้างเอง
    LaunchedEffect(Unit) {
        val currentUid = auth.currentUser?.uid
        if (currentUid != null) {
            firestore.collection("users").document(currentUid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName") ?: "แอดมิน"
                    val role = doc.getString("role") ?: "ADMIN"
                    adminName = name
                    adminRoleText = role
                }


            firestore.collection("complaints")
                .addSnapshotListener { snapshot, error ->
                    isLoading = false
                    if (error != null) return@addSnapshotListener

                    if (snapshot != null) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val complaint = doc.toObject(ComplaintModel::class.java)
                                val role = complaint?.userRole?.uppercase() ?: ""
                                val creatorId = complaint?.userId ?: ""

                                val isNotClosed = complaint != null && complaint.status != "CLOSED"
                                val isNotMyOwnComplaint = creatorId != currentUid && role != "ADMIN"

                                if (isNotClosed && isNotMyOwnComplaint) {
                                    complaint
                                } else {
                                    null
                                }
                            } catch (e: Exception) {
                                null
                            }
                        }.sortedByDescending { it.createdAt }

                        complaintList = list
                    }
                }
        } else {
            isLoading = false
        }
    }

    // 🟢 ฟังก์ชันส่งข้อความแชตจริงลง Firestore[cite: 23]
    fun sendMessage(textToSend: String) {
        if (textToSend.isBlank() || activeChatComplaint == null) return
        val complaint = activeChatComplaint!!
        val msgId = "MSG-${System.currentTimeMillis()}"
        val msgData = ChatMessage(
            messageId = msgId,
            senderId = auth.currentUser?.uid ?: "ADMIN",
            senderName = adminName,
            senderRole = "ADMIN",
            text = textToSend.trim(),
            timestamp = System.currentTimeMillis()
        )

        firestore.collection("complaints").document(complaint.complaintId)
            .collection("messages").document(msgId)
            .set(msgData)
            .addOnSuccessListener {
                inputMessageText = ""
                coroutineScope.launch {
                    if (chatMessages.isNotEmpty()) {
                        chatListState.animateScrollToItem(chatMessages.size - 1)
                    }
                }
            }
    }

    // 🟢 ฟังก์ชันส่งเรื่องให้ผู้จัดการ (บันทึกฟิลด์ forwardedToManager = true และข้อความระบบ)[cite: 23]
    fun forwardToManager(complaint: ComplaintModel) {
        val msgId = "MSG-${System.currentTimeMillis()}"
        val systemMsg = ChatMessage(
            messageId = msgId,
            senderId = "SYSTEM",
            senderName = "ระบบจัดการ",
            senderRole = "SYSTEM",
            text = "📢 แอดมินได้ส่งเรื่องเคสดังกล่าวให้ผู้จัดการสาขาตรวจสอบและพิจารณาเรียบร้อยแล้ว",
            timestamp = System.currentTimeMillis()
        )

        firestore.collection("complaints").document(complaint.complaintId)
            .update("forwardedToManager", true)

        firestore.collection("complaints").document(complaint.complaintId)
            .collection("messages").document(msgId)
            .set(systemMsg)
            .addOnSuccessListener {
                Toast.makeText(context, "ส่งเรื่องให้ผู้จัดการเรียบร้อย", Toast.LENGTH_SHORT).show()
            }
    }

    // 🟢 ฟังก์ชันปิดเคสจริงใน Firestore (อัปเดต status เป็น CLOSED เพื่อให้ซ่อนจากหน้าจออัตโนมัติ)[cite: 23]
    fun closeComplaint(complaintId: String) {
        firestore.collection("complaints").document(complaintId)
            .update("status", "CLOSED")
            .addOnSuccessListener {
                Toast.makeText(context, "ปิดเคสและซ่อนรายการเรียบร้อยแล้ว", Toast.LENGTH_SHORT).show()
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
                                text = "$adminName",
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
                    onClick = { selectedTab = 0
                    onNavigateToIngredients()
                    },
                    icon = { Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null, tint = Color.Gray) },
                    label = { Text("วัตถุดิบ", color = Color.Gray, fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                    label = { Text("รับคำร้องเรียน", color = Color(0xFFDC2626), fontSize = 12.sp) }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        onNavigateToProfile()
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
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "รับคำร้องเรียน", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = Color(0xFFDC2626),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "${complaintList.size} รายการ",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }

                Text(
                    text = "ตรวจสอบข้อผิดพลาดเมนูอาหารเพื่อความพึงพอใจของลูกค้า",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
                )

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFDC2626))
                    }
                } else if (complaintList.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(text = "ไม่มีรายการคำร้องเรียนในขณะนี้ 🎉", color = Color.Gray, fontSize = 15.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(complaintList, key = { it.complaintId }) { item ->
                            val refText = if (item.orderId.isNotBlank()) "ออเดอร์ #${item.orderId}" else "รหัสพนักงาน #${item.empCode}"

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "$refText (${item.userName})",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF111827)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = Color(0xFFF5F3FF)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(text = "⚠️ ", fontSize = 14.sp)
                                                Text(
                                                    text = item.issueType,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFDC2626)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = "\"${item.title}\"",
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF111827)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { forwardToManager(item) },
                                            modifier = Modifier.weight(1.2f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFF8FAFC))
                                        ) {
                                            Text(text = "✉️ ส่ง ผจก.", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Color(0xFF1F2937))
                                        }

                                        OutlinedButton(
                                            onClick = { activeChatComplaint = item },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFEEF2FF)),
                                        ) {
                                            Text(text = "💬 แชท", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                                        }

                                        Button(
                                            onClick = { closeComplaint(item.complaintId) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black)
                                        ) {
                                            Text(
                                                text = "✔ ปิดเคส",
                                                fontSize = 11.sp,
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
        // 🟢 ModalBottomSheet หน้าแชทโต้ตอบจริง (Realtime)[cite: 23]
        // ==========================================
        if (activeChatComplaint != null) {
            val complaint = activeChatComplaint!!
            val userRoleDisplay = when (complaint.userRole.uppercase()) {
                "DRIVER" -> "พนักงานขนส่ง"
                "KITCHEN" -> "พนักงานครัว"
                "MANAGER" -> "ผู้จัดการสาขา"
                else -> "ลูกค้า"
            }

            ModalBottomSheet(
                onDismissRequest = { activeChatComplaint = null },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.92f)
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = Color.LightGray,
                                modifier = Modifier.size(36.dp)
                            ) {
                                IconButton(onClick = { activeChatComplaint = null }) {
                                    Text(text = "←", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Surface(
                                shape = CircleShape,
                                color = Color.Black,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = complaint.userName.take(1).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column {
                                Text(
                                    text = "${complaint.userName} ($userRoleDisplay)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF111827)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF22C55E))
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(text = "ออนไลน์ • ตอบกลับข้อร้องเรียน", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }

                        IconButton(onClick = { activeChatComplaint = null }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Divider(color = Color(0xFFF1F5F9))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        color = Color(0xFFFEF2F2),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "⚠️", fontSize = 14.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "ข้อร้องเรียน: \"${complaint.title}\"",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF991B1B)
                            )
                        }
                    }

                    LazyColumn(
                        state = chatListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(chatMessages) { msg ->
                            val isAdmin = msg.senderRole == "ADMIN"
                            val timeStr = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.timestamp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isAdmin) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    color = if (isAdmin) Color.Black else Color(0xFFF3F4F6),
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = if (isAdmin) 16.dp else 4.dp,
                                        bottomEnd = if (isAdmin) 4.dp else 16.dp
                                    ),
                                    modifier = Modifier.widthIn(max = 280.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = msg.text,
                                            fontSize = 13.sp,
                                            color = if (isAdmin) Color.White else Color(0xFF111827)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = timeStr,
                                            fontSize = 10.sp,
                                            color = if (isAdmin) Color.LightGray else Color.Gray,
                                            modifier = Modifier.align(Alignment.End)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Quick Action Tags สำหรับพิมพ์ข้อความด่วน[cite: 23]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { sendMessage("ส่งชุดใหม่ให้ทันทีครับ") },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFEEF2FF)
                        ) {
                            Text(text = "ส่งชุดใหม่ให้ทันที", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5), modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp), maxLines = 1)
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { sendMessage("ทางแอดมินแจ้งตักเตือนและตรวจสอบห้องครัวแล้วครับ") },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFEEF2FF)
                        ) {
                            Text(text = "แจ้งตรวจสอบครัว", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5), modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp), maxLines = 1)
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { sendMessage("ขอเสนอคูปองส่วนลดชดเชยให้ออเดอร์ถัดไปครับ") },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFEEF2FF)
                        ) {
                            Text(text = "เสนอคูปองชดเชย", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5), modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp), maxLines = 1)
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = inputMessageText,
                            onValueChange = { inputMessageText = it },
                            placeholder = { Text("พิมพ์ข้อความตอบกลับ...", fontSize = 13.sp, color = Color.LightGray) },
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                unfocusedContainerColor = Color(0xFFF1F5F9),
                                focusedContainerColor = Color.White
                            )
                        )

                        Spacer(modifier = Modifier.width(8.dp))

                        IconButton(
                            onClick = { sendMessage(inputMessageText) },
                            modifier = Modifier
                                .size(48.dp)
                                .background(Color.Black, CircleShape)
                        ) {
                            Text(text = "➤", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}