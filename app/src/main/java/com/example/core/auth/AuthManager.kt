package com.example.core.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.util.Log
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.OAuthProvider
import kotlinx.coroutines.tasks.await

class AuthManager(context: Context) {
    private val credentialManager = CredentialManager.create(context.applicationContext)
    private val auth: FirebaseAuth? by lazy {
        runCatching { FirebaseAuth.getInstance() }.getOrNull()
    }

    fun isAndroid8OrHigher(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O

    /**
     * Unwraps Context to find the enclosing Activity if available.
     */
    fun findActivity(context: Context): Activity? {
        var currentContext = context
        while (currentContext is ContextWrapper) {
            if (currentContext is Activity) return currentContext
            currentContext = currentContext.baseContext
        }
        return null
    }

    /**
     * Fallback for Google Sign-In via browser (Firebase OAuth Provider).
     * Works when Google Play Services accounts are unavailable or CredentialManager throws.
     */
    suspend fun signInWithGoogleWebFallback(activity: Activity): Boolean {
        val firebaseAuth = auth ?: return false
        val provider = OAuthProvider.newBuilder("google.com")
        return try {
            firebaseAuth.startActivityForSignInWithProvider(activity, provider.build()).await()
            true
        } catch (e: Exception) {
            Log.e("AuthManager", "Web Fallback Google SignIn failed", e)
            false
        }
    }

    /**
     * Authenticates with Google.
     * Uses CredentialManager with GetSignInWithGoogleOption (1 option per request, compliant with API 36).
     * If CredentialManager fails or has no credentials, seamlessly falls back to Google OAuth web flow.
     */
    suspend fun signIn(context: Context, webClientId: String): String? {
        val activity = findActivity(context)
        val targetContext = activity ?: context

        try {
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val response = credentialManager.getCredential(targetContext, request)
            val idToken = handleSignIn(response)
            if (idToken != null) {
                return idToken
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("AuthManager", "User cancelled Google Sign-In: ${e.message}")
            throw e
        } catch (e: Exception) {
            Log.e("AuthManager", "CredentialManager SignIn failed: ${e.message}", e)
            // If activity is available and sign-in wasn't user-cancelled, attempt Web Fallback
            if (activity != null) {
                Log.d("AuthManager", "Attempting Google Web Fallback...")
                val webSuccess = signInWithGoogleWebFallback(activity)
                if (webSuccess) {
                    return "ALREADY_SIGNED_IN"
                }
            }
            throw e
        }

        return null
    }

    private fun handleSignIn(response: GetCredentialResponse): String? {
        val credential = response.credential
        if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return try {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                googleIdTokenCredential.idToken
            } catch (e: Exception) {
                Log.e("AuthManager", "Failed to parse GoogleIdTokenCredential", e)
                null
            }
        }
        return null
    }
}

