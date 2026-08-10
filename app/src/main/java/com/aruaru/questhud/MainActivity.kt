package com.aruaru.questhud

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.aruaru.questhud.data.GoogleWorkspaceQuestGateway
import com.aruaru.questhud.state.QuestHudStore
import com.aruaru.questhud.ui.QuestHudApp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope

class MainActivity : ComponentActivity() {
    private val authorizationClient by lazy { Identity.getAuthorizationClient(this) }
    private val store by lazy { QuestHudStore(lifecycleScope, GoogleWorkspaceQuestGateway()) }

    private val authorizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        val data: Intent = activityResult.data ?: run {
            store.authorizationFailed("Google authorization was cancelled")
            return@registerForActivityResult
        }
        runCatching { authorizationClient.getAuthorizationResultFromIntent(data) }
            .onSuccess(::useAuthorization)
            .onFailure { store.authorizationFailed(it.message ?: "Google authorization failed") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        setContent {
            QuestHudApp(
                stateFlow = store.state,
                onComplete = store::complete,
                onConnectGoogle = ::requestGoogleAuthorization,
                onRewardConsumed = store::consumeReward,
            )
        }
    }

    private fun requestGoogleAuthorization() {
        store.authorizationStarted()
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(
                listOf(
                    Scope(CALENDAR_READONLY_SCOPE),
                    Scope(TASKS_SCOPE),
                ),
            )
            .build()

        authorizationClient.authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pendingIntent = result.pendingIntent
                    if (pendingIntent == null) {
                        store.authorizationFailed("Google authorization resolution is unavailable")
                    } else {
                        authorizationLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                        )
                    }
                } else {
                    useAuthorization(result)
                }
            }
            .addOnFailureListener { store.authorizationFailed(it.message ?: "Google authorization failed") }
    }

    private fun useAuthorization(result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            store.authorizationFailed("Google did not return an access token")
        } else {
            store.sync(token)
        }
    }

    private companion object {
        const val CALENDAR_READONLY_SCOPE = "https://www.googleapis.com/auth/calendar.readonly"
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks"
    }
}
