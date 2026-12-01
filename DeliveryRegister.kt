package com.example.project_pfc

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeliveryRegisterScreen(
    onBack: () -> Unit,
    onRegisterSuccess: () -> Unit
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    var fullName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var empCode by remember { mutableStateOf("") }
    var vehiclePlate by remember { mutableStateOf("") }
    var vehicleModel by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }

    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var isWaitingVerification by remember { mutableStateOf(false) }
    var timeLeftSeconds by remember { mutableIntStateOf(60) }

    // 📌 ฟังก์ชันล้างข้อมูลผู้ใช้ใน Firestore และ Firebase Auth เมื่อยกเลิกหรือหมดเวลา
    fun cleanupUnverifiedAccount(onComplete: () -> Unit = {}) {
        val pendingUser = auth.currentUser
        val uid = pendingUser?.uid
        val formattedCode = empCode.trim().uppercase()

        if (uid != null) {
            // 1. ลบเอกสารข้อมูลผู้ใช้ใน collection "users"
            firestore.collection("users").document(uid).delete()
                .addOnCompleteListener {
                    // 2. คืนค่าสถานะรหัสพนักงานใน "employee_codes" ให้เป็น false
                    firestore.collection("employee_codes").document(formattedCode)
                        .update("isUsed", false)
                        .addOnCompleteListener {
                            // 3. ลบบัญชีผู้ใช้ใน Firebase Auth และ SignOut
                            pendingUser.delete().addOnCompleteListener {
                                auth.signOut()
                                isWaitingVerification = false
                                timeLeftSeconds = 60
                                onComplete()
                            }
                        }
                }
        } else {
            auth.signOut()
            isWaitingVerification = false
            timeLeftSeconds = 60
            onComplete()
        }
    }

    LaunchedEffect(isWaitingVerification) {
        if (isWaitingVerification) {
            val pendingUser = auth.currentUser
            while (timeLeftSeconds > 0) {
                delay(1000L)
                timeLeftSeconds--

                if (timeLeftSeconds % 3 == 0) {
                    pendingUser?.reload()?.addOnCompleteListener {
                        if (pendingUser.isEmailVerified) {
                            auth.signOut()
                            Toast.makeText(context, "ยืนยันอีเมลสำเร็จเรียบร้อยแล้ว!", Toast.LENGTH_LONG).show()
                            onRegisterSuccess()
                        }
                    }
                }
            }

            // หมดเวลา 1 นาที -> เรียกใช้ Cleanup Function เพื่อคืนค่ารหัสพนักงานและลบ Firestore/Auth
            pendingUser?.reload()?.addOnCompleteListener {
                if (pendingUser.isEmailVerified != true) {
                    cleanupUnverifiedAccount {
                        Toast.makeText(context, "หมดเวลา 1 นาที ยืนยันอีเมลไม่ทัน บัญชีถูกยกเลิกแล้ว", Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    if (isWaitingVerification) {
        val user = auth.currentUser
        val minutes = timeLeftSeconds / 60
        val seconds = timeLeftSeconds % 60
        val timeFormatted = String.format("%02d:%02d", minutes, seconds)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(horizontal = 24.dp, vertical = 24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Spacer(modifier = Modifier.height(80.dp))

            Image(
                painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                contentDescription = "PFC Logo",
                modifier = Modifier.size(150.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "กรุณายืนยันอีเมลของคุณ",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF111827)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "ระบบได้ส่งลิงก์ยืนยันไปที่",
                fontSize = 14.sp,
                color = Color(0xFF6B7280)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color(0xFFF3F4F6),
                modifier = Modifier.padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        painter = painterResource(id = R.drawable.mail_24px),
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = user?.email ?: "email@example.com",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1F2937)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "กรุณากดลิงก์ในอีเมลภายในเวลาที่กำหนด",
                fontSize = 13.sp,
                color = Color(0xFF6B7280)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                border = BorderStroke(1.dp, Color(0xFFF3F4F6))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.lock_24px),
                            contentDescription = null,
                            tint = Color(0xFFDC2626),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "เวลาที่เหลือ",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF4B5563)
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = timeFormatted,
                        fontSize = 48.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (timeLeftSeconds <= 15) Color.Red else Color(0xFF0284C7)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .height(4.dp)
                            .background(Color(0xFFF3F4F6), shape = RoundedCornerShape(2.dp))
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {

                Spacer(modifier = Modifier.width(6.dp))

                Text(
                    fontSize = 14.sp,
                    text = "1.)ถ้ากดยืนยันในเมลแล้วจะไปหน้าLoginทันที\n2.)ไม่ได้รับอีเมล? ตรวจในJunk/Spam\n3.)ถ้าแอพเด้งหรือปัดแอพทิ้งแล้วมาสมัครใหม่\nแต่[E-mailใช้ไปแล้ว]ให้กดลืมรหัสที่หน้าlogin",
                    color = Color(0xFF4B5563)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = {
                        isLoading = true
                        user?.reload()?.addOnCompleteListener {
                            isLoading = false
                            if (user.isEmailVerified) {
                                auth.signOut()
                                Toast.makeText(context, "ยืนยันอีเมลสำเร็จเรียบร้อยแล้ว!", Toast.LENGTH_SHORT).show()
                                onRegisterSuccess()
                            } else {
                                Toast.makeText(context, "ยังไม่ได้กดลิงก์ยืนยันในอีเมล", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(id = R.drawable.check_circle_24px),
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ฉันกดลิงก์ยืนยันในอีเมลแล้ว",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 📌 ปุ่มยกเลิกการสมัคร -> เรียกใช้ Cleanup Function เพื่อคืนค่ารหัสพนักงานและลบ Firestore/Auth
                Button(
                    onClick = {
                        cleanupUnverifiedAccount()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFEF2F2),
                        contentColor = Color(0xFFEF4444)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(id = R.drawable.lock_reset_24px),
                            contentDescription = null,
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "ยกเลิกการสมัคร / สมัครใหม่",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onBack() }) {
                    Icon(
                        painter = painterResource(id = R.drawable.arrow_left_alt_24px),
                        contentDescription = "ย้อนกลับ"
                    )
                }
                Text(
                    text = "ย้อนกลับ",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Image(
                painter = painterResource(id = R.drawable.cehcg_removebg_preview),
                contentDescription = "PFC Logo",
                modifier = Modifier.size(110.dp)
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "สมัครสมาชิกพนักงานจัดส่ง",
                fontSize = 24.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "กรอกข้อมูลสำหรับพนักงานจัดส่งและเข้าสู่ระบบ",
                fontSize = 14.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(24.dp))

            // 1. ชื่อ - นามสกุล
            Text(text = "ชื่อ - นามสกุล", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                placeholder = { Text("สมชาย ใจดี", color = Color.LightGray) },
                leadingIcon = { Icon(painter = painterResource(R.drawable.person_24px), contentDescription = null) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 2. อีเมล
            Text(text = "อีเมล", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                placeholder = { Text("yourname@email.com", color = Color.LightGray) },
                leadingIcon = { Icon(painter = painterResource(R.drawable.mail_24px), contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 3. เบอร์โทรศัพท์
            Text(text = "เบอร์โทรศัพท์", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = phone,
                onValueChange = { newValue ->
                    val digitsOnly = newValue.filter { it.isDigit() }
                    if (digitsOnly.length <= 10) {
                        phone = digitsOnly
                    }
                },
                placeholder = { Text("08X-XXX-XXXX", color = Color.LightGray) },
                leadingIcon = { Icon(painter = painterResource(R.drawable.phone_in_talk_24px), contentDescription = null) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 4. รหัสพนักงาน
            Text(text = "รหัสพนักงาน", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = empCode,
                onValueChange = { empCode = it },
                placeholder = { Text("เช่น PFC-8899", color = Color.LightGray) },
                leadingIcon = { Icon(painter = painterResource(R.drawable.support_agent_24px), contentDescription = null) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 5. ทะเบียนรถ
            Text(text = "ทะเบียนรถ", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = vehiclePlate,
                onValueChange = { vehiclePlate = it },
                placeholder = { Text("เช่น 1กข 1234 กทม.", color = Color.LightGray) },
                leadingIcon = { Icon(painter = painterResource(R.drawable.pin_24px), contentDescription = null) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 6. รุ่นรถ
            Text(text = "รุ่นรถ", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = vehicleModel,
                onValueChange = { vehicleModel = it },
                placeholder = { Text("เช่น Honda Wave 125i", color = Color.LightGray) },
                leadingIcon = { Icon(painter = painterResource(R.drawable.motorcycle_24px), contentDescription = null) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 7. รหัสผ่าน
            Text(text = "รหัสผ่าน", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            val iconPasswordVisible = if (passwordVisible) R.drawable.visibility_24px else R.drawable.visibility_off_24px
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                placeholder = { Text("ตั้งรหัสผ่านของคุณ", color = Color.LightGray) },
                leadingIcon = { Icon(painterResource(R.drawable.lock_24px), contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { passwordVisible = !passwordVisible }) {
                        Icon(painterResource(iconPasswordVisible), contentDescription = null)
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(16.dp))

            // 8. ยืนยันรหัสผ่าน
            Text(text = "ยืนยันรหัสผ่าน", modifier = Modifier.fillMaxWidth(), fontWeight = FontWeight.Medium)
            Spacer(modifier = Modifier.height(4.dp))
            val iconConfirmPassword = if (confirmPasswordVisible) R.drawable.visibility_24px else R.drawable.visibility_off_24px
            OutlinedTextField(
                value = confirmPassword,
                onValueChange = { confirmPassword = it },
                placeholder = { Text("กรอกรหัสผ่านอีกครั้ง", color = Color.LightGray) },
                leadingIcon = { Icon(painterResource(R.drawable.lock_reset_24px), contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { confirmPasswordVisible = !confirmPasswordVisible }) {
                        Icon(painterResource(iconConfirmPassword), contentDescription = null)
                    }
                },
                visualTransformation = if (confirmPasswordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            errorMessage?.let {
                Spacer(modifier = Modifier.height(8.dp))
                Text(text = it, color = Color.Red, fontSize = 14.sp)
            }

            Spacer(modifier = Modifier.height(28.dp))

            Button(
                onClick = {
                    when {
                        fullName.isBlank() -> errorMessage = "กรุณากรอกชื่อ-นามสกุล"
                        email.isBlank() -> errorMessage = "กรุณากรอกอีเมล"
                        phone.isBlank() -> errorMessage = "กรุณากรอกเบอร์โทรศัพท์"
                        !phone.startsWith("0") || phone.length != 10 -> errorMessage = "เบอร์โทรศัพท์ต้องขึ้นต้นด้วย 0 และมี 10 หลักพอดี"
                        empCode.isBlank() -> errorMessage = "กรุณากรอกรหัสพนักงาน"
                        vehiclePlate.isBlank() -> errorMessage = "กรุณากรอกทะเบียนรถ"
                        vehicleModel.isBlank() -> errorMessage = "กรุณากรอกรุ่นรถ"
                        password.length < 6 -> errorMessage = "รหัสผ่านต้องมีอย่างน้อย 6 ตัวอักษร"
                        password != confirmPassword -> errorMessage = "รหัสผ่านไม่ตรงกัน"
                        else -> {
                            errorMessage = null
                            isLoading = true

                            val formattedCode = empCode.trim().uppercase()

                            firestore.collection("employee_codes")
                                .document(formattedCode)
                                .get()
                                .addOnSuccessListener { document ->
                                    if (document.exists()) {
                                        val isUsed = document.getBoolean("isUsed") ?: true

                                        if (isUsed) {
                                            isLoading = false
                                            errorMessage = "รหัสพนักงานนี้ถูกใช้งานไปแล้ว"
                                        } else {
                                            val assignedRole = document.getString("role") ?: "DRIVER"

                                            auth.createUserWithEmailAndPassword(email.trim(), password)
                                                .addOnCompleteListener { task ->
                                                    if (task.isSuccessful) {
                                                        val user = auth.currentUser
                                                        val uid = user?.uid ?: ""

                                                        val userData = hashMapOf(
                                                            "uid" to uid,
                                                            "fullName" to fullName.trim(),
                                                            "email" to email.trim(),
                                                            "phone" to phone.trim(),
                                                            "empCode" to formattedCode,
                                                            "vehiclePlate" to vehiclePlate.trim(),
                                                            "vehicleModel" to vehicleModel.trim(),
                                                            "role" to assignedRole,
                                                            "createdAt" to System.currentTimeMillis()
                                                        )

                                                        firestore.collection("users").document(uid)
                                                            .set(userData)
                                                            .addOnSuccessListener {
                                                                firestore.collection("employee_codes")
                                                                    .document(formattedCode)
                                                                    .update("isUsed", true)
                                                                    .addOnSuccessListener {
                                                                        user?.sendEmailVerification()?.addOnCompleteListener { verifyTask ->
                                                                            isLoading = false
                                                                            if (verifyTask.isSuccessful) {
                                                                                isWaitingVerification = true
                                                                                timeLeftSeconds = 60
                                                                            } else {
                                                                                errorMessage = "ส่งอีเมลยืนยันไม่สำเร็จ: ${verifyTask.exception?.localizedMessage}"
                                                                            }
                                                                        }
                                                                    }
                                                                    .addOnFailureListener { e ->
                                                                        isLoading = false
                                                                        errorMessage = "ไม่สามารถอัปเดตรหัสพนักงานได้: ${e.localizedMessage}"
                                                                    }
                                                            }
                                                            .addOnFailureListener { e ->
                                                                isLoading = false
                                                                errorMessage = "ไม่สามารถบันทึกข้อมูลผู้ใช้ได้: ${e.localizedMessage}"
                                                            }
                                                    } else {
                                                        isLoading = false
                                                        errorMessage = task.exception?.localizedMessage ?: "ไม่สามารถลงทะเบียนได้"
                                                    }
                                                }
                                        }
                                    } else {
                                        isLoading = false
                                        errorMessage = "ไม่พบรหัสพนักงานนี้ในระบบ"
                                    }
                                }
                                .addOnFailureListener { e ->
                                    isLoading = false
                                    errorMessage = "เกิดข้อผิดพลาดในการเชื่อมต่อฐานข้อมูล: ${e.localizedMessage}"
                                }
                        }
                    }
                },
                enabled = !isLoading,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.Black),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(text = "ลงทะเบียนพนักงาน", fontSize = 16.sp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            painter = painterResource(id = R.drawable.arrow_forward_24px),
                            contentDescription = null,
                            tint = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}