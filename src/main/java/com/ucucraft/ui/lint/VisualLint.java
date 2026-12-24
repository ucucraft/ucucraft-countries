package com.ucucraft.ui.lint;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.ucucraft.ui.core.Argb;
import com.ucucraft.ui.core.DrawOp;
import com.ucucraft.ui.core.DrawOp.ItemOp;
import com.ucucraft.ui.core.DrawOp.RectOp;
import com.ucucraft.ui.core.DrawOp.TextOp;
import com.ucucraft.ui.core.Frame;
import com.ucucraft.ui.core.Hit;
import com.ucucraft.ui.core.Rect;

/**
 * Finds visual bugs in a laid-out frame without a client: things drawn outside the panel, text
 * spilling out of its box or hidden under something, MiniMessage tags shown as text, colours too
 * close to read, buttons too
 * small or stacked on each other, two opaque shapes fighting for the same depth, and more
 * entities than the budget. Runs in unit tests over every screen and in the in-game self test.
 */
public final class VisualLint {

    public enum Severity { ERROR, WARNING }

    public record Issue(Severity severity, String code, String key, String detail) {

        @Override
        public String toString() {
            return severity + " " + code + " " + key + ": " + detail;
        }
    }

    /** Thresholds; the defaults match what the shipped screens are held to. */
    public record Rules(float tolerance, double minContrast, float minTarget, float minTextScale, int budget,
                       int worldColor) {

        public static Rules defaults(int budget) {
            return new Rules(0.51f, 3.0, 8, 0.6f, budget, 0xFF6B7A5A);
        }
    }

    /** A MiniMessage colour, style or closing tag. Usage hints such as {@code <name>} don't count. */
    private static final java.util.regex.Pattern MARKUP = java.util.regex.Pattern.compile(
            "</[a-z_:#0-9]+>|<(#[0-9a-fA-F]{6}|(dark_)?(red|green|blue|aqua|purple|gray)|light_purple|gold|yellow|white|black"
                    + "|bold|italic|underlined|reset|gradient:[^>]*)>");

    private VisualLint() {
    }

    public static List<Issue> check(Frame frame, Rules rules) {
        List<Issue> issues = new ArrayList<>();
        List<DrawOp> ops = frame.ops();
        Rect panel = frame.panel();
        float tol = rules.tolerance();

        Set<String> keys = new HashSet<>();
        for (DrawOp op : ops) {
            if (!keys.add(op.key())) {
                issues.add(new Issue(Severity.ERROR, "DUPLICATE_KEY", op.key(), "two drawables share a key"));
            }
        }
        if (ops.size() > rules.budget()) {
            issues.add(new Issue(Severity.ERROR, "ENTITY_BUDGET", "-",
                    ops.size() + " drawables, budget is " + rules.budget()));
        }

        for (DrawOp op : ops) {
            Rect extent = extent(op);
            if (!extent.within(panel, tol)) {
                issues.add(new Issue(Severity.ERROR, "OUT_OF_PANEL", op.key(), extent + " outside " + panel));
            }
            if (op instanceof TextOp text) {
                if (!text.bounds().within(text.box(), tol)) {
                    issues.add(new Issue(Severity.ERROR, "TEXT_OVERFLOW", op.key(),
                            "text " + text.bounds() + " does not fit its box " + text.box()));
                }
                String words = com.ucucraft.ui.core.FontMetrics.plain(text.text());
                if (MARKUP.matcher(words).find()) {
                    issues.add(new Issue(Severity.ERROR, "RAW_MARKUP", op.key(), "tags shown as text: " + words));
                }
                if (text.scale() < rules.minTextScale()) {
                    issues.add(new Issue(Severity.ERROR, "TINY_TEXT", op.key(), "scale " + text.scale()));
                } else if (text.scale() < 0.75f) {
                    issues.add(new Issue(Severity.WARNING, "SMALL_TEXT", op.key(), "scale " + text.scale()));
                }
                double contrast = Argb.contrast(text.color(), backgroundAt(ops, text, rules.worldColor()));
                if (contrast < rules.minContrast()) {
                    issues.add(new Issue(Severity.ERROR, "LOW_CONTRAST", op.key(),
                            String.format("contrast %.2f below %.1f", contrast, rules.minContrast())));
                }
            }
            if (op instanceof RectOp rect && Argb.alpha(rect.argb()) > 0 && Argb.alpha(rect.argb()) < 255) {
                for (DrawOp under : ops) {
                    if (under.layer() < rect.layer() && !(under instanceof RectOp r && Argb.alpha(r.argb()) < 255)
                            && extent(under).overlaps(rect.bounds(), tol)) {
                        issues.add(new Issue(Severity.WARNING, "TRANSLUCENT_OVER", op.key(),
                                "translucent fill over " + under.key() + "; the client may hide it instead of tinting it"));
                        break;
                    }
                }
            }
        }

        int sheet = sheetLayer(ops, panel);
        for (int i = 0; i < ops.size(); i++) {
            DrawOp a = ops.get(i);
            for (int j = i + 1; j < ops.size(); j++) {
                DrawOp b = ops.get(j);
                if ((a.layer() < sheet) != (b.layer() < sheet)) {
                    // One lies under a dimming sheet (a dialog's backdrop), the other on it: hiding is the point.
                    continue;
                }
                if (a instanceof TextOp && b instanceof TextOp && a.bounds().overlaps(b.bounds(), tol)) {
                    issues.add(new Issue(Severity.ERROR, "TEXT_OVERLAP", a.key(), "overlaps text " + b.key()));
                }
                if (a instanceof TextOp && !(b instanceof TextOp) && covers(b, a, tol)) {
                    issues.add(new Issue(Severity.ERROR, "TEXT_COVERED", a.key(), "hidden under " + b.key()));
                }
                if (b instanceof TextOp && !(a instanceof TextOp) && covers(a, b, tol)) {
                    issues.add(new Issue(Severity.ERROR, "TEXT_COVERED", b.key(), "hidden under " + a.key()));
                }
                if (a instanceof RectOp ra && b instanceof RectOp rb && ra.layer() == rb.layer()
                        && Argb.alpha(ra.argb()) == 255 && Argb.alpha(rb.argb()) == 255 && ra.argb() != rb.argb()
                        && extent(ra).overlaps(extent(rb), tol)) {
                    issues.add(new Issue(Severity.ERROR, "Z_FIGHT", a.key(), "same depth as " + b.key()));
                }
            }
        }

        List<Hit> clickable = frame.hits().stream().filter(Hit::clickable).toList();
        for (int i = 0; i < clickable.size(); i++) {
            Hit a = clickable.get(i);
            if (a.bounds().w() < rules.minTarget() || a.bounds().h() < rules.minTarget()) {
                issues.add(new Issue(Severity.ERROR, "SMALL_TARGET", a.key(), "clickable area " + a.bounds()));
            }
            if (!a.bounds().within(panel, tol)) {
                issues.add(new Issue(Severity.ERROR, "TARGET_OUTSIDE", a.key(), a.bounds().toString()));
            }
            for (int j = i + 1; j < clickable.size(); j++) {
                Hit b = clickable.get(j);
                if (a.layer() == b.layer() && a.bounds().overlaps(b.bounds(), tol)) {
                    issues.add(new Issue(Severity.ERROR, "AMBIGUOUS_TARGET", a.key(), "overlaps " + b.key()));
                }
            }
        }
        return issues;
    }

    public static List<Issue> errors(List<Issue> issues) {
        return issues.stream().filter(i -> i.severity() == Severity.ERROR).toList();
    }

    /**
     * Layer of the topmost translucent fill spanning nearly the whole panel, such as the backdrop
     * of a confirmation. Everything below it is meant to be dimmed and covered; MAX_VALUE if none.
     */
    static int sheetLayer(List<DrawOp> ops, Rect panel) {
        int sheet = Integer.MAX_VALUE;
        int top = Integer.MIN_VALUE;
        for (DrawOp op : ops) {
            if (op instanceof RectOp rect && Argb.alpha(rect.argb()) > 0 && Argb.alpha(rect.argb()) < 255
                    && rect.bounds().area() >= panel.area() * 0.9f && rect.layer() > top) {
                top = rect.layer();
                sheet = rect.layer();
            }
        }
        return sheet;
    }

    /** Area an op really covers, rotation included. */
    public static Rect extent(DrawOp op) {
        if (op instanceof RectOp rect && rect.rotation() != 0) {
            double r = Math.toRadians(rect.rotation());
            double c = Math.abs(Math.cos(r));
            double s = Math.abs(Math.sin(r));
            Rect b = rect.bounds();
            float w = (float) (b.w() * c + b.h() * s);
            float h = (float) (b.w() * s + b.h() * c);
            return new Rect(b.cx() - w / 2, b.cy() - h / 2, w, h);
        }
        return op.bounds();
    }

    /** Whether front is drawn over text and overlaps it. */
    private static boolean covers(DrawOp front, DrawOp text, float tol) {
        if (front.layer() <= text.layer()) {
            return false;
        }
        if (front instanceof RectOp rect && Argb.alpha(rect.argb()) == 0) {
            return false;
        }
        return extent(front).overlaps(text.bounds(), tol);
    }

    /** Colour behind the middle of the text: every fill below it composited over the world. */
    static int backgroundAt(List<DrawOp> ops, TextOp text, int world) {
        float x = text.bounds().cx();
        float y = text.bounds().cy();
        List<RectOp> under = new ArrayList<>();
        for (DrawOp op : ops) {
            if (op instanceof RectOp rect && rect.layer() < text.layer() && extent(rect).contains(x, y)) {
                under.add(rect);
            }
        }
        under.sort(Comparator.comparingInt(DrawOp::layer));
        int color = world;
        for (RectOp rect : under) {
            color = Argb.over(rect.argb(), color);
        }
        for (DrawOp op : ops) {
            if (op instanceof ItemOp && op.layer() < text.layer() && op.bounds().contains(x, y)) {
                return Argb.mix(color, Argb.WHITE, 0.3);
            }
        }
        return color;
    }
}
