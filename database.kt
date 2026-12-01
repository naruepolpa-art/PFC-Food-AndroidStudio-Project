package com.example.project_pfc

import android.content.Context

import android.app.Activity

import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.OAuthProvider

import com.google.firebase.firestore.FirebaseFirestore

fun launchGoogleWebSignIn(
    context: Context,
    onSuccess: (String) -> Unit, // คืนค่า role กลับไปเพื่อนำไปเปลี่ยนหน้า
    onError: (String) -> Unit
) {
    val auth = FirebaseAuth.getInstance()
    val db = FirebaseFirestore.getInstance()

    val provider = OAuthProvider.newBuilder("google.com")
    provider.addCustomParameter("prompt", "select_account")

    val activity = context as? Activity
    if (activity != null) {
        auth.startActivityForSignInWithProvider(activity, provider.build())
            .addOnSuccessListener { authResult ->
                val user = authResult.user
                if (user != null) {
                    val uid = user.uid
                    val email = user.email ?: ""
                    val displayName = user.displayName ?: email.substringBefore("@")

                    val userRef = db.collection("users").document(uid)

                    userRef.get().addOnSuccessListener { document ->
                        if (!document.exists()) {
                            // หากเป็นผู้ใช้ใหม่ ให้สร้างเอกสารพร้อมโครงสร้างข้อมูล
                            val userData = hashMapOf(
                                "uid" to uid,
                                "fullName" to displayName.ifBlank { null },
                                "email" to email.trim(),
                                "phone" to null,               // ให้เป็น null ไว้ก่อน
                                "role" to "CUSTOMER",         // กำหนด role เป็น CUSTOMER
                                "createdAt" to System.currentTimeMillis()
                            )

                            userRef.set(userData)
                                .addOnSuccessListener {
                                    Toast.makeText(context, "เข้าสู่ระบบด้วย Google สำเร็จ!", Toast.LENGTH_SHORT).show()
                                    onSuccess("CUSTOMER")
                                }
                                .addOnFailureListener { e ->
                                    onError("บันทึกข้อมูลผู้ใช้ไม่สำเร็จ: ${e.localizedMessage}")
                                }
                        } else {
                            // หากมีเอกสารอยู่แล้ว ให้ใช้ role เดิม
                            val existingRole = document.getString("role") ?: "CUSTOMER"
                            Toast.makeText(context, "เข้าสู่ระบบด้วย Google สำเร็จ!", Toast.LENGTH_SHORT).show()
                            onSuccess(existingRole)
                        }
                    }.addOnFailureListener { e ->
                        onError("ดึงข้อมูลผู้ใช้ไม่สำเร็จ: ${e.localizedMessage}")
                    }
                } else {
                    onError("ไม่พบข้อมูลผู้ใช้งาน")
                }
            }
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "เกิดข้อผิดพลาดในการล็อกอิน")
            }
    } else {
        onError("Context ไม่ถูกต้อง")
    }
}

data class MenuItem(
    val menuId: String = "",
    val name: String = "",
    val description: String = "",
    val price: Double = 0.0,
    val originalPrice: Double? = null,
    val imageUrl: String = "",
    val status: String = "AVAILABLE", // AVAILABLE, OUT_OF_STOCK, HIDDEN
    val isPromotion: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class ComplaintModel(
    val complaintId: String = "",
    val orderId: String = "",
    val userId: String = "",
    val userName: String = "ผู้ใช้งาน",
    val userRole: String = "CUSTOMER", // CUSTOMER, DRIVER, KITCHEN, MANAGER ฯลฯ
    val empCode: String = "", // เช่น EMP-102 สำหรับพนักงาน
    val issueType: String = "ข้อผิดพลาดจากครัว",
    val title: String = "",
    val menuName: String = "",
    val status: String = "OPEN", // OPEN, CLOSED
    val createdAt: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val messageId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "ADMIN",
    val text: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

