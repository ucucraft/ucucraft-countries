package com.ucucraft.ui.session;

import com.ucucraft.ui.core.Argb;
import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.Icon;
import com.ucucraft.ui.core.IconRef;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Paragraph;
import com.ucucraft.ui.core.Shape;
import com.ucucraft.ui.core.Spacer;
import com.ucucraft.ui.core.Theme;

import net.kyori.adventure.text.Component;

/**
 * Ready-made widgets in the theme's colours. Everything here is plain nodes, so a screen can
 * restyle any part by changing the returned box before adding it.
 */
public final class Kit {

    public static final float BUTTON_HEIGHT = 16;

    private final Theme theme;

    public Kit(Theme theme) {
        this.theme = theme;
    }

    public Theme theme() {
        return theme;
    }

    /** A theme colour by token. */
    public int c(String token) {
        return theme.color(token);
    }

    // ---- text ----

    public Label text(Component text) {
        return Label.of(text).color(c("text"));
    }

    public Label text(String text) {
        return text(Component.text(text));
    }

    public Label muted(Component text) {
        return Label.of(text).color(c("text-muted"));
    }

    public Label muted(String text) {
        return muted(Component.text(text));
    }

    public Label dim(String text) {
        return Label.of(Component.text(text)).color(c("text-dim"));
    }

    public Label dim(Component text) {
        return Label.of(text).color(c("text-dim"));
    }

    public Label heading(Component text) {
        return Label.of(text).color(c("title"));
    }

    public Paragraph paragraph(String text, String token) {
        return Paragraph.of(text).color(c(token));
    }

    // ---- buttons ----

    /** A button; with a null action it is drawn disabled and the tooltip says why. */
    public Box button(String id, Component label, Component tooltip, Runnable action) {
        return styled(id, label, tooltip, action, "surface", "surface-hover", "text");
    }

    public Box button(String id, Component label, Runnable action) {
        return button(id, label, null, action);
    }

    public Box primary(String id, Component label, Component tooltip, Runnable action) {
        return styled(id, label, tooltip, action, "accent", "accent-hover", "accent-text");
    }

    public Box danger(String id, Component label, Component tooltip, Runnable action) {
        return styled(id, label, tooltip, action, "danger-surface", "danger-hover", "text");
    }

    private Box styled(String id, Component label, Component tooltip, Runnable action,
                       String bg, String hover, String fg) {
        boolean enabled = action != null;
        return Box.row(Label.of(label).color(c(enabled ? fg : "text-dim")).center().grow(1))
                .id(id).height(BUTTON_HEIGHT).padding(0, 6).cross(Box.Align.CENTER)
                .background(c(bg)).hover(c(hover)).hoverAccent(c("accent"))
                .disabledBackground(c("surface-disabled"))
                .disabled(!enabled).tooltip(tooltip).onClick(action);
    }

    /** A button with an icon in front of its label. */
    public Box iconButton(String id, IconRef icon, Component label, Component tooltip, Runnable action) {
        boolean enabled = action != null;
        return Box.row(Icon.of(icon, 12), Label.of(label).color(c(enabled ? "text" : "text-dim")).grow(1))
                .id(id).height(BUTTON_HEIGHT + 2).padding(0, 4).gap(5).cross(Box.Align.CENTER)
                .background(c("surface")).hover(c("surface-hover")).hoverAccent(c("accent"))
                .disabledBackground(c("surface-disabled"))
                .disabled(!enabled).tooltip(tooltip).onClick(action);
    }

    // ---- containers ----

    public Box card() {
        return Box.column().background(c("surface")).padding(5).gap(3);
    }

    public Box sunken() {
        return Box.column().background(c("surface-sunken")).padding(4).gap(2);
    }

    /** A small tag with coloured text on a dark pill. */
    public Box chip(Component text, int color) {
        return Box.row(Label.of(text).color(color).center()).padding(1, 4).height(11)
                .background(Argb.withAlpha(Argb.shade(color, -0.75), 255)).cross(Box.Align.CENTER);
    }

    public Shape divider() {
        return Shape.rect(c("panel-edge")).height(1);
    }

    // ---- data ----

    /** A progress bar; turns the done colour when full. */
    public Box bar(double fraction, float height) {
        return bar(fraction, height, fraction >= 1 ? "bar-done" : "bar-fill");
    }

    public Box bar(double fraction, float height, String fillToken) {
        double f = Math.max(0, Math.min(1, fraction));
        Box bar = Box.row().height(height).background(c("bar-track"));
        if (f > 0) {
            bar.add(Shape.rect(c(fillToken)).grow((float) f));
        }
        if (f < 1) {
            bar.add(Spacer.of(0).grow((float) (1 - f)));
        }
        return bar;
    }

    /** A vertical scrollbar for a list showing visible of total rows starting at offset. */
    public Box scrollbar(int offset, int visible, int total) {
        Box track = Box.column().width(3).background(c("surface-sunken"));
        if (total <= visible || total == 0) {
            return track;
        }
        float before = offset / (float) total;
        float thumb = visible / (float) total;
        float after = Math.max(0, 1 - before - thumb);
        if (before > 0) {
            track.add(Spacer.of(0).grow(before));
        }
        track.add(Shape.rect(c("text-dim")).grow(thumb));
        if (after > 0) {
            track.add(Spacer.of(0).grow(after));
        }
        return track;
    }

    /** Pads a node list with empty rows so a list keeps its height as items come and go. */
    public static Node<?> filler(float height) {
        return Spacer.of(0).height(height);
    }

    /** Scroll position of a list: which row is first, kept inside the list. */
    public static final class Scroll {

        private int offset;

        public int offset() {
            return offset;
        }

        public void by(int delta, int total, int visible) {
            offset = clamp(offset + delta, total, visible);
        }

        /** Clamps after the list changed size. */
        public int clampTo(int total, int visible) {
            offset = clamp(offset, total, visible);
            return offset;
        }

        private static int clamp(int value, int total, int visible) {
            return Math.max(0, Math.min(value, Math.max(0, total - visible)));
        }
    }
}
