package com.sour.duoremote.ui.screens.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.sour.duoremote.protocol.api.ErrorText
import com.sour.duoremote.protocol.api.UuApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class LoginMode { QR, SMS }

enum class LoginField { PHONE, CODE }

enum class LoginNav { UP, DOWN, LEFT, RIGHT }

/** All focus stops on the bottom login pane, including every keypad key. */
sealed interface LoginFocusTarget {
    data object Refresh : LoginFocusTarget
    data object SmsToggle : LoginFocusTarget
    data object Phone : LoginFocusTarget
    data object Code : LoginFocusTarget
    data object Send : LoginFocusTarget
    data object Login : LoginFocusTarget
    data class Keypad(val index: Int) : LoginFocusTarget
}

/** 3x4 in-app numeric keypad labels; index 9 clears, index 11 is backspace. */
val LoginKeypadLabels: List<String> = listOf(
    "1", "2", "3",
    "4", "5", "6",
    "7", "8", "9",
    "清空", "0", "⌫",
)

/**
 * Activity-scoped login state shared by the top read-only pane and the bottom controls.
 * Owns the polling/cooldown jobs so both screens see the same state.
 *
 * SMS login has no system text fields: [activeField] decides where keypad presses land,
 * and [focusTarget] drives the manual focus ring so the gamepad can reach every key.
 */
class LoginController(
    private val api: UuApiClient,
    private val scope: CoroutineScope,
    private val onLoggedIn: () -> Unit,
) {
    var mode by mutableStateOf(LoginMode.QR)
        private set
    var focusTarget by mutableStateOf<LoginFocusTarget>(LoginFocusTarget.Refresh)
        private set
    var activeField by mutableStateOf(LoginField.PHONE)
        private set
    var sentNotice by mutableStateOf(false)
        private set

    var qr by mutableStateOf<UuApiClient.QrLogin?>(null)
    var qrLoading by mutableStateOf(false)
    var qrError by mutableStateOf<String?>(null)
    var qrStatus by mutableStateOf(1)
    var remaining by mutableStateOf(0)
    var expired by mutableStateOf(false)

    var countryCode by mutableStateOf("+86")
    var mobile by mutableStateOf("")
    var smsCode by mutableStateOf("")
    var smsSending by mutableStateOf(false)
    var smsLogging by mutableStateOf(false)
    var smsError by mutableStateOf<String?>(null)
    var cooldown by mutableStateOf(0)

    private var pollJob: Job? = null
    private var timerJob: Job? = null
    private var refreshJob: Job? = null
    private var cooldownJob: Job? = null
    private var completed = false

    val focusedTarget: LoginFocusTarget
        get() = focusTarget

    fun isFocused(target: LoginFocusTarget): Boolean = focusTarget == target

    fun switchMode(next: LoginMode) {
        if (mode == next) return
        mode = next
        smsError = null
        sentNotice = false
        if (next == LoginMode.SMS) {
            focusTarget = LoginFocusTarget.Phone
            activeField = LoginField.PHONE
        } else {
            focusTarget = LoginFocusTarget.Refresh
        }
    }

    fun toggleMode() {
        switchMode(if (mode == LoginMode.QR) LoginMode.SMS else LoginMode.QR)
    }

    fun focusOn(target: LoginFocusTarget) {
        focusTarget = target
        when (target) {
            LoginFocusTarget.Phone -> {
                activeField = LoginField.PHONE
                sentNotice = false
                smsError = null
            }

            LoginFocusTarget.Code -> {
                activeField = LoginField.CODE
                sentNotice = false
                smsError = null
            }

            else -> Unit
        }
    }

    /**
     * D-pad navigation graph. The right 3x4 keypad is fully connected to the form:
     * Right enters the keypad, Left leaves it, and Up/Down/Left/Right move inside the grid.
     */
    fun moveFocus(direction: LoginNav) {
        if (mode == LoginMode.QR) {
            focusTarget = when (direction) {
                LoginNav.UP, LoginNav.LEFT -> LoginFocusTarget.Refresh
                LoginNav.DOWN, LoginNav.RIGHT -> LoginFocusTarget.SmsToggle
            }
            return
        }
        val current = focusTarget
        if (current is LoginFocusTarget.Keypad) {
            val index = current.index
            val row = index / 3
            val col = index % 3
            when (direction) {
                LoginNav.UP -> if (row > 0) focusTarget = LoginFocusTarget.Keypad(index - 3)
                LoginNav.DOWN -> if (row < 3) focusTarget = LoginFocusTarget.Keypad(index + 3)
                LoginNav.RIGHT -> if (col < 2) focusTarget = LoginFocusTarget.Keypad(index + 1)
                LoginNav.LEFT -> {
                    if (col > 0) {
                        focusTarget = LoginFocusTarget.Keypad(index - 1)
                    } else {
                        focusTarget = when (row) {
                            0 -> LoginFocusTarget.Phone
                            1 -> LoginFocusTarget.Send
                            2 -> LoginFocusTarget.Login
                            else -> LoginFocusTarget.SmsToggle
                        }
                        if (focusTarget == LoginFocusTarget.Phone) activeField = LoginField.PHONE
                    }
                }
            }
            return
        }
        val next: LoginFocusTarget = when (current) {
            LoginFocusTarget.Phone -> when (direction) {
                LoginNav.DOWN -> LoginFocusTarget.Code
                LoginNav.RIGHT -> LoginFocusTarget.Keypad(0)
                else -> current
            }

            LoginFocusTarget.Code -> when (direction) {
                LoginNav.UP -> LoginFocusTarget.Phone
                LoginNav.DOWN -> LoginFocusTarget.Login
                LoginNav.RIGHT -> LoginFocusTarget.Send
                else -> current
            }

            LoginFocusTarget.Send -> when (direction) {
                LoginNav.UP -> LoginFocusTarget.Phone
                LoginNav.DOWN -> LoginFocusTarget.Login
                LoginNav.LEFT -> LoginFocusTarget.Code
                LoginNav.RIGHT -> LoginFocusTarget.Keypad(3)
            }

            LoginFocusTarget.Login -> when (direction) {
                LoginNav.UP -> LoginFocusTarget.Code
                LoginNav.DOWN -> LoginFocusTarget.SmsToggle
                LoginNav.RIGHT -> LoginFocusTarget.Keypad(6)
                else -> current
            }

            LoginFocusTarget.SmsToggle -> when (direction) {
                LoginNav.UP -> LoginFocusTarget.Login
                LoginNav.RIGHT -> LoginFocusTarget.Keypad(9)
                else -> current
            }

            else -> current
        }
        focusTarget = next
        when (next) {
            LoginFocusTarget.Phone -> {
                activeField = LoginField.PHONE
                sentNotice = false
                smsError = null
            }

            LoginFocusTarget.Code -> {
                activeField = LoginField.CODE
                sentNotice = false
                smsError = null
            }

            else -> Unit
        }
    }

    fun activateFocused(): Boolean = when (val target = focusTarget) {
        LoginFocusTarget.Refresh -> {
            refreshQr()
            true
        }

        LoginFocusTarget.SmsToggle -> {
            toggleMode()
            true
        }

        LoginFocusTarget.Phone -> {
            focusOn(LoginFocusTarget.Phone)
            true
        }

        LoginFocusTarget.Code -> {
            focusOn(LoginFocusTarget.Code)
            true
        }

        LoginFocusTarget.Send -> {
            sendSmsCode()
            true
        }

        LoginFocusTarget.Login -> {
            loginSms()
            true
        }

        is LoginFocusTarget.Keypad -> {
            pressKeypad(target.index)
            true
        }
    }

    /** Applies a keypad press to the active field; never touches the system IME. */
    fun pressKeypad(index: Int) {
        if (mode != LoginMode.SMS) return
        smsError = null
        sentNotice = false
        val target = activeField
        when (index) {
            in 0..8 -> appendDigit((index + 1).toString(), target)
            9 -> {
                if (target == LoginField.PHONE) mobile = "" else smsCode = ""
            }

            10 -> appendDigit("0", target)
            11 -> {
                if (target == LoginField.PHONE) {
                    mobile = mobile.dropLast(1)
                } else {
                    smsCode = smsCode.dropLast(1)
                }
            }
        }
    }

    private fun appendDigit(digit: String, target: LoginField) {
        if (target == LoginField.PHONE) {
            if (mobile.length < 15) mobile += digit
        } else if (smsCode.length < 6) {
            smsCode += digit
        }
    }

    fun start() {
        if (qr == null && !qrLoading && qrError == null) refreshQr()
    }

    fun refreshQr() {
        if (qrLoading) return
        pollJob?.cancel()
        timerJob?.cancel()
        refreshJob?.cancel()
        qrLoading = true
        qrError = null
        qr = null
        expired = false
        qrStatus = 1
        refreshJob = scope.launch {
            try {
                val created = api.generateQr()
                qr = created
                qrStatus = created.status
                startTimer()
                startPolling(created)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                qrError = ErrorText.friendly(e, "获取二维码失败")
                expired = true
            } finally {
                qrLoading = false
            }
        }
    }

    private fun startTimer() {
        timerJob?.cancel()
        val expiresAt = System.currentTimeMillis() + 180_000L
        timerJob = scope.launch {
            while (true) {
                val left = ((expiresAt - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L).toInt()
                remaining = left
                if (left == 0) {
                    expired = true
                    break
                }
                delay(500)
            }
        }
    }

    private fun startPolling(created: UuApiClient.QrLogin) {
        pollJob?.cancel()
        pollJob = scope.launch {
            var status = created.status
            while (true) {
                delay(1800)
                if (expired) break
                try {
                    val poll = api.pollQr(created.copy(status = status))
                    status = poll.status
                    qrStatus = status
                    if (status == 4) {
                        api.loginByQr(created)
                        completeLogin()
                        break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    qrError = ErrorText.friendly(e, "扫码状态获取失败")
                    expired = true
                    break
                }
            }
        }
    }

    fun sendSmsCode() {
        if (smsSending || cooldown > 0) return
        val digits = mobile.filter { it.isDigit() }
        if (digits.length < 4) {
            smsError = "请输入有效手机号"
            return
        }
        smsError = null
        sentNotice = false
        smsSending = true
        scope.launch {
            try {
                api.sendSmsCode(countryCode, digits)
                startCooldown()
                activeField = LoginField.CODE
                sentNotice = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                smsError = ErrorText.friendly(e, "验证码发送失败")
            } finally {
                smsSending = false
            }
        }
    }

    fun loginSms() {
        if (smsLogging) return
        val digits = mobile.filter { it.isDigit() }
        if (digits.length < 4 || smsCode.length != 6) {
            smsError = "请输入有效手机号和 6 位验证码"
            return
        }
        smsError = null
        sentNotice = false
        smsLogging = true
        scope.launch {
            try {
                api.loginBySms(countryCode, digits, smsCode)
                completeLogin()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                smsError = ErrorText.friendly(e, "登录失败")
            } finally {
                smsLogging = false
            }
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldown = 60
        cooldownJob = scope.launch {
            while (cooldown > 0) {
                delay(1000)
                cooldown -= 1
            }
        }
    }

    private fun completeLogin() {
        if (completed) return
        completed = true
        pollJob?.cancel()
        timerJob?.cancel()
        cooldownJob?.cancel()
        onLoggedIn()
    }

    fun dispose() {
        pollJob?.cancel()
        timerJob?.cancel()
        refreshJob?.cancel()
        cooldownJob?.cancel()
    }
}
