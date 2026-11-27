package fixture.modulith.reach.a

import fixture.modulith.reach.b.internal.Hidden

class Caller(
    private val hidden: Hidden,
) {
    fun call(): String = hidden.name()
}
