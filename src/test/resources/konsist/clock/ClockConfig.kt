package com.lumeserve.api.platform.jobs

import java.time.Clock

class ClockConfig {
    fun clock(): Clock = Clock.systemUTC()
}
