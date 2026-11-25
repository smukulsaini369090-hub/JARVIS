package com.maxai.jarvis.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Splash : Route

    @Serializable
    data object Chat : Route

    @Serializable
    data object Settings : Route
    
    @Serializable
    data object Help : Route

    @Serializable
    data object ReportIssue : Route

    @Serializable
    data object Login : Route

    @Serializable
    data object Signup : Route

    @Serializable
    data object CommandsLibrary : Route

    @Serializable
    data object GeminiSetup : Route

    @Serializable
    data object PersonalDetails : Route

    @Serializable
    data object Suggestions : Route

    @Serializable
    data object KnowledgeBase : Route

    @Serializable
    data object Profile : Route

    @Serializable
    data object EvalDashboard : Route

    @Serializable
    data object PrivacyPolicy : Route

    @Serializable
    data object TermsOfService : Route
}

