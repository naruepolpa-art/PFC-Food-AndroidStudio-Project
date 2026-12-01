package com.example.project_pfc

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.Image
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.firestore.FirebaseFirestore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    onLoginSuccess: (String) -> Unit,
    onNavigateToRegister: () -> Unit,
    onNavigateToStaffRegister: () -> Unit = {},
    onNavigateToDiveryRegister: () -> Unit = {}
) {
    val context = LocalContext.current
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    var emailState by remember { mutableStateOf("") }
    var passwordState by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val eyeIconRes = if (passwordVisible) R.drawable.visibility_24px else R.drawable.visibility_off_24px

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(100.dp))

        Image(
            painter = painterResource(id = R.drawable.cehcg_removebg_preview),
            contentDescription = "PFC Logo",
            modifier = Modifier.size(170.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = buildAnnotatedString {
                append("ยินดีต้อนรับสู่ ")
                withStyle(style = SpanStyle(color = Color(0xFFE53935), fontWeight = FontWeight.Bold)) {
                    append("PFC")
                }
            },
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Log in",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ช่องกรอก อีเมล
        Text(
            text = "อีเมล",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = emailState,
            onValueChange = { emailState = it },
            placeholder = { Text("name@example.com", color = Color.LightGray) },
            leadingIcon = {
                Icon(painter = painterResource(R.drawable.mail_24px), contentDescription = null)
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(16.dp))

        // ช่องกรอก รหัสผ่าน
        Text(
            text = "รหัสผ่าน",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedTextField(
            value = passwordState,
            onValueChange = { passwordState = it },
            placeholder = { Text("••••••••••••", color = Color.LightGray) },
            leadingIcon = {
                Icon(painter = painterResource(R.drawable.lock_24px), contentDescription = null)
            },
            trailingIcon = {
                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                    Icon(painter = painterResource(eyeIconRes), contentDescription = null)
                }
            },
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.CenterEnd
        ) {
            TextButton(onClick = {
                if (emailState.isBlank()) {
                    Toast.makeText(context, "กรุณากรอกอีเมลเพื่อรีเซ็ตรหัสผ่าน", Toast.LENGTH_SHORT).show()
                } else {
                    auth.sendPasswordResetEmail(emailState.trim())
                        .addOnSuccessListener {
                            Toast.makeText(context, "ส่งลิงก์รีเซ็ตรหัสผ่านไปที่อีเมลแล้ว", Toast.LENGTH_SHORT).show()
                        }
                        .addOnFailureListener { e ->
                            Toast.makeText(context, e.localizedMessage ?: "เกิดข้อผิดพลาด", Toast.LENGTH_SHORT).show()
                        }
                }
            }) {
                Text(text = "ลืมรหัสผ่าน?", color = Color(0xFF3F51B5), fontSize = 13.sp)
            }
        }

        errorMessage?.let {
            Text(text = it, color = Color.Red, fontSize = 14.sp)
            Spacer(modifier = Modifier.height(8.dp))
        }

        Spacer(modifier = Modifier.height(8.dp))

        // ปุ่ม เข้าสู่ระบบ
        Button(
            onClick = {
                if (emailState.isBlank() || passwordState.isBlank()) {
                    errorMessage = "กรุณากรอกอีเมลและรหัสผ่าน"
                } else {
                    errorMessage = null
                    isLoading = true
                    auth.signInWithEmailAndPassword(emailState.trim(), passwordState)
                        .addOnCompleteListener { task ->
                            if (task.isSuccessful) {
                                val user = auth.currentUser
                                user?.reload()?.addOnCompleteListener {
                                    if (user.isEmailVerified) {
                                        isLoading = false
                                        Toast.makeText(context, "เข้าสู่ระบบสำเร็จ!", Toast.LENGTH_SHORT).show()
                                        // ส่งสัญญาณสำเร็จไปยัง MainActivity ให้จัดการสลับหน้า
                                        onLoginSuccess(user.email ?: emailState.trim())
                                    } else {
                                        isLoading = false
                                        auth.signOut()
                                        errorMessage = "กรุณายืนยันตัวตนผ่านอีเมลที่คุณได้รับก่อนเข้าสู่ระบบ"
                                    }
                                }
                            } else {
                                isLoading = false
                                val rawError = task.exception?.localizedMessage ?: ""
                                errorMessage = when {
                                    rawError.contains("password", ignoreCase = true) ||
                                            rawError.contains("credential", ignoreCase = true) ||
                                            rawError.contains("no user record", ignoreCase = true) ||
                                            rawError.contains("malformed", ignoreCase = true) -> "อีเมลหรือรหัสผ่านไม่ถูกต้อง กรุณาตรวจสอบอีกครั้ง"

                                    rawError.contains("badly formatted", ignoreCase = true) -> "รูปแบบอีเมลไม่ถูกต้อง"

                                    rawError.contains("network", ignoreCase = true) -> "กรุณาตรวจสอบการเชื่อมต่ออินเทอร์เน็ต"

                                    else -> "เกิดข้อผิดพลาดในการเข้าสู่ระบบ กรุณาลองใหม่อีกครั้ง"
                                }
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
                    Text(text = "เข้าสู่ระบบ", fontSize = 16.sp, color = Color.White)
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

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = Color.LightGray)
            Text(
                text = "หรือเข้าสู่ระบบด้วย",
                fontSize = 12.sp,
                color = Color.Gray,
                modifier = Modifier.padding(horizontal = 8.dp)
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = Color.LightGray)
        }

        Spacer(modifier = Modifier.height(20.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Google Sign-In
            // ใน Login_3.kt (โซนปุ่ม Google Sign-In)
            OutlinedIconButton(
                onClick = {
                    launchGoogleWebSignIn(
                        context = context,
                        onSuccess = { role ->
                            // ไม่ต้องส่ง role ต่อ ล็อกอินสำเร็จแล้วให้ callback บอก MainActivity เช็กเปลี่ยนหน้าได้เลย
                            onLoginSuccess(role)
                        },
                        onError = { err ->
                            Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                        }
                    )
                },
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(
                    painter = painterResource(id = R.drawable.icons8_google_48),
                    contentDescription = "Google Sign-In"
                )
            }

            // Mail Register
            OutlinedIconButton(
                onClick = { onNavigateToRegister() },
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null)
            }

            // Delivery Register
            OutlinedIconButton(
                onClick = { onNavigateToDiveryRegister() },
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(painter = painterResource(id = R.drawable.motorcycle_24px), contentDescription = null)
            }

            // Staff Register
            OutlinedIconButton(
                onClick = { onNavigateToStaffRegister() },
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null)
            }
        }

        Spacer(modifier = Modifier.height(28.dp))
    }
}