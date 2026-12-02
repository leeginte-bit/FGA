package io.github.fate_grand_automata.scripts.modules.smart

import assertk.assertThat
import assertk.assertions.containsExactly
import assertk.assertions.isEmpty
import assertk.assertions.isEqualTo
import assertk.assertions.isNull
import io.github.fate_grand_automata.scripts.models.FieldSlot
import kotlin.test.Test

class SmartTurnPlannerTest {
    private val a = FieldSlot.A
    private val b = FieldSlot.B
    private val c = FieldSlot.C

    private fun servant(
        slot: FieldSlot,
        np: Int,
        readySkills: List<Int> = listOf(0, 1, 2),
        knownCharge: Map<Int, Int> = emptyMap()
    ) = ServantState(slot, np, readySkills, knownCharge)

    @Test
    fun `ready NP uses every ready skill on the attacker, its own skills last`() {
        val plan = SmartTurnPlanner.plan(
            listOf(
                servant(a, 100, readySkills = listOf(0, 2)),
                servant(b, 30, readySkills = listOf(1)),
                servant(c, 0, readySkills = emptyList())
            )
        )

        assertThat(plan.attacker).isEqualTo(a)
        assertThat(plan.chargeSkills).isEmpty()
        assertThat(plan.buffSkills).containsExactly(
            SkillChoice(b, 1, a),
            SkillChoice(a, 0, a),
            SkillChoice(a, 2, a)
        )
    }

    @Test
    fun `with several ready NPs, the earlier slot is the attacker`() {
        val plan = SmartTurnPlanner.plan(
            listOf(servant(a, 100), servant(b, 100), servant(c, 20))
        )

        assertThat(plan.attacker).isEqualTo(a)
    }

    @Test
    fun `known charges that fill a gauge are used first`() {
        val plan = SmartTurnPlanner.plan(
            listOf(
                servant(a, 70, readySkills = listOf(0, 1), knownCharge = mapOf(0 to 0, 1 to 0)),
                // A support whose skill charged 30% before
                servant(b, 0, readySkills = listOf(2), knownCharge = mapOf(2 to 30)),
                servant(c, 0, readySkills = listOf(0, 1), knownCharge = mapOf(0 to 0))
            )
        )

        assertThat(plan.attacker).isEqualTo(a)
        assertThat(plan.chargeSkills).containsExactly(SkillChoice(b, 2, a))
        assertThat(plan.buffSkills).containsExactly(
            SkillChoice(c, 0, a),
            SkillChoice(c, 1, a),
            SkillChoice(a, 0, a),
            SkillChoice(a, 1, a)
        )
    }

    @Test
    fun `known charges that fall short are saved`() {
        val plan = SmartTurnPlanner.plan(
            listOf(
                servant(a, 40, readySkills = listOf(0), knownCharge = mapOf(0 to 20)),
                servant(b, 0, readySkills = emptyList()),
                servant(c, 0, readySkills = emptyList())
            )
        )

        assertThat(plan).isEqualTo(TurnPlan.cardsOnly)
    }

    @Test
    fun `untried skills of a Servant at half NP are tried on itself`() {
        val plan = SmartTurnPlanner.plan(
            listOf(
                servant(a, 20),
                servant(b, 60, readySkills = listOf(0, 1), knownCharge = mapOf(0 to 0)),
                servant(c, 0, readySkills = listOf(2))
            )
        )

        assertThat(plan.attacker).isEqualTo(b)
        assertThat(plan.chargeSkills).containsExactly(SkillChoice(b, 1, b))
        assertThat(plan.buffSkills).containsExactly(
            SkillChoice(a, 0, b),
            SkillChoice(a, 1, b),
            SkillChoice(a, 2, b),
            SkillChoice(c, 2, b),
            SkillChoice(b, 0, b)
        )
    }

    @Test
    fun `low NP everywhere means face cards only`() {
        val plan = SmartTurnPlanner.plan(
            listOf(servant(a, 40), servant(b, 10), servant(c, 0))
        )

        assertThat(plan.attacker).isNull()
        assertThat(plan.chargeSkills).isEmpty()
        assertThat(plan.buffSkills).isEmpty()
    }

    @Test
    fun `on the first turn of a run, the Servant with the most NP tries its skills at any NP`() {
        val servants = listOf(
            servant(a, 0, readySkills = listOf(0, 2)),
            servant(b, 10, readySkills = listOf(1)),
            servant(c, 0, readySkills = emptyList())
        )

        val plan = SmartTurnPlanner.plan(servants, isFirstTurnOfRun = true)

        assertThat(plan.attacker).isEqualTo(b)
        assertThat(plan.chargeSkills).containsExactly(SkillChoice(b, 1, b))
        assertThat(SmartTurnPlanner.plan(servants)).isEqualTo(TurnPlan.cardsOnly)
    }

    @Test
    fun `no Servants means face cards only`() {
        assertThat(SmartTurnPlanner.plan(emptyList())).isEqualTo(TurnPlan.cardsOnly)
    }
}
