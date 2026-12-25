package com.ucucraft.ui.session;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import com.ucucraft.ui.core.Box;
import com.ucucraft.ui.core.DrawOp;
import com.ucucraft.ui.core.FontMetrics;
import com.ucucraft.ui.core.Frame;
import com.ucucraft.ui.core.Hit;
import com.ucucraft.ui.core.Label;
import com.ucucraft.ui.core.Layout;
import com.ucucraft.ui.core.Node;
import com.ucucraft.ui.core.Patch;
import com.ucucraft.ui.core.Rect;
import com.ucucraft.ui.core.Shape;
import com.ucucraft.ui.core.Spacer;

import net.kyori.adventure.text.Component;

/**
 * One player's open menu: a stack of screens, an optional confirmation on top, recent action
 * results, and what the crosshair is over. The session owns the life cycle
 * (opening, open, suspended, closed) and turns game interruptions into reactions through the
 * configured policies. It never touches the game directly; everything goes through {@link Host}.
 */
public final class UiSession {

    public enum State { OPENING, OPEN, SUSPENDED, CLOSED }

    /** Fixed texts of the frame around every screen. */
    public record Texts(Component back, Component close, Component cancel, Component hints, Component suspended,
                        Component modalHint, Component separator) {

        public static Texts english() {
            return new Texts(Component.text("‹"), Component.text("✕"), Component.text("Cancel"),
                    Component.text("Click to choose · Sneak to go back · Scroll to scroll"),
                    Component.text("Paused"), Component.text("Sneak to cancel"), Component.text(" › "));
        }
    }

    private record Modal(Component title, Component message, Component yes, boolean danger, Runnable onYes) {
    }

    private record Toast(Component line, long until) {
    }

    private static final float PAD = 6;
    private static final int MAX_TOASTS = 3;

    private final UiConfig config;
    private final Host host;
    private final Kit kit;
    private final Texts texts;
    private final Deque<Screen> stack = new ArrayDeque<>();
    private final List<Toast> toasts = new ArrayList<>();
    private final Set<Interrupt> suspensions = EnumSet.noneOf(Interrupt.class);
    private Map<String, DrawOp> live = new HashMap<>();
    private Frame frame = Frame.EMPTY;
    private Modal modal;
    private State state = State.OPENING;
    private boolean anchored;
    private boolean dirty = true;
    private String hovered;
    private float pointerX;
    private float pointerY;
    private boolean pointerValid;
    private long tick;
    private long lastClick = Long.MIN_VALUE / 2;
    /** Ticks a drag outlives the latest secondary click: a held button repeats every four. */
    static final int DRAG_HOLD = 7;
    private String dragKey;
    private long dragUntil;
    private float dragX;
    private float dragY;
    /** Where the pointer was when the frame was last drawn, for nodes that track it. */
    private float drawnX = Float.NaN;
    private float drawnY = Float.NaN;
    /** What was hovered when the latest results arrived; hovering anything else shows its tooltip again. */
    private String toastHover;
    private float toastX, toastY;
    private Interrupt closeReason;
    private int renders;

    public UiSession(UiConfig config, Host host, Texts texts) {
        this.config = config;
        this.host = host;
        this.kit = new Kit(config.theme());
        this.texts = texts;
    }

    // ---- life cycle ----

    /** Takes over the viewer and shows root once {@link #anchored()} is called. False if the viewer cannot be locked. */
    public boolean open(Screen root) {
        if (state != State.OPENING || !stack.isEmpty()) {
            throw new IllegalStateException("Session already opened");
        }
        if (!host.lock()) {
            state = State.CLOSED;
            closeReason = Interrupt.USER;
            return false;
        }
        stack.push(root);
        root.onShow(this);
        host.sound("open");
        return true;
    }

    /** The panel has a place in the world; draw it. */
    public void anchored() {
        if (state == State.CLOSED) {
            return;
        }
        anchored = true;
        if (state == State.OPENING) {
            state = suspensions.isEmpty() ? State.OPEN : State.SUSPENDED;
        }
        dirty = true;
        render();
    }

    public void close() {
        close(Interrupt.USER);
    }

    /** Ends the session: removes every drawable and gives the viewer back. Safe to call twice. */
    public void close(Interrupt reason) {
        if (state == State.CLOSED) {
            return;
        }
        state = State.CLOSED;
        closeReason = reason;
        Screen top = stack.peek();
        try {
            if (top != null) {
                top.onHide(this);
            }
            host.clear();
        } finally {
            live = new HashMap<>();
            frame = Frame.EMPTY;
            modal = null;
            toasts.clear();
            stack.clear();
            suspensions.clear();
            try {
                host.unlock();
            } finally {
                if (reason == Interrupt.USER) {
                    host.sound("close");
                }
                host.closed(reason);
            }
        }
    }

    /** Applies the policy for something that happened to the viewer. */
    public void interrupt(Interrupt cause) {
        if (state == State.CLOSED) {
            return;
        }
        switch (config.reaction(cause)) {
            case CLOSE -> close(cause);
            case SUSPEND -> suspend(cause);
            case RESUME -> resume(opener(cause));
            case REMASK -> host.remask();
            case IGNORE -> {
            }
        }
    }

    private static Interrupt opener(Interrupt closer) {
        return switch (closer) {
            case INVENTORY_CLOSE -> Interrupt.INVENTORY_OPEN;
            case PROMPT_CLOSE -> Interrupt.PROMPT_OPEN;
            default -> null;
        };
    }

    private void suspend(Interrupt cause) {
        suspensions.add(cause);
        if (state == State.OPEN) {
            state = State.SUSPENDED;
        }
        hovered = null;
        dirty = true;
    }

    /** Lifts the suspension started by opener, or every suspension when opener is null. */
    private void resume(Interrupt opener) {
        if (opener == null) {
            suspensions.clear();
        } else {
            suspensions.remove(opener);
        }
        if (state == State.SUSPENDED && suspensions.isEmpty()) {
            state = anchored ? State.OPEN : State.OPENING;
            dirty = true;
            if (pointerValid) {
                pointer(pointerX, pointerY);
            }
        }
    }

    /** One server tick: expires results, refreshes live screens and redraws if anything changed. */
    public void tick() {
        if (state == State.CLOSED) {
            return;
        }
        tick++;
        for (Iterator<Toast> it = toasts.iterator(); it.hasNext(); ) {
            if (it.next().until() <= tick) {
                it.remove();
                dirty = true;
            }
        }
        if (dragKey != null && tick > dragUntil) {
            dragKey = null;
        }
        Screen top = stack.peek();
        if (top != null && top.refreshTicks() > 0 && tick % top.refreshTicks() == 0) {
            dirty = true;
        }
        if (dirty) {
            render();
        }
    }

    // ---- input ----

    /** Where the crosshair meets the panel, in panel pixels. */
    public void pointer(float x, float y) {
        pointerX = x;
        pointerY = y;
        pointerValid = true;
        if (state != State.OPEN) {
            return;
        }
        if (dragKey != null && tick <= dragUntil) {
            Hit dragged = frame.hit(dragKey);
            float dx = x - dragX;
            float dy = y - dragY;
            dragX = x;
            dragY = y;
            if (dragged != null && dragged.drag() != null && (dx != 0 || dy != 0)) {
                dragged.drag().by(dx, dy);
                dirty = true;
            }
        }
        Hit hit = frame.hitAt(x, y);
        String next = hit == null ? null : hit.key();
        if (!java.util.Objects.equals(next, hovered)) {
            hovered = next;
            dirty = true;
            if (hit != null && hit.clickable()) {
                host.sound("hover");
            }
        } else if (hit != null && hit.tracks() && !(Math.abs(x - drawnX) < 0.5f && Math.abs(y - drawnY) < 0.5f)) {
            dirty = true;
        }
    }

    /** Whether the pointer is on the panel; {@link #pointerX()} and {@link #pointerY()} say where. */
    public boolean pointerValid() {
        return pointerValid;
    }

    public float pointerX() {
        return pointerX;
    }

    public float pointerY() {
        return pointerY;
    }

    /** Whether a drag is under way (the secondary button held over a draggable node). */
    public boolean dragging() {
        return dragKey != null && tick <= dragUntil;
    }

    /** The crosshair left the panel. */
    public void pointerLost() {
        pointerValid = false;
        if (hovered != null) {
            hovered = null;
            dirty = true;
        }
    }

    public void click(Node.Click click) {
        if (click == Node.Click.SECONDARY && state == State.OPEN && drag()) {
            return;
        }
        if (state != State.OPEN || tick - lastClick < config.clickCooldown()) {
            return;
        }
        lastClick = tick;
        Hit hit = hovered == null ? null : frame.hit(hovered);
        if (hit == null) {
            return;
        }
        if (!hit.clickable()) {
            if (hit.disabled()) {
                host.sound("error");
            }
            return;
        }
        host.sound(hit.sound() != null ? hit.sound() : "click");
        hit.action().run(click);
        dirty = true;
    }

    /** Starts or keeps up a drag when the secondary button is on a draggable node; false otherwise. */
    private boolean drag() {
        boolean ongoing = dragKey != null && tick <= dragUntil;
        Hit target = ongoing ? frame.hit(dragKey) : hovered == null ? null : frame.hit(hovered);
        if (target == null || target.drag() == null || target.disabled()) {
            return false;
        }
        if (!ongoing || !target.key().equals(dragKey)) {
            dragX = pointerX;
            dragY = pointerY;
        }
        dragKey = target.key();
        dragUntil = tick + DRAG_HOLD;
        return true;
    }

    public void scroll(int delta) {
        if (state != State.OPEN || modal != null || delta == 0) {
            return;
        }
        Hit area = pointerValid ? frame.scrollAt(pointerX, pointerY) : null;
        if (area != null) {
            area.scroll().accept(delta);
        } else if (!stack.isEmpty()) {
            stack.peek().onScroll(this, delta);
        }
        dirty = true;
    }

    public void move(int dx, int dy) {
        if (state != State.OPEN || modal != null || stack.isEmpty()) {
            return;
        }
        stack.peek().onMove(this, dx, dy);
        dirty = true;
    }

    public void jump() {
        if (state != State.OPEN || modal != null || stack.isEmpty()) {
            return;
        }
        stack.peek().onJump(this);
        dirty = true;
    }

    /** Closes the confirmation, else the top screen, else the whole menu. */
    public void back() {
        if (state != State.OPEN) {
            return;
        }
        if (modal != null) {
            modal = null;
            host.sound("back");
            dirty = true;
        } else if (stack.size() > 1) {
            pop();
        } else {
            close(Interrupt.USER);
        }
    }

    // ---- navigation ----

    public void push(Screen screen) {
        if (state == State.CLOSED) {
            return;
        }
        Screen top = stack.peek();
        if (top != null) {
            top.onHide(this);
        }
        stack.push(screen);
        screen.onShow(this);
        modal = null;
        hovered = null;
        dirty = true;
    }

    public void pop() {
        if (state == State.CLOSED || stack.size() <= 1) {
            return;
        }
        stack.pop().onHide(this);
        stack.peek().onShow(this);
        modal = null;
        hovered = null;
        host.sound("back");
        dirty = true;
    }

    /** Swaps the top screen, for flows that should not be returned to. */
    public void replace(Screen screen) {
        if (state == State.CLOSED) {
            return;
        }
        Screen top = stack.poll();
        if (top != null) {
            top.onHide(this);
        }
        stack.push(screen);
        screen.onShow(this);
        modal = null;
        hovered = null;
        dirty = true;
    }

    /** Starts over from a new root, for example after the viewer's country changed. */
    public void reset(Screen root) {
        if (state == State.CLOSED) {
            return;
        }
        Screen top = stack.peek();
        if (top != null) {
            top.onHide(this);
        }
        stack.clear();
        stack.push(root);
        root.onShow(this);
        modal = null;
        hovered = null;
        dirty = true;
    }

    /** Asks before doing something that cannot be undone. */
    public void confirm(Component title, Component message, Component yes, boolean danger, Runnable onYes) {
        if (state == State.CLOSED) {
            return;
        }
        modal = new Modal(title, message, yes, danger, onYes);
        hovered = null;
        dirty = true;
    }

    /** Asks for a line of text in a dialog; the menu waits behind it. */
    public void prompt(Component title, Component label, String initial, int maxLength, Consumer<String> onSubmit) {
        if (state != State.OPEN) {
            return;
        }
        suspend(Interrupt.PROMPT_OPEN);
        host.prompt(new Host.Prompt(title, label, initial == null ? "" : initial, maxLength), value -> {
            if (state == State.CLOSED) {
                return;
            }
            resume(Interrupt.PROMPT_OPEN);
            onSubmit.accept(value);
            dirty = true;
        }, () -> resume(Interrupt.PROMPT_OPEN));
    }

    /** Shows action results for a few seconds. */
    public void toast(Collection<Component> lines) {
        if (lines.isEmpty()) {
            return;
        }
        // A new result replaces the last one; the status bar has room for one action's worth.
        toasts.clear();
        for (Component line : lines) {
            toasts.add(new Toast(line, tick + config.toastTicks()));
        }
        while (toasts.size() > MAX_TOASTS) {
            toasts.removeFirst();
        }
        if (!lines.isEmpty()) {
            toastHover = hovered;
            toastX = pointerX;
            toastY = pointerY;
            dirty = true;
        }
    }

    public void toast(Component line) {
        toast(List.of(line));
    }

    /** Redraw on the next tick. */
    public void invalidate() {
        dirty = true;
    }

    // ---- drawing ----

    /** Lays out and sends whatever changed. Called by {@link #tick()}; public for tests and tools. */
    public void render() {
        if (!anchored || state == State.CLOSED || stack.isEmpty()) {
            return;
        }
        dirty = false;
        renders++;
        drawnX = pointerValid ? pointerX : Float.NaN;
        drawnY = pointerValid ? pointerY : Float.NaN;
        Frame next = Layout.render(chrome(), new Rect(0, 0, config.panelWidth(), config.panelHeight()), hovered);
        Patch patch = Patch.diff(live, next.ops());
        if (!patch.isEmpty()) {
            host.apply(patch);
        }
        Map<String, DrawOp> now = new HashMap<>();
        for (DrawOp op : next.ops()) {
            now.put(op.key(), op);
        }
        live = now;
        frame = next;
        if (hovered != null && frame.hit(hovered) == null) {
            hovered = null;
            if (pointerValid && state == State.OPEN) {
                pointer(pointerX, pointerY);
            }
        }
    }

    private Node<?> chrome() {
        int w = config.panelWidth();
        int h = config.panelHeight();
        float contentH = h - config.headerHeight() - config.footerHeight();
        Screen top = stack.peek();
        Node<?> content = top.render(this, w - 2 * PAD, contentH - 2 * PAD);

        Box panel = Box.column(header(top), Box.stack(content).id("content").size(w, contentH).padding(PAD)
                                .main(Box.Align.STRETCH).cross(Box.Align.STRETCH),
                        footer(top))
                .id("panel").size(w, h).background(kit.c("panel")).border(kit.c("panel-edge"), 1);
        Box root = Box.stack(panel).id("root").size(w, h);
        if (modal != null) {
            root.add(modalOverlay(w, h));
        }
        return root;
    }

    private Box header(Screen top) {
        Box header = Box.row().id("header").height(config.headerHeight()).background(kit.c("header"))
                .padding(0, 3).gap(4).cross(Box.Align.CENTER);
        if (stack.size() > 1) {
            header.add(navButton("nav-back", texts.back(), this::back));
        } else {
            header.add(Spacer.of(2));
        }
        List<Screen> path = new ArrayList<>(stack);
        java.util.Collections.reverse(path);
        StringBuilder parents = new StringBuilder();
        String separator = FontMetrics.plain(texts.separator());
        for (int i = 0; i < path.size() - 1; i++) {
            parents.append(FontMetrics.plain(path.get(i).title())).append(separator);
        }
        if (!parents.isEmpty()) {
            header.add(Label.of(parents.toString().stripTrailing()).color(kit.c("text-dim")).id("crumbs"));
        }
        header.add(Label.of(top.title()).color(kit.c("title")).id("title").shrink(true));
        header.add(Spacer.fill());
        header.add(navButton("nav-close", texts.close(), () -> close(Interrupt.USER)));
        return header;
    }

    private Box navButton(String id, Component label, Runnable action) {
        return Box.row(Label.of(label).color(kit.c("text")).center().grow(1)).id(id)
                .size(14, 12).cross(Box.Align.CENTER).background(kit.c("surface")).hover(kit.c("danger-surface"))
                .onClick(action);
    }

    /**
     * Whether the pointer hasn't really moved since the result came up. A dialog that closes leaves
     * the pointer over something else, which must not hide what the dialog's button did.
     */
    private boolean pointerAtToast() {
        return pointerValid && Math.abs(pointerX - toastX) < 8 && Math.abs(pointerY - toastY) < 8;
    }

    /**
     * The status bar: why the menu is paused, else the results of the last action, else what the
     * hovered thing does, else the controls. Results sit here rather than over the content so
     * they never hide a button; hovering something new brings tooltips back.
     */
    private Box footer(Screen top) {
        Hit hit = hovered == null ? null : frame.hit(hovered);
        boolean tooltip = hit != null && hit.tooltip() != null;
        Component status;
        boolean result = false;
        if (state == State.SUSPENDED) {
            status = texts.suspended();
        } else if (!toasts.isEmpty() && (!tooltip || java.util.Objects.equals(hovered, toastHover) || pointerAtToast())) {
            status = toastLine();
            result = true;
        } else if (tooltip) {
            status = singleLine(hit.tooltip());
        } else if (modal != null) {
            status = texts.modalHint();
        } else {
            status = top.hints() != null ? top.hints() : texts.hints();
        }
        Box footer = Box.row().id("footer").height(config.footerHeight()).background(kit.c("footer")).padding(0, 5)
                .gap(4).cross(Box.Align.CENTER);
        if (result) {
            footer.add(Shape.rect(kit.c("accent")).size(2, 8).id("result-mark"));
        }
        return footer.add(Label.of(status).color(kit.c(result ? "text" : "text-muted")).id("status").grow(1)
                .minScale(0.8f));
    }

    /** Every current result on one line, newest last. */
    private Component toastLine() {
        if (toasts.size() == 1) {
            return singleLine(toasts.getFirst().line());
        }
        StringBuilder text = new StringBuilder();
        for (Toast toast : toasts) {
            if (!text.isEmpty()) {
                text.append("  ·  ");
            }
            text.append(FontMetrics.plain(toast.line()).replace("\n", "  ·  "));
        }
        return Component.text(text.toString());
    }

    /** Tooltips go in a one-line status bar; extra lines are joined. */
    private static Component singleLine(Component tooltip) {
        if (FontMetrics.lines(tooltip) <= 1) {
            return tooltip;
        }
        return Component.text(FontMetrics.plain(tooltip).replace("\n", "  ·  ")).color(tooltip.color());
    }

    private Box modalOverlay(int w, int h) {
        Modal m = modal;
        Box buttons = Box.row(
                kit.button("modal-cancel", texts.cancel(), () -> {
                    modal = null;
                    dirty = true;
                }).grow(1),
                (m.danger() ? kit.danger("modal-yes", m.yes(), null, () -> {
                    modal = null;
                    m.onYes().run();
                }) : kit.primary("modal-yes", m.yes(), null, () -> {
                    modal = null;
                    m.onYes().run();
                })).grow(1)).gap(6);
        Box card = Box.column(
                        Label.of(m.title()).color(kit.c("title")).id("modal-title"),
                        kit.paragraph(FontMetrics.plain(m.message()), "text-muted").id("modal-message"),
                        buttons)
                .id("modal-card").width(230).padding(8).gap(7)
                .background(kit.c("header")).border(kit.c("accent"), 1);
        return Box.stack(card).id("modal").size(w, h).center().background(kit.c("overlay")).layerBoost(150)
                .tooltip(texts.modalHint());
    }

    // ---- state for tools and tests ----

    public State state() {
        return state;
    }

    public boolean isOpen() {
        return state != State.CLOSED;
    }

    public Interrupt closeReason() {
        return closeReason;
    }

    public Frame frame() {
        return frame;
    }

    public String hovered() {
        return hovered;
    }

    public Screen top() {
        return stack.peek();
    }

    public int depth() {
        return stack.size();
    }

    public boolean hasModal() {
        return modal != null;
    }

    public Set<Interrupt> suspensions() {
        return suspensions.isEmpty() ? EnumSet.noneOf(Interrupt.class) : EnumSet.copyOf(suspensions);
    }

    public int toastCount() {
        return toasts.size();
    }

    public int renders() {
        return renders;
    }

    public long ticks() {
        return tick;
    }

    public UiConfig config() {
        return config;
    }

    public Kit kit() {
        return kit;
    }

    public Texts texts() {
        return texts;
    }
}
