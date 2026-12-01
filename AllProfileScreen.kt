package com.example.project_pfc

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniversalProfileScreen(
    profileViewModel: UserProfileViewModel = viewModel(),
    onNavigateToHome: () -> Unit = {},
    onNavigateToOrders: () -> Unit = {},
    onNavigateToComplaints: () -> Unit = {},
    onNavigateToAdminComplaints: () -> Unit = {},
    onNavigateToIngredients: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    val context = LocalContext.current
    val uiState = profileViewModel.uiState

    // State ควบคุม Dialog แก้ไขข้อมูลส่วนตัว
    var showEditDialog by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var editPhone by remember { mutableStateOf("") }
    var editVehicleModel by remember { mutableStateOf("") }
    var editVehiclePlate by remember { mutableStateOf("") }

    val isDriver = uiState.role.equals("DRIVER", ignoreCase = true)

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
                            modifier = Modifier.size(42.dp), // ปรับขนาดตามต้องการได้เลยครับ
                            contentScale = ContentScale.Fit
                        )

                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(text = "โปรไฟล์ผู้ใช้งาน", fontSize = 11.sp, color = Color.Gray)
                            Text(
                                text = uiState.fullName.ifBlank { "ผู้ใช้งานระบบ" },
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
            NavigationBar(containerColor = Color.White, tonalElevation = 8.dp) {
                when (uiState.role.uppercase()) {
                    "CUSTOMER" -> {
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToHome() },
                            icon = { Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("เมนู", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToOrders() },
                            icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("สถานะการสั่งซื้อ", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = true,
                            onClick = { },
                            icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                            label = { Text("โปรไฟล์", color = Color(0xFFDC2626), fontSize = 12.sp) }
                        )
                    }
                    "MANAGER" -> {
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToHome() }, // กลับไปหน้าจัดการเมนูของผู้จัดการ
                            icon = { Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("แก้ไขเมนู", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToComplaints() }, // ไปหน้ารับเรื่องร้องเรียนของผู้จัดการ
                            icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("รับเรื่องร้องเรียน", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = true,
                            onClick = { },
                            icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                            label = { Text("โปรไฟล์", color = Color(0xFFDC2626), fontSize = 12.sp) }
                        )
                    }

                    "KITCHEN" -> {
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToHome() },
                            icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("ออเดอร์", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = true,
                            onClick = { },
                            icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                            label = { Text("โปรไฟล์", color = Color(0xFFDC2626), fontSize = 12.sp) }
                        )
                    }

                    "ADMIN" -> {
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToHome() }, // ถ้าหน้าหลักของแอดมินคือคลังวัตถุดิบ
                            icon = { Icon(painter = painterResource(id = R.drawable.person_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("คลังวัตถุดิบ", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToAdminComplaints() }, // ไปหน้ารับคำร้องเรียน
                            icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("รับคำร้องเรียน", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = true,
                            onClick = { },
                            icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                            label = { Text("โปรไฟล์", color = Color(0xFFDC2626), fontSize = 12.sp) }
                        )
                    }
                    else -> {
                        NavigationBarItem(
                            selected = false,
                            onClick = { onNavigateToHome() },
                            icon = { Icon(painter = painterResource(id = R.drawable.mail_24px), contentDescription = null, tint = Color.Gray) },
                            label = { Text("หน้าหลัก", color = Color.Gray, fontSize = 12.sp) }
                        )
                        NavigationBarItem(
                            selected = true,
                            onClick = { },
                            icon = { Icon(painter = painterResource(id = R.drawable.account_circle_24px), contentDescription = null, tint = Color(0xFFDC2626)) },
                            label = { Text("โปรไฟล์", color = Color(0xFFDC2626), fontSize = 12.sp) }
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
                .padding(paddingValues),
            contentAlignment = Alignment.Center
        ) {
            if (uiState.isLoading) {
                CircularProgressIndicator(color = Color(0xFFDC2626))
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(modifier = Modifier.height(20.dp))

                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFFEE2E2),
                        modifier = Modifier.size(90.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = when (uiState.role.uppercase()) {
                                    "DRIVER" -> "🛵"
                                    "KITCHEN" -> "🍳"
                                    "ADMIN" -> "👑"
                                    "MANAGER" -> "📊"
                                    else -> "🧑‍💻"
                                },
                                fontSize = 42.sp
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = uiState.fullName.ifBlank { "ไม่ระบุชื่อ" },
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111827)
                    )

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Text(
                            text = "บทบาท: ${uiState.role.uppercase()}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1D4ED8),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    // การ์ดแสดงข้อมูลบัญชี
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(text = "📋 ข้อมูลบัญชีผู้ใช้", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF111827))
                            Spacer(modifier = Modifier.height(12.dp))

                            ProfileInfoRow(label = "อีเมลระบบ", value = uiState.email.ifBlank { "-" })
                            Divider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFF1F5F9))

                            ProfileInfoRow(label = "เบอร์โทรศัพท์", value = uiState.phone.ifBlank { "ยังไม่ได้ระบุเบอร์โทร" })

                            if (uiState.empCode.isNotBlank()) {
                                Divider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFF1F5F9))
                                ProfileInfoRow(label = "รหัสพนักงาน (Emp Code)", value = uiState.empCode)
                            }

                            // 🟢 ซ่อนช่องรถอัตโนมัติหากไม่ใช่ Driver
                            if (isDriver) {
                                Divider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFF1F5F9))
                                ProfileInfoRow(label = "รุ่นรถ (Vehicle)", value = uiState.vehicleModel.ifBlank { "ไม่มีข้อมูล" })
                                Divider(modifier = Modifier.padding(vertical = 8.dp), color = Color(0xFFF1F5F9))
                                ProfileInfoRow(label = "ทะเบียนรถ (Plate)", value = uiState.vehiclePlate.ifBlank { "ไม่มีข้อมูล" })
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    OutlinedButton(
                        onClick = {
                            editName = uiState.fullName
                            editPhone = uiState.phone
                            editVehicleModel = uiState.vehicleModel
                            editVehiclePlate = uiState.vehiclePlate
                            showEditDialog = true
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626))
                    ) {
                        Text(text = "✏️ แก้ไขข้อมูลส่วนตัว", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    Button(
                        onClick = {
                            profileViewModel.logout {
                                onLogout()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Text(text = "↪ ออกจากระบบ", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Text(text = "เวอร์ชันแอปพลิเคชัน 1.0.0Beta (PFC Official)", fontSize = 11.sp, color = Color.Gray)
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }

        // Dialog แก้ไขข้อมูลส่วนตัว
        if (showEditDialog) {
            AlertDialog(
                onDismissRequest = { showEditDialog = false },
                title = {
                    Text(text = "✏️ แก้ไขข้อมูลส่วนตัว", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        Text(text = "ชื่อ - นามสกุล", fontSize = 13.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = editName,
                            onValueChange = { editName = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Text(text = "เบอร์โทรศัพท์", fontSize = 13.sp, color = Color.Gray)
                        Spacer(modifier = Modifier.height(4.dp))
                        OutlinedTextField(
                            value = editPhone,
                            onValueChange = { editPhone = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true
                        )

                        if (isDriver) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(text = "รุ่นรถ (Vehicle Model)", fontSize = 13.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = editVehicleModel,
                                onValueChange = { editVehicleModel = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(text = "ทะเบียนรถ (Vehicle Plate)", fontSize = 13.sp, color = Color.Gray)
                            Spacer(modifier = Modifier.height(4.dp))
                            OutlinedTextField(
                                value = editVehiclePlate,
                                onValueChange = { editVehiclePlate = it },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            profileViewModel.updateProfile(
                                newFullName = editName,
                                newPhone = editPhone,
                                newVehicleModel = editVehicleModel,
                                newVehiclePlate = editVehiclePlate
                            ) {
                                showEditDialog = false
                                Toast.makeText(context, "บันทึกข้อมูลสำเร็จ!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        enabled = !uiState.isSaving
                    ) {
                        if (uiState.isSaving) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp))
                        } else {
                            Text(text = "บันทึก", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showEditDialog = false }) {
                        Text(text = "ยกเลิก", color = Color.Gray)
                    }
                }
            )
        }
    }
}

@Composable
fun ProfileInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = Color.Gray)
        Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = Color(0xFF111827))
    }
}