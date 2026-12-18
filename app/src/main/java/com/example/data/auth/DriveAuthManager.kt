package com.example.data.auth

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import java.security.MessageDigest
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object DriveTokenStore {
    private val _accessToken = MutableStateFlow<String?>(null)
    val accessToken: StateFlow<String?> = _accessToken.asStateFlow()

    fun updateToken(token: String?) {
        _accessToken.value = token?.takeIf { it.isNotBlank() }
    }

    fun clear() {
        _accessToken.value = null
    }
}

sealed interface DriveAuthResult {
    data class Authorized(val accessToken: String) : DriveAuthResult
    data class NeedsConsent(val pendingIntent: PendingIntent) : DriveAuthResult
    data class Error(val message: String) : DriveAuthResult
}

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object DriveAuthManager {
    private const val TAG = "DriveAuth"
    const val DRIVE_READONLY_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
    const val DRIVE_FULL_SCOPE = "https://www.googleapis.com/auth/drive"

    private fun resolveWebClientId(context: Context): String? {
        return runCatching {
            context.getString(R.string.default_web_client_id)
        }.getOrNull()?.takeIf { it.isNotBlank() }
    }

    suspend fun attemptAutoSignIn(context: Context): Boolean {
        if (Firebase.auth.currentUser != null) return true
        val activity = context.findActivity() ?: return false
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            Log.w(TAG, "Missing default_web_client_id")
            return false
        }
        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()
        return try {
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun signInInteractive(context: Context): Result<Unit> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to launch Google Sign-In without an Activity context"))
        val clientId = resolveWebClientId(context)
            ?: return Result.failure(
                IllegalStateException("Google Sign-In configuration missing (google-services.json required)")
            )
        val credentialManager = CredentialManager.create(context)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()
        return try {
            val result = credentialManager.getCredential(activity, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                Result.success(Unit)
            } else {
                Result.failure(IllegalStateException("Unexpected credential type returned by Google Sign-In."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    suspend fun createLegacyGoogleSignInIntent(context: Context): Result<Intent> {
        val activity = context.findActivity()
            ?: return Result.failure(IllegalStateException("Unable to launch Google Sign-In without an Activity context"))
        val clientId = resolveWebClientId(context)
            ?: return Result.failure(
                IllegalStateException("Google Sign-In configuration missing (google-services.json required)")
            )
        return try {
            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestIdToken(clientId)
                .requestEmail()
                .build()
            val client = GoogleSignIn.getClient(activity, gso)
            runCatching { client.signOut().await() }
            Result.success(client.signInIntent)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Failed to prepare Google Sign-In intent", e)
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    private fun getAppSigningSha1(context: Context): String? {
        return runCatching {
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                info.signingInfo?.apkContentsSigners
            } else {
                val info = context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                )
                info.signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    }

    @Suppress("DEPRECATION")
    suspend fun handleLegacyGoogleSignInResult(context: Context, intentData: Intent?): Result<Unit> {
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(intentData)
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken.isNullOrBlank()) {
                return Result.failure(IllegalStateException("Google did not return an ID token for this account."))
            }
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            val detail = when (e.statusCode) {
                10 -> {
                    val sha1 = getAppSigningSha1(context) ?: "unknown"
                    "Sign-in configuration mismatch (code 10). Package: ${context.packageName}, APK SHA-1: $sha1"
                }
                12500 -> "Google Sign-In failed (code 12500). Ensure this account is allowed and Google Play Services is updated."
                CommonStatusCodes.CANCELED, 12501 -> "Google Sign-In was cancelled."
                else -> "Google Sign-In failed (code ${e.statusCode}): ${e.localizedMessage ?: "Unknown error"}"
            }
            Log.w(TAG, "Legacy Google Sign-In ApiException code=${e.statusCode}", e)
            Result.failure(IllegalStateException(detail, e))
        } catch (e: Exception) {
            Log.e(TAG, "Legacy Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun authorizeDriveAccess(context: Context): DriveAuthResult =
        authorizeScope(context, DRIVE_READONLY_SCOPE)

    suspend fun authorizeDriveWriteAccess(context: Context): DriveAuthResult =
        authorizeScope(context, DRIVE_FULL_SCOPE)

    private suspend fun authorizeScope(context: Context, scopeUri: String): DriveAuthResult {
        val activity = context.findActivity()
            ?: return DriveAuthResult.Error("Activity context unavailable for Drive authorization")
        return try {
            val authRequest = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(scopeUri)))
                .build()
            val result = Identity.getAuthorizationClient(activity).authorize(authRequest).await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    DriveAuthResult.NeedsConsent(pendingIntent)
                } else {
                    DriveAuthResult.Error("Drive authorization requires consent, but no consent prompt was returned.")
                }
            } else {
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    DriveTokenStore.updateToken(token)
                    DriveAuthResult.Authorized(token)
                } else {
                    DriveAuthResult.Error("Google Drive returned an empty access token.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            Log.e(TAG, "Drive authorization ApiException code=${e.statusCode}", e)
            DriveAuthResult.Error("Google Drive authorization failed (${e.statusCode}): ${e.localizedMessage ?: "Please check Google Play Services."}")
        } catch (e: Exception) {
            Log.e(TAG, "Drive authorization failed", e)
            DriveAuthResult.Error(e.localizedMessage ?: "Unable to connect to Google Drive.")
        }
    }

    fun handleAuthorizationResultIntent(context: Context, intentData: Intent?): DriveAuthResult {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(intentData)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveTokenStore.updateToken(token)
                DriveAuthResult.Authorized(token)
            } else {
                DriveAuthResult.Error("Drive authorization was not granted.")
            }
        } catch (e: ApiException) {
            Log.w(TAG, "Drive consent canceled or failed code=${e.statusCode}", e)
            DriveAuthResult.Error("Drive permission was cancelled or denied.")
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse Drive authorization intent", e)
            DriveAuthResult.Error(e.localizedMessage ?: "Drive permission failed.")
        }
    }

    @Suppress("DEPRECATION")
    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            DriveTokenStore.clear()
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                resolveWebClientId(context)?.let { clientId ->
                    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestIdToken(clientId)
                        .requestEmail()
                        .build()
                    GoogleSignIn.getClient(context, gso).signOut().await()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
            }
        }
    }
}
