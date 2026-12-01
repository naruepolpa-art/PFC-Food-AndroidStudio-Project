package com.example.project_pfc

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManagerComplaintScreen(
    onNavigateToHome: () -> Unit = {},
    onNavigateToProfile: () -> Unit = {}
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    var currentUserName by remember { mutableStateOf("ผู้จัดการ") }
    var userEmpCode by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(1) } // 1 คือหน้า "รับเรื่องร้องเรียน"

    var complaintList by remember { mutableStateOf<List<ComplaintModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // State สำหรับ ModalBottomSheet สร้างคำร้อง
    var showCreateModal by remember { mutableStateOf(false) }
    var inputProblemDetail by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    // State สำหรับเปิดแชตโต้ตอบ
    var activeChatComplaint by remember { mutableStateOf<ComplaintModel?>(null) }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputMessageText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val chatListState = rememberLazyListState()

    // 🟢 ดึงข้อมูลผู้จัดการ + กรองเฉพาะเคสที่ส่งมาจากแอดมิน OR แอดมินสร้างถาม
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName") ?: "ผู้จัดการ"
                    val empCode = doc.getString("empCode") ?: "MGR-001"
                    currentUserName = name
                    userEmpCode = empCode
                }

            // 🟢 กรองเฉพาะ: 1. ส่งมาจากแอดมินหรือแอดมินสร้าง และ 2. สถานะต้องไม่ใช่ "CLOSED" (ซ่อนเมื่อปิดเคสแล้ว แต่ข้อมูลยังอยู่ใน DB)
            firestore.collection("complaints")
                .addSnapshotListener { snapshot, error ->
                    isLoading = false
                    if (error != null) return@addSnapshotListener

                    if (snapshot != null) {
                        val list = snapshot.documents.mapNotNull { doc ->
                            try {
                                val complaint = doc.toObject(ComplaintModel::class.java)
                                val isForwarded = doc.getBoolean("forwardedToManager") == true
                                val role = doc.getString("userRole") ?: ""

                                // เพิ่มเงื่อนไข complaint.status != "CLOSED" ตรงนี้
                                if (complaint != null && (isForwarded || role.uppercase() == "ADMIN") && complaint.status != "CLOSED") {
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

    // 🟢 ดึงข้อความแชตแบบ Realtime[cite: 29]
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

    // 🟢 ฟังก์ชันส่งคำร้องฝั่งผู้จัดการ[cite: 29]
    fun submitManagerComplaint() {
        val uid = auth.currentUser?.uid ?: return
        val problemText = inputProblemDetail.trim()

        if (problemText.isBlank()) {
            Toast.makeText(context, "กรุณาระบุรายละเอียดปัญหา", Toast.LENGTH_SHORT).show()
            return
        }

        isSubmitting = true
        val complaintId = "CMP-MGR-${(1000..9999).random()}"

        val newComplaint = hashMapOf(
            "complaintId" to complaintId,
            "orderId" to "",
            "empCode" to userEmpCode,
            "userId" to uid,
            "userName" to currentUserName,
            "userRole" to "MANAGER",
            "issueType" to "รายงานปัญหาบริหารจัดการสาขา",
            "title" to problemText,
            "menuName" to "",
            "status" to "OPEN",
            "createdAt" to System.currentTimeMillis()
        )

        firestore.collection("complaints").document(complaintId)
            .set(newComplaint)
            .addOnSuccessListener {
                isSubmitting = false
                showCreateModal = false
                inputProblemDetail = ""
                Toast.makeText(context, "ส่งเรื่องถึงผู้จัดการเรียบร้อย!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                isSubmitting = false
                Toast.makeText(context, "ส่งคำร้องไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    // 🟢 ส่งข้อความแชต[cite: 29]
    fun sendChatMessage(textToSend: String) {
        if (textToSend.isBlank() || activeChatComplaint == null) return
        val complaint = activeChatComplaint!!
        val currentUid = auth.currentUser?.uid ?: ""

        val msgId = "MSG-${System.currentTimeMillis()}"
        val msgData = ChatMessage(
            messageId = msgId,
            senderId = currentUid,
            senderName = currentUserName,
            senderRole = "MANAGER",
            text = textToSend.trim(),
            timestamp = System.currentTimeMillis()
        )

        firestore.collection("complaints").document(complaint.complaintId)
            .collection("messages").document(msgId)
            .set(msgData)

        inputMessageText = ""
        coroutineScope.launch {
            if (chatMessages.isNotEmpty()) {
                chatListState.animateScrollToItem(chatMessages.size - 1)
            }
        }
    }

    // 🟢 ปิดเคส[cite: 29]
    fun closeComplaint(complaintId: String) {
        firestore.collection("complaints").document(complaintId)
            .update("status", "CLOSED")
            .addOnSuccessListener {
                Toast.makeText(context, "ปิดเคสเรียบร้อยแล้ว", Toast.LENGTH_SHORT).show()
            }
    }

    Scaffold(
        topBar = {
            Surface(color = Color.White, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                            contentDescription = "PFC Logo",
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(text = "ศูนย์จัดการเรื่องร้องเรียนผู้จัดการ", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = "คุณ$currentUserName",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF111827),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            // 🟢 เพิ่ม BottomBar มาตรฐานสไตล์ ManagerHomeScreen[cite: 30]
            NavigationBar(
                containerColor = Color.White,
                tonalElevation = 8.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        onNavigateToHome()
                    },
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
                    onClick = { selectedTab = 1 },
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "รายการที่ส่งมาจากแอดมิน",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )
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
                    text = "เคสที่ถูกส่งต่อมาจากแอดมินและคำถามจากระบบแอดมิน",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 2.dp, bottom = 12.dp)
                )

                if (isLoading) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFDC2626))
                    }
                } else if (complaintList.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "📭", fontSize = 42.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "ยังไม่มีเรื่องที่ส่งมาจากแอดมินในขณะนี้", fontSize = 14.sp, color = Color.Gray, fontWeight = FontWeight.Medium)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(complaintList, key = { it.complaintId }) { item ->
                            val isClosed = item.status == "CLOSED"
                            val refText = if (item.orderId.isNotBlank()) "ออเดอร์ #${item.orderId}" else "รหัสพนักงาน #${item.empCode}"

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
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
                                        Surface(
                                            color = if (isClosed) Color(0xFFE2E8F0) else Color(0xFFDCFCE7),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text(
                                                text = if (isClosed) "ปิดเคสแล้ว" else "กำลังดำเนินการ",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isClosed) Color.Gray else Color(0xFF15803D),
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color(0xFFF5F3FF)
                                    ) {
                                        Column(modifier = Modifier.padding(10.dp)) {
                                            Text(
                                                text = item.issueType,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFFDC2626)
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "\"${item.title}\"",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF111827)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { activeChatComplaint = item },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFEEF2FF)),
                                            border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                                        ) {
                                            Text(text = "💬 แชท", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                                        }

                                        Button(
                                            onClick = { closeComplaint(item.complaintId) },
                                            enabled = !isClosed,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 6.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = Color.Black,
                                                disabledContainerColor = Color(0xFFE2E8F0)
                                            )
                                        ) {
                                            Text(
                                                text = if (isClosed) "ปิดแล้ว" else "✔ ปิดเคส",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isClosed) Color.Gray else Color.White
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
        // 🟢 ModalBottomSheet หน้าแชทผู้จัดการ[cite: 29]
        // ==========================================
        if (activeChatComplaint != null) {
            val complaint = activeChatComplaint!!
            val myUid = auth.currentUser?.uid ?: ""

            ModalBottomSheet(
                onDismissRequest = { activeChatComplaint = null },
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                containerColor = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.9f)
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
                                color = Color.Black,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = complaint.userName.take(1).uppercase(),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "คุณ${complaint.userName} (${complaint.userRole})",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF111827)
                                )
                                Text(text = "ห้องสนทนากับผู้จัดการสาขา", fontSize = 11.sp, color = Color.Gray)
                            }
                        }
                        IconButton(onClick = { activeChatComplaint = null }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Divider(color = Color(0xFFF1F5F9))

                    LazyColumn(
                        state = chatListState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(chatMessages) { msg ->
                            // 🟢 แก้ไขให้เช็กทั้ง senderRole และ senderId
                            val isMe = msg.senderRole == "MANAGER" || msg.senderId == myUid

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                            ) {
                                Surface(
                                    color = if (isMe) Color.Black else Color(0xFFF3F4F6),
                                    shape = RoundedCornerShape(
                                        topStart = 16.dp,
                                        topEnd = 16.dp,
                                        bottomStart = if (isMe) 16.dp else 4.dp,
                                        bottomEnd = if (isMe) 4.dp else 16.dp
                                    ),
                                    modifier = Modifier.widthIn(max = 280.dp)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = msg.text,
                                            fontSize = 13.sp,
                                            color = if (isMe) Color.White else Color(0xFF111827)
                                        )
                                    }
                                }
                            }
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
                            placeholder = { Text("พิมพ์ข้อความตอบกลับในฐานะผู้จัดการ...", fontSize = 12.sp, color = Color.LightGray) },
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
                            onClick = { sendChatMessage(inputMessageText) },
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