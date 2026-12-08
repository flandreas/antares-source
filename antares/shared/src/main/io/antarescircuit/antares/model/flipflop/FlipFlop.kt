package io.antarescircuit.antares.model.flipflop

import io.antarescircuit.antares.model.Logic
import io.antarescircuit.antares.model.Trigger
import io.antarescircuit.antares.model.port.DigitalPort
import io.antarescircuit.jabbah.graph.model.Vertice
import io.antarescircuit.jabbah.graph.model.InputPort
import io.antarescircuit.jabbah.graph.model.OutputPort

/**
 * A bi-stable circuit that can store a digital bit.
 *
 * Contains properties, [InputPort]s and [OutputPort] common to all flip-flop implementations.
 * Implementation will have to add the signal [InputPort]s specific to the flip-flop variant.
 */
interface FlipFlop : Vertice {

    val arePresetAndClearUnconnected: Boolean get() =
        !presetInput.isConnected && !clearInput.isConnected

    /**
     * If `true`, the [FlipFlop] uses its [presetInput] and [clearInput].
     * Otherwise, they are ignored during simulation.
     */
    var usePresetClear: Boolean

    /**
     * If `true`, input changed don't cause immediate changes in output. Instead,
     * the input is captured in a temporary storage when [triggerInput] is asserted,
     * and then forwarded to the output when the inverted [triggerInput] is asserted.
     *
     * Only supported if [trigger] is [Trigger.EDGE].
     */
    var masterSlave: Boolean

    /**
     * If `true`, this [FlipFlop] supports selecting [trigger] by the user.
     * Some [FlipFlop] variants only allow [Trigger.EDGE]. Depends on the implementing class.
     */
    val supportTriggerSelection: Boolean

    /**
     * Determines what triggers this [FlipFlop] to store the signal from its inputs.
     * If set to `null`, [triggerInput] is not used.
     */
    var trigger: Trigger?

    /** Determines the [Logic] of [triggerInput]. */
    var triggerLogic: Logic

    /** Determines the [Logic] of [presetInput]. */
    var presetLogic: Logic

    /** Determines the [Logic] of [clearInput]. */
    var clearLogic: Logic

    /** The input for asynchronously setting the state to 1. Only active if [usePresetClear] is set. */
    val presetInput: DigitalPort

    /** The input for asynchronously clearing the state to 0. Only active if [usePresetClear] is set. */
    val clearInput: DigitalPort

    /** The input to trigger storing the signal from the inputs. */
    val triggerInput: DigitalPort

    /** The output producing the stored value. */
    val qOutput: DigitalPort

    /** The output producing the negated stored value.*/
    val qNegOutput: DigitalPort
}