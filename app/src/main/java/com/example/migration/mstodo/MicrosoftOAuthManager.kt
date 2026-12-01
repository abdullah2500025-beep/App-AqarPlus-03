package com.example.migration.mstodo

import android.app.Activity
import android.content.Context
import com.example.BuildConfig
import com.example.R
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.Prompt
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.SignInParameters
import com.microsoft.identity.client.exception.MsalClientException
import com.microsoft.identity.client.exception.MsalException
import com.microsoft.identity.client.exception.MsalServiceException
import com.microsoft.identity.client.exception.MsalUiRequiredException
import com.microsoft.identity.client.exception.MsalUserCancelException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed class OAuthExchangeResult {
    data class Success(val session: MicrosoftAuthSession) : OAuthExchangeResult()
    data class Error(
        val messageAr: String,
        val messageEn: String,
        val diagnosticDetail: String = ""
    ) : OAuthExchangeResult()
}

data class MsalAccountSummary(
    val username: String,
    val displayName: String,
    val authority: String
)

sealed class MsalBackendResult {
    data class Success(
        val accessToken: String,
        val expiresAtMillis: Long,
        val accountEmail: String,
        val accountName: String
    ) : MsalBackendResult()

    data class Cancelled(val reason: String = "User cancelled sign-in") : MsalBackendResult()

    data class Failure(
        val errorCode: String,
        val message: String,
        val uiRequired: Boolean = false
    ) : MsalBackendResult()
}

interface MsalAuthBackend {
    suspend fun signInInteractive(
        activity: Activity,
        clientId: String,
        scopes: List<String>
    ): MsalBackendResult

    suspend fun acquireTokenSilent(
        clientId: String,
        scopes: List<String>,
        forceRefresh: Boolean
    ): MsalBackendResult

    suspend fun getCurrentAccount(clientId: String): MsalAccountSummary?

    suspend fun signOut(clientId: String)
}

/**
 * Production MSAL Android backend using Single-Account PublicClientApplication.
 * - Uses official Entra Android redirect URI & BrowserTabActivity flow (PKCE, no client_secret).
 * - Supports both Personal Microsoft accounts & Work/School (Entra) accounts.
 * - Dynamically applies the runtime Client ID from BuildConfig.MICROSOFT_CLIENT_ID into R.raw.auth_config_single_account.
 */
class AndroidMsalAuthBackend(
    private val context: Context
) : MsalAuthBackend {

    private val appContext = context.applicationContext
    private val initMutex = Mutex()

    @Volatile
    private var cachedClientId: String? = null

    @Volatile
    private var cachedApp: ISingleAccountPublicClientApplication? = null

    private suspend fun getOrCreateApp(clientId: String): ISingleAccountPublicClientApplication {
        val existing = cachedApp
        if (existing != null && cachedClientId == clientId) {
            return existing
        }
        return initMutex.withLock {
            val current = cachedApp
            if (current != null && cachedClientId == clientId) {
                current
            } else {
                val configFile = withContext(Dispatchers.IO) {
                    writeResolvedMsalConfig(appContext, clientId)
                }
                val app = suspendCancellableCoroutine { continuation ->
                    PublicClientApplication.createSingleAccountPublicClientApplication(
                        appContext,
                        configFile,
                        object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                            override fun onCreated(application: ISingleAccountPublicClientApplication) {
                                if (continuation.isActive) {
                                    continuation.resume(application)
                                }
                            }

                            override fun onError(exception: MsalException) {
                                if (continuation.isActive) {
                                    continuation.resumeWithException(exception)
                                }
                            }
                        }
                    )
                }
                cachedClientId = clientId
                cachedApp = app
                app
            }
        }
    }

    override suspend fun signInInteractive(
        activity: Activity,
        clientId: String,
        scopes: List<String>
    ): MsalBackendResult {
        return try {
            val app = getOrCreateApp(clientId)
            // Avoid MsalClientException("An account is already signed in") when switching or re-authenticating.
            withContext(Dispatchers.IO) {
                val currentAccount = runCatching { app.currentAccount?.currentAccount }.getOrNull()
                if (currentAccount != null) {
                    runCatching { app.signOut() }
                }
            }
            suspendCancellableCoroutine { continuation ->
                val params = SignInParameters.builder()
                    .withActivity(activity)
                    .withScopes(scopes)
                    .withPrompt(Prompt.SELECT_ACCOUNT)
                    .withCallback(object : AuthenticationCallback {
                        override fun onSuccess(authenticationResult: IAuthenticationResult) {
                            if (continuation.isActive) {
                                val account = authenticationResult.account
                                val displayName = account.claims?.get("name")?.toString().orEmpty()
                                val email = account.username.orEmpty()
                                val expiresAt = authenticationResult.expiresOn.time
                                continuation.resume(
                                    MsalBackendResult.Success(
                                        accessToken = authenticationResult.accessToken,
                                        expiresAtMillis = expiresAt,
                                        accountEmail = email,
                                        accountName = displayName
                                    )
                                )
                            }
                        }

                        override fun onError(exception: MsalException) {
                            if (continuation.isActive) {
                                val code = exception.errorCode.orEmpty()
                                val msg = exception.message.orEmpty()
                                continuation.resume(
                                    when (exception) {
                                        is MsalUserCancelException -> MsalBackendResult.Cancelled(msg)
                                        is MsalUiRequiredException -> MsalBackendResult.Failure(
                                            errorCode = code,
                                            message = msg,
                                            uiRequired = true
                                        )
                                        else -> MsalBackendResult.Failure(
                                            errorCode = code,
                                            message = msg,
                                            uiRequired = false
                                        )
                                    }
                                )
                            }
                        }

                        override fun onCancel() {
                            if (continuation.isActive) {
                                continuation.resume(MsalBackendResult.Cancelled())
                            }
                        }
                    })
                    .build()
                app.signIn(params)
            }
        } catch (e: MsalException) {
            if (e is MsalUserCancelException) {
                MsalBackendResult.Cancelled(e.message.orEmpty())
            } else {
                MsalBackendResult.Failure(
                    errorCode = e.errorCode.orEmpty(),
                    message = e.message.orEmpty(),
                    uiRequired = e is MsalUiRequiredException
                )
            }
        } catch (t: Throwable) {
            MsalBackendResult.Failure(
                errorCode = "msal_init_error",
                message = t.localizedMessage ?: t.javaClass.simpleName
            )
        }
    }

    override suspend fun acquireTokenSilent(
        clientId: String,
        scopes: List<String>,
        forceRefresh: Boolean
    ): MsalBackendResult = withContext(Dispatchers.IO) {
        try {
            val app = getOrCreateApp(clientId)
            val account = app.currentAccount?.currentAccount
                ?: return@withContext MsalBackendResult.Failure(
                    errorCode = "no_current_account",
                    message = "No active Microsoft account found in MSAL cache",
                    uiRequired = true
                )
            val authority = account.authority.takeIf { it.isNotBlank() }
                ?: MicrosoftOAuthManager.DEFAULT_AUTHORITY
            val silentParams = AcquireTokenSilentParameters.Builder()
                .forAccount(account)
                .fromAuthority(authority)
                .withScopes(scopes)
                .forceRefresh(forceRefresh)
                .build()
            val result = app.acquireTokenSilent(silentParams)
            val resultAccount = result.account
            val displayName = resultAccount.claims?.get("name")?.toString().orEmpty()
            val email = resultAccount.username.orEmpty()
            val expiresAt = result.expiresOn.time
            MsalBackendResult.Success(
                accessToken = result.accessToken,
                expiresAtMillis = expiresAt,
                accountEmail = email,
                accountName = displayName
            )
        } catch (e: MsalException) {
            MsalBackendResult.Failure(
                errorCode = e.errorCode.orEmpty(),
                message = e.message.orEmpty(),
                uiRequired = e is MsalUiRequiredException
            )
        } catch (t: Throwable) {
            MsalBackendResult.Failure(
                errorCode = "silent_acquire_error",
                message = t.localizedMessage ?: t.javaClass.simpleName
            )
        }
    }

    override suspend fun getCurrentAccount(clientId: String): MsalAccountSummary? = withContext(Dispatchers.IO) {
        runCatching {
            val app = getOrCreateApp(clientId)
            val account = app.currentAccount?.currentAccount ?: return@runCatching null
            MsalAccountSummary(
                username = account.username.orEmpty(),
                displayName = account.claims?.get("name")?.toString().orEmpty(),
                authority = account.authority.orEmpty()
            )
        }.getOrNull()
    }

    override suspend fun signOut(clientId: String) {
        withContext(Dispatchers.IO) {
            runCatching {
                val app = getOrCreateApp(clientId)
                if (app.currentAccount?.currentAccount != null) {
                    app.signOut()
                }
            }
        }
    }

    companion object {
        internal fun writeResolvedMsalConfig(context: Context, clientId: String): File {
            val rawJson = context.resources.openRawResource(R.raw.auth_config_single_account)
                .bufferedReader()
                .use { it.readText() }
            val json = JSONObject(rawJson)
            if (clientId.isNotBlank()) {
                json.put("client_id", clientId)
            }
            val resolvedRedirectUri = MicrosoftOAuthManager.REDIRECT_URI
            check(resolvedRedirectUri.isNotBlank()) {
                "MSAL redirect URI is not configured for ${BuildConfig.APPLICATION_ID}. Provide MSAL_RELEASE_SIGNATURE_HASH for release builds."
            }
            json.put("redirect_uri", resolvedRedirectUri)
            val targetFile = File(context.noBackupFilesDir, "msal_auth_config_resolved.json")
            targetFile.writeText(json.toString(2))
            return targetFile
        }
    }
}

class MicrosoftOAuthManager(
    private val context: Context,
    private val tokenStore: MicrosoftTokenStorage,
    private val authBackend: MsalAuthBackend = AndroidMsalAuthBackend(context.applicationContext),
    private val buildConfigClientIdProvider: () -> String = { BuildConfig.MICROSOFT_CLIENT_ID.trim() }
) {
    private fun configDefaultClientId(): String {
        return runCatching {
            context.resources.openRawResource(R.raw.auth_config_single_account)
                .bufferedReader()
                .use { JSONObject(it.readText()).optString("client_id", "").trim() }
        }.getOrDefault("")
    }

    fun isUsingEnvironmentClientId(): Boolean {
        val envId = buildConfigClientIdProvider().trim()
        return envId.isNotEmpty() && !isPlaceholderClientId(envId)
    }

    fun resolveClientId(overrideClientId: String = ""): String {
        val candidate = overrideClientId.trim()
        if (candidate.isNotEmpty() && !isPlaceholderClientId(candidate)) return candidate

        // Prioritize environment variable MICROSOFT_CLIENT_ID (BuildConfig.MICROSOFT_CLIENT_ID)
        val envClientId = buildConfigClientIdProvider().trim()
        if (envClientId.isNotEmpty() && !isPlaceholderClientId(envClientId)) return envClientId

        val stored = tokenStore.loadCustomClientId().trim()
        if (stored.isNotEmpty() && !isPlaceholderClientId(stored)) return stored

        val rawDefault = configDefaultClientId()
        return if (rawDefault.isNotEmpty() && !isPlaceholderClientId(rawDefault)) rawDefault else ""
    }

    private fun isPlaceholderClientId(value: String): Boolean =
        value.equals("MICROSOFT_CLIENT_ID_PLACEHOLDER", ignoreCase = true) ||
            value.equals("YOUR_MICROSOFT_CLIENT_ID", ignoreCase = true)

    fun isRedirectConfigured(): Boolean =
        PACKAGE_NAME.isNotBlank() && SIGNATURE_HASH.isNotBlank() && REDIRECT_URI.isNotBlank()

    fun isClientConfigured(overrideClientId: String = ""): Boolean =
        resolveClientId(overrideClientId).isNotBlank()

    fun saveCustomClientId(clientId: String) {
        tokenStore.saveCustomClientId(clientId)
    }

    suspend fun signIn(activity: Activity, overrideClientId: String = ""): OAuthExchangeResult {
        if (!isRedirectConfigured()) {
            return OAuthExchangeResult.Error(
                messageAr = "بصمة توقيع Microsoft للإصدار الرسمي غير مهيأة في هذا البناء.",
                messageEn = "Release MSAL signing signature hash is not configured in this build.",
                diagnosticDetail = "Missing MSAL_RELEASE_SIGNATURE_HASH for package=$PACKAGE_NAME"
            )
        }
        val clientId = resolveClientId(overrideClientId)
        if (clientId.isBlank()) {
            return OAuthExchangeResult.Error(
                messageAr = "ربط Microsoft غير مهيأ في هذه النسخة حالياً؛ تحقق من سجل التشخيص.",
                messageEn = "Microsoft connection is not configured in this build.",
                diagnosticDetail = "Missing MICROSOFT_CLIENT_ID in BuildConfig / auth_config_single_account.json"
            )
        }
        return when (val result = authBackend.signInInteractive(activity, clientId, READ_ONLY_SCOPES)) {
            is MsalBackendResult.Success -> {
                val session = MicrosoftAuthSession(
                    accessToken = result.accessToken,
                    refreshToken = "",
                    expiresAtMillis = result.expiresAtMillis,
                    accountEmail = result.accountEmail,
                    accountName = result.accountName
                )
                tokenStore.saveSession(session)
                OAuthExchangeResult.Success(session)
            }
            is MsalBackendResult.Cancelled -> {
                OAuthExchangeResult.Error(
                    messageAr = "تم إلغاء تسجيل الدخول بحساب Microsoft",
                    messageEn = "Microsoft sign-in was cancelled"
                )
            }
            is MsalBackendResult.Failure -> mapMsalFailureToError(result, isRefresh = false)
        }
    }

    suspend fun refreshAccessToken(
        overrideClientId: String = "",
        forceRefresh: Boolean = true
    ): OAuthExchangeResult {
        if (!isRedirectConfigured()) {
            return OAuthExchangeResult.Error(
                messageAr = "بصمة توقيع Microsoft للإصدار الرسمي غير مهيأة في هذا البناء.",
                messageEn = "Release MSAL signing signature hash is not configured in this build.",
                diagnosticDetail = "Missing MSAL_RELEASE_SIGNATURE_HASH on silent refresh for package=$PACKAGE_NAME"
            )
        }
        val existing = tokenStore.loadSession()
        val clientId = resolveClientId(overrideClientId)
        if (clientId.isBlank()) {
            return OAuthExchangeResult.Error(
                messageAr = "ربط Microsoft غير مهيأ في هذه النسخة حالياً.",
                messageEn = "Microsoft connection is not configured in this build.",
                diagnosticDetail = "Missing MICROSOFT_CLIENT_ID on silent refresh"
            )
        }

        return when (val result = authBackend.acquireTokenSilent(clientId, READ_ONLY_SCOPES, forceRefresh)) {
            is MsalBackendResult.Success -> {
                val updated = MicrosoftAuthSession(
                    accessToken = result.accessToken,
                    refreshToken = "",
                    expiresAtMillis = result.expiresAtMillis,
                    accountEmail = result.accountEmail.ifBlank { existing?.accountEmail.orEmpty() },
                    accountName = result.accountName.ifBlank { existing?.accountName.orEmpty() }
                )
                tokenStore.saveSession(updated)
                OAuthExchangeResult.Success(updated)
            }
            is MsalBackendResult.Cancelled -> {
                OAuthExchangeResult.Error(
                    messageAr = "تم إلغاء تحديث جلسة Microsoft",
                    messageEn = "Microsoft session refresh was cancelled"
                )
            }
            is MsalBackendResult.Failure -> {
                if (result.uiRequired) {
                    tokenStore.clearSession()
                }
                mapMsalFailureToError(result, isRefresh = true)
            }
        }
    }

    suspend fun syncAccountStatus(): MicrosoftAuthSession? {
        val currentStored = tokenStore.loadSession()
        if (currentStored != null && !currentStored.isExpiredOrNearExpiry) {
            return currentStored
        }
        val clientId = resolveClientId()
        if (clientId.isBlank()) return currentStored
        val msalAccount = authBackend.getCurrentAccount(clientId) ?: return currentStored
        if (currentStored != null) {
            val refreshed = refreshAccessToken(forceRefresh = false)
            if (refreshed is OAuthExchangeResult.Success) {
                return refreshed.session
            }
        } else if (msalAccount.username.isNotBlank()) {
            val refreshed = refreshAccessToken(forceRefresh = false)
            if (refreshed is OAuthExchangeResult.Success) {
                return refreshed.session
            }
        }
        return currentStored
    }

    suspend fun signOut(overrideClientId: String = "") {
        tokenStore.clearSession()
        val clientId = resolveClientId(overrideClientId)
        if (clientId.isNotBlank()) {
            authBackend.signOut(clientId)
        }
    }

    private fun mapMsalFailureToError(
        failure: MsalBackendResult.Failure,
        isRefresh: Boolean
    ): OAuthExchangeResult.Error {
        val code = failure.errorCode
        val raw = failure.message
        val combined = "$code $raw"

        val detailLine = raw.lineSequence().firstOrNull().orEmpty().take(200)
        val diag = "code=$code detail=$detailLine"
        return when {
            failure.uiRequired -> OAuthExchangeResult.Error(
                messageAr = "انتهت صلاحية الجلسة أو يلزم إعادة الموافقة؛ يرجى تسجيل الدخول بحساب Microsoft مرة أخرى.",
                messageEn = "Microsoft session expired or consent is required; please sign in again.",
                diagnosticDetail = diag
            )
            combined.contains("AADSTS50011", ignoreCase = true) ||
                combined.contains("redirect_uri", ignoreCase = true) -> OAuthExchangeResult.Error(
                messageAr = "تعذر إتمام تسجيل الدخول بسبب عدم تطابق إعداد الربط؛ راجع سجل التشخيص التقني.",
                messageEn = "Microsoft sign-in connection configuration mismatch. Check Developer Diagnostics.",
                diagnosticDetail = "$diag expectedRedirect=$REDIRECT_URI signatureHash=$SIGNATURE_HASH"
            )
            combined.contains("AADSTS50194", ignoreCase = true) -> OAuthExchangeResult.Error(
                messageAr = "إعداد تطبيق Microsoft لا يدعم نوع هذا الحساب حالياً؛ راجع سجل التشخيص التقني.",
                messageEn = "Microsoft app configuration does not allow this account type. Check Developer Diagnostics.",
                diagnosticDetail = "$diag expectedAudience=AzureADandPersonalMicrosoftAccount"
            )
            combined.contains("no_browser", ignoreCase = true) ||
                combined.contains("browser", ignoreCase = true) && combined.contains("not", ignoreCase = true) -> OAuthExchangeResult.Error(
                messageAr = "لا يوجد متصفح متاح على الجهاز لإتمام تسجيل الدخول عبر Microsoft.",
                messageEn = "No compatible browser found on the device to complete Microsoft sign-in.",
                diagnosticDetail = diag
            )
            combined.contains("network", ignoreCase = true) ||
                combined.contains("connection", ignoreCase = true) ||
                combined.contains("timeout", ignoreCase = true) -> OAuthExchangeResult.Error(
                messageAr = "تعذر الاتصال بخوادم Microsoft؛ يرجى التحقق من اتصال الإنترنت والمحاولة مجدداً.",
                messageEn = "Unable to connect to Microsoft servers; check your internet connection.",
                diagnosticDetail = diag
            )
            else -> {
                if (isRefresh) {
                    OAuthExchangeResult.Error(
                        messageAr = "انتهت صلاحية الجلسة ولم يتم تجديدها؛ يرجى إعادة تسجيل الدخول.",
                        messageEn = "Your session expired and could not be refreshed. Please sign in again.",
                        diagnosticDetail = diag
                    )
                } else {
                    OAuthExchangeResult.Error(
                        messageAr = "تعذر إكمال تسجيل الدخول إلى Microsoft حالياً؛ حاول مرة أخرى أو راجع التشخيص.",
                        messageEn = "Unable to complete Microsoft sign-in right now. Try again or check Diagnostics.",
                        diagnosticDetail = diag
                    )
                }
            }
        }
    }

    companion object {
        const val PACKAGE_NAME = BuildConfig.APPLICATION_ID
        const val SIGNATURE_HASH = BuildConfig.MSAL_SIGNATURE_HASH
        val REDIRECT_URI: String = buildRedirectUri(PACKAGE_NAME, SIGNATURE_HASH)
        const val DEFAULT_AUTHORITY = "https://login.microsoftonline.com/common"

        fun buildRedirectUri(packageName: String, signatureHash: String): String {
            val cleanPkg = packageName.trim()
            val cleanHash = signatureHash.trim().removePrefix("/")
            if (cleanPkg.isEmpty() || cleanHash.isEmpty()) return ""
            val encodedHash = URLEncoder.encode(cleanHash, "UTF-8").replace("+", "%20")
            return "msauth://$cleanPkg/$encodedHash"
        }

        /**
         * Strictly read-only Microsoft Graph permissions.
         * MSAL automatically includes openid, profile, and offline_access for silent token refresh.
         */
        val READ_ONLY_SCOPES = listOf("User.Read", "Tasks.Read")
    }
}
