package com.example.project_pfc

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

data class UserProfileUiState(
    val uid: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = "CUSTOMER",
    val empCode: String = "",
    val vehicleModel: String = "",
    val vehiclePlate: String = "",
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

class UserProfileViewModel : ViewModel() {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()

    var uiState by mutableStateOf(UserProfileUiState())
        private set

    init {
        loadUserProfile()
    }

    // ดึงข้อมูลโปรไฟล์จาก Cloud Firestore
    fun loadUserProfile() {
        val currentUid = auth.currentUser?.uid ?: return
        uiState = uiState.copy(isLoading = true)

        firestore.collection("users").document(currentUid)
            .get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    uiState = uiState.copy(
                        uid = currentUid,
                        fullName = doc.getString("fullName") ?: "",
                        email = doc.getString("email") ?: (auth.currentUser?.email ?: ""),
                        phone = doc.getString("phone") ?: "",
                        role = doc.getString("role") ?: "CUSTOMER",
                        empCode = doc.getString("empCode") ?: "",
                        vehicleModel = doc.getString("vehicleModel") ?: "",
                        vehiclePlate = doc.getString("vehiclePlate") ?: "",
                        isLoading = false
                    )
                } else {
                    uiState = uiState.copy(
                        uid = currentUid,
                        email = auth.currentUser?.email ?: "",
                        isLoading = false
                    )
                }
            }
            .addOnFailureListener { e ->
                uiState = uiState.copy(
                    isLoading = false,
                    errorMessage = e.localizedMessage
                )
            }
    }

    // อัปเดตข้อมูลส่วนตัว (ซ่อน/อัปเดตข้อมูลรถเฉพาะเมื่อเป็น Driver)
    fun updateProfile(
        newFullName: String,
        newPhone: String,
        newVehicleModel: String = "",
        newVehiclePlate: String = "",
        onSuccess: () -> Unit
    ) {
        val currentUid = auth.currentUser?.uid ?: return
        uiState = uiState.copy(isSaving = true)

        val updateData = hashMapOf<String, Any>(
            "fullName" to newFullName.trim(),
            "phone" to newPhone.trim()
        )

        if (uiState.role.equals("DRIVER", ignoreCase = true)) {
            updateData["vehicleModel"] = newVehicleModel.trim()
            updateData["vehiclePlate"] = newVehiclePlate.trim()
        }

        firestore.collection("users").document(currentUid)
            .update(updateData)
            .addOnSuccessListener {
                uiState = uiState.copy(
                    fullName = newFullName.trim(),
                    phone = newPhone.trim(),
                    vehicleModel = newVehicleModel.trim(),
                    vehiclePlate = newVehiclePlate.trim(),
                    isSaving = false
                )
                onSuccess()
            }
            .addOnFailureListener { e ->
                uiState = uiState.copy(
                    isSaving = false,
                    errorMessage = e.localizedMessage
                )
            }
    }

    // ออกจากระบบ
    fun logout(onLogoutSuccess: () -> Unit) {
        auth.signOut()
        onLogoutSuccess()
    }
}