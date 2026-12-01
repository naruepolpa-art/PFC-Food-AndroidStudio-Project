package com.example.project_pfc

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier

import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

import com.example.project_pfc.ui.theme.Project_PFCTheme
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            Project_PFCTheme {
                MyAppNavigation()
            }
        }
    }
}

@Composable
fun MyAppNavigation() {
    val navController = rememberNavController()
    val auth = remember { FirebaseAuth.getInstance() }
    val firestore = remember { FirebaseFirestore.getInstance() }

    // ฟังก์ชันช่วยจัดการสลับหน้าแบบ Bottom Navigation ไม่ให้ Stack ซ้อนทับกันมั่ว
    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.startDestinationId) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    NavHost(
        navController = navController,
        startDestination = "login",
        modifier = Modifier.fillMaxSize()
    ) {
        composable("login") {
            LoginScreen(
                onLoginSuccess = { _ ->
                    val uid = auth.currentUser?.uid
                    if (uid != null) {
                        firestore.collection("users").document(uid).get()
                            .addOnSuccessListener { document ->
                                val userRole = document.getString("role") ?: "CUSTOMER"
                                val targetRoute = when (userRole.uppercase()) {
                                    "ADMIN" -> "admin_home"
                                    "MANAGER" -> "manager_home"
                                    "DRIVER" -> "driver_home"
                                    "KITCHEN" -> "kitchen_home"
                                    else -> "customer_home"
                                }
                                navController.navigate(targetRoute) {
                                    popUpTo("login") { inclusive = true }
                                }
                            }
                            .addOnFailureListener {
                                navController.navigate("customer_home") {
                                    popUpTo("login") { inclusive = true }
                                }
                            }
                    } else {
                        navController.navigate("customer_home") {
                            popUpTo("login") { inclusive = true }
                        }
                    }
                },
                onNavigateToRegister = { navController.navigate("register") },
                onNavigateToStaffRegister = { navController.navigate("staff_register") },
                onNavigateToDiveryRegister = { navController.navigate("Delivery_register") }
            )
        }

        // --- หน้าของแต่ละ Role (ใช้ฟังก์ชัน navigateToTab ควบคุมการสลับแท็บ) ---

        composable("customer_home") {
            CustomerHomeScreen(
                onNavigateToOrders = { navigateToTab("customer_order_status") },
                onNavigateToProfile = { navigateToTab("profile") },
                onNavigateToContact = { navController.navigate("universal_complaint") }
            )
        }

        composable("customer_order_status") {
            CustomerOrderStatusScreen(
                onNavigateToMenu = { navigateToTab("customer_home") },
                onNavigateToProfile = { navigateToTab("profile") },
                onNavigateToContact = { navController.navigate("universal_complaint") }
            )
        }

        composable("admin_home") {
            AdminIngredientsScreen(
                onNavigateToComplaints = { navigateToTab("admin_complaints") },
                onNavigateToProfile = { navigateToTab("profile") },
                onNavigateToContact = { navController.navigate("staff_manager_complaint") }
            )
        }

        composable("manager_home") {
            ManagerHomeScreen(
                onNavigateToContact = { navController.navigate("universal_complaint") },
                onNavigateToComplaints = { navigateToTab("manager_complaint_screen") },
                onNavigateToProfile = { navigateToTab("profile") }
            )
        }

        composable("driver_home") {
            DriverHomeScreen(
                onNavigateToProfile = { navigateToTab("profile") },
                onNavigateToContact = { navController.navigate("universal_complaint") }
            )
        }

        composable("kitchen_home") {
            KitchenHomeScreen(
                onNavigateToProfile = { navigateToTab("profile") },
                onNavigateToContact = { navController.navigate("universal_complaint") }
            )
        }

        // --- หน้าโปรไฟล์อเนกประสงค์ (ใช้ร่วมกันทุก Role) ---
        composable("profile") {
            UniversalProfileScreen(
                onNavigateToHome = { navController.popBackStack() },
                onNavigateToIngredients = { navigateToTab("admin_home") },
                onNavigateToAdminComplaints = { navigateToTab("admin_complaints") },
                onNavigateToComplaints = { navigateToTab("manager_complaint_screen") },
                onLogout = {
                    navController.navigate("login") {
                        popUpTo(0) { inclusive = true }
                    }
                }
            )
        }

        // --- หน้าสมัครสมาชิกต่างๆ ---
        composable("register") {
            RegisterScreen(
                onBack = { navController.popBackStack() },
                onRegisterSuccess = { navController.navigate("login") }
            )
        }

        composable("staff_register") {
            StaffRegisterScreen(
                onBack = { navController.popBackStack() },
                onRegisterSuccess = {
                    navController.navigate("login") {
                        popUpTo("staff_register") { inclusive = true }
                    }
                }
            )
        }

        composable("Delivery_register") {
            DeliveryRegisterScreen(
                onBack = { navController.popBackStack() },
                onRegisterSuccess = {
                    navController.navigate("login") {
                        popUpTo("Delivery_register") { inclusive = true }
                    }
                }
            )
        }

        // --- หน้าจอคำร้องต่างๆ ---
        composable("universal_complaint") {
            UniversalComplaintScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("manager_complaint_screen") {
            ManagerComplaintScreen(
                onNavigateToHome = {
                    navController.navigate("manager_home") {
                        popUpTo("manager_home") { inclusive = true }
                    }
                },
                onNavigateToProfile = {
                    navigateToTab("profile")
                }
            )
        }

        composable("staff_manager_complaint") {
            StaffManagerComplaintScreen(
                onBack = { navController.popBackStack() }
            )
        }

        composable("admin_complaints") {
            AdminHomeScreen(
                onNavigateToIngredients = { navigateToTab("admin_home") },
                onNavigateToProfile = { navigateToTab("profile") },
                onNavigateToContact = { navController.navigate("staff_manager_complaint") }
            )
        }
    }
}