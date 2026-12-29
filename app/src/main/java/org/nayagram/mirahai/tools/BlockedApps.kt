package org.nayagram.mirahai.tools

/**
 * Code-enforced safety checks for blocked apps, sensitive fields/Luhn card numbers, and risky labels.
 */
object BlockedApps {

    private val BLOCKED_KEYWORDS = listOf(
        "bank", "banking", "wallet", "payment", "paypal", "paytm", "phonepe", "gpay",
        "tez", "venmo", "cashapp", "zelle", "stripe", "bhim", "upi", "credential",
        "authenticator", "totp", "authy", "1password", "bitwarden", "lastpass",
        "dashlane", "keepass", "password", "passcode", "binance", "coinbase",
        "metamask", "robinhood", "zerodha", "groww"
    )

    private val BLOCKED_PACKAGES = setOf(
        "com.google.android.apps.walletnfcrel",
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.paypal.android.p2pmobile",
        "com.venmo",
        "com.squareup.cash",
        "com.google.android.apps.authenticator2",
        "com.authy.authy",
        "com.azure.authenticator",
        "com.agilebits.onepassword",
        "com.x8bit.bitwarden",
        "com.lastpass.lpandroid",
        "com.dashlane",
        "keepass2android.keepass2android"
    )

    private val SENSITIVE_FIELD_HINTS = listOf(
        "password", "passcode", "pin", "cvv", "cvc", "security code", "card number",
        "credit card", "debit card", "ssn", "aadhaar", "otp",
        "পাসওয়ার্ড", "পাসওয়ার্ড", "পিন", "ওটিপি", "যাচাইকরণ কোড",
        "ভেরিফিকেশন কোড", "নিরাপত্তা কোড", "কার্ড নম্বর", "সিভিভি"
    )

    private val CRITICAL_TAP_LABELS = listOf(
        "confirm payment", "place order", "checkout", "purchase", "transfer",
        "unsend", "delete", "remove", "pay", "buy", "order", "book",
        "মুছুন", "ডিলিট", "সরান", "পেমেন্ট", "অর্থ প্রদান", "ট্রান্সফার",
        "স্থানান্তর", "কিনুন", "অর্ডার করুন", "বুকিং করুন"
    )

    private val SEND_SUBMIT_TAP_LABELS = listOf(
        "send", "post", "publish",
        "পাঠান", "পাঠিয়ে দিন", "প্রেরণ করুন", "প্রকাশ করুন", "পোস্ট করুন",
        "নিশ্চিত করুন", "সাবমিট করুন"
    )

    private val RISKY_TAP_LABELS = CRITICAL_TAP_LABELS + SEND_SUBMIT_TAP_LABELS

    fun isBlockedAppOrPackage(packageName: String?, appName: String? = null): Boolean {
        val pkg = packageName?.lowercase().orEmpty()
        val app = appName?.lowercase().orEmpty()
        if (pkg in BLOCKED_PACKAGES) return true
        return BLOCKED_KEYWORDS.any { kw -> pkg.contains(kw) || app.contains(kw) }
    }

    fun isSensitiveTextInput(isPasswordNode: Boolean, nodeLabel: String, textToType: String): Boolean {
        if (isPasswordNode) return true
        val lowerLabel = nodeLabel.lowercase()
        if (SENSITIVE_FIELD_HINTS.any { lowerLabel.contains(it) }) return true
        return containsLuhnCardNumber(textToType)
    }

    fun isRiskyTapLabel(label: String, includeSendLabels: Boolean = true): Boolean {
        val normalized = label.lowercase().trim()
        if (normalized.isEmpty() || normalized == "(no label)") return false
        val list = if (includeSendLabels) RISKY_TAP_LABELS else CRITICAL_TAP_LABELS
        return list.any { risky ->
            Regex("""(?<![\p{L}\p{N}])${Regex.escape(risky)}(?![\p{L}\p{N}])""").containsMatchIn(normalized)
        }
    }

    fun isCriticalFinancialOrDeleteLabel(label: String): Boolean =
        isRiskyTapLabel(label, includeSendLabels = false)

    private fun containsLuhnCardNumber(input: String): Boolean {
        // \p{Nd} includes decimal digits from scripts such as Bengali and Arabic.
        val candidates = Regex("""[\p{Nd}\s-]{13,25}""").findAll(input)
        for (match in candidates) {
            val digits = match.value.filter { it.isDigit() }
            if (digits.length in 13..19 && passesLuhn(digits)) return true
        }
        return false
    }

    private fun passesLuhn(digits: String): Boolean {
        var sum = 0
        var alternate = false
        for (i in digits.length - 1 downTo 0) {
            // Char.digitToIntOrNull handles Unicode decimal digits, unlike subtracting '0'.
            var n = digits[i].digitToIntOrNull() ?: return false
            if (alternate) {
                n *= 2
                if (n > 9) n -= 9
            }
            sum += n
            alternate = !alternate
        }
        return sum % 10 == 0
    }
}
