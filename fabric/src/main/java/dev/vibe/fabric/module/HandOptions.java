package dev.vibe.fabric.module;

import dev.vibe.combat.HandCurve;
import dev.vibe.combat.HandProfile;
import dev.vibe.combat.HandProfile.Span;
import dev.vibe.fabric.module.Modules.Option;
import dev.vibe.fabric.screen.AimWidgets;
import dev.vibe.fabric.screen.SettingHeading;
import dev.vibe.fabric.screen.SettingWidget;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** Settings of Killaura's Custom rotations, sorted below headings with a graph each. */
public final class HandOptions {
    public final List<Option> options = new ArrayList<>();
    private final BooleanSupplier active, clicksByCps;
    private Option heading;

    public final Option axis, returnSpeed;
    public final Option best, nearest, center, height, margin, spread, hold, lead;
    public final Option points, curves, choice, mirror, pitch, bend, side;
    public final Option dpi, weight, friction, speed, error;
    public final Option accuracy, slipDistance, slipTime, follow, followDelay, reaction, freeZone, correction, magnet, jumpCalm, hitFocus;
    public final Option overshoot, overshootAmount, overshootReturn, overshootAngle, stayOnHitbox;
    public final Option wander, wanderSpeed, shake, earlyClick, earlyClickTime;

    HandOptions(BooleanSupplier active, BooleanSupplier clicksByCps) {
        this.active = active;
        this.clicksByCps = clicksByCps;
        add(Option.widget("Rotation Preview", new AimWidgets.Preview(this))).when(active);
        axis = add(Option.choice("Rotation Axis", "Both", "Both", "Only Yaw", "Only Pitch")).when(active)
                .hint("Only Yaw leaves looking up and down to you, Only Pitch leaves turning to you.");
        returnSpeed = add(Option.number("Return Speed", 60, 0, 180, 1)).when(active)
                .hint("How many degrees per tick the rotation may turn back to your view after the fight. 0 jumps back at once.");

        Option aim = heading("Aim Point", true);
        best = percent("Best Vec", 80.6, "Pulls the aim to the point that needs the least turning.");
        nearest = percent("Nearest Vec", 59, "Pulls the aim to the point that is closest to your eyes.");
        center = percent("Center Vec", 75, "Pulls the aim to the middle of the body, at the height below.");
        height = percent("Aim Height", 65, "Height of the body's middle point. 0 is the feet, 100 the top of the head.");
        margin = percent("Edge Margin", 15, "How far the aim stays away from the edges of the hitbox.");
        spread = percent("Point Spread", 52, "How far the aim is spread over the hitbox instead of always using one spot.");
        hold = add(Option.range("Point Hold Ms", 400, 723, 50, 3000, 1)).hint("How long one spot is kept before the next one is picked.");
        lead = percent("Lead", 80, "Aims ahead of a moving target, without leaving the hitbox.");
        graph(aim, new AimWidgets.Radar(List.of(best, lead, nearest, spread, center, margin),
                List.of("Best", "Lead", "Nearest", "Spread", "Center", "Margin")));

        Option shape = heading("Curves", false);
        points = add(Option.text("Curve Points", HandCurve.DEFAULTS, 400));
        curves = add(Option.choice("Curve Count", "4", "1", "2", "3", "4")).hint("How many of the curves are used.");
        choice = add(Option.choice("Curve Choice", "Random", "Random", "In Order", "Blend")).hint("Which curve the next turn uses. Blend mixes two of them.");
        mirror = percent("Curve Mirror", 0, "Chance that a turn runs its curve backwards, so a fast start becomes a fast end.");
        pitch = add(Option.choice("Pitch Curve", "Opposite Mix", "Same", "Opposite", "Opposite Mix", "Random"))
                .hint("The curve for looking up and down, compared with the one for turning.");
        bend = percent("Path Bend", 20, "How much the path curves sideways instead of going straight to the target.");
        side = add(Option.choice("Bend Side", "Random", "Random", "Left", "Right")).hint("The side that the path curves to.");
        graph(shape, new AimWidgets.Curves(points, curves));

        Option mouse = heading("Mouse", false);
        dpi = add(Option.number("Mouse DPI", 1459, 100, 6400, 1)).hint("With more DPI the hand has a shorter way, so turns get faster. Your Minecraft sensitivity counts too.");
        weight = add(Option.number("Mouse Weight", 161, 30, 300, 1)).hint("Weight in grams. A heavy mouse takes longer to get going.");
        friction = percent("Pad Friction", 34.1, "A rough pad slows every turn down.");
        speed = add(Option.range("Hand Speed", 180, 249, 10, 500, 1)).hint("How hard the hand pushes the mouse. Each turn picks a value in between.");
        error = percent("Hand Error", 69.7, "How far long turns land beside the aim point before they are corrected.");
        graph(mouse, new AimWidgets.Mouse(this));

        Option tracking = heading("Tracking", false);
        accuracy = percent("Accuracy", 60, "How rarely the aim slips off while it follows the target. 100 never slips.");
        slipDistance = add(Option.range("Slip Distance", 20, 90, 0, 200, .1)).hint("How far a slip goes, in percent of the way from the aim point to the edge of the hitbox.");
        slipTime = add(Option.range("Slip Ms", 60, 600, 20, 1000, 1)).hint("How long a slip takes, including the way back.");
        follow = percent("Follow", 44, "How much of the target's movement the aim copies right away.");
        followDelay = add(Option.number("Follow Delay Ms", 20, 0, 500, 1)).hint("How late the target's movement is copied.");
        reaction = add(Option.range("Reaction Ms", 10, 40, 0, 1000, 1)).hint("Time before the aim reacts to a new target or leaves for a correction.");
        freeZone = percent("Free Zone", 37, "Part of the hitbox around the aim point in which no correction starts.");
        correction = add(Option.range("Correction Ms", 90, 180, 20, 1000, 1)).hint("How long a correction takes.");
        magnet = percent("Magnet", 41, "Steady pull towards the aim point, also inside the free zone.");
        jumpCalm = percent("Jump Calm", 37, "How little the aim follows up and down while the target is in the air.");
        hitFocus = percent("Hit Focus", 63, "How much slips, drifting and shaking calm down right before a hit.");
        graph(tracking, new AimWidgets.Radar(List.of(accuracy, follow, magnet, hitFocus, jumpCalm, freeZone),
                List.of("Accuracy", "Follow", "Magnet", "Focus", "Calm", "Zone")));

        heading("Overshoot", false);
        overshoot = percent("Overshoot Chance", 28.2, "Chance that a turn goes past the aim point and comes back.");
        overshootAmount = add(Option.range("Overshoot Amount", 28.2, 30.1, 0, 100, .1)).hint("How far it goes past, in percent of the target's size.");
        overshootReturn = add(Option.range("Overshoot Return Ms", 247, 303, 20, 1000, 1)).hint("How long the way back takes.");
        overshootAngle = add(Option.decimal("Overshoot Min Angle", 55.9, 0, 180, .1)).hint("Shorter turns never go past the aim point.");
        stayOnHitbox = add(Option.toggle("Stay On Hitbox", true)).hint("Going past the aim point never leaves the hitbox.");

        heading("Hand", false);
        wander = percent("Wander", 100, "How far the aim drifts around its point.");
        wanderSpeed = percent("Wander Speed", 77.7, "How fast it drifts.");
        shake = percent("Shake", 62.1, "Trembling of the hand.");
        earlyClick = percent("Early Click", 20, "Chance of one click before the crosshair has reached a new target.");
        earlyClickTime = add(Option.range("Early Click Ms", 60, 300, 0, 500, 1)).hint("How early that click comes.");
        earlyClick.when(clicksByCps);
        earlyClickTime.when(clicksByCps);
    }

    private Option add(Option option) {
        options.add(option);
        return heading == null ? option : option.in(heading);
    }

    private Option percent(String label, double initial, String hint) {
        return add(Option.decimal(label, initial, 0, 100, .1)).hint(hint);
    }

    private Option heading(String label, boolean open) {
        heading = null;
        Option[] self = new Option[1];
        self[0] = add(Option.widget(label, new SettingHeading(label, open, () -> (int)options.stream()
                .filter(o -> o.parent() == self[0] && o.widget() == null && !o.text() && o.visible()).count()))).when(active);
        return heading = self[0];
    }

    /** The graph of a section comes first. */
    private void graph(Option section, SettingWidget widget) {
        options.add(options.indexOf(section) + 1, Option.widget(section.label() + " Graph", widget).in(section));
    }

    private static double share(Option option) { return option.decimal() / 100; }
    private static Span span(Option option, double scale) { return new Span(option.lower() * scale, option.upper() * scale); }

    public HandProfile profile() {
        return new HandProfile(
                new HandProfile.Point(share(best), share(nearest), share(center), share(height), share(margin), share(spread), span(hold, 1), share(lead)),
                new HandProfile.Shape(HandCurve.parse(points.value()).subList(0, curves.number()), choice.value(), share(mirror), pitch.value(), share(bend), side.value()),
                new HandProfile.Mouse(dpi.number(), weight.number(), share(friction), span(speed, 1), share(error)),
                new HandProfile.Tracking(share(accuracy), span(slipDistance, .01), span(slipTime, 1), share(follow), followDelay.number(), span(reaction, 1),
                        share(freeZone), span(correction, 1), share(magnet), share(jumpCalm), share(hitFocus)),
                new HandProfile.Overshoot(share(overshoot), span(overshootAmount, .01), span(overshootReturn, 1), overshootAngle.decimal(), stayOnHitbox.on()),
                new HandProfile.Hand(share(wander), share(wanderSpeed), share(shake), share(earlyClick), span(earlyClickTime, 1)));
    }
}
