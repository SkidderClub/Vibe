package dev.vibe.fabric.screen;

import java.math.BigDecimal;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class CalcArithmeticTest {
    @Test public void precedenceAndScientificFunctions() {
        assertEquals("19", calc("-2^2 + 4! - sin(90)"));
        assertEquals("512", calc("2^3^2"));
        assertEquals("0.125", calc("12.5%"));
    }

    @Test public void signedProgrammerArithmetic() {
        var result = CalcArithmetic.evaluate("F0 >> 2", CalcArithmetic.Angle.DEG, BigDecimal.ZERO, BigDecimal.ZERO, 16, 8);
        assertEquals("-4", result.toPlainString());
        assertEquals("fc", CalcArithmetic.unsigned(result, 8).toString(16));
    }

    @Test public void datesAndAffineTemperatureConversion() {
        assertEquals("2024-02-29", CalcConversions.dates("2024-01-31", "+1m").getFirst());
        assertEquals("0", CalcArithmetic.format(CalcConversions.convert(BigDecimal.valueOf(32),
                CalcConversions.CATEGORIES.get(3), 1, 0)));
    }

    private static String calc(String input) {
        return CalcArithmetic.format(CalcArithmetic.evaluate(input, CalcArithmetic.Angle.DEG, BigDecimal.ZERO, BigDecimal.ZERO, 10, 0));
    }
}
