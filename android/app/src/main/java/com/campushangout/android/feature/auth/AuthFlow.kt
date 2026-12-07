package com.campushangout.android.feature.auth

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.campushangout.android.feature.legal.LegalDocument
import com.campushangout.android.feature.legal.LegalDocumentScreen
import kotlinx.serialization.Serializable

@Serializable
internal data object LoginRoute

@Serializable
internal data object SignupRoute

/** [document] is a [LegalDocument] name. */
@Serializable
internal data class AuthLegalRoute(val document: String)

/** Screens for people who are not logged in: login, create account and the documents it asks to agree to. */
@Composable
fun AuthFlow() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = LoginRoute) {
        composable<LoginRoute> {
            LoginScreen(onCreateAccount = { navController.navigate(SignupRoute) })
        }
        composable<SignupRoute> {
            SignupScreen(
                onBack = { navController.popBackStack() },
                onOpenDocument = { navController.navigate(AuthLegalRoute(it.name)) },
            )
        }
        composable<AuthLegalRoute> { entry ->
            LegalDocumentScreen(
                document = LegalDocument.valueOf(entry.toRoute<AuthLegalRoute>().document),
                onBack = { navController.popBackStack() },
            )
        }
    }
}
