package com.aruaru.questhud

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.aruaru.questhud.data.GoogleWorkspaceQuestGateway
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.navigation.AndroidNavigationTracker
import com.aruaru.questhud.navigation.CalendarTargetResolver
import com.aruaru.questhud.reader.ReaderClip
import com.aruaru.questhud.reader.toReaderClip
import com.aruaru.questhud.state.QuestHudStore
import com.aruaru.questhud.ui.QuestHudApp
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val authorizationClient by lazy { Identity.getAuthorizationClient(this) }
    private val store by lazy { QuestHudStore(lifecycleScope, GoogleWorkspaceQuestGateway()) }
    private var compassSkinPath by mutableStateOf<String?>(null)
    private var compassSkinMessage by mutableStateOf("Default HUD frame")
    private var readerClip by mutableStateOf<ReaderClip?>(null)
    private val targetResolver by lazy { CalendarTargetResolver.create(this) }
    private val navigationTracker by lazy {
        AndroidNavigationTracker(
            context = this,
            onHeading = store::updateLiveHeading,
            onWaypoint = store::updateLiveWaypoint,
            onHeadingUnavailable = store::headingUnavailable,
            onLocationUnavailable = store::locationUnavailable,
        )
    }

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            store.locationWaitingForFix()
            navigationTracker.startLocation()
        } else {
            store.locationPermissionDenied()
        }
    }

    private val compassSkinLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            val mimeType = contentResolver.getType(uri)
            require(mimeType == "image/png") { "Choose a PNG image" }
            val target = filesDir.resolve(COMPASS_SKIN_FILE)
            contentResolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "Unable to open the selected image" }
                target.outputStream().use { output -> input.copyTo(output) }
            }
            require(target.length() <= MAX_SKIN_BYTES) { "Skin must be 10 MB or smaller" }
            val bitmap = BitmapFactory.decodeFile(target.absolutePath)
            requireNotNull(bitmap) { "The selected PNG could not be decoded" }
            require(bitmap.width >= 480 && bitmap.height >= 64) {
                "Skin must be at least 480 × 64 px"
            }
            require(bitmap.hasAlpha()) { "Use a PNG with an alpha channel" }
            compassSkinPath = target.absolutePath
            compassSkinMessage = "Custom PNG skin"
        }.onFailure { error ->
            filesDir.resolve(COMPASS_SKIN_FILE).delete()
            compassSkinMessage = "Default HUD frame"
            Toast.makeText(this, error.message ?: "Skin import failed", Toast.LENGTH_LONG).show()
        }
    }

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
        handleIncomingIntent(intent)
        filesDir.resolve(COMPASS_SKIN_FILE).takeIf { it.isFile }?.let {
            compassSkinPath = it.absolutePath
            compassSkinMessage = "Custom PNG skin"
        }
        setContent {
            QuestHudApp(
                stateFlow = store.state,
                onComplete = ::completeQuest,
                onNavigate = ::navigateToQuest,
                onCancelNavigation = ::cancelNavigation,
                onConnectGoogle = ::requestGoogleAuthorization,
                onEnableLocation = ::requestLocation,
                compassSkinPath = compassSkinPath,
                compassSkinMessage = compassSkinMessage,
                onChooseCompassSkin = { compassSkinLauncher.launch(arrayOf("image/png")) },
                onResetCompassSkin = ::resetCompassSkin,
                onRewardConsumed = store::consumeReward,
                startInReaderMode = intent.getBooleanExtra(EXTRA_START_IN_READER, false),
                readerClip = readerClip,
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        navigationTracker.startHeading()
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            store.locationWaitingForFix()
            navigationTracker.startLocation()
        }
    }

    override fun onStop() {
        navigationTracker.stopLocation()
        navigationTracker.stopHeading()
        super.onStop()
    }

    private fun resetCompassSkin() {
        filesDir.resolve(COMPASS_SKIN_FILE).delete()
        compassSkinPath = null
        compassSkinMessage = "Default HUD frame"
    }

    private fun handleIncomingIntent(incomingIntent: Intent) {
        runCatching {
            incomingIntent.toReaderClip(
                sourcePackage = callingActivity?.packageName ?: referrer?.host,
            )
        }.onSuccess { clip ->
            if (clip != null) readerClip = clip
        }.onFailure { error ->
            Toast.makeText(this, error.message ?: "Unable to open shared text", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            store.locationWaitingForFix()
            navigationTracker.startLocation()
        } else {
            store.locationPermissionRequested()
            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
        }
    }

    private fun navigateToQuest(quest: Quest) {
        val locationLabel = quest.locationLabel ?: return
        store.targetResolutionStarted(quest.id, locationLabel)
        lifecycleScope.launch {
            runCatching { targetResolver.resolve(locationLabel) }
                .onSuccess { target ->
                    requestLocation()
                    navigationTracker.selectWaypoint(quest.title, target)
                }
                .onFailure { error ->
                    store.targetResolutionFailed(error.message ?: "Event location could not be resolved")
                }
        }
    }

    private fun cancelNavigation() {
        store.navigationCancelled()
        navigationTracker.clearWaypoint()
    }

    private fun completeQuest(questId: String) {
        val wasActiveTarget = store.state.value.activeNavigationQuestId == questId
        store.complete(questId)
        if (wasActiveTarget) cancelNavigation()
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
        const val COMPASS_SKIN_FILE = "compass_skin.png"
        const val MAX_SKIN_BYTES = 10L * 1024L * 1024L
        const val CALENDAR_READONLY_SCOPE = "https://www.googleapis.com/auth/calendar.readonly"
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks"
        const val EXTRA_START_IN_READER = "com.aruaru.questhud.extra.START_IN_READER"
    }
}
