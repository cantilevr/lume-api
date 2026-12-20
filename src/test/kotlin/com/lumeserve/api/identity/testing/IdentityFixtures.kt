package com.lumeserve.api.identity.testing

import com.lumeserve.api.platform.testing.fixtures.InCommand
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(
    PersonBuilder::class,
    AgentBuilder::class,
    AuthorizationRows::class,
    ClientRows::class,
    ConnectionRows::class,
    FakeClientMetadataFetcher::class,
    InCommand::class,
    LinkRows::class,
    OAuthTokenRows::class,
    RequestedLinks::class,
    SessionBuilder::class,
    SweptRows::class,
)
class IdentityFixtures
