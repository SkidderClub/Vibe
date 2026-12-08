package dev.vibe.event;

import dev.vibe.path.PathTestFixture;
import java.time.LocalDate;
import org.junit.Test;
import static org.junit.Assert.*;

public class AprilStartupTest {
    @Test public void showsTheQuizOnlyOnTheFirstTitleOpenOfAnAprilFirstLaunch() throws Exception {
        try (PathTestFixture ignored = new PathTestFixture()) {
            LocalDate aprilFirst = LocalDate.of(2027, 4, 1);
            MainMenuEvents prank = new MainMenuEvents();
            assertTrue(prank.startupQuiz(aprilFirst));
            assertFalse(prank.startupQuiz(aprilFirst));

            MainMenuEvents earlierLaunch = new MainMenuEvents();
            assertFalse(earlierLaunch.startupQuiz(aprilFirst.minusDays(1)));
            assertFalse(earlierLaunch.startupQuiz(aprilFirst));
            assertFalse(new MainMenuEvents().startupQuiz(aprilFirst.plusDays(1)));
        }
    }
}
