package com.pacepilot.adaptation.engine;

import static org.assertj.core.api.Assertions.assertThat;

import com.pacepilot.adaptation.AdaptationDecision;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AdaptationEngineTest {

    private final AdaptationEngine engine = new AdaptationEngine();

    @Test
    void painAlwaysPrioritizesRecovery() {
        AdaptationResult result = engine.evaluate(context(4, 5, 5, 8, true));

        assertThat(result.decision()).isEqualTo(AdaptationDecision.RECOVER);
        assertThat(result.safetyConsiderations()).contains("medical");
    }

    @Test
    void highEffortWithoutPainReducesLoad() {
        AdaptationResult result = engine.evaluate(context(4, 8, 6, 6, false));

        assertThat(result.decision()).isEqualTo(AdaptationDecision.REDUCE);
    }

    @Test
    void plentyOfDataButLowAdherenceTriggersReassessment() {
        AdaptationContext context = new AdaptationContext(
            3, 6, 4, 7, false, 10, 3, 7,
            BigDecimal.valueOf(30), -4,
            BigDecimal.valueOf(22), BigDecimal.valueOf(25), 30
        );

        assertThat(engine.evaluate(context).decision())
            .isEqualTo(AdaptationDecision.REASSESS);
    }

    @Test
    void insufficientHistoryMaintainsThePlan() {
        AdaptationResult result = engine.evaluate(context(2, 5, 4, 8, false));

        assertThat(result.decision()).isEqualTo(AdaptationDecision.MAINTAIN);
        assertThat(result.reason()).contains("not enough");
    }

    @Test
    void controlledFasterSessionsWithRecoveryCanProgress() {
        AdaptationContext context = new AdaptationContext(
            5, 5, 4, 8, false, 5, 5, 0,
            BigDecimal.valueOf(100), -12,
            BigDecimal.valueOf(28), BigDecimal.valueOf(30), 14
        );

        assertThat(engine.evaluate(context).decision())
            .isEqualTo(AdaptationDecision.PROGRESS);
    }

    @Test
    void recentProgressIsNotCompoundedInsideCooldown() {
        AdaptationContext context = new AdaptationContext(
            5, 5, 4, 8, false, 5, 5, 0,
            BigDecimal.valueOf(100), -12,
            BigDecimal.valueOf(28), BigDecimal.valueOf(30), 3
        );

        assertThat(engine.evaluate(context).decision())
            .isEqualTo(AdaptationDecision.MAINTAIN);
    }

    @Test
    void excessiveVolumeWithElevatedEffortReducesLoad() {
        AdaptationContext context = new AdaptationContext(
            4, 7, 6, 6, false, 4, 4, 0,
            BigDecimal.valueOf(100), 0,
            BigDecimal.valueOf(50), BigDecimal.valueOf(30), 30
        );

        assertThat(engine.evaluate(context).decision())
            .isEqualTo(AdaptationDecision.REDUCE);
    }

    private AdaptationContext context(int workouts, Integer rpe, Integer tiredness,
                                      Integer recovery, boolean pain) {
        return new AdaptationContext(
            workouts, rpe, tiredness, recovery, pain, 4, 4, 0,
            BigDecimal.valueOf(100), -3,
            BigDecimal.valueOf(24), BigDecimal.valueOf(25), 30
        );
    }
}
