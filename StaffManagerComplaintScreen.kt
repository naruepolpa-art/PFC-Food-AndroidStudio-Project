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
fun StaffManagerComplaintScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    var currentUserName by remember { mutableStateOf("พนักงาน") }
    var currentUserRole by remember { mutableStateOf("STAFF") }
    var userEmpCode by remember { mutableStateOf("") }

    var complaintList by remember { mutableStateOf<List<ComplaintModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // State สำหรับ ModalBottomSheet สร้างคำร้อง
    var showCreateModal by remember { mutableStateOf(false) }
    var inputReferenceCode by remember { mutableStateOf("") } // รหัสพนักงาน
    var inputProblemDetail by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    // State สำหรับเปิดแชตโต้ตอบ
    var activeChatComplaint by remember { mutableStateOf<ComplaintModel?>(null) }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputMessageText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val chatListState = rememberLazyListState()

    // 🟢 ดึงข้อมูลผู้ใช้ปัจจุบัน + ดึงเฉพาะรายการคำร้องเรียนของพนักงานคนนี้
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName") ?: "พนักงาน"
                    val role = doc.getString("role") ?: "STAFF"
                    val empCode = doc.getString("empCode") ?: ""

                    currentUserName = name
                    currentUserRole = role
                    userEmpCode = empCode
                    inputReferenceCode = empCode
                }

            firestore.collection("complaints")
                .whereEqualTo("userId", uid)
                .addSnapshotListener { snapshot, error ->
                    isLoading = false
                    if (error != null) return@addSnapshotListener

                    if (snapshot != null) {
                        val myComplaints = snapshot.documents.mapNotNull { doc ->
                            try {
                                doc.toObject(ComplaintModel::class.java)
                            } catch (e: Exception) {
                                null
                            }
                        }.sortedByDescending { it.createdAt }

                        complaintList = myComplaints
                    }
                }
        } else {
            isLoading = false
        }
    }

    // 🟢 ดึงข้อความแชตแบบ Realtime สำหรับคำร้องที่เลือก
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

    // 🟢 ฟังก์ชันส่งคำร้องถึงผู้จัดการ (มีเฉพาะพนักงาน)
    fun submitStaffComplaint() {
        val uid = auth.currentUser?.uid ?: return
        val rawCode = inputReferenceCode.trim()
        val problemText = inputProblemDetail.trim()

        if (problemText.isBlank()) {
            Toast.makeText(context, "กรุณาระบุรายละเอียดปัญหาที่พบ", Toast.LENGTH_SHORT).show()
            return
        }

        if (rawCode.isBlank()) {
            Toast.makeText(context, "กรุณากรอกรหัสพนักงาน", Toast.LENGTH_SHORT).show()
            return
        }

        isSubmitting = true
        val complaintId = "CMP-STAFF-${(1000..9999).random()}"

        val newComplaint = hashMapOf(
            "complaintId" to complaintId,
            "orderId" to "",
            "empCode" to rawCode,
            "userId" to uid,
            "userName" to currentUserName,
            "userRole" to currentUserRole,
            "issueType" to "รายงานปัญหาการปฏิบัติงานถึงผู้จัดการ",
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
                Toast.makeText(context, "ส่งเรื่องถึงผู้จัดการเรียบร้อยแล้ว!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                isSubmitting = false
                Toast.makeText(context, "ส่งคำร้องไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    // 🟢 ฟังก์ชันส่งข้อความแช็ตลง Firestore Realtime
    fun sendChatMessage(textToSend: String) {
        if (textToSend.isBlank() || activeChatComplaint == null) return
        val complaint = activeChatComplaint!!
        val currentUid = auth.currentUser?.uid ?: ""

        val msgId = "MSG-${System.currentTimeMillis()}"
        val msgData = ChatMessage(
            messageId = msgId,
            senderId = currentUid,
            senderName = currentUserName,
            senderRole = currentUserRole,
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

    // 🟢 ฟังก์ชันยกเลิกคำร้องเรียน
    fun cancelComplaint(complaintId: String) {
        firestore.collection("complaints").document(complaintId)
            .delete()
            .addOnSuccessListener {
                Toast.makeText(context, "ยกเลิกคำร้องเรียนแล้ว", Toast.LENGTH_SHORT).show()
            }
    }

    Scaffold(
        topBar = {
            Surface(color = Color.White, shadowElevation = 1.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { onBack() }) {
                        Text(text = "←", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                    }

                    Spacer(modifier = Modifier.width(4.dp))

                    Image(
                        painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                        contentDescription = "PFC Logo",
                        modifier = Modifier.size(38.dp)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Column {
                        Text(text = "ศูนย์ช่วยเหลือและแจ้งผู้จัดการ", fontSize = 11.sp, color = Color.Gray)
                        Text(
                            text = "คุณ$currentUserName",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF111827)
                        )
                    }
                }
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
                        text = "รายการเรื่องแจ้งผู้จัดการของคุณ",
                        fontSize = 20.sp,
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
                    text = "ติดตามสถานะการแก้ไขปัญหาและการติดต่อผู้จัดการสาขา",
                    fontSize = 12.sp,
                    color = Color.Gray,
                    modifier = Modifier.padding(top = 2.dp, bottom = 14.dp)
                )

                if (isLoading) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color(0xFFDC2626))
                    }
                } else if (complaintList.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(text = "📋", fontSize = 48.sp)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "คุณยังไม่มีเรื่องแจ้งในขณะนี้", fontSize = 15.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(bottom = 70.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(complaintList, key = { it.complaintId }) { item ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    val refText = "รหัสพนักงาน #${item.empCode}"

                                    Text(
                                        text = refText,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF111827)
                                    )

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

                                    Spacer(modifier = Modifier.height(14.dp))

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { activeChatComplaint = item },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(vertical = 8.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color(0xFFEEF2FF)),
                                            border = BorderStroke(1.dp, Color(0xFFC7D2FE))
                                        ) {
                                            Text(text = "💬 แชท", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                                        }

                                        Button(
                                            onClick = { cancelComplaint(item.complaintId) },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                                            contentPadding = PaddingValues(vertical = 8.dp)
                                        ) {
                                            Text(text = "✕ ยกเลิกคำร้อง", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ปุ่มลอยสร้างคำร้องด้านล่างสุด
            Button(
                onClick = { showCreateModal = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = "สร้างเรื่องแจ้ง ผจก.  +", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // ==========================================
        // 🟢 ModalBottomSheet หน้าแชตใช้งานได้จริง
        // ==========================================
        if (activeChatComplaint != null) {
            val complaint = activeChatComplaint!!
            val myUid = auth.currentUser?.uid ?: ""
            val refTag = "#${complaint.empCode}"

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
                                    text = "คุณ${complaint.userName} $refTag",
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
                                    Text(text = "ห้องสนทนากับผู้จัดการสาขา", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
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
                                text = "เรื่องแจ้ง: \"${complaint.title}\"",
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
                            val isMe = msg.senderId == myUid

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

        // ==========================================
        // 🟢 ModalBottomSheet ฟอร์มสร้างคำร้อง (มีเฉพาะพนักงาน ไม่มีลูกค้า)
        // ==========================================
        if (showCreateModal) {
            ModalBottomSheet(
                onDismissRequest = { if (!isSubmitting) showCreateModal = false },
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
                            Text(text = "🔔 ", fontSize = 18.sp)
                            Text(text = "สร้างเรื่องแจ้งผู้จัดการสาขา", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { if (!isSubmitting) showCreateModal = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "รหัสพนักงานของคุณ *", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = inputReferenceCode,
                        onValueChange = { inputReferenceCode = it },
                        placeholder = { Text("เช่น EMP-102", color = Color.LightGray) },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "รายละเอียดปัญหาที่ต้องการแจ้ง ผจก. *", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(text = "ระบุให้ชัดเจน", fontSize = 11.sp, color = Color.Gray)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = inputProblemDetail,
                        onValueChange = { inputProblemDetail = it },
                        placeholder = {
                            Text(
                                text = "ระบุรายละเอียดเรื่องที่ต้องการแจ้งผู้จัดการสาขา...",
                                color = Color.LightGray,
                                fontSize = 12.sp
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = Color(0xFFF9FAFB))
                    )

                    Spacer(modifier = Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { showCreateModal = false },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(text = "ยกเลิก", color = Color(0xFF374151), fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { submitStaffComplaint() },
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                            } else {
                                Text(text = "➤ ยืนยันส่งเรื่อง", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}