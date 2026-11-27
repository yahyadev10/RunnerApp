package com.pacepilot.adaptation.engine;

import com.pacepilot.adaptation.AdaptationDecision;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

@Component
public class AdaptationEngine {

    public AdaptationResult evaluate(AdaptationContext context) {
        if (context.painReported()) {
            return new AdaptationResult(
                AdaptationDecision.RECOVER,
                "Pain was reported after a recent workout. Hard sessions are converted to easy "
                    + "recovery runs and volume is reduced.",
                "Do not continue an intense session while pain persists. Seek qualified medical "
                    + "advice if pain is sharp, worsening or persistent. This is not a diagnosis."
            );
        }

        if (context.avgRecovery() != null && context.avgRecovery() <= 2
            || context.avgRpe() != null && context.avgRpe() >= 9) {
            return new AdaptationResult(
                AdaptationDecision.RECOVER,
                "Recent recovery ratings are very low or perceived effort is maximal. The next "
                    + "hard sessions are replaced by recovery running.",
                "Recovery takes priority over the plan. Stop if symptoms worsen. This is not "
                    + "medical advice."
            );
        }

        if (context.avgRecovery() != null && context.avgRecovery() <= 3
            || context.avgRpe() != null && context.avgRpe() >= 8
            || context.avgTiredness() != null && context.avgTiredness() >= 8) {
            return new AdaptationResult(
                AdaptationDecision.REDUCE,
                "Elevated fatigue or effort across recent workouts justifies a temporary "
                    + "reduction in volume and intensity.",
                "Keep the next sessions easy until recovery ratings improve."
            );
        }

        if (context.consistencyPct() != null
            && context.consistencyPct().compareTo(BigDecimal.valueOf(40)) < 0
            && context.recentWorkoutCount() >= 3) {
            return new AdaptationResult(
                AdaptationDecision.REASSESS,
                "Training consistency is too low for the current progression. No extra load is "
                    + "added and the schedule or objective should be reviewed.",
                "Review availability before regenerating the plan. Missed sessions will not be "
                    + "stacked automatically."
            );
        }

        if (context.missedSessions() >= 2
            || context.consistencyPct() != null
            && context.consistencyPct().compareTo(BigDecimal.valueOf(60)) < 0) {
            return new AdaptationResult(
                AdaptationDecision.REDUCE,
                "Several planned sessions were missed or adherence is below 60%. The upcoming "
                    + "load is reduced instead of compressing missed work.",
                "Missed distance is not rescheduled into back-to-back sessions."
            );
        }

        if (context.recentWorkoutCount() < 3) {
            return new AdaptationResult(
                AdaptationDecision.MAINTAIN,
                "There is not enough recent completed-workout and feedback data to justify a "
                    + "plan change.",
                null
            );
        }

        boolean recoveryReady = context.avgRecovery() != null && context.avgRecovery() >= 7;
        boolean effortControlled = context.avgRpe() != null && context.avgRpe() <= 6;
        boolean adherenceStrong = context.consistencyPct() != null
            && context.consistencyPct().compareTo(BigDecimal.valueOf(80)) >= 0;
        boolean paceAhead = context.avgPaceDeltaSecPerKm() != null
            && context.avgPaceDeltaSecPerKm() <= -5;

        if (recoveryReady && effortControlled && adherenceStrong && paceAhead
            && context.daysSinceLastProgress() >= 7) {
            return new AdaptationResult(
                AdaptationDecision.PROGRESS,
                "Several recent sessions were faster than target with controlled effort, good "
                    + "recovery and strong adherence. One future session receives a small volume "
                    + "increase.",
                "Volume increases by at most 5%. Intensity is unchanged in the same step."
            );
        }

        if (context.recentWeeklyDistanceKm() != null
            && context.profileWeeklyDistanceKm() != null
            && context.profileWeeklyDistanceKm().compareTo(BigDecimal.ZERO) > 0
            && context.recentWeeklyDistanceKm()
                .compareTo(context.profileWeeklyDistanceKm().multiply(BigDecimal.valueOf(1.3))) > 0
            && context.avgRpe() != null && context.avgRpe() >= 7) {
            return new AdaptationResult(
                AdaptationDecision.REDUCE,
                "Recent weekly volume is more than 30% above the runner's declared baseline while "
                    + "effort is elevated.",
                "The increase is not compounded with more intensity."
            );
        }

        return new AdaptationResult(
            AdaptationDecision.MAINTAIN,
            "Recent performance, recovery and adherence do not justify changing the plan.",
            null
        );
    }
}
