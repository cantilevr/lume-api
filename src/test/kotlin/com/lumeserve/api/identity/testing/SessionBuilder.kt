package com.lumeserve.api.identity.testing

import com.lumeserve.api.identity.IdentityApi
import com.lumeserve.api.identity.LinkPurpose
import com.lumeserve.api.identity.internal.adapter.security.SessionCookie
import com.lumeserve.api.identity.internal.core.application.port.SessionRepository
import com.lumeserve.api.identity.internal.core.application.service.SessionStore
import com.lumeserve.api.identity.internal.core.domain.Session
import com.lumeserve.api.identity.internal.core.domain.Token
import com.lumeserve.api.shared.MagicLinkId
import org.springframework.boot.test.context.TestComponent
import org.springframework.http.HttpHeaders
import java.util.function.Consumer

@TestComponent
class SessionBuilder(
    private val people: PersonBuilder,
    private val identity: IdentityApi,
    private val store: SessionStore,
    private val sessions: SessionRepository,
) {
    fun signedIn(person: TestPerson): Consumer<HttpHeaders> = withCookie(signIn(person))

    fun signIn(
        person: TestPerson,
        userAgent: String = "lume-test",
    ): Token = store.signIn(aLiveLink(person).token, userAgent).token

    fun aLiveLink(
        person: TestPerson,
        purpose: LinkPurpose = LinkPurpose.SIGN_IN,
    ): LiveLink {
        val issued = checkNotNull(identity.issueLink(people.aRequestedLink(person, purpose)))
        return LiveLink(issued.link, Token(issued.token))
    }

    fun issueAgain(link: MagicLinkId): Token = Token(checkNotNull(identity.issueLink(link)).token)

    fun sessionOf(token: Token): Session = checkNotNull(sessions.findByTokenHash(token.hash()))

    data class LiveLink(
        val id: MagicLinkId,
        val token: Token,
    )

    companion object {
        fun withCookie(token: Token): Consumer<HttpHeaders> =
            Consumer { it.add(HttpHeaders.COOKIE, "${SessionCookie.NAME}=${token.value}") }
    }
}
