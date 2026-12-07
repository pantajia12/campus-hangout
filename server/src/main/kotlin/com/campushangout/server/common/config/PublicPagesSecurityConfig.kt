package com.campushangout.server.common.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain

/**
 * Public pages that must open without signing in: the terms, the privacy policy and the account
 * deletion page (Google Play asks for web links to these). They live in resources/static/legal.
 * A separate filter chain, checked before the API chain, so the API security rules stay as they are.
 */
@Configuration
class PublicPagesSecurityConfig {

    @Bean
    @Order(1)
    fun publicPagesFilterChain(http: HttpSecurity): SecurityFilterChain =
        http
            .securityMatcher("/legal/**")
            .authorizeHttpRequests { it.anyRequest().permitAll() }
            .csrf { it.disable() }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .httpBasic { it.disable() }
            .formLogin { it.disable() }
            .build()
}
