package fixture.modulith.clean.a

import fixture.modulith.clean.b.BApi

class Caller(
    private val b: BApi,
) {
    fun call(): String = b.name()
}
