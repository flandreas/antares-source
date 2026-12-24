package io.antarescircuit.model.arithmetic

import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.antares.model.signal.BitWidth
import io.antarescircuit.antares.model.signal.DigitalSignal
import io.antarescircuit.antares.model.vertice.AdjustableBitWidth

interface ArithmeticComponent : AdjustableBitWidth {
    var bitWidth: BitWidth
    val inputA: DigitalPort get() = getPort<DigitalSignal>(1) as DigitalPort
    val inputB: DigitalPort get() = getPort<DigitalSignal>(2) as DigitalPort
    val secondaryInput: DigitalPort get() = getPort<DigitalSignal>(3) as DigitalPort
    val resultPort: DigitalPort get() = getPort<DigitalSignal>(4) as DigitalPort
}

interface DualOutputArithmeticComponent : ArithmeticComponent {
    val secondaryOutput: DigitalPort get() = getPort<DigitalSignal>(5) as DigitalPort
}
