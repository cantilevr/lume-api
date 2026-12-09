package com.lumeserve.api.listing.testing

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.context.annotation.Import

@TestConfiguration(proxyBeanMethods = false)
@Import(ListingBuilder::class, ListingRows::class)
class ListingFixtures
