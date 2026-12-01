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
fun UniversalComplaintScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val firestore = remember { FirebaseFirestore.getInstance() }
    val auth = remember { FirebaseAuth.getInstance() }

    var currentUserName by remember { mutableStateOf("ผู้ใช้งาน") }
    var currentUserRole by remember { mutableStateOf("CUSTOMER") }
    var userEmpCode by remember { mutableStateOf("") }

    var complaintList by remember { mutableStateOf<List<ComplaintModel>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }

    // State สำหรับ ModalBottomSheet สร้างคำร้อง
    var showCreateModal by remember { mutableStateOf(false) }
    var senderType by remember { mutableStateOf("CUSTOMER") } // "CUSTOMER" หรือ "STAFF"
    var inputReferenceCode by remember { mutableStateOf("") } // เลขออเดอร์ หรือ รหัสพนักงาน
    var inputProblemDetail by remember { mutableStateOf("") }
    var isSubmitting by remember { mutableStateOf(false) }

    // State สำหรับเปิดแชตโต้ตอบ
    var activeChatComplaint by remember { mutableStateOf<ComplaintModel?>(null) }
    var chatMessages by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var inputMessageText by remember { mutableStateOf("") }
    val coroutineScope = rememberCoroutineScope()
    val chatListState = rememberLazyListState()

    // 🟢 ดึงข้อมูลผู้ใช้ปัจจุบัน + ดึงเฉพาะรายการคำร้องเรียนของตัวเอง
    LaunchedEffect(Unit) {
        val uid = auth.currentUser?.uid
        if (uid != null) {
            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { doc ->
                    val name = doc.getString("fullName") ?: "ผู้ใช้งาน"
                    val role = doc.getString("role") ?: "CUSTOMER"
                    val empCode = doc.getString("empCode") ?: ""

                    currentUserName = name
                    currentUserRole = role
                    userEmpCode = empCode

                    senderType = if (role in listOf("DRIVER", "KITCHEN", "MANAGER", "STAFF")) "STAFF" else "CUSTOMER"
                    if (senderType == "STAFF") {
                        inputReferenceCode = empCode
                    }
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

    // ฟังก์ชันย่อยสำหรับบันทึกคำร้อง
    fun saveComplaintToFirestore(validOrderId: String, validEmpCode: String) {
        val uid = auth.currentUser?.uid ?: return
        val complaintId = "CMP-${(1000..9999).random()}"

        val newComplaint = hashMapOf(
            "complaintId" to complaintId,
            "orderId" to validOrderId,
            "empCode" to validEmpCode,
            "userId" to uid,
            "userName" to currentUserName,
            "userRole" to currentUserRole,
            "issueType" to if (senderType == "CUSTOMER") "ข้อผิดพลาดรายการอาหาร/บริการ" else "รายงานปัญหาปฏิบัติงานพนักงาน",
            "title" to inputProblemDetail.trim(),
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
                Toast.makeText(context, "ส่งคำร้องเรียนเรียบร้อยแล้ว!", Toast.LENGTH_SHORT).show()
            }
            .addOnFailureListener { e ->
                isSubmitting = false
                Toast.makeText(context, "ส่งคำร้องไม่สำเร็จ: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
    }

    // 🟢 ฟังก์ชันตรวจสอบเลขออเดอร์ / รหัสพนักงาน แบบปลอดภัยและยืดหยุ่น
    fun submitNewComplaint() {
        val uid = auth.currentUser?.uid ?: return
        val rawCode = inputReferenceCode.trim()
        val problemText = inputProblemDetail.trim()

        if (problemText.isBlank()) {
            Toast.makeText(context, "กรุณาระบุรายละเอียดปัญหาที่พบ", Toast.LENGTH_SHORT).show()
            return
        }

        isSubmitting = true

        // 1️⃣ ตรวจสอบในกรณี "ลูกค้า" (รองรับทั้ง Document ID และ Query ฟิลด์ orderId)
        if (senderType == "CUSTOMER") {
            if (rawCode.isBlank()) {
                isSubmitting = false
                Toast.makeText(context, "กรุณากรอกเลขออเดอร์", Toast.LENGTH_SHORT).show()
                return
            }

            val cleanOrderId = rawCode.replace("#", "").trim()

            // ค้นหาใน orders แบบ Query ฟิลด์ orderId ก่อน
            firestore.collection("orders")
                .whereEqualTo("orderId", cleanOrderId)
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener { querySnapshot ->
                    if (!querySnapshot.isEmpty) {
                        saveComplaintToFirestore(cleanOrderId, "")
                    } else {
                        // ถ้าไม่เจอ ลองค้นหาใน orderSuccessful
                        firestore.collection("orderSuccessful")
                            .whereEqualTo("orderId", cleanOrderId)
                            .whereEqualTo("userId", uid)
                            .get()
                            .addOnSuccessListener { successSnapshot ->
                                if (!successSnapshot.isEmpty) {
                                    saveComplaintToFirestore(cleanOrderId, "")
                                } else {
                                    // Fallback: ลองเช็กแบบ Document ID ตรงๆ
                                    firestore.collection("orders").document(cleanOrderId).get()
                                        .addOnSuccessListener { docOrder ->
                                            if (docOrder.exists() && docOrder.getString("userId") == uid) {
                                                saveComplaintToFirestore(cleanOrderId, "")
                                            } else {
                                                firestore.collection("orderSuccessful").document(cleanOrderId).get()
                                                    .addOnSuccessListener { docSuccess ->
                                                        if (docSuccess.exists() && docSuccess.getString("userId") == uid) {
                                                            saveComplaintToFirestore(cleanOrderId, "")
                                                        } else {
                                                            isSubmitting = false
                                                            Toast.makeText(context, "ไม่พบเลขออเดอร์ #$cleanOrderId ของบัญชีคุณในระบบ", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                    .addOnFailureListener {
                                                        isSubmitting = false
                                                        Toast.makeText(context, "ไม่พบเลขออเดอร์ในระบบ", Toast.LENGTH_SHORT).show()
                                                    }
                                            }
                                        }
                                        .addOnFailureListener {
                                            isSubmitting = false
                                            Toast.makeText(context, "ตรวจสอบเลขออเดอร์ล้มเหลว", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            }
                            .addOnFailureListener {
                                isSubmitting = false
                                Toast.makeText(context, "ตรวจสอบเลขออเดอร์ล้มเหลว", Toast.LENGTH_SHORT).show()
                            }
                    }
                }
                .addOnFailureListener {
                    isSubmitting = false
                    Toast.makeText(context, "เกิดข้อผิดพลาดในการตรวจสอบออเดอร์", Toast.LENGTH_SHORT).show()
                }
        } else {
            // 2️⃣ ตรวจสอบในกรณี "พนักงาน" (ตัดช่องว่าง `.trim()` ทั้งสองฝั่ง ป้องกันปัญหากรอกไม่ตรง)
            if (rawCode.isBlank()) {
                isSubmitting = false
                Toast.makeText(context, "กรุณากรอกรหัสพนักงาน", Toast.LENGTH_SHORT).show()
                return
            }

            firestore.collection("users").document(uid).get()
                .addOnSuccessListener { userDoc ->
                    val savedEmpCode = (userDoc.getString("empCode") ?: "").trim()
                    val inputCode = rawCode.trim()

                    // ถ้าระบบใน DB มีบันทึกรหัสพนักงานไว้ และพิมพ์ไม่ตรงกัน
                    if (savedEmpCode.isNotBlank() && !savedEmpCode.equals(inputCode, ignoreCase = true)) {
                        isSubmitting = false
                        Toast.makeText(context, "รหัสพนักงาน $inputCode ไม่ตรงกับบัญชีของคุณ", Toast.LENGTH_LONG).show()
                    } else {
                        // หากในระบบยังไม่ได้กรอกรหัสพนักงานไว้ หรือพิมพ์ถูกต้องแล้ว ให้ผ่านไปสร้างคำร้องได้เลย
                        saveComplaintToFirestore("", inputCode)
                    }
                }
                .addOnFailureListener {
                    isSubmitting = false
                    Toast.makeText(context, "ตรวจสอบรหัสพนักงานล้มเหลว", Toast.LENGTH_SHORT).show()
                }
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
                        Text(text = "ศูนย์ช่วยเหลือและคำร้องเรียน", fontSize = 11.sp, color = Color.Gray)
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
                        text = "รายการคำร้องเรียนของคุณ",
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
                    text = "ตรวจสอบข้อผิดพลาดและติดตามการแก้ไขปัญหาของคุณ",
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
                            Text(text = "คุณยังไม่มีคำร้องเรียนในขณะนี้", fontSize = 15.sp, color = Color.Gray, fontWeight = FontWeight.Bold)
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
                                    val refText = if (item.orderId.isNotBlank()) "ออเดอร์ #${item.orderId}" else "รหัสพนักงาน #${item.empCode}"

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

                                    // 🟢 ปรับเหลือแค่ 2 ปุ่ม: [💬 แชท] และ [✕ ยกเลิกคำร้อง] ตามบรีฟใหม่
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
                Text(text = "สร้างคำร้อง  +", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
        }

        // ==========================================
        // 🟢 ModalBottomSheet หน้าแชตใช้งานได้จริง ( Realtime )
        // ==========================================
        if (activeChatComplaint != null) {
            val complaint = activeChatComplaint!!
            val myUid = auth.currentUser?.uid ?: ""

            val refTag = if (complaint.orderId.isNotBlank()) "#${complaint.orderId}" else "#${complaint.empCode}"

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
                    // Header แชท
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
                                    Text(text = "ห้องสนทนาฝ่ายดูแลลูกค้า PFC", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }

                    }

                    Divider(color = Color(0xFFF1F5F9))

                    // กล่องข้อร้องเรียนด้านบน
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

                    // รายการข้อความแชต (ไม่มีการแสดงเวลาหรือวันตามที่ขอ)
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

                    // ช่องพิมพ์ข้อความแชต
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
        // 🟢 ModalBottomSheet ฟอร์มสร้างคำร้อง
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
                            Text(text = "สร้างคำร้องเรียนใหม่", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        }
                        IconButton(onClick = { if (!isSubmitting) showCreateModal = false }) {
                            Text("✕", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.Gray)
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(text = "ประเภทผู้ส่ง *", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    senderType = "CUSTOMER"
                                    inputReferenceCode = ""
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (senderType == "CUSTOMER") Color(0xFFFEF2F2) else Color(0xFFF3F4F6),
                            border = if (senderType == "CUSTOMER") BorderStroke(1.5.dp, Color(0xFFDC2626)) else null
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                RadioButton(
                                    selected = senderType == "CUSTOMER",
                                    onClick = { senderType = "CUSTOMER"; inputReferenceCode = "" },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFDC2626))
                                )
                                Text(text = "👤 ลูกค้า", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    senderType = "STAFF"
                                    inputReferenceCode = userEmpCode
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (senderType == "STAFF") Color(0xFFFEF2F2) else Color(0xFFF3F4F6),
                            border = if (senderType == "STAFF") BorderStroke(1.5.dp, Color(0xFFDC2626)) else null
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                RadioButton(
                                    selected = senderType == "STAFF",
                                    onClick = { senderType = "STAFF"; inputReferenceCode = userEmpCode },
                                    colors = RadioButtonDefaults.colors(selectedColor = Color(0xFFDC2626))
                                )
                                Text(text = "💼 พนักงาน", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    val labelText = if (senderType == "CUSTOMER") "เลขออเดอร์ (ระบุเลขออเดอร์ของคุณ)" else "รหัสพนักงาน *"
                    val placeholderText = if (senderType == "CUSTOMER") "เช่น PFC-12345" else "เช่น EMP-102"

                    Text(text = labelText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = inputReferenceCode,
                        onValueChange = { inputReferenceCode = it },
                        placeholder = { Text(placeholderText, color = Color.LightGray) },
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
                        Text(text = "รายละเอียดปัญหาที่พบ *", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(text = "ระบุให้ชัดเจน", fontSize = 11.sp, color = Color.Gray)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedTextField(
                        value = inputProblemDetail,
                        onValueChange = { inputProblemDetail = it },
                        placeholder = {
                            Text(
                                text = "ระบุรายละเอียดปัญหา เช่น ไก่ทอดไม่สุกด้านใน มีกลิ่นไหม้...",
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

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(text = "แนบรูปถ่ายหลักฐาน", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(100.dp)
                            .clickable { Toast.makeText(context, "เลือกรูปถ่ายเรียบร้อย", Toast.LENGTH_SHORT).show() },
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF9FAFB),
                        border = BorderStroke(1.dp, Color(0xFFE5E7EB))
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(text = "📷", fontSize = 24.sp)
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(text = "แตะเพื่อถ่ายภาพหรือแนบรูป", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                            Text(text = "รองรับ JPG, PNG ไม่เกิน 10MB", fontSize = 10.sp, color = Color.Gray)
                        }
                    }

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
                            onClick = { submitNewComplaint() },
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
                                Text(text = "➤ ยืนยันสร้างคำร้อง", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }
            }
        }
    }
}