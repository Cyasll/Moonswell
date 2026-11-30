package com.antigravity.companion.system

import kotlinx.serialization.json.put

data class SensitiveScreenResult(
    val isSensitive: Boolean,
    val matchedReason: String? = null,
    val category: String = "other",
)

/**
 * Pure hit-zone geometry helper ensuring the Phone Use Kill Switch pill automatically
 * dodges synthetic gesture coordinates in addition to temporary touch pass-through.
 */
object PhoneUseKillZoneGuard {
    fun intersectsWithMargin(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        x: Float,
        y: Float,
        marginPx: Float,
    ): Boolean = x >= (left - marginPx) &&
        x <= (right + marginPx) &&
        y >= (top - marginPx) &&
        y <= (bottom + marginPx)

    fun computeDodgedOffsetX(
        currentOffsetX: Int,
        screenWidthPx: Int,
        targetX: Float,
    ): Int {
        val maxShift = (screenWidthPx * 0.34f).toInt().coerceAtLeast(1)
        // Push the pill cleanly to the opposite horizontal side of the target tap
        val targetOnLeftHalf = targetX < screenWidthPx * 0.5f
        val preferred = if (targetOnLeftHalf) maxShift else -maxShift
        return if (kotlin.math.abs(preferred - currentOffsetX) < maxShift / 2) {
            -preferred
        } else {
            preferred
        }
    }
}

/**
 * Safety & Manual-Handoff detector for Moonswell Phone Use:
 * Detects payment, transfer, password, OTP/SMS verification, CAPTCHA, and destructive uninstall screens
 * so Moonswell pauses smoothly for human handoff instead of blindly tapping or abruptly killing the task.
 */
object PhoneUseGuard {
    val unavailable = SensitiveScreenResult(true, category = "protected")

    fun handoffPayload(reason: SensitiveScreenResult) = kotlinx.serialization.json.buildJsonObject {
        put("sensitive_screen", true)
        put("status", "manual_handoff_required")
        put("category", reason.category)
    }


    private val PASSWORD_KEYWORDS = listOf(
        "输入密码", "登录密码", "支付密码", "银行卡密码", "手势密码", "验证密码",
        "password", "passcode", "pin code", "パスワード", "暗証番号", "비밀번호",
    )

    private val OTP_CAPTCHA_KEYWORDS = listOf(
        "短信验证码", "输入验证码", "获取验证码", "安全验证", "滑块验证", "拖动滑块",
        "图形验证", "人机验证", "按住拖动", "点选验证", "人脸核验", "身份验证",
        "验证码", "verification code", "one-time", "security code", "captcha", "verify you are human",
        "認証コード", "確認コード", "인증번호", "인증 코드",
    )

    private val PAYMENT_KEYWORDS = listOf(
        "确认支付", "立即付款", "立即支付", "确认付款", "输入支付密码",
        "免密支付", "指纹支付", "面容支付", "刷脸支付", "确认转账", "立即转账",
        "确认收款", "confirm payment", "pay now", "transfer money", "支払い", "送金", "결제", "송금",
    )

    private val DESTRUCTIVE_KEYWORDS = listOf(
        "卸载此应用", "确定要卸载", "格式化", "恢复出厂设置",
        "uninstall this app", "factory reset",
    )

    private val SENSITIVE_PACKAGES = setOf(
        "com.google.android.packageinstaller",
        "com.android.packageinstaller",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller", "com.android.systemui",
        "com.unionpay",
        "com.chinamworld.main",
        "com.icbc",
        "com.cmbchina.ccd.pluto.cmbActivity",
    )

    fun inspect(packageName: String?, visibleTexts: List<String>): SensitiveScreenResult {
        val pkg = packageName?.trim().orEmpty()
        if (pkg in SENSITIVE_PACKAGES) {
            return SensitiveScreenResult(
                isSensitive = true,
                matchedReason = "检测到高危系统/金融界面 ($pkg)",
                category = "protected",
            )
        }
        val combined = visibleTexts.joinToString(" ").lowercase()

        PAYMENT_KEYWORDS.firstOrNull { combined.contains(it.lowercase()) }?.let { hit ->
            return SensitiveScreenResult(
                isSensitive = true,
                matchedReason = "检测到支付/转账界面关键词「$hit」",
                category = "payment",
            )
        }
        PASSWORD_KEYWORDS.firstOrNull { combined.contains(it.lowercase()) }?.let { hit ->
            return SensitiveScreenResult(
                isSensitive = true,
                matchedReason = "检测到密码输入界面（「$hit」）",
                category = "password",
            )
        }
        OTP_CAPTCHA_KEYWORDS.firstOrNull { combined.contains(it.lowercase()) }?.let { hit ->
            return SensitiveScreenResult(
                isSensitive = true,
                matchedReason = "检测到验证码/人机验证界面（「$hit」）",
                category = "captcha",
            )
        }
        DESTRUCTIVE_KEYWORDS.firstOrNull { combined.contains(it.lowercase()) }?.let { hit ->
            return SensitiveScreenResult(
                isSensitive = true,
                matchedReason = "检测到高风险不可逆操作（「$hit」）",
                category = "confirm",
            )
        }
        return SensitiveScreenResult(false)
    }
}
