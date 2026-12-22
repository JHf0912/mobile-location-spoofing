package com.snake.mobilespoofing.account

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single door to the auth server for the app: wraps [AuthApi] and owns the local session.
 *
 * Login/register save the returned session (token + user) immediately. No password is stored or
 * logged. The live server has no profile-edit / change-password endpoints, so those repository
 * methods do not exist.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val api: AuthApi,
    private val sessionStore: AuthSessionStore,
) {
    fun cachedSession(): AuthSession? = sessionStore.load()

    fun cachedUser(): AuthUser? = sessionStore.getUser()

    fun cachedToken(): String? = sessionStore.load()?.token

    suspend fun health(): ServerHealth = api.health()

    /**
     * Registers and signs the new user in: the server returns a token right away.
     * [userCode] is the optional public ID; null/blank lets the server assign one.
     */
    suspend fun register(nickname: String, pass: String, userCode: String? = null): AuthSession {
        val session = api.register(nickname, pass, userCode)
        sessionStore.save(session)
        return session
    }

    suspend fun login(nickname: String, pass: String): AuthSession {
        val session = api.login(nickname, pass)
        sessionStore.save(session)
        return session
    }

    /** Fetches the user for [token] and refreshes the cached user when it belongs to the session. */
    suspend fun me(token: String): AuthUser {
        val user = api.me(token)
        if (sessionStore.load()?.token == token) sessionStore.updateUser(user)
        return user
    }

    /** Changes the nickname (server enforces a rolling 30-day cooldown) and refreshes the cache. */
    suspend fun updateNickname(token: String, nickname: String): AuthUser {
        val user = api.updateNickname(token, nickname)
        if (sessionStore.load()?.token == token) sessionStore.updateUser(user)
        return user
    }

    /** Uploads a compressed avatar; the server stores it and returns the refreshed user. */
    suspend fun uploadAvatar(token: String, imageBytes: ByteArray): AuthUser {
        val user = api.uploadAvatar(token, imageBytes)
        if (sessionStore.load()?.token == token) sessionStore.updateUser(user)
        return user
    }

    /** Removes the custom avatar; the server returns the user with an empty avatarUrl. */
    suspend fun removeAvatar(token: String): AuthUser {
        val user = api.removeAvatar(token)
        if (sessionStore.load()?.token == token) sessionStore.updateUser(user)
        return user
    }

    /**
     * Revokes the current session on the server, then clears it locally. If the network call
     * fails the local session is still cleared (the user is logged out on this device).
     */
    suspend fun logout() {
        val token = sessionStore.load()?.token
        try {
            if (token != null) api.logout(token)
        } finally {
            sessionStore.clear()
        }
    }

    suspend fun logout(token: String) {
        try {
            api.logout(token)
        } finally {
            sessionStore.clear()
        }
    }

    fun saveUser(user: AuthUser) = sessionStore.updateUser(user)

    fun clearSession() = sessionStore.clear()
}
