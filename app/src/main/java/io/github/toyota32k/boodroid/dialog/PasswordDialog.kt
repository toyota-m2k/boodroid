package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.auth.Authentication
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.UtGuardColor
import io.github.toyota32k.compose.dialog.UtTaskBusyException
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * パスワードを入力して認証するダイアログ（Compose 版）。
 * Done で認証し、成功したら閉じる。失敗したらメッセージを出して入力を続ける。
 */
class PasswordDialog(title: String) : UtComposeDialog() {
    class PasswordViewModel : UtComposeTaskViewModel() {
        lateinit var authentication: Authentication
        val password = MutableStateFlow("")
        val message = MutableStateFlow("")
        val busy = MutableStateFlow(false)

        /** 認証する。成功なら true */
        suspend fun check(): Boolean {
            busy.value = true
            return try {
                if (authentication.authWithPassword(password.value)) {
                    true
                } else {
                    message.value = "Try again ..."
                    false
                }
            } catch (e: Throwable) {
                BooApplication.logger.error(e)
                message.value = "Fatal Error."
                false
            } finally {
                busy.value = false
            }
        }
    }

    companion object {
        private const val TASK_NAME = "Authentication.authenticate"

        /**
         * パスワードダイアログを出して認証する。
         * @return 認証できたら true、キャンセルされたら（またはエラーなら）false
         */
        suspend fun show(authentication: Authentication, title: String): Boolean {
            return try {
                UtComposeTask.awaitResult(TASK_NAME) {
                    createViewModel<PasswordViewModel>().authentication = authentication
                    showDialog(PasswordDialog(title)).status.ok
                }
            } catch (e: UtTaskBusyException) {
                // 表示中にもう一度呼ばれた（一覧の取得と withAuth が重なったなど）。後から来たほうは認証しなかったことにする（以前と同じ）
                BooApplication.logger.warn("password dialog is already shown.")
                false
            } catch (e: Throwable) {
                BooApplication.logger.error(e)
                false
            }
        }
    }

    init {
        this.title = title
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.COMPACT
        guardColor = UtGuardColor.THEME_DIM
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        return owner.createViewModel<PasswordViewModel>().check()
    }

    @Composable
    override fun Content() {
        val vm = viewModel<PasswordViewModel>()
        val password by vm.password.collectAsState()
        val message by vm.message.collectAsState()
        // SideEffect の中だけで読む値は、by で受けると変化を購読できない（再コンポーズされない）ので、ここで読む
        val busy = vm.busy.collectAsState().value
        SideEffect {
            bodyGuardVisible = busy
            progressOnTitleBar = busy
            leftButtonEnabled = !busy
            rightButtonEnabled = !busy && password.isNotEmpty()
        }

        var visible by rememberSaveable { mutableStateOf(false) }
        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(Unit) { focusRequester.requestFocus() }

        Column(Modifier.padding(horizontal = 22.dp, vertical = 22.dp)) {
            OutlinedTextField(
                value = password,
                onValueChange = { vm.password.value = it },
                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                label = { Text(stringResource(R.string.password_hint)) },
                singleLine = true,
                visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (password.isNotEmpty() && !busy) onPositive() }),
                trailingIcon = {
                    IconButton(onClick = { visible = !visible }) {
                        Icon(painterResource(if (visible) R.drawable.ic_visibility_off else R.drawable.ic_visibility), contentDescription = null)
                    }
                },
            )
            if (message.isNotEmpty()) {
                Text(message, Modifier.padding(top = 10.dp))
            }
        }
    }
}
