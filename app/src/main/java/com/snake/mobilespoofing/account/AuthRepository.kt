package com.snake.mobilespoofing.account

import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single door to the auth server for the app: wraps [AuthApi] and owns the local session.
 *
 * Login saves the returned session (token + user) immediately; [me] is called with the cached
 * token by `MainViewModel.restoreSession()`. No password is stored or logged.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val api: AuthApi,
    private val sessionStore: AuthSessionStore,
) {
    fun cachedSession(): AuthSession? = sessionStore.load()

    fun getSession(): AuthSession? = sessionStore.load()

    fun cachedUser(): AuthUser? = sessionStore.getUser()

    fun saveSession(session: AuthSession) = sessionStore.save(session)

    suspend fun health(): ServerHealth = api.health()

    suspend fun register(username: String, password: String, nickname: String? = null): AuthUser =
        api.register(username, password, nickname)

    suspend fun login(username: String, password: String): AuthSession {
        val session = api.login(username, password)
        sessionStore.save(session)
        return session
    }

    suspend fun me(token: String): AuthUser = api.me(token)

    suspend fun updateProfile(
        token: String,
        nickname: String? = null,
        email: String? = null,
        bio: String? = null,
    ): AuthUser {
        val user = api.updateProfile(token, nickname, email, bio)
        sessionStore.updateUser(user)
        return user
    }

    suspend fun changePassword(token: String, oldPassword: String, newPassword: String) {
        api.changePassword(token, oldPassword, newPassword)
    }

    fun saveUser(user: AuthUser) = sessionStore.updateUser(user)

    fun clearSession() = sessionStore.clear()
}
