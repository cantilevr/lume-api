package com.lumeserve.api.platform.observability

enum class LogField(
    val key: String,
) {
    ACTOR("actor"),
    USE_CASE("use_case"),
    COMMAND_ID("command_id"),
    ACCOUNT_ID("account_id"),
    CAUSED_BY("caused_by"),
    LISTENER("listener"),
    JOB("job"),
    TOOL("tool"),
}
