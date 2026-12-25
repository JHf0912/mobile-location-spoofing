package com.snake.mobilespoofing

import android.app.Activity
import android.app.Application
import android.os.Bundle
import com.snake.mobilespoofing.core.location.AppStartupCoordinator
import com.snake.mobilespoofing.core.location.LocationManagerMockEngine
import com.snake.mobilespoofing.core.location.ProviderLeaseStore
import com.snake.mobilespoofing.service.PresenceHeartbeat
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Runs the cold-start provider cleanup.
 *
 * A `LocationManager` test provider lives in `system_server` and survives this process. If the app
 * was killed (crash, LMK, force-stop) while a session was running, the device keeps reporting the
 * last mock position to every app. The only recovery inside the app is this cleanup on the next
 * process start; force-stop itself never runs `onTerminate`.
 *
 * The cleanup runs on [Dispatchers.IO] and is serialized with a service start through
 * [startupCoordinator]. The service joins it before starting the runner, so the cleanup cannot
 * remove a provider the new session just registered.
 */
@HiltAndroidApp
class SpoofingApp : Application() {

    @Inject lateinit var leaseStore: ProviderLeaseStore
    @Inject lateinit var locationManagerEngine: LocationManagerMockEngine

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * Null until [onCreate]. The service uses it to mark its start and join cleanup; a null value
     * only happens in tests or if a component is created before the application.
     */
    var startupCoordinator: AppStartupCoordinator? = null
        private set

    override fun onCreate() {
        super.onCreate()
        startupCoordinator = AppStartupCoordinator(
            leaseStore = leaseStore,
            locationManagerEngine = locationManagerEngine,
            packageName = packageName,
            scope = applicationScope,
        )
        registerActivityLifecycleCallbacks(PresenceHeartbeatLifecycleCallbacks())
    }

    /**
     * Starts the online-presence heartbeat while at least one activity is visible and stops it when
     * the last activity disappears. Uses started/stopped (not resumed/paused) so a transient dialog
     * activity or a brief overlay does not flap the heartbeat.
     */
    private class PresenceHeartbeatLifecycleCallbacks : ActivityLifecycleCallbacks {
        private var visibleActivities = 0

        override fun onActivityStarted(activity: Activity) {
            visibleActivities++
            if (visibleActivities == 1) PresenceHeartbeat.start(activity)
        }

        override fun onActivityStopped(activity: Activity) {
            visibleActivities--
            if (visibleActivities == 0) PresenceHeartbeat.stop()
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }
}
