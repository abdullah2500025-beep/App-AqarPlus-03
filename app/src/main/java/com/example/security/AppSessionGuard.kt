package com.example.security

/**
 * Lifecycle-tied guard tracking legitimate external Android activities (document/photo pickers,
 * CreateDocument SAF exports, share intents, dialer, system settings) launched while the app is
 * unlocked so returning from those flows does not falsely re-lock the session.
 *
 * Security invariants:
 * - This guard NEVER unlocks an already locked session.
 * - Any pending/awaiting external-flow flag is cleared immediately in [onActivityResumed],
 *   so subsequent backgrounding always re-locks cleanly.
 */
object AppSessionGuard {

    @Volatile
    private var pendingExternalFlow: Boolean = false

    @Volatile
    private var awaitingExternalReturn: Boolean = false

    @Synchronized
    fun markExternalFlowStarting() {
        pendingExternalFlow = true
    }

    @Synchronized
    fun cancelPendingExternalFlow() {
        pendingExternalFlow = false
        awaitingExternalReturn = false
    }

    @Synchronized
    fun shouldSuppressLockOnStop(isChangingConfigurations: Boolean): Boolean {
        if (isChangingConfigurations) {
            return true
        }
        if (pendingExternalFlow) {
            pendingExternalFlow = false
            awaitingExternalReturn = true
            return true
        }
        return false
    }

    @Synchronized
    fun onActivityResumed() {
        pendingExternalFlow = false
        awaitingExternalReturn = false
    }

    @Synchronized
    fun reset() {
        pendingExternalFlow = false
        awaitingExternalReturn = false
    }

    @Synchronized
    fun hasActiveExternalTransition(): Boolean = pendingExternalFlow || awaitingExternalReturn
}
