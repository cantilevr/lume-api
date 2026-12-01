package com.lumeserve.api.platform.testing.fixtures

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(
    TestDatabase::class,
    CallController::class,
    RefusingController::class,
    LeakingController::class,
    ThrowingFilter::class,
    MdcProbe::class,
    Spans::class,
)
class WebFixtures
