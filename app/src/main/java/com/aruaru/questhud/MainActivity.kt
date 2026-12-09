package com.aruaru.questhud

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.aruaru.questhud.conversation.AndroidSpeechRecognizerFactory
import com.aruaru.questhud.conversation.ConversationModeCoordinator
import com.aruaru.questhud.conversation.ConversationSpeechEnvironment
import com.aruaru.questhud.conversation.ExperienceMode
import com.aruaru.questhud.data.demoQuestTitleRes
import com.aruaru.questhud.model.Quest
import com.aruaru.questhud.model.QuestIdentity
import com.aruaru.questhud.model.identity
import com.aruaru.questhud.navigation.AndroidNavigationTracker
import com.aruaru.questhud.navigation.CalendarTargetResolver
import com.aruaru.questhud.navigation.HeadingRouter
import com.aruaru.questhud.navigation.LatestNavigationResolution
import com.aruaru.questhud.reader.ReaderClipInbox
import com.aruaru.questhud.reader.ReaderClipShareActivity
import com.aruaru.questhud.skin.CompassSkinImportException
import com.aruaru.questhud.skin.CompassSkinImporter
import com.aruaru.questhud.skin.CompassSkinMutationSequence
import com.aruaru.questhud.skin.CompassSkinPolicy
import com.aruaru.questhud.state.QuestHudViewModel
import com.aruaru.questhud.ui.AppLocales
import com.aruaru.questhud.ui.QuestHudApp
import com.aruaru.questhud.ui.UiText
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val authorizationClient by lazy { Identity.getAuthorizationClient(this) }
    private val hudViewModel by lazy { ViewModelProvider(this)[QuestHudViewModel::class.java] }
    private val store get() = hudViewModel.store
    private val experienceCoordinator = ConversationModeCoordinator()
    private val speechRecognizerFactory by lazy { AndroidSpeechRecognizerFactory(this) }
    private val conversationSpeechEnvironment by lazy {
        ConversationSpeechEnvironment(
            capability = speechRecognizerFactory.capability(),
            createRecognizer = speechRecognizerFactory::create,
            isMicrophonePermissionGranted = ::isMicrophonePermissionGranted,
            requestMicrophonePermission = ::requestMicrophonePermission,
            shouldShowMicrophoneRationale = {
                shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
            },
            openAppSettings = ::openAppSettings,
        )
    }
    private var pendingMicrophonePermissionResult: ((Boolean) -> Unit)? = null
    private var compassSkinPath by mutableStateOf<String?>(null)
    private var compassSkinRevision by mutableLongStateOf(0L)
    private var compassSkinMessageRes by mutableIntStateOf(R.string.skin_default)
    private val compassSkinImporter by lazy { CompassSkinImporter(contentResolver, filesDir) }
    private val compassSkinMutationMutex = Mutex()
    private val compassSkinMutations = CompassSkinMutationSequence()
    private val targetResolver by lazy { CalendarTargetResolver.create(this) }
    private val targetResolution = LatestNavigationResolution()
    private var targetResolutionJob: Job? = null
    // Head yaw from the glasses (when the spatial HUD has head tracking) drives the compass;
    // the rotation-vector sensor only aligns it to north or stands in without head pose.
    private val headingRouter by lazy {
        HeadingRouter { degrees, fromHead -> store.updateLiveHeading(degrees, fromHead) }
    }
    private val navigationTracker by lazy {
        AndroidNavigationTracker(
            context = this,
            onHeading = headingRouter::onSensorHeading,
            onDeclination = headingRouter::setDeclination,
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

    private val microphonePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        pendingMicrophonePermissionResult?.also { callback ->
            pendingMicrophonePermissionResult = null
            callback(granted)
        }
    }

    private val compassSkinLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val mutation = compassSkinMutations.begin()
        lifecycleScope.launch {
            try {
                val target = compassSkinMutationMutex.withLock {
                    withContext(Dispatchers.IO) { compassSkinImporter.import(uri) }
                }
                if (compassSkinMutations.isLatest(mutation)) {
                    compassSkinPath = target.absolutePath
                    compassSkinRevision++
                    compassSkinMessageRes = R.string.skin_custom
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (compassSkinMutations.isLatest(mutation)) {
                    Toast.makeText(
                        this@MainActivity,
                        getString((error as? CompassSkinImportException)?.messageRes ?: R.string.skin_import_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private val authorizationLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        val data: Intent = activityResult.data ?: run {
            store.authorizationFailed(UiText.of(R.string.auth_cancelled))
            return@registerForActivityResult
        }
        runCatching { authorizationClient.getAuthorizationResultFromIntent(data) }
            .onSuccess(::useAuthorization)
            .onFailure { store.authorizationFailed(it.failureText(R.string.auth_failed)) }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppLocales.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawableResource(android.R.color.transparent)
        if (intent.getBooleanExtra(EXTRA_START_IN_READER, false)) experienceCoordinator.openReader()
        handleIncomingIntent(intent)
        filesDir.resolve(COMPASS_SKIN_FILE).takeIf { it.isFile }?.let {
            compassSkinPath = it.absolutePath
            compassSkinRevision = it.lastModified()
            compassSkinMessageRes = R.string.skin_custom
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
                compassSkinRevision = compassSkinRevision,
                compassSkinMessage = stringResource(compassSkinMessageRes),
                onChooseCompassSkin = { compassSkinLauncher.launch(arrayOf("image/png")) },
                onResetCompassSkin = ::resetCompassSkin,
                onRewardConsumed = store::consumeReward,
                experienceCoordinator = experienceCoordinator,
                speechEnvironment = conversationSpeechEnvironment,
                sourceWorkspace = hudViewModel.sourceReview,
                headingRouter = headingRouter,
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
        hudViewModel.sourceReview.flushInput()
        experienceCoordinator.onHostStopped()
        if (cancelPendingTargetResolution()) {
            navigationTracker.clearWaypoint()
            store.navigationCancelled()
        }
        navigationTracker.stopLocation()
        navigationTracker.stopHeading()
        super.onStop()
    }

    private fun resetCompassSkin() {
        val mutation = compassSkinMutations.begin()
        val target = filesDir.resolve(COMPASS_SKIN_FILE)
        compassSkinPath = null
        compassSkinRevision++
        compassSkinMessageRes = R.string.skin_default
        lifecycleScope.launch {
            try {
                compassSkinMutationMutex.withLock {
                    withContext(Dispatchers.IO) {
                        if (target.exists() && !target.delete()) {
                            error("Unable to reset the custom skin")
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                if (compassSkinMutations.isLatest(mutation) && target.isFile) {
                    compassSkinPath = target.absolutePath
                    compassSkinRevision++
                    compassSkinMessageRes = R.string.skin_custom
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.skin_reset_failed),
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    private fun handleIncomingIntent(incomingIntent: Intent) {
        if (incomingIntent.action == ReaderClipShareActivity.ACTION_OPEN_PENDING_CLIP) {
            ReaderClipInbox.take()?.let(experienceCoordinator::offerReaderClip)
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

    private fun isMicrophonePermissionGranted(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestMicrophonePermission(onResult: (Boolean) -> Unit) {
        if (isMicrophonePermissionGranted()) {
            onResult(true)
            return
        }
        pendingMicrophonePermissionResult?.invoke(false)
        pendingMicrophonePermissionResult = { granted ->
            val conversationIsVisible =
                experienceCoordinator.state.value.mode == ExperienceMode.CONVERSATION
            val hostIsForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
            onResult(granted && conversationIsVisible && hostIsForeground)
        }
        microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null),
            ),
        )
    }

    private fun navigateToQuest(quest: Quest) {
        val locationLabel = quest.locationLabel ?: return
        targetResolutionJob?.cancel()
        val requestId = targetResolution.begin()
        // Discard the previous live target before resolving a replacement. Otherwise a late
        // location callback can revive that stale waypoint when the new resolution fails.
        navigationTracker.clearWaypoint()
        store.targetResolutionStarted(quest.identity, locationLabel)
        targetResolutionJob = lifecycleScope.launch {
            try {
                val target = targetResolver.resolve(locationLabel)
                if (!targetResolution.isCurrent(requestId)) return@launch
                requestLocation()
                if (targetResolution.isCurrent(requestId)) {
                    navigationTracker.selectWaypoint(demoQuestTitleRes(quest)?.let(::getString) ?: quest.title, target)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                if (targetResolution.isCurrent(requestId)) {
                    store.targetResolutionFailed(error.failureText(R.string.nav_resolve_failed))
                }
            } finally {
                targetResolution.finish(requestId)
            }
        }
    }

    private fun cancelNavigation() {
        cancelPendingTargetResolution()
        navigationTracker.clearWaypoint()
        store.navigationCancelled()
    }

    private fun cancelPendingTargetResolution(): Boolean {
        val hadPendingResolution = targetResolution.cancel()
        targetResolutionJob?.cancel()
        targetResolutionJob = null
        return hadPendingResolution
    }

    private fun completeQuest(identity: QuestIdentity) {
        val wasActiveTarget = store.state.value.activeNavigationQuestIdentity == identity
        store.complete(identity)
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
                        store.authorizationFailed(UiText.of(R.string.auth_resolution_unavailable))
                    } else {
                        authorizationLauncher.launch(
                            IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                        )
                    }
                } else {
                    useAuthorization(result)
                }
            }
            .addOnFailureListener { store.authorizationFailed(it.failureText(R.string.auth_failed)) }
    }

    private fun useAuthorization(result: AuthorizationResult) {
        val token = result.accessToken
        if (token.isNullOrBlank()) {
            store.authorizationFailed(UiText.of(R.string.auth_no_token))
        } else {
            store.sync(token)
        }
    }

    /** Platform error text when present, otherwise a localized fallback. */
    private fun Throwable.failureText(fallback: Int): UiText =
        message?.trim()?.takeIf(String::isNotEmpty)?.let(UiText::Raw) ?: UiText.of(fallback)

    private companion object {
        const val COMPASS_SKIN_FILE = CompassSkinPolicy.FILE_NAME
        const val CALENDAR_READONLY_SCOPE = "https://www.googleapis.com/auth/calendar.readonly"
        const val TASKS_SCOPE = "https://www.googleapis.com/auth/tasks"
        const val EXTRA_START_IN_READER = "com.aruaru.questhud.extra.START_IN_READER"
    }
}
