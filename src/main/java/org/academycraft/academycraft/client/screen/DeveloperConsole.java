package org.academycraft.academycraft.client.screen;

import net.minecraft.util.StringUtil;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mirrors {@code cn.academy.ability.client.ui.SkillTree.Console} — a task-queue-driven pseudo
 * terminal, NOT a {@code TextBox} widget: raw key input (backspace/enter/printable chars only, no
 * cursor movement/history/tab-complete), a 10-line max output ring buffer with {@code \b}/{@code \n}
 * control-character interpretation in {@link #output} (enables in-place progress-percentage
 * overwrites), a blinking cursor, and an exact-string-match command table. Render-framework-agnostic
 * on purpose — {@link AbilityDeveloperScreen} owns drawing (font/color choices), this owns state.
 */
public final class DeveloperConsole {

    public interface Task {
        default void begin() {
        }

        default void update() {
        }

        default void finish() {
        }

        boolean isFinished();
    }

    private static final int MAX_LINES = 10;
    private static final String PROMPT = "OS >";
    /** {@code 0.01s/char} in the original, expressed in ticks (20/s). */
    private static final float TICKS_PER_CHAR = 0.2f;

    private final Deque<String> lines = new ArrayDeque<>();
    private final Deque<Task> queue = new ArrayDeque<>();
    private final Map<String, Runnable> commands = new LinkedHashMap<>();
    private final StringBuilder input = new StringBuilder();

    private Task current;
    private boolean acceptingInput;
    private int cursorTicks;
    private String invalidCommandMessage = "Invalid command.";

    public void setInvalidCommandMessage(String message) {
        this.invalidCommandMessage = message;
    }

    public void registerCommand(String name, Runnable action) {
        commands.put(name, action);
    }

    // ------------------------------------------------------------------------------------------
    // Output buffer
    // ------------------------------------------------------------------------------------------

    /** {@code \b} deletes the last character of the in-progress (last) line, {@code \n} commits it
     *  and starts a fresh one, everything else is appended — same control-character contract as the
     *  original, enabling e.g. {@code output("\b\b\b" + "42%")} to overwrite a previous percentage
     *  in place rather than appending a new line per update. */
    public void output(String content) {
        StringBuilder cur = new StringBuilder(lines.isEmpty() ? "" : lines.removeLast());
        for (int i = 0; i < content.length(); i++) {
            char c = content.charAt(i);
            if (c == '\b') {
                if (cur.length() > 0) {
                    cur.setLength(cur.length() - 1);
                }
            } else if (c == '\n') {
                lines.addLast(cur.toString());
                cur = new StringBuilder();
            } else {
                cur.append(c);
            }
        }
        lines.addLast(cur.toString());
        while (lines.size() > MAX_LINES) {
            lines.removeFirst();
        }
    }

    public void outputLine(String content) {
        output(content + "\n");
    }

    public void outputLine() {
        output("\n");
    }

    public List<String> getDisplayLines() {
        return List.copyOf(lines);
    }

    public boolean isAcceptingInput() {
        return acceptingInput;
    }

    public String getInput() {
        return input.toString();
    }

    public boolean isCursorOn() {
        return (cursorTicks % 20) < 10; // 500ms on / 500ms off at 20 ticks/sec
    }

    // ------------------------------------------------------------------------------------------
    // Task queue
    // ------------------------------------------------------------------------------------------

    /** Enqueuing while accepting input echoes the just-typed line into permanent output history
     *  first (matching the original: the prompt line the player was looking at becomes a real
     *  committed log line the moment a command starts running). */
    public void enqueue(Task task) {
        if (acceptingInput) {
            outputLine(input.toString());
            input.setLength(0);
            acceptingInput = false;
        }
        queue.addLast(task);
    }

    public Task print(String text) {
        return new Task() {
            @Override
            public void begin() {
                output(text);
            }

            @Override
            public boolean isFinished() {
                return true;
            }
        };
    }

    public Task slowPrint(String text) {
        return new Task() {
            private int idx;
            private float accumTicks;

            @Override
            public void update() {
                accumTicks += 1f;
                int n = (int) (accumTicks / TICKS_PER_CHAR);
                if (n > 0) {
                    int end = Math.min(text.length(), idx + n);
                    output(text.substring(idx, end));
                    accumTicks -= n * TICKS_PER_CHAR;
                    idx = end;
                }
            }

            @Override
            public boolean isFinished() {
                return idx >= text.length();
            }
        };
    }

    public Task pause(int ticks) {
        return new Task() {
            private int elapsed;

            @Override
            public void update() {
                elapsed++;
            }

            @Override
            public boolean isFinished() {
                return elapsed >= ticks;
            }
        };
    }

    /** Mirrors {@code animSequence}: each string is shown for {@code ticksPerStep}, then erased via
     *  backspaces (except the last, which is left on screen) before the next one begins. */
    public void enqueueAnimSequence(int ticksPerStep, List<String> steps) {
        for (int i = 0; i < steps.size(); i++) {
            String s = steps.get(i);
            boolean last = i == steps.size() - 1;
            enqueue(new Task() {
                private int elapsed;

                @Override
                public void begin() {
                    output(s);
                }

                @Override
                public void update() {
                    elapsed++;
                }

                @Override
                public boolean isFinished() {
                    return elapsed >= ticksPerStep;
                }

                @Override
                public void finish() {
                    if (!last) {
                        output("\b".repeat(s.length()));
                    }
                }
            });
        }
    }

    public void tick() {
        if (current != null && current.isFinished()) {
            current.finish();
            current = null;
        }
        if (current != null) {
            current.update();
        }
        if (current == null) {
            if (queue.isEmpty()) {
                if (!acceptingInput) {
                    acceptingInput = true;
                    output(PROMPT);
                }
            } else {
                current = queue.removeFirst();
                current.begin();
            }
        }
        cursorTicks++;
    }

    // ------------------------------------------------------------------------------------------
    // Input
    // ------------------------------------------------------------------------------------------

    /** @return whether the key was consumed. */
    public boolean keyPressed(int keyCode) {
        if (!acceptingInput) {
            return false;
        }
        if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            if (input.length() > 0) {
                input.setLength(input.length() - 1);
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            parseCommand(input.toString());
            return true;
        }
        return false;
    }

    /** @return whether the character was consumed. */
    public boolean charTyped(char c) {
        if (!acceptingInput || !StringUtil.isAllowedChatCharacter(c)) {
            return false;
        }
        input.append(c);
        return true;
    }

    private void parseCommand(String cmd) {
        Runnable action = commands.get(cmd);
        if (action == null) {
            enqueue(print(invalidCommandMessage));
        } else {
            action.run();
        }
    }

    static List<String> percentSteps(java.util.random.RandomGenerator random, String bootFailedMessage) {
        List<String> steps = new ArrayList<>();
        for (int i = 1; i <= 6; i++) {
            int pct = i * 10 + random.nextInt(6) - 3;
            steps.add(pct + "%");
        }
        steps.add((64 + random.nextInt(4)) + "%");
        steps.add(bootFailedMessage);
        return steps;
    }

    public static String fmt(int percent) {
        return percent < 10 ? "0" + percent : Integer.toString(percent);
    }
}
