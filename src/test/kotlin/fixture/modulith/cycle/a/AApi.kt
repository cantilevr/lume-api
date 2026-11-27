package fixture.modulith.cycle.a

import fixture.modulith.cycle.b.BApi

class AApi(
    private val b: BApi,
) {
    fun name(): String = b.name()
}
