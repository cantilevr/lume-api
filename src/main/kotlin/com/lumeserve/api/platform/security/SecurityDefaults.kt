package com.lumeserve.api.platform.security

import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration
import org.springframework.context.annotation.Bean
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain

@AutoConfiguration(
    before = [
        ServletWebSecurityAutoConfiguration::class,
        ManagementWebSecurityAutoConfiguration::class,
    ],
)
class SecurityDefaults {
    @Bean
    @ConditionalOnMissingBean
    fun permissionGate(): PermissionGate = DenyingPermissionGate()

    @Bean
    @ConditionalOnMissingBean
    fun productGate(): ProductGate = NoProductGate()

    @Bean
    @ConditionalOnMissingBean
    fun noCredentialsChain(http: HttpSecurity): SecurityFilterChain =
        http
            .csrf { it.disable() }
            .headers { it.disable() }
            .anonymous { it.disable() }
            .requestCache { it.disable() }
            .logout { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .authorizeHttpRequests { it.anyRequest().permitAll() }
            .build()
}
