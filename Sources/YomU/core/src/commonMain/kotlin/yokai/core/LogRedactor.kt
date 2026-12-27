package yokai.core

private val LOG_URL_QUERY_OR_FRAGMENT_REGEX = Regex(
    """((?:https?|yokai|tachiyomi)://[^\s?#]+)[?#][^\s"']*""",
    RegexOption.IGNORE_CASE,
)
private val LOG_HEADER_SECRET_REGEX = Regex(
    """(?im)((?:authorization|proxy-authorization|cookie|set-cookie|x-api-key|x-auth-token)\s*:\s*)[^\r\n]+""",
)
private val LOG_BEARER_REGEX = Regex("""(?i)\b((?:bearer|basic)\s+)[A-Za-z0-9._\-+/=]+""")
private val LOG_PARAM_SECRET_REGEX = Regex(
    """(?i)((?:access_token|refresh_token|token|code_verifier|code_challenge|code|password|passwd|secret|api_?key|session|cookie|state)\s*=\s*)[^\s&;"']+""",
)
private val LOG_JSON_SECRET_REGEX = Regex(
    """(?i)("(?:access_token|refresh_token|token|code_verifier|code_challenge|password|passwd|secret|api_?key|session|cookie|state)"\s*:\s*")[^"]*(")""",
)

fun redactSensitiveLogLines(raw: String): String =
    raw
        .replace(LOG_URL_QUERY_OR_FRAGMENT_REGEX, "$1?<redacted>")
        .replace(LOG_HEADER_SECRET_REGEX, "$1<redacted>")
        .replace(LOG_BEARER_REGEX, "$1<redacted>")
        .replace(LOG_PARAM_SECRET_REGEX, "$1<redacted>")
        .replace(LOG_JSON_SECRET_REGEX, "$1<redacted>$2")
