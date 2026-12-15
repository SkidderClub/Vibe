package dev.vibe.fabric.screen;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

final class CalcConversions {
    record Unit(String name, BigDecimal factor) {}
    record Category(String name, List<Unit> units) {}

    static final List<Category> CATEGORIES = List.of(
            units("Length", "mm=0.001 cm=0.01 m=1 km=1000 in=0.0254 ft=0.3048 yd=0.9144 mi=1609.344 nmi=1852"),
            units("Volume", "mL=0.001 L=1 m³=1000 tsp-US=0.00492892159375 tbsp-US=0.01478676478125 fl-oz-US=0.0295735295625 cup-US=0.2365882365 pt-US=0.473176473 qt-US=0.946352946 gal-US=3.785411784 gal-UK=4.54609"),
            units("Weight and mass", "mg=0.000001 g=0.001 kg=1 t=1000 oz=0.028349523125 lb=0.45359237 st=6.35029318 ton-US=907.18474"),
            units("Temperature", "°C=1 °F=1 K=1"),
            units("Energy", "eV=0.0000000000000000001602176634 J=1 kJ=1000 cal=4.184 kcal=4184 Wh=3600 kWh=3600000 BTU=1055.05585262"),
            units("Area", "mm²=0.000001 cm²=0.0001 m²=1 ha=10000 km²=1000000 in²=0.00064516 ft²=0.09290304 yd²=0.83612736 acre=4046.8564224 mi²=2589988.110336"),
            units("Speed", "m/s=1 km/h=0.2777777777777777777777777777777778 mph=0.44704 ft/s=0.3048 knot=0.5144444444444444444444444444444444"),
            units("Time", "µs=0.000001 ms=0.001 s=1 min=60 h=3600 day=86400 week=604800 year=31536000"),
            units("Power", "mW=0.001 W=1 kW=1000 MW=1000000 hp=745.69987158227"),
            units("Data", "bit=0.125 B=1 KB=1000 MB=1000000 GB=1000000000 TB=1000000000000 KiB=1024 MiB=1048576 GiB=1073741824 TiB=1099511627776"),
            units("Pressure", "Pa=1 hPa=100 kPa=1000 MPa=1000000 bar=100000 atm=101325 psi=6894.757293168 torr=133.3223684210526315789473684210526"),
            units("Angle", "deg=1 rad=57.29577951308232087679815481410517 grad=0.9 turn=360 arcmin=0.01666666666666666666666666666666667 arcsec=0.0002777777777777777777777777777777778"),
            new Category("Currency", List.of()));

    private static Category units(String name, String entries) {
        var units = new ArrayList<Unit>();
        for (String entry : entries.split(" ")) {
            String[] parts = entry.split("=", 2);
            units.add(new Unit(parts[0], new BigDecimal(parts[1])));
        }
        return new Category(name, List.copyOf(units));
    }

    static BigDecimal convert(BigDecimal amount, Category category, int from, int to) {
        if (from == to) return amount;
        if (!category.name.equals("Temperature")) {
            return amount.multiply(category.units.get(from).factor, CalcArithmetic.PRECISION)
                    .divide(category.units.get(to).factor, CalcArithmetic.PRECISION);
        }
        var context = CalcArithmetic.PRECISION;
        BigDecimal freezing = BigDecimal.valueOf(32), kelvin = new BigDecimal("273.15");
        BigDecimal celsius = switch (from) {
            case 1 -> amount.subtract(freezing).multiply(BigDecimal.valueOf(5)).divide(BigDecimal.valueOf(9), context);
            case 2 -> amount.subtract(kelvin);
            default -> amount;
        };
        return switch (to) {
            case 1 -> celsius.multiply(BigDecimal.valueOf(9)).divide(BigDecimal.valueOf(5), context).add(freezing);
            case 2 -> celsius.add(kelvin);
            default -> celsius;
        };
    }

    static List<String> dates(String dated, String end) {
        LocalDate first = LocalDate.parse(dated.strip());
        String argument = end.strip().replace('−', '-');
        if (argument.matches("[+-]\\d{1,6}[dDwWmMyY]")) {
            long amount = Long.parseLong(argument.substring(0, argument.length() - 1));
            LocalDate result = switch (Character.toLowerCase(argument.charAt(argument.length() - 1))) {
                case 'w' -> first.plusWeeks(amount);
                case 'm' -> first.plusMonths(amount);
                case 'y' -> first.plusYears(amount);
                default -> first.plusDays(amount);
            };
            return List.of(result.toString(), result.getDayOfWeek().getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault()));
        }
        LocalDate second = LocalDate.parse(argument);
        Period period = first.isAfter(second) ? Period.between(second, first) : Period.between(first, second);
        return List.of(period.getYears() + " y  " + period.getMonths() + " mo  " + period.getDays() + " d",
                Math.abs(ChronoUnit.DAYS.between(first, second)) + " days total");
    }
}
