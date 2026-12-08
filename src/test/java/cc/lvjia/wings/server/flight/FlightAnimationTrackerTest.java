package cc.lvjia.wings.server.flight;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FlightAnimationTrackerTest {
    @ParameterizedTest
    @CsvSource({
            "23, 39, 50, 23, 23",
            "24, 10, 50, 30, 38",
            "1, 40, 50, 30, 38",
            "24, 49, 50, 30, 38",
            "1, 50, 50, 42, 54",
            "24, 65, 50, 42, 54",
            "1, 50, 100, 23, 23",
            "1, 25, 25, 42, 54"
    })
    void periodicIntervalsRespectPlayerCountAndTickBudget(int players, long averageMillis, long budgetMillis,
                                                         int minimum, int maximum) {
        long averageNanos = TimeUnit.MILLISECONDS.toNanos(averageMillis);
        long budgetNanos = TimeUnit.MILLISECONDS.toNanos(budgetMillis);
        for (int sample = 0; sample < 32; sample++) {
            int interval = FlightAnimationTracker.choosePeriodicSyncInterval(players, averageNanos, budgetNanos);
            assertTrue(interval >= minimum && interval <= maximum,
                    () -> "Interval " + interval + " outside " + minimum + "–" + maximum + " ticks");
        }
    }
}
