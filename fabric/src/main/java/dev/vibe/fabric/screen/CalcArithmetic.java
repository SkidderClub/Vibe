package dev.vibe.fabric.screen;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.MathContext;
import java.util.Locale;

/** Expression evaluation for Calc. All input is parsed as numbers and known operations. */
final class CalcArithmetic {
    static final MathContext PRECISION = MathContext.DECIMAL128;
    enum Angle {
        DEG("DEG", Math.PI / 180), RAD("RAD", 1), GRAD("GRAD", Math.PI / 200);
        final String label;
        final double radians;
        Angle(String label, double radians) { this.label = label; this.radians = radians; }
    }

    static BigDecimal evaluate(String expression, Angle angle, BigDecimal answer, BigDecimal x, int radix, int word) {
        return new CalcArithmetic(expression, angle, answer, x, radix, word).evaluate();
    }

    static String format(BigDecimal value) {
        value = value.stripTrailingZeros();
        return value.signum() != 0 && (value.precision() - value.scale() > 19 || value.scale() > 26)
                ? value.round(PRECISION).toEngineeringString() : value.toPlainString();
    }

    static BigInteger unsigned(BigDecimal value, int word) {
        return value.toBigInteger().mod(BigInteger.ONE.shiftLeft(word));
    }

    private final String expression;
    private final Angle angle;
    private final BigDecimal answer, x;
    private final int radix, word;
    private int pos;

    private CalcArithmetic(String expression, Angle angle, BigDecimal answer, BigDecimal x, int radix, int word) {
        if (expression.length() > 240) throw new IllegalArgumentException("Expression too long");
        this.expression = expression.replace("×", "*").replace("÷", "/").replace("−", "-").replace("π", "pi");
        this.answer = answer;
        this.x = x;
        this.radix = radix;
        this.word = word;
        this.angle = angle;
    }

    private BigDecimal evaluate() {
        var value = expression(0);
        skip();
        if (pos != expression.length()) throw new IllegalArgumentException("Unexpected input");
        return value;
    }

    private BigDecimal expression(int minimum) {
        var left = prefix();
        while (true) {
            String op = nextOperator();
            int precedence = precedence(op);
            if (precedence < minimum) return left;
            pos += op.length();
            left = operate(left, expression(precedence + (op.equals("^") ? 0 : 1)), op);
        }
    }

    private BigDecimal prefix() {
        if (take("+")) return expression(7);
        if (take("-")) return wrap(expression(7).negate());
        if (word > 0 && take("~")) return wrap(new BigDecimal(expression(7).toBigInteger().not()));
        BigDecimal value;
        if (take("(")) {
            value = expression(0);
            if (!take(")")) throw new IllegalArgumentException("Missing )");
        } else {
            skip();
            if (pos == expression.length()) throw new IllegalArgumentException("Enter a number");
            if (word == 0 && Character.isLetter(expression.charAt(pos))) {
                int start = pos++;
                while (pos < expression.length() && Character.isLetterOrDigit(expression.charAt(pos))) pos++;
                String name = expression.substring(start, pos).toLowerCase(Locale.ROOT);
                value = switch (name) {
                    case "pi" -> BigDecimal.valueOf(Math.PI);
                    case "e" -> BigDecimal.valueOf(Math.E);
                    case "ans" -> answer;
                    case "x" -> x;
                    default -> {
                        if (!take("(")) throw new IllegalArgumentException("Expected ( after " + name);
                        var arg = expression(0);
                        if (!take(")")) throw new IllegalArgumentException("Missing )");
                        yield function(name, arg);
                    }
                };
            } else value = number();
        }
        while (word == 0) {
            if (take("!")) value = factorial(value);
            else if (take("%")) value = value.movePointLeft(2);
            else break;
        }
        return wrap(value);
    }

    private BigDecimal number() {
        int start = pos;
        if (word > 0) {
            while (pos < expression.length() && Character.digit(expression.charAt(pos), radix) >= 0) pos++;
            if (start == pos) throw new IllegalArgumentException("Digit is invalid in this base");
            return new BigDecimal(new BigInteger(expression.substring(start, pos), radix));
        }
        while (pos < expression.length() && (Character.isDigit(expression.charAt(pos)) || expression.charAt(pos) == '.')) pos++;
        if (pos < expression.length() && (expression.charAt(pos) == 'e' || expression.charAt(pos) == 'E')) {
            pos++;
            if (pos < expression.length() && "+-".indexOf(expression.charAt(pos)) >= 0) pos++;
            while (pos < expression.length() && Character.isDigit(expression.charAt(pos))) pos++;
        }
        if (start == pos) throw new IllegalArgumentException("Enter a number");
        var number = new BigDecimal(expression.substring(start, pos), PRECISION);
        if (Math.abs((long)number.scale()) > 10000) throw new ArithmeticException("Number too large");
        return number;
    }

    private BigDecimal operate(BigDecimal left, BigDecimal right, String op) {
        if (word > 0) {
            BigInteger a = left.toBigInteger(), b = right.toBigInteger();
            return wrap(new BigDecimal(switch (op) {
                case "+" -> a.add(b);
                case "-" -> a.subtract(b);
                case "*" -> a.multiply(b);
                case "/" -> a.divide(b);
                case "%", "mod" -> a.remainder(b);
                case "&" -> a.and(b);
                case "|" -> a.or(b);
                case "xor" -> a.xor(b);
                case "<<" -> a.shiftLeft(shift(b));
                case ">>" -> a.shiftRight(shift(b));
                default -> throw new IllegalArgumentException("Invalid operator");
            }));
        }
        BigDecimal result = switch (op) {
            case "+" -> left.add(right, PRECISION);
            case "-" -> left.subtract(right, PRECISION);
            case "*" -> left.multiply(right, PRECISION);
            case "/" -> left.divide(right, PRECISION);
            case "mod" -> left.remainder(right, PRECISION);
            case "^" -> power(left, right);
            default -> throw new IllegalArgumentException("Invalid operator");
        };
        if (Math.abs((long)result.scale()) > 10000) throw new ArithmeticException("Number too large");
        return result;
    }

    private BigDecimal wrap(BigDecimal number) {
        if (word == 0) return number;
        BigInteger limit = BigInteger.ONE.shiftLeft(word);
        BigInteger value = number.toBigInteger().mod(limit);
        return new BigDecimal(value.testBit(word - 1) ? value.subtract(limit) : value);
    }

    private static BigDecimal power(BigDecimal base, BigDecimal exponent) {
        if (exponent.abs().compareTo(BigDecimal.valueOf(10000)) > 0) throw new ArithmeticException("Exponent too large");
        if (exponent.stripTrailingZeros().scale() <= 0) return base.pow(exponent.intValueExact(), PRECISION);
        return BigDecimal.valueOf(Math.pow(base.doubleValue(), exponent.doubleValue()));
    }

    private static BigDecimal factorial(BigDecimal value) {
        int n = value.intValueExact();
        if (n < 0 || n > 1000) throw new ArithmeticException("Factorial requires 0 to 1000");
        BigInteger product = BigInteger.ONE;
        for (int i = 2; i <= n; i++) product = product.multiply(BigInteger.valueOf(i));
        return new BigDecimal(product);
    }

    private static int shift(BigInteger value) {
        if (value.signum() < 0) throw new ArithmeticException("Negative shift");
        return value.min(BigInteger.valueOf(64)).intValue();
    }

    private BigDecimal function(String name, BigDecimal arg) {
        if (name.equals("sqrt")) return arg.sqrt(PRECISION);
        if (name.equals("abs")) return arg.abs();
        if (name.equals("fact")) return factorial(arg);
        double v = arg.doubleValue();
        double radians = v * angle.radians;
        return BigDecimal.valueOf(switch (name) {
            case "sin" -> Math.sin(radians);
            case "cos" -> Math.cos(radians);
            case "tan" -> Math.tan(radians);
            case "asin" -> Math.asin(v) / angle.radians;
            case "acos" -> Math.acos(v) / angle.radians;
            case "atan" -> Math.atan(v) / angle.radians;
            case "sinh" -> Math.sinh(v);
            case "cosh" -> Math.cosh(v);
            case "tanh" -> Math.tanh(v);
            case "ln" -> Math.log(v);
            case "log" -> Math.log10(v);
            case "log2" -> Math.log(v) / Math.log(2);
            case "exp" -> Math.exp(v);
            case "cbrt" -> Math.cbrt(v);
            case "floor" -> Math.floor(v);
            case "ceil" -> Math.ceil(v);
            case "round" -> Math.rint(v);
            case "rand" -> java.util.concurrent.ThreadLocalRandom.current().nextDouble();
            default -> throw new IllegalArgumentException("Unknown function " + name);
        });
    }

    private String nextOperator() {
        skip();
        if (pos == expression.length()) return "";
        for (String op : new String[]{"mod", "xor", "<<", ">>"}) if (expression.startsWith(op, pos)) return op;
        return String.valueOf(expression.charAt(pos));
    }

    private int precedence(String op) {
        return switch (op) {
            case "|" -> word > 0 ? 0 : -1;
            case "xor" -> word > 0 ? 1 : -1;
            case "&" -> word > 0 ? 2 : -1;
            case "<<", ">>" -> word > 0 ? 3 : -1;
            case "+", "-" -> 4;
            case "*", "/", "mod" -> 5;
            case "%" -> word > 0 ? 5 : -1;
            case "^" -> word == 0 ? 8 : -1;
            default -> -1;
        };
    }

    private void skip() { while (pos < expression.length() && Character.isWhitespace(expression.charAt(pos))) pos++; }
    private boolean take(String match) {
        skip();
        if (!expression.startsWith(match, pos)) return false;
        pos += match.length();
        return true;
    }
}
