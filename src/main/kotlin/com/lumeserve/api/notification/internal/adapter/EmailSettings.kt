package com.lumeserve.api.notification.internal.adapter

import org.springframework.boot.context.properties.ConfigurationProperties

@ConfigurationProperties("lume.email")
data class EmailSettings(
    val sender: String,
    val from: String,
    val resendApiKey: String? = null,
) {
    override fun toString() = "EmailSettings(sender=$sender, from=$from)"
}
