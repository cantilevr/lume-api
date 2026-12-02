package com.lumeserve.api.notification.internal.core.application.service

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.IssuedLink
import com.lumeserve.api.platform.command.OutsideAccount
import com.lumeserve.api.shared.MagicLinkId
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class LinkIssuer(
    private val identity: IdentityApi,
) {
    @Transactional
    @OutsideAccount
    fun issue(link: MagicLinkId): IssuedLink? = identity.issueLink(link)
}
