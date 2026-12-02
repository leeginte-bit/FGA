package io.github.fate_grand_automata.scripts.modules.smart

import io.github.fate_grand_automata.scripts.IFgoAutomataApi
import io.github.fate_grand_automata.scripts.models.CommandCard
import io.github.fate_grand_automata.scripts.models.FieldSlot
import io.github.fate_grand_automata.scripts.models.NPUsage
import io.github.fate_grand_automata.scripts.models.ServantTarget
import io.github.fate_grand_automata.scripts.models.TeamSlot
import io.github.fate_grand_automata.scripts.models.skills
import io.github.fate_grand_automata.scripts.models.toFieldSlot
import io.github.fate_grand_automata.scripts.modules.Caster
import io.github.fate_grand_automata.scripts.modules.ServantTracker
import io.github.fate_grand_automata.scripts.modules.SkillSpam
import io.github.lib_automata.dagger.ScriptScope
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds

/**
 * Plays a turn without a skill command: reads the NP gauges and the skills that are off cooldown,
 * lets [SmartTurnPlanner] decide, uses the skills and returns the NPs to fire.
 *
 * Learns how much NP each skill charges by reading the gauges before and after using it.
 * What it learns is kept for the whole script run, per party position.
 */
@ScriptScope
class SmartBattle @Inject constructor(
    api: IFgoAutomataApi,
    private val servantTracker: ServantTracker,
    private val caster: Caster,
    private val npGaugeReader: NpGaugeReader
) : IFgoAutomataApi by api {
    private companion object {
        /** Smaller NP changes are reading noise, not a charge */
        const val MIN_CHARGE = 10

        /** The NP gauge fills with a short animation after a charge */
        val gaugeAnimationWait = 0.5.seconds
    }

    private val knownCharge = mutableMapOf<TeamSlot, MutableMap<Int, Int>>()

    private var npsLastTurn = emptySet<FieldSlot>()

    /**
     * Remembers whose NPs were chosen this turn, by this class or by the skill command.
     */
    fun npsChosen(npUsage: NPUsage) {
        npsLastTurn = npUsage.nps.map { it.toFieldSlot() }.toSet()
    }

    /**
     * Some Servants (e.g. Aoko) transform when they use their NP. Tells [ServantTracker] about
     * it before it checks the field, so the new form is kept as the same Servant.
     * Does nothing for Servants that look the same as before.
     */
    fun checkTransformations() {
        npsLastTurn.forEach { servantTracker.servantTransformed(it) }
        npsLastTurn = emptySet()
    }

    fun playTurn(isFirstTurnOfRun: Boolean = false): NPUsage {
        val deployed = servantTracker.deployed.toMap()

        if (deployed.isEmpty()) {
            return NPUsage.none
        }

        // Some delay for skill icons to be loaded
        SkillSpam.skillSpamDelay.wait()

        val plan = SmartTurnPlanner.plan(readStates(deployed), isFirstTurnOfRun)
        val attacker = plan.attacker ?: return NPUsage.none

        plan.chargeSkills.forEach { use(it, deployed) }

        if (plan.chargeSkills.isNotEmpty() && readNp(deployed).values.none { NpGauge.isReady(it) }) {
            // The charge fell short, keep the buffs for a turn that can fire
            return NPUsage.none
        }

        plan.buffSkills
            .filter { isSkillReady(it.owner, it.skillIndex, deployed) }
            .forEach { use(it, deployed) }

        val readyNps = readNp(deployed)
            .filterValues { NpGauge.isReady(it) }
            .keys
            // Fire the attacker's NP first
            .sortedBy { it != attacker }
            .map { it.np() }
            .toSet()

        return NPUsage(readyNps, cardsBeforeNP = 0)
    }

    private fun readStates(deployed: Map<FieldSlot, TeamSlot>): List<ServantState> =
        useSameSnapIn {
            deployed.map { (slot, teamSlot) ->
                ServantState(
                    slot = slot,
                    np = npGaugeReader.read(slot),
                    readySkills = (0..2).filter { isSkillReady(slot, it, deployed) },
                    knownCharge = knownCharge[teamSlot].orEmpty()
                )
            }
        }

    private fun readNp(deployed: Map<FieldSlot, TeamSlot>): Map<FieldSlot, Int> {
        gaugeAnimationWait.wait()

        return npGaugeReader.readAll(deployed.keys)
    }

    /**
     * A skill is off cooldown when its icon looks like it did at the start of the run.
     */
    private fun isSkillReady(slot: FieldSlot, skillIndex: Int, deployed: Map<FieldSlot, TeamSlot>): Boolean {
        val teamSlot = deployed[slot] ?: return false
        val readyIcon = servantTracker.checkImages[teamSlot]?.skills?.getOrNull(skillIndex)
            ?: return false

        return readyIcon in locations.battle.imageRegion(slot.skills()[skillIndex])
    }

    private fun use(choice: SkillChoice, deployed: Map<FieldSlot, TeamSlot>) {
        val owner = deployed[choice.owner] ?: return
        val before = npGaugeReader.readAll(deployed.keys)

        val used = caster.castServantSkillAutoTarget(
            skill = choice.owner.skills()[choice.skillIndex],
            target = choice.target.servantTarget()
        )

        if (!used) {
            return
        }

        // A gauge that was already full can't show a charge
        val measurable = deployed.keys.filter { (before[it] ?: 100) < NpGauge.READY_PERCENT }

        if (measurable.isNotEmpty()) {
            val after = readNp(deployed)
            val charge = measurable
                .maxOf { (after[it] ?: 0) - (before[it] ?: 0) }
                .takeIf { it >= MIN_CHARGE }
                ?: 0

            val skillCharges = knownCharge.getOrPut(owner) { mutableMapOf() }
            skillCharges[choice.skillIndex] = maxOf(skillCharges[choice.skillIndex] ?: 0, charge)
        }
    }

    private fun FieldSlot.servantTarget() = when (this) {
        FieldSlot.A -> ServantTarget.A
        FieldSlot.B -> ServantTarget.B
        FieldSlot.C -> ServantTarget.C
    }

    private fun FieldSlot.np() = when (this) {
        FieldSlot.A -> CommandCard.NP.A
        FieldSlot.B -> CommandCard.NP.B
        FieldSlot.C -> CommandCard.NP.C
    }
}
