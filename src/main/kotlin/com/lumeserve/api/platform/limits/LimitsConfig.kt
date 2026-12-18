package com.lumeserve.api.platform.limits

import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@Configuration
@EnableConfigurationProperties(LimitSettings::class)
class LimitsConfig
