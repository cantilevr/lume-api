package com.lumeserve.api.listing.testing

import com.lumeserve.api.platform.testing.fixtures.InCommand
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(ListingBuilder::class, ListingRows::class, InCommand::class)
class ListingFixtures
