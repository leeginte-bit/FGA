package io.github.fate_grand_automata.scripts.modules.smart

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.locations.BattleScreenLocations
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject

/**
 * Reads the NP gauges on the battle screen.
 */
@ScriptScope
class NpGaugeReader @Inject constructor(
    api: IFgoAutomataApi
) : IFgoAutomataApi by api {
    /**
     * The NP percentage of the Servant in [slot], capped at 100.
     * Only meaningful while the battle screen is shown and a Servant is in [slot].
     */
    fun read(slot: FieldSlot): Int {
        val brightness = (0 until BattleScreenLocations.NpGaugeSegments).map { segment ->
            locations.battle.npGaugeSegmentRegion(slot, segment).brightness()
        }

        return NpGauge.percent(brightness)
    }

    /**
     * The NP percentage of every Servant in [slots], all read from the same screenshot.
     */
    fun readAll(slots: Collection<FieldSlot>): Map<FieldSlot, Int> =
        useSameSnapIn {
            slots.associateWith { read(it) }
        }
}
