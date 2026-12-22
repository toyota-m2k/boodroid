package io.github.toyota32k.boodroid.auth

import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.MainActivity
import io.github.toyota32k.boodroid.auth.HashUtils.encodeBase64
import io.github.toyota32k.boodroid.auth.HashUtils.encodeHex
import io.github.toyota32k.boodroid.data.NetClient
import io.github.toyota32k.boodroid.dialog.PasswordDialog
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.dialog.UtDialogHelper
import io.github.toyota32k.dialog.UtDialogHostManager
import io.github.toyota32k.dialog.task.UtImmortalTask
import io.github.toyota32k.dialog.task.UtImmortalTaskManager
import io.github.toyota32k.dialog.task.createViewModel
import io.github.toyota32k.dialog.task.withActivity
import io.github.toyota32k.dialog.task.withOwner
import io.github.toyota32k.logger.UtLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import kotlin.time.Duration.Companion.milliseconds

class Authentication {
    companion object {
        const val PWD_SEED = "y6c46S/PBqd1zGFwghK2AFqvSDbdjl+YL/DKXgn/pkECj0x2fic5hxntizw5"
        val logger = UtLog("Auth", BooApplication.logger)
    }
    var authToken:String? = null
        private set
    var challenge:String? = null
        private set
    val authenticated = MutableStateFlow(false)


    fun reset() {
        authToken = null
        challenge = null
        authenticated.value = false
    }

    private fun challengeFromResponse(res: Response):String {
        if(res.code != 401 || res.body.contentType() != "application/json".toMediaType()) {
            throw IllegalStateException("unknown response from the server.")
        }
        val body = res.body.use { it.string() }
        val j =  JSONObject(body)
        return j.optString("challenge").apply { challenge = this }
    }

    private fun authTokenFromResponse(res:Response):String {
        if(res.code!=200 || res.body.contentType() != "application/json".toMediaType()) {
            throw IllegalStateException("unknown response from the server.")
        }
        val body = res.body.use { it.string() }
        val j =  JSONObject(body)
        return j.optString("token").apply { authToken = this }
    }

    private suspend fun getChallenge():String {
        val url = AppViewModel.url.auth("")
        val req = Request.Builder()
            .url(url)
            .get()
            .build()
        return challengeFromResponse(NetClient.executeAsync(req))
    }

    private fun getPassPhrase(password:String, challenge:String) : String {
        val hashedPassword = HashUtils.sha256(password, PWD_SEED).encodeHex()
        return HashUtils.sha256(challenge, hashedPassword).encodeBase64()
    }

    suspend fun authWithPassword(password:String) : Boolean {
        return withContext(Dispatchers.IO) {
            val challenge = challenge ?: getChallenge()
            val passPhrase = getPassPhrase(password, challenge)
            val url = AppViewModel.url.auth
            val req = Request.Builder()
                .url(url)
                .put(passPhrase.toRequestBody("text/plain".toMediaType()))
                .build()
            val res = NetClient.executeAsync(req)
            if(res.code==200) {
                // OK
                authTokenFromResponse(res)
                authenticated.value = true
                true
            } else {
                val c = challengeFromResponse(res)
                if(c!=challenge) {
                    authWithPassword(password)
                } else {
                    false
                }
            }
        }
    }

    private suspend fun checkAuthToken():Boolean {
        val token = authToken ?: return false
        return withContext(Dispatchers.IO) {
            val url = AppViewModel.url.auth(token)
            val req = Request.Builder()
                .url(url)
                .get()
                .build()
            val res = NetClient.executeAsync(req)
            if (res.code == 200) {
                // OK
                true
            } else {
                challengeFromResponse(res)
                false
            }
        }

    }

    suspend fun authenticate(force:Boolean=false):Boolean {
        if(!AppViewModel.instance.needAuth) return true
        if(!force && checkAuthToken()) return true

        val tag = "Authentication.authenticate"
        return try {
            UtImmortalTask.awaitTaskResult(tag) {
                createViewModel<PasswordDialog.PasswordViewModel> {
                    authentication = this@Authentication
                }
                showDialog(taskName) { PasswordDialog() }.status.ok
            }
        } catch(e: IllegalStateException) {
            if (e.message?.startsWith("task already running")==true) {
                UtImmortalTaskManager.mortalInstanceSource.withOwner { owner->
                    val activity = owner.asActivity()
                    if (activity!=null) {
                        val dlg = UtDialogHelper.findDialog(activity, tag)
                        if (dlg !=null) {
                            logger.warn("previous PasswordDialog remains in hidden.")
                            dlg.cancel()
                        }
                    }
                }
            }
            false
        } catch(e: Throwable) {
            logger.error(e)
            false
        }
    }

    private val mutex = Mutex()
    private val scope by lazy { CoroutineScope(Dispatchers.Main) }
    fun withAuth(force:Boolean=false, fn: ()->Unit) {
        if(!AppViewModel.instance.needAuth) {
            fn()
            return
        }
        scope.launch {
            logger.debug()
            mutex.withLock {
                if (authenticate(force)) {
                    fn()
                }
            }
        }
    }
}