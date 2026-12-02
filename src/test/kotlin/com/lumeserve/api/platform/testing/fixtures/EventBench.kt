package com.lumeserve.api.platform.testing.fixtures

import com.lumeserve.api.platform.testing.fixtures.module.Hearings
import com.lumeserve.api.platform.testing.fixtures.module.WidgetListener
import com.lumeserve.api.platform.testing.fixtures.module.WidgetPublisher
import org.springframework.boot.test.context.TestComponent

@TestComponent
class EventBench(
    val hearings: Hearings,
    val rows: EventRows,
    val publisher: WidgetPublisher,
    val listener: WidgetListener,
)
