package deltazero.amarok.utils

import com.topjohnwu.superuser.Shell
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlinx.coroutines.suspendCancellableCoroutine

// Submitted shell work outlives coroutine cancellation. Wait for it before reversing.
suspend fun Shell.Job.await(): Shell.Result = suspendCoroutine { cont ->
  submit { result -> cont.resume(result) }
}

suspend fun awaitShell(): Shell = suspendCancellableCoroutine { cont ->
  Shell.getShell { shell -> cont.resume(shell) }
}
