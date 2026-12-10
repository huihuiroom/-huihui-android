package com.github.kr328.clash.util

import android.os.DeadObjectException
import com.github.kr328.clash.common.log.Log
import com.github.kr328.clash.remote.Remote
import com.github.kr328.clash.service.remote.IClashManager
import com.github.kr328.clash.service.remote.IProfileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.CoroutineContext

private const val REMOTE_WAIT_MS = 1500L

private class RemoteNotReadyException : IllegalStateException("Remote service is not ready")

val remoteReady: Boolean
    get() = Remote.service.available

private suspend fun <T> awaitRemote(block: () -> T): T? {
    if (!remoteReady) return null

    return withTimeoutOrNull(REMOTE_WAIT_MS) {
        block()
    }
}

suspend fun <T> withClash(
    context: CoroutineContext = Dispatchers.IO,
    block: suspend IClashManager.() -> T
): T {
    while (true) {
        val remote = awaitRemote { Remote.service.remote.get() }
            ?: throw RemoteNotReadyException()
        val client = remote.clash()

        try {
            return withContext(context) { client.block() }
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: DeadObjectException) {
            Log.w("Remote services panic")

            Remote.service.remote.reset(remote)
        }
    }
}

suspend fun <T> withProfile(
    context: CoroutineContext = Dispatchers.IO,
    block: suspend IProfileManager.() -> T
): T {
    while (true) {
        val remote = awaitRemote { Remote.service.remote.get() }
            ?: throw RemoteNotReadyException()
        val client = remote.profile()

        try {
            return withContext(context) { client.block() }
        } catch (e: TimeoutCancellationException) {
            throw e
        } catch (e: DeadObjectException) {
            Log.w("Remote services panic")

            Remote.service.remote.reset(remote)
        }
    }
}
