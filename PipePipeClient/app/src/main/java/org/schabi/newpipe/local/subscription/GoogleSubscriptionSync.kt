package org.schabi.newpipe.local.subscription

import android.accounts.Account
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.lifecycle.MutableLiveData
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.R
import java.io.IOException
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/** Main-thread coordinator. A silent launch never opens a consent screen. */
object GoogleSubscriptionSync {
    private const val READ = "https://www.googleapis.com/auth/youtube.readonly"
    private const val TIMEOUT = 25L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var work: Job? = null
    private var lastAttempt = -1L
    private val scopes get() = listOf(Scope(READ))

    internal data class Prompt(val account: String, val request: PendingIntent)
    internal val prompt = MutableLiveData<Prompt?>()
    internal val status = MutableLiveData(0)
    internal val busy get() = status.value == R.string.hy_sub_working ||
        status.value == R.string.hy_sub_removing

    @JvmStatic fun onLaunch(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis()
        GoogleSubscriptions.expire(app, now)
        if (!GoogleSubscriptions.due(app, now) || busy || prompt.value != null) return
        if (lastAttempt >= 0 && SystemClock.elapsedRealtime() - lastAttempt < 15 * 60_000L) return
        sync(app, GoogleSubscriptions.account(app), false)
    }

    internal fun sync(context: Context, name: String, interactive: Boolean, result: Intent? = null) {
        if (busy || name.isBlank()) return
        val app = context.applicationContext
        val current = GoogleSubscriptions.account(app)
        if (current.isNotBlank() && name != current) return
        prompt.value = null
        lastAttempt = SystemClock.elapsedRealtime()
        status.value = R.string.hy_sub_working
        work = scope.launch {
            try {
                val resultOrPrompt = runInterruptible(Dispatchers.IO) {
                    if (GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(app) != 0) {
                        return@runInterruptible null
                    }
                    val client = Identity.getAuthorizationClient(app)
                    if (result != null) client.getAuthorizationResultFromIntent(result)
                    else Tasks.await(client.authorize(AuthorizationRequest.builder()
                        .setAccount(Account(name, "com.google"))
                        .setRequestedScopes(scopes)
                        .build()), TIMEOUT, TimeUnit.SECONDS)
                }
                if (resultOrPrompt == null) {
                    status.value = R.string.hy_sub_play_services
                    return@launch
                }
                if (resultOrPrompt.hasResolution()) {
                    GoogleSubscriptions.requireConsent(app)
                    status.value = R.string.hy_sub_approval
                    if (interactive && result == null) {
                        resultOrPrompt.pendingIntent?.let { prompt.value = Prompt(name, it) }
                    }
                    return@launch
                }
                load(app, name, resultOrPrompt)
                status.value = 0
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val failure = if (e is ExecutionException) e.cause else e
                if (failure is YouTubeSubscriptionsApi.Failure && failure.status == 401) {
                    GoogleSubscriptions.requireConsent(app)
                }
                status.value = errorMessage(failure)
            }
        }
    }

    private suspend fun load(app: Context, name: String, authorization: AuthorizationResult) {
        val token = authorization.accessToken
        if (token.isNullOrBlank() || READ !in authorization.grantedScopes) {
            GoogleSubscriptions.requireConsent(app)
            throw SecurityException()
        }
        GoogleSubscriptions.connect(app, name)
        val (json, count) = runInterruptible(Dispatchers.IO) {
            try {
                val channels = YouTubeSubscriptionsApi.fetch(token)
                GoogleSubscriptions.encode(channels) to channels.size
            } catch (e: YouTubeSubscriptionsApi.Failure) {
                if (e.status == 401) {
                    Identity.getAuthorizationClient(app).clearToken(
                        ClearTokenRequest.builder().setToken(token).build())
                }
                throw e
            }
        }
        // Cancellation while the request is in flight must never restore a disconnected account.
        if (GoogleSubscriptions.account(app) == name) {
            GoogleSubscriptions.save(app, json, count, System.currentTimeMillis())
        }
    }

    internal fun disconnect(context: Context) {
        val app = context.applicationContext
        val name = GoogleSubscriptions.account(app)
        work?.cancel()
        prompt.value = null
        GoogleSubscriptions.disconnect(app)
        status.value = R.string.hy_sub_removing
        work = scope.launch {
            try {
                if (name.isNotBlank()) runInterruptible(Dispatchers.IO) {
                    val request = RevokeAccessRequest.builder()
                        .setAccount(Account(name, "com.google"))
                        .setScopes(scopes).build()
                    Tasks.await(Identity.getAuthorizationClient(app).revokeAccess(request),
                        TIMEOUT, TimeUnit.SECONDS)
                }
                status.value = 0
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status.value = R.string.hy_sub_revoke_error
            }
        }
    }

    internal fun errorMessage(error: Throwable?): Int = when (error) {
        is YouTubeSubscriptionsApi.Failure -> when {
            error.quota -> R.string.hy_sub_quota
            error.status == 401 -> R.string.hy_sub_approval
            error.status == 403 -> R.string.hy_sub_denied
            error.status == 0 -> R.string.hy_sub_incomplete
            else -> R.string.hy_sub_network
        }
        is ApiException -> when (error.statusCode) {
            7, 15 -> R.string.hy_sub_network
            10 -> R.string.hy_sub_config
            16, 12501 -> R.string.hy_sub_cancelled
            else -> R.string.hy_sub_auth_error
        }
        is IOException, is TimeoutException -> R.string.hy_sub_network
        is SecurityException -> R.string.hy_sub_approval
        else -> R.string.hy_sub_auth_error
    }
}
