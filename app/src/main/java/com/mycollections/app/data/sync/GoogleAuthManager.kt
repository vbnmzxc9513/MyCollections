package com.mycollections.app.data.sync

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class TokenResult {
    data class Success(val accessToken: String, val accountEmail: String) : TokenResult()
    data class NeedsConsent(val consentIntent: Intent) : TokenResult()
    data class Error(val message: String) : TokenResult()
    data object SignedOut : TokenResult()
}

/**
 * Handles Google Sign-In and OAuth2 access tokens for visible Google Drive folder access.
 * Uses `drive.file` (non-sensitive scope, suitable for public distribution without CASA audit):
 * creates and syncs the visible folder `My Drive/MyCollections/collections.json` and
 * `collections.csv` (never hidden `appDataFolder`) without requesting access to unrelated user files.
 */
@Suppress("DEPRECATION")
class GoogleAuthManager(private val context: Context) {

    companion object {
        const val DRIVE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }

    private val signInClient: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DRIVE_SCOPE))
            .build()
        GoogleSignIn.getClient(context, gso)
    }

    fun getSignInIntent(): Intent = signInClient.signInIntent

    fun getLastSignedInAccount(): GoogleSignInAccount? {
        return GoogleSignIn.getLastSignedInAccount(context)
    }

    fun getSignedInEmail(): String? = getLastSignedInAccount()?.email

    fun handleSignInResult(data: Intent?): Result<GoogleSignInAccount> {
        return runCatching {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            task.getResult(ApiException::class.java)
        }
    }

    suspend fun signOut() {
        runCatching { signInClient.signOut().await() }
    }

    suspend fun getAccessToken(forceRefresh: Boolean = false): TokenResult = withContext(Dispatchers.IO) {
        val account = getLastSignedInAccount() ?: return@withContext TokenResult.SignedOut
        val androidAccount: Account = account.account
            ?: account.email?.let { Account(it, "com.google") }
            ?: return@withContext TokenResult.SignedOut

        val scope = "oauth2:$DRIVE_SCOPE"
        try {
            if (forceRefresh) {
                val old = runCatching { GoogleAuthUtil.getToken(context, androidAccount, scope) }.getOrNull()
                if (!old.isNullOrBlank()) {
                    GoogleAuthUtil.clearToken(context, old)
                }
            }
            val token = GoogleAuthUtil.getToken(context, androidAccount, scope)
            TokenResult.Success(token, account.email.orEmpty())
        } catch (recoverable: UserRecoverableAuthException) {
            val intent = recoverable.intent
            if (intent != null) {
                TokenResult.NeedsConsent(intent)
            } else {
                TokenResult.Error("需要重新授權 Google 雲端硬碟存取權限")
            }
        } catch (ex: Exception) {
            TokenResult.Error("取得 Google 授權失敗：${ex.localizedMessage ?: ex.javaClass.simpleName}")
        }
    }

    suspend fun invalidateToken(token: String) = withContext(Dispatchers.IO) {
        runCatching { GoogleAuthUtil.clearToken(context, token) }
    }
}
