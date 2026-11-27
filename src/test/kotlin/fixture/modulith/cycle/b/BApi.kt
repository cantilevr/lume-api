package fixture.modulith.cycle.b

import fixture.modulith.cycle.a.AApi

class BApi(
    private val a: AApi?,
) {
    fun name(): String = a?.toString().orEmpty()
}
