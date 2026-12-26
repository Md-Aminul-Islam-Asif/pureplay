package com.pureplay.auth

import android.app.Activity
import android.content.Intent
import android.content.IntentSender
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.tasks.await

/** Google Play services owns the grant. No passwords, cookies or tokens are written to disk. */
class GoogleAccess(activity: Activity) {
    private val client = Identity.getAuthorizationClient(activity)
    private val request = AuthorizationRequest.builder()
        .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/youtube.readonly")))
        .build()

    sealed interface Result {
        data class Consent(val sender: IntentSender) : Result
        class Granted(val accessToken: String) : Result
    }

    suspend fun connect() = decode(client.authorize(request).await())
    fun finish(data: Intent?) = decode(client.getAuthorizationResultFromIntent(data))
    private fun decode(result: AuthorizationResult): Result =
        if (result.hasResolution()) Result.Consent(requireNotNull(result.pendingIntent).intentSender)
        else Result.Granted(requireNotNull(result.accessToken))
}
