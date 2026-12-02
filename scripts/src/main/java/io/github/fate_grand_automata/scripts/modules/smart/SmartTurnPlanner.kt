package io.github.fate_grand_automata.scripts.modules.smart

import io.github.fate_grand_automata.scripts.models.FieldSlot

/**
 * What the battle screen shows about one Servant at the start of a turn, plus what was learned
 * about its skills in earlier turns.
 *
 * @param readySkills indices (0..2) of the skills that are off cooldown
 * @param knownCharge for each skill used before, the most NP it was seen to charge (0 if none);
 * skills never used yet are missing
 */
data class ServantState(
    val slot: FieldSlot,
    val np: Int,
    val readySkills: List<Int>,
    val knownCharge: Map<Int, Int> = emptyMap()
) {
    val isReady get() = NpGauge.isReady(np)
}

data class SkillChoice(
    val owner: FieldSlot,
    val skillIndex: Int,
    /** Used only if the skill asks for a target */
    val target: FieldSlot
)

/**
 * @param attacker the Servant this turn is built around, or null for a turn of face cards only
 * @param chargeSkills used first, to bring [attacker] to 100% NP
 * @param buffSkills used only once some NP is ready, right before attacking
 */
data class TurnPlan(
    val attacker: FieldSlot?,
    val chargeSkills: List<SkillChoice>,
    val buffSkills: List<SkillChoice>
) {
    companion object {
        val cardsOnly = TurnPlan(null, emptyList(), emptyList())
    }
}

/**
 * Decides which skills to use in a turn without any per-quest setup, from the NP gauges and the
 * skills that are off cooldown.
 *
 * - Some NP is ready: use every ready skill on the strongest attacker, then fire.
 * - No NP is ready, but known NP charges can fill a gauge: use those, then the rest as above.
 * - A Servant is at [EXPLORE_FROM_PERCENT] or more and has skills never used before: try its own
 *   skills, since many attackers charge their own NP. What they charge is learned for later turns.
 * - On the first turn of a run, the Servant with the most NP tries its untried skills even below
 *   [EXPLORE_FROM_PERCENT], so attackers that start at 0% still get going.
 * - Otherwise: attack with face cards and save the skills.
 */
object SmartTurnPlanner {
    const val EXPLORE_FROM_PERCENT = 50

    /**
     * @param isFirstTurnOfRun lets the Servant with the most NP try its skills at any NP
     */
    fun plan(servants: List<ServantState>, isFirstTurnOfRun: Boolean = false): TurnPlan {
        val readyAttacker = servants
            .filter { it.isReady }
            .maxWithOrNull(byNpThenSlot)

        if (readyAttacker != null) {
            return TurnPlan(
                attacker = readyAttacker.slot,
                chargeSkills = emptyList(),
                buffSkills = allReadySkills(servants, readyAttacker.slot)
            )
        }

        knownChargePlan(servants)?.let { return it }

        explorePlan(servants, minNp = if (isFirstTurnOfRun) 0 else EXPLORE_FROM_PERCENT)?.let { return it }

        return TurnPlan.cardsOnly
    }

    private val byNpThenSlot = compareBy<ServantState> { it.np }
        // On equal NP, prefer the earlier slot
        .thenByDescending { it.slot.position }

    /**
     * Every ready skill, aimed at [attacker]. The attacker's own skills go last, so that
     * buffs from the others are already active when its own skills run.
     */
    private fun allReadySkills(
        servants: List<ServantState>,
        attacker: FieldSlot,
        except: Collection<SkillChoice> = emptyList()
    ): List<SkillChoice> {
        val exceptKeys = except.map { it.owner to it.skillIndex }.toSet()

        return servants
            .sortedBy { it.slot == attacker }
            .flatMap { servant ->
                servant.readySkills.map { SkillChoice(servant.slot, it, attacker) }
            }
            .filter { (it.owner to it.skillIndex) !in exceptKeys }
    }

    private fun knownChargePlan(servants: List<ServantState>): TurnPlan? =
        servants
            .sortedWith(byNpThenSlot.reversed())
            .firstNotNullOfOrNull { candidate ->
                val chargers = servants.flatMap { servant ->
                    servant.readySkills
                        .filter { (servant.knownCharge[it] ?: 0) > 0 }
                        .map { SkillChoice(servant.slot, it, candidate.slot) to servant.knownCharge.getValue(it) }
                }

                val total = candidate.np + chargers.sumOf { it.second }

                if (chargers.isNotEmpty() && NpGauge.isReady(total)) {
                    val chargeSkills = chargers.map { it.first }

                    TurnPlan(
                        attacker = candidate.slot,
                        chargeSkills = chargeSkills,
                        buffSkills = allReadySkills(servants, candidate.slot, except = chargeSkills)
                    )
                } else null
            }

    private fun explorePlan(servants: List<ServantState>, minNp: Int): TurnPlan? =
        servants
            .filter { it.np >= minNp }
            .sortedWith(byNpThenSlot.reversed())
            .firstNotNullOfOrNull { candidate ->
                val untried = candidate.readySkills
                    .filter { it !in candidate.knownCharge }
                    .map { SkillChoice(candidate.slot, it, candidate.slot) }

                if (untried.isNotEmpty()) {
                    TurnPlan(
                        attacker = candidate.slot,
                        chargeSkills = untried,
                        buffSkills = allReadySkills(servants, candidate.slot, except = untried)
                    )
                } else null
            }
}
