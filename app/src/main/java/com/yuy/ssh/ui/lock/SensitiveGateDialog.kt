package com.yuy.ssh.ui.lock

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.yuy.ssh.lock.AppLockManager

/**
 * 6B：敏感操作（查看密码 / 导出私钥）的强制验证门。
 *
 * 规则（不再「只提示」）：
 * - 设备支持指纹 → BiometricPrompt（打开即弹，失败可改用应用锁 PIN）。
 * - 无指纹但有应用锁 PIN → 只能输 PIN。
 * - 两者都没有 → 直接拒绝（不显示内容）；先到 设置 → 安全 设置 PIN 或录入指纹。
 * 即使「应用锁」总开关没开，查看密码也必须过这一关。
 */
@Composable
fun SensitiveGateDialog(
    title: String,
    subtitle: String,
    lock: AppLockManager,
    onDismiss: () -> Unit,
    onVerified: () -> Unit,
) {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val biometricOk = remember { activity != null && canUseBiometric(activity) }
    val pinOk = remember { lock.hasPin() }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var usePin by remember { mutableStateOf(!biometricOk) }

    fun tryBiometric() {
        val act = activity ?: return
        if (!biometricOk) return
        promptBiometric(
            activity = act,
            title = title,
            subtitle = subtitle,
            negative = if (pinOk) "使用 PIN" else "取消",
            onSuccess = { onVerified() },
            onError = { msg ->
                error = msg
                if (pinOk) usePin = true
            },
        )
    }

    LaunchedEffect(Unit) { if (biometricOk && !usePin) tryBiometric() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                when {
                    biometricOk && !usePin -> {
                        Text("需要指纹验证才能继续。", style = MaterialTheme.typography.bodySmall)
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                        if (pinOk) {
                            TextButton(onClick = { error = null; usePin = true }) { Text("改用应用锁 PIN") }
                        }
                    }
                    pinOk -> {
                        Text(subtitle, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it.filter(Char::isDigit).take(12) },
                            label = { Text("应用锁 PIN") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                        )
                        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    }
                    else -> {
                        Text(
                            "未设置应用锁 PIN，且此设备未录入指纹，无法验证。\n" +
                                "请先到 设置 → 安全 设置应用锁 PIN，或在系统里录入指纹后再试。",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                biometricOk && !usePin -> TextButton(onClick = { tryBiometric() }) { Text("指纹验证") }
                pinOk -> TextButton(onClick = {
                    if (lock.verifyPin(pin)) onVerified() else { error = "PIN 不正确"; pin = "" }
                }) { Text("验证") }
                else -> {}
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
