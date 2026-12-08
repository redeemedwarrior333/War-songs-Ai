package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

enum class FederatedAuthProvider(
  val providerId: String,
  val displayName: String,
  val testTag: String,
) {
  GITHUB("github.com", "GitHub", "oauth_github_button"),
  MICROSOFT("microsoft.com", "Microsoft", "oauth_microsoft_button"),
  APPLE("apple.com", "Apple", "oauth_apple_button"),
  X("twitter.com", "X (Twitter)", "oauth_x_button"),
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

private fun resolveConfiguredClientId(context: Context): String? {
  val clientId =
    try {
      context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
      return null
    }
  return clientId.takeIf { it.isNotBlank() && it != "UNCONFIGURED" && !it.startsWith("placeholder") }
}

private fun formatFederatedAuthError(providerName: String, error: Throwable): String {
  if (error is FirebaseAuthException) {
    return when (error.errorCode) {
      "ERROR_OPERATION_NOT_ALLOWED" ->
        "$providerName sign-in is not enabled yet in Firebase Console (Authentication → Sign-in method). Use Google Sign-In above or enable $providerName in your Firebase project."
      "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL" ->
        "An account already exists with this email using a different sign-in provider. Sign in with your original provider first."
      "ERROR_INVALID_CREDENTIAL" ->
        "$providerName credentials could not be verified. Please try again."
      else -> error.localizedMessage ?: "$providerName sign-in failed (${error.errorCode})."
    }
  }
  return error.localizedMessage ?: "$providerName sign-in failed."
}

private fun isAuthCancellation(error: Throwable): Boolean {
  if (error is GetCredentialCancellationException) return true
  if (error is FirebaseAuthException) {
    val code = error.errorCode.uppercase()
    if (code.contains("CANCELED") || code.contains("CANCELLED") || code == "ERROR_WEB_CONTEXT_ALREADY_PRESENTED") {
      return true
    }
  }
  val msg = error.message.orEmpty().lowercase()
  return msg.contains("canceled by user") || msg.contains("cancelled by user") || msg.contains("web_context_canceled")
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  if (FirebaseApp.getApps(context).isEmpty()) {
    onUnauthenticated()
    return
  }
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val clientId = resolveConfiguredClientId(context)
  if (clientId == null) {
    onUnauthenticated()
    return
  }
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(true)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(true)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(context, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun checkPendingFederatedSignIn(
  context: Context,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
) {
  if (FirebaseApp.getApps(context).isEmpty()) return
  val pendingTask = Firebase.auth.pendingAuthResult ?: return
  scope.launch {
    try {
      pendingTask.await()
      if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (!isAuthCancellation(e)) {
        Log.e("Auth", "Pending federated sign-in failed", e)
        onAuthError(formatFederatedAuthError("OAuth", e))
      }
    }
  }
}

@Composable
fun GoogleSignInButton(
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  isBusy: Boolean = false,
  onLoadingChanged: (Boolean) -> Unit = {},
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  var internalLoading by remember { mutableStateOf(false) }
  val showProgress = internalLoading || isBusy

  Button(
    onClick = {
      internalLoading = true
      onLoadingChanged(true)
      onGoogleSignInClicked(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = {
          internalLoading = false
          onLoadingChanged(false)
          onAuthSuccess()
        },
        onAuthError = { msg ->
          internalLoading = false
          onLoadingChanged(false)
          onAuthError(msg)
        },
        scope = scope,
        onAuthCancelled = {
          internalLoading = false
          onLoadingChanged(false)
        },
      )
    },
    enabled = enabled && !showProgress,
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    modifier = modifier.fillMaxWidth().height(54.dp).testTag("google_sign_in_button"),
  ) {
    if (showProgress) {
      CircularProgressIndicator(
        modifier = Modifier.size(22.dp),
        color = MaterialTheme.colorScheme.onPrimary,
        strokeWidth = 2.dp,
      )
    } else {
      Icon(imageVector = Icons.Filled.Shield, contentDescription = null)
      Spacer(modifier = Modifier.width(10.dp))
      Text(
        text = stringResource(R.string.sign_in_google),
        style = MaterialTheme.typography.titleMedium,
      )
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  if (FirebaseApp.getApps(context).isEmpty()) {
    onAuthError("Firebase configuration (google-services.json) is missing in this build.")
    return
  }
  val activity = context.findActivity()
  if (activity == null) {
    onAuthError("Unable to locate host Activity for Google Sign-In.")
    return
  }
  val clientId = resolveConfiguredClientId(context)
  if (clientId == null) {
    onAuthError("Google Sign-In configuration missing: add google-services.json to enable sign-in.")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed")
    }
  }
}

fun onGoogleAccountPickerClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  if (FirebaseApp.getApps(context).isEmpty()) {
    onAuthError("Firebase configuration (google-services.json) is missing in this build.")
    return
  }
  val activity = context.findActivity()
  if (activity == null) {
    onAuthError("Unable to locate host Activity for Google account picker.")
    return
  }
  val clientId = resolveConfiguredClientId(context)
  if (clientId == null) {
    onAuthError("Google Sign-In configuration missing: add google-services.json to enable sign-in.")
    return
  }
  // One credential option per GetCredentialRequest for Android API 36 compatibility
  val googleIdOption =
    GetGoogleIdOption.Builder()
      .setFilterByAuthorizedAccounts(false)
      .setServerClientId(clientId)
      .setAutoSelectEnabled(false)
      .build()
  val request = GetCredentialRequest.Builder().addCredentialOption(googleIdOption).build()
  scope.launch {
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type")
      }
    } catch (_: NoCredentialException) {
      // Fallback to explicit Google Sign-In bottom sheet when no One-Tap account is surfaced
      onGoogleSignInClicked(
        context = context,
        credentialManager = credentialManager,
        onAuthSuccess = onAuthSuccess,
        onAuthError = onAuthError,
        scope = scope,
        onAuthCancelled = onAuthCancelled,
      )
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google account picker cancelled: ${e.message}", e)
      onAuthCancelled()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e("Auth", "Google account picker failed", e)
      onAuthError(e.localizedMessage ?: "Account selection failed")
    }
  }
}

fun onFederatedProviderClicked(
  context: Context,
  provider: FederatedAuthProvider,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  if (FirebaseApp.getApps(context).isEmpty()) {
    onAuthError("Firebase configuration (google-services.json) is missing in this build.")
    return
  }
  val activity = context.findActivity()
  if (activity == null) {
    onAuthError("Unable to locate host Activity for ${provider.displayName} sign-in.")
    return
  }

  val builder = OAuthProvider.newBuilder(provider.providerId)
  when (provider) {
    FederatedAuthProvider.GITHUB -> builder.setScopes(listOf("user:email"))
    FederatedAuthProvider.APPLE -> builder.setScopes(listOf("email", "name"))
    FederatedAuthProvider.MICROSOFT -> builder.addCustomParameter("prompt", "select_account")
    FederatedAuthProvider.X -> Unit
  }

  scope.launch {
    try {
      val pending = Firebase.auth.pendingAuthResult
      if (pending != null) {
        pending.await()
      } else {
        Firebase.auth.startActivityForSignInWithProvider(activity, builder.build()).await()
      }
      if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
      } else {
        onAuthError("${provider.displayName} sign-in did not complete.")
      }
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      if (isAuthCancellation(e)) {
        Log.w("Auth", "${provider.displayName} sign-in cancelled: ${e.message}", e)
        onAuthCancelled()
      } else {
        Log.e("Auth", "${provider.displayName} sign-in failed", e)
        onAuthError(formatFederatedAuthError(provider.displayName, e))
      }
    }
  }
}

fun signOut(
  credentialManager: CredentialManager,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}
