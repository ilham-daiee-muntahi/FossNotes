package com.fossnotes.core.sync

import android.net.Uri
import android.util.Base64
import com.fossnotes.core.database.EditorPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.ServerSocket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class GoogleOAuthFlowState(
    val inProgress: Boolean = false,
    val statusText: String = "",
    val errorText: String? = null,
)

/**
 * RFC 7636 OAuth 2.0 PKCE client for Google Drive API v3.
 * Supports:
 * 1) Loopback redirect (`http://127.0.0.1:<ephemeralPort>`) for Desktop OAuth Client IDs (no SHA-1 required)
 * 2) Android custom URI redirect (`com.fossnotes.app:/oauth2redirect`) for Android OAuth Client IDs
 * 3) Direct Access Token connection (verified immediately against Google Drive API)
 * 4) Automatic silent token refresh via `refresh_token`
 */
@Singleton
class GoogleDriveOAuthManager @Inject constructor(
    private val preferences: EditorPreferences,
) {
    companion object {
        const val REDIRECT_MODE_LOOPBACK = "LOOPBACK"
        const val REDIRECT_MODE_ANDROID_URI = "ANDROID_URI"
        const val ANDROID_REDIRECT_URI = "com.fossnotes.app:/oauth2redirect"
        const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
        const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
        const val REVOKE_ENDPOINT = "https://oauth2.googleapis.com/revoke"
        const val DRIVE_SCOPES =
            "https://www.googleapis.com/auth/drive.file https://www.googleapis.com/auth/userinfo.email"
    }

    private data class PendingPkceSession(
        val clientId: String,
        val clientSecret: String,
        val redirectUri: String,
        val codeVerifier: String,
        val state: String,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val json = Json { ignoreUnknownKeys = true }
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()

    private val _authState = MutableStateFlow(GoogleOAuthFlowState())
    val authState: StateFlow<GoogleOAuthFlowState> = _authState.asStateFlow()

    @Volatile
    private var pendingSession: PendingPkceSession? = null

    @Volatile
    private var loopbackServer: ServerSocket? = null
    private var loopbackJob: Job? = null

    fun clearAuthMessage() {
        _authState.value = _authState.value.copy(statusText = "", errorText = null)
    }

    fun cancelActiveSignIn() {
        loopbackJob?.cancel()
        loopbackJob = null
        runCatching { loopbackServer?.close() }
        loopbackServer = null
        pendingSession = null
        _authState.value = GoogleOAuthFlowState()
    }

    /**
     * Starts an OAuth 2.0 PKCE sign-in flow and returns the Google authorization URL to launch in the browser.
     * In [REDIRECT_MODE_LOOPBACK], binds a local 127.0.0.1 HTTP listener to receive the auth code automatically.
     */
    suspend fun beginSignIn(
        clientId: String,
        clientSecret: String,
        redirectMode: String,
        onSignInSuccess: (() -> Unit)? = null,
    ): Result<Uri> = withContext(Dispatchers.IO) {
        val cleanClientId = clientId.trim()
        val cleanSecret = clientSecret.trim()
        if (cleanClientId.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Enter your Google OAuth Client ID first"))
        }
        cancelActiveSignIn()
        preferences.setGoogleOAuthClientConfig(cleanClientId, cleanSecret, redirectMode)

        val codeVerifier = generateRandomUrlSafe(64)
        val codeChallenge = sha256Base64Url(codeVerifier)
        val state = generateRandomUrlSafe(24)

        val redirectUri = if (redirectMode == REDIRECT_MODE_ANDROID_URI) {
            ANDROID_REDIRECT_URI
        } else {
            val server = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).apply {
                soTimeout = 300_000 // 5 minutes
            }
            loopbackServer = server
            val uri = "http://127.0.0.1:${server.localPort}"
            startLoopbackListener(server, onSignInSuccess)
            uri
        }

        pendingSession = PendingPkceSession(
            clientId = cleanClientId,
            clientSecret = cleanSecret,
            redirectUri = redirectUri,
            codeVerifier = codeVerifier,
            state = state,
        )

        val authUrl = AUTH_ENDPOINT.toHttpUrl().newBuilder()
            .addQueryParameter("client_id", cleanClientId)
            .addQueryParameter("redirect_uri", redirectUri)
            .addQueryParameter("response_type", "code")
            .addQueryParameter("scope", DRIVE_SCOPES)
            .addQueryParameter("access_type", "offline")
            .addQueryParameter("prompt", "consent")
            .addQueryParameter("code_challenge", codeChallenge)
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("state", state)
            .build()

        _authState.value = GoogleOAuthFlowState(
            inProgress = true,
            statusText = "Waiting for Google sign-in in browser...",
            errorText = null,
        )
        Result.success(Uri.parse(authUrl.toString()))
    }

    /** Handles `com.fossnotes.app:/oauth2redirect?code=...&state=...` delivered to MainActivity. */
    fun handleRedirectUri(uri: Uri, onSignInSuccess: (() -> Unit)? = null): Boolean {
        if (uri.scheme != "com.fossnotes.app" || uri.path != "/oauth2redirect") return false
        val code = uri.getQueryParameter("code")
        val state = uri.getQueryParameter("state")
        val error = uri.getQueryParameter("error")
        scope.launch {
            completeAuthorizationCallback(code, state, error, onSignInSuccess)
        }
        return true
    }

    private fun readBoundedRequestLine(input: java.io.InputStream, maxBytes: Int = 8_192): String {
        val sb = StringBuilder()
        var count = 0
        while (count < maxBytes) {
            val b = input.read()
            if (b == -1 || b == '\n'.code) break
            if (b != '\r'.code) sb.append(b.toChar())
            count++
        }
        return sb.toString()
    }

    private fun constantTimeEquals(a: String?, b: String?): Boolean {
        if (a == null || b == null) return false
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    private fun startLoopbackListener(server: ServerSocket, onSignInSuccess: (() -> Unit)?) {
        loopbackJob = scope.launch {
            try {
                // Loop up to 8 connections so auxiliary browser requests (/favicon.ico) never abort the OAuth flow
                var attempts = 0
                var completed = false
                while (!completed && attempts < 8 && pendingSession != null) {
                    attempts++
                    server.accept().use { socket ->
                        socket.soTimeout = 10_000
                        val requestLine = readBoundedRequestLine(socket.getInputStream())
                        val pathAndQuery = requestLine.split(" ").getOrNull(1).orEmpty()
                        val parsed = Uri.parse("http://127.0.0.1$pathAndQuery")
                        val reqPath = parsed.path.orEmpty()
                        if (reqPath == "/favicon.ico") {
                            val notFound = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                            socket.getOutputStream().write(notFound.toByteArray(Charsets.UTF_8))
                            socket.getOutputStream().flush()
                            return@use
                        }
                        val code = parsed.getQueryParameter("code")
                        val state = parsed.getQueryParameter("state")
                        val error = parsed.getQueryParameter("error")
                        val session = pendingSession
                        val validState = session != null && constantTimeEquals(state, session.state)

                        // Never reflect untrusted query strings into HTML (prevents reflected XSS)
                        val html = when {
                            validState && error.isNullOrBlank() && !code.isNullOrBlank() ->
                                """<!DOCTYPE html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>FossNotes</title></head><body style="font-family:sans-serif;background:#16171a;color:#eef1f6;display:flex;align-items:center;justify-content:center;min-height:100vh;margin:0;text-align:center;padding:24px;"><div><h2 style="color:#3E7BFA;">Sign-in Received</h2><p>Completing sign-in in <b>FossNotes</b>. You can close this tab.</p></div></body></html>"""
                            !validState ->
                                """<!DOCTYPE html><html><head><meta charset="utf-8"><title>FossNotes</title></head><body style="font-family:sans-serif;background:#16171a;color:#eef1f6;text-align:center;padding:40px;"><h2 style="color:#EF5350;">Invalid Session</h2><p>Please return to FossNotes and start sign-in again.</p></body></html>"""
                            else ->
                                """<!DOCTYPE html><html><head><meta charset="utf-8"><title>FossNotes</title></head><body style="font-family:sans-serif;background:#16171a;color:#eef1f6;text-align:center;padding:40px;"><h2 style="color:#EF5350;">Sign-in Cancelled</h2><p>Authorization was not completed. Please return to FossNotes.</p></body></html>"""
                        }
                        val htmlBytes = html.toByteArray(Charsets.UTF_8)
                        val httpResp = "HTTP/1.1 200 OK\r\n" +
                            "Content-Type: text/html; charset=UTF-8\r\n" +
                            "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'\r\n" +
                            "X-Content-Type-Options: nosniff\r\n" +
                            "Cache-Control: no-store\r\n" +
                            "Content-Length: ${htmlBytes.size}\r\n" +
                            "Connection: close\r\n\r\n"
                        socket.getOutputStream().apply {
                            write(httpResp.toByteArray(Charsets.UTF_8))
                            write(htmlBytes)
                            flush()
                        }
                        if (validState) {
                            completeAuthorizationCallback(code, state, error, onSignInSuccess)
                            completed = true
                        }
                    }
                }
            } catch (_: SocketTimeoutException) {
                _authState.value = GoogleOAuthFlowState(
                    inProgress = false,
                    errorText = "Google sign-in timed out. Tap Sign in with Google to try again.",
                )
            } catch (e: Exception) {
                if (pendingSession != null) {
                    _authState.value = GoogleOAuthFlowState(
                        inProgress = false,
                        errorText = "Sign-in listener interrupted: ${e.message ?: "cancelled"}",
                    )
                }
            } finally {
                runCatching { server.close() }
                if (loopbackServer === server) loopbackServer = null
            }
        }
    }

    private suspend fun completeAuthorizationCallback(
        code: String?,
        state: String?,
        error: String?,
        onSignInSuccess: (() -> Unit)?,
    ) {
        val session = pendingSession
        if (session == null) {
            _authState.value = GoogleOAuthFlowState(inProgress = false, errorText = "No active Google sign-in session")
            return
        }
        // Verify CSRF state in constant time BEFORE consuming pendingSession (prevents pre-auth DoS)
        if (!constantTimeEquals(state, session.state)) {
            _authState.value = GoogleOAuthFlowState(inProgress = false, errorText = "OAuth state mismatch; please retry")
            return
        }
        pendingSession = null
        if (!error.isNullOrBlank()) {
            _authState.value = GoogleOAuthFlowState(inProgress = false, errorText = "Google sign-in denied: ${error.take(64)}")
            return
        }
        if (code.isNullOrBlank()) {
            _authState.value = GoogleOAuthFlowState(inProgress = false, errorText = "Missing OAuth authorization code")
            return
        }

        _authState.value = GoogleOAuthFlowState(inProgress = true, statusText = "Exchanging Google OAuth token...")
        runCatching {
            val formBuilder = FormBody.Builder()
                .add("code", code)
                .add("client_id", session.clientId)
                .add("redirect_uri", session.redirectUri)
                .add("grant_type", "authorization_code")
                .add("code_verifier", session.codeVerifier)
            if (session.clientSecret.isNotBlank()) {
                formBuilder.add("client_secret", session.clientSecret)
            }
            val req = Request.Builder()
                .url(TOKEN_ENDPOINT)
                .post(formBuilder.build())
                .build()
            val (accessToken, refreshToken, expiresInSec) = httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val errDesc = runCatching {
                        val obj = json.parseToJsonElement(body).jsonObject
                        obj["error_description"]?.jsonPrimitive?.content ?: obj["error"]?.jsonPrimitive?.content
                    }.getOrNull()
                    throw IllegalStateException(errDesc ?: "Token exchange failed (HTTP ${resp.code})")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val access = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
                val refresh = obj["refresh_token"]?.jsonPrimitive?.content
                val expSec = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
                if (access.isBlank()) throw IllegalStateException("Google did not return an access token")
                Triple(access, refresh, expSec)
            }

            val email = runCatching { GoogleDriveApiClient(httpClient).fetchUserEmail(accessToken) }.getOrNull()
            val expiryMs = System.currentTimeMillis() + (expiresInSec * 1000L)
            preferences.saveGoogleOAuthTokens(
                accessToken = accessToken,
                refreshToken = refreshToken,
                expiryMs = expiryMs,
                accountEmail = email ?: "Google Drive Connected",
            )
            _authState.value = GoogleOAuthFlowState(
                inProgress = false,
                statusText = "Connected to Google Drive${email?.let { " ($it)" }.orEmpty()}",
                errorText = null,
            )
            onSignInSuccess?.invoke()
        }.onFailure { err ->
            _authState.value = GoogleOAuthFlowState(
                inProgress = false,
                errorText = err.message ?: "Google sign-in failed",
            )
        }
    }

    /**
     * Connects using a directly pasted OAuth access token (e.g. from Google OAuth Playground)
     * and verifies it live against the Google Drive v3 API.
     */
    suspend fun connectWithDirectToken(
        accessToken: String,
        refreshToken: String = "",
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanAccess = accessToken.trim()
        if (cleanAccess.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Paste a Google Drive access token first"))
        }
        runCatching {
            val email = GoogleDriveApiClient(httpClient).fetchUserEmail(cleanAccess) ?: "Google Drive"
            preferences.saveGoogleOAuthTokens(
                accessToken = cleanAccess,
                refreshToken = refreshToken.trim().takeIf { it.isNotBlank() },
                expiryMs = System.currentTimeMillis() + 55L * 60_000L,
                accountEmail = email,
            )
            _authState.value = GoogleOAuthFlowState(
                inProgress = false,
                statusText = "Connected as $email",
                errorText = null,
            )
            email
        }.onFailure { err ->
            _authState.value = GoogleOAuthFlowState(
                inProgress = false,
                errorText = err.message ?: "Token verification failed",
            )
        }
    }

    /**
     * Returns a valid Google Drive Bearer access token, automatically refreshing via `refresh_token`
     * when expired or when [forceRefresh] is true (e.g. after an HTTP 401 response).
     */
    suspend fun getValidAccessToken(forceRefresh: Boolean = false): String = withContext(Dispatchers.IO) {
        val settings = preferences.settingsFlow.first()
        val now = System.currentTimeMillis()
        val hasUnexpiredAccess = !forceRefresh &&
            settings.googleAccessToken.isNotBlank() &&
            (settings.googleTokenExpiryMs == 0L || now < settings.googleTokenExpiryMs - 90_000L)
        if (hasUnexpiredAccess) {
            return@withContext settings.googleAccessToken
        }

        val refreshToken = settings.googleRefreshToken
        val clientId = settings.googleOAuthClientId
        if (refreshToken.isBlank() || clientId.isBlank()) {
            if (!forceRefresh && settings.googleAccessToken.isNotBlank()) {
                return@withContext settings.googleAccessToken
            }
            throw GoogleDriveUnauthorizedException(
                "Google Drive session expired. Please sign in to Google Drive again in Settings.",
            )
        }

        val formBuilder = FormBody.Builder()
            .add("client_id", clientId)
            .add("refresh_token", refreshToken)
            .add("grant_type", "refresh_token")
        if (settings.googleOAuthClientSecret.isNotBlank()) {
            formBuilder.add("client_secret", settings.googleOAuthClientSecret)
        }
        val req = Request.Builder()
            .url(TOKEN_ENDPOINT)
            .post(formBuilder.build())
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw GoogleDriveUnauthorizedException(
                    "Could not refresh Google Drive token (HTTP ${resp.code}). Please sign in again.",
                )
            }
            val obj = json.parseToJsonElement(body).jsonObject
            val newAccess = obj["access_token"]?.jsonPrimitive?.content.orEmpty()
            val expSec = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L
            if (newAccess.isBlank()) {
                throw GoogleDriveUnauthorizedException("Google token refresh returned empty access token")
            }
            preferences.saveGoogleOAuthTokens(
                accessToken = newAccess,
                refreshToken = null,
                expiryMs = System.currentTimeMillis() + expSec * 1000L,
            )
            newAccess
        }
    }

    suspend fun signOut() {
        cancelActiveSignIn()
        val settings = runCatching { preferences.settingsFlow.first() }.getOrNull()
        val tokenToRevoke = settings?.googleRefreshToken?.takeIf { it.isNotBlank() }
            ?: settings?.googleAccessToken?.takeIf { it.isNotBlank() }
        if (tokenToRevoke != null) {
            withContext(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url(REVOKE_ENDPOINT)
                        .post(FormBody.Builder().add("token", tokenToRevoke).build())
                        .build()
                    httpClient.newCall(req).execute().close()
                }
            }
        }
        preferences.clearGoogleOAuthSession()
    }

    private fun generateRandomUrlSafe(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    private fun sha256Base64Url(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }
}
