package org.academycraft.academycraft.client.screen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.academycraft.academycraft.contract.exam.ExamQuestion;
import org.academycraft.academycraft.network.ClientboundExamPayload;
import org.academycraft.academycraft.network.ServerboundExamActionPayload;

/**
 * School exam (multiple choice). Intro page -> Start (server charges the fee and sends the questions) -> one question
 * at a time with a clickable progress strip, Prev/Next, Hand in / Give up -> result page with a per-question review
 * (your answer red when wrong, the right one green). Escape does nothing mid-exam so it can't be forfeited by
 * accident; Give up asks for a second click. Contents come entirely from the server (SchoolService).
 */
public class ExamScreen extends Screen {

    private static final int W = 340, PAD = 10, BTN_H = 18, GAP = 3, CELL = 16;
    private static final int BG = 0xE0101820, BORDER = 0xFF4FA3C7, TITLE = 0xFF8FD8F0, TEXT = 0xFFE6EEF2, DIM = 0xFF8A9AA5;

    private final ClientboundExamPayload data;
    private final int[] answers;
    private int current;
    private boolean confirmGiveUp, confirmHandIn;

    private final List<FormattedCharSequence> wrapped = new ArrayList<>();
    private int left, top, panelH, textY;

    private ExamScreen(ClientboundExamPayload data) {
        super(data.title());
        this.data = data;
        this.answers = new int[data.questions().size()];
        Arrays.fill(answers, -1);
    }

    public static void show(ClientboundExamPayload payload) {
        Minecraft.getInstance().setScreen(new ExamScreen(payload));
    }

    private int stage() {
        return data.stage() & ~ClientboundExamPayload.MORE;
    }

    /** Other exams can be picked on the intro page (rank exam + ability course exams). */
    private boolean more() {
        return (data.stage() & ClientboundExamPayload.MORE) != 0;
    }

    private boolean questionPage() {
        return (stage() == ClientboundExamPayload.EXAM || stage() == ClientboundExamPayload.RESULT) && !data.questions().isEmpty();
    }

    @Override
    protected void init() {
        wrapped.clear();
        int inner = W - 2 * PAD;
        if (stage() == ClientboundExamPayload.RESULT || !questionPage()) {
            for (Component line : data.info()) {
                wrapped.addAll(line.getString().isEmpty() ? List.of(FormattedCharSequence.EMPTY) : font.split(line, inner));
            }
            if (questionPage()) {
                wrapped.add(FormattedCharSequence.EMPTY);
            }
        }
        ExamQuestion q = questionPage() ? data.questions().get(current) : null;
        if (q != null) {
            MutableComponent head = Component.literal("Q" + (current + 1) + "/" + data.questions().size() + "  ")
                    .withStyle(ChatFormatting.AQUA)
                    .append(Component.literal("[" + q.topic() + "]").withStyle(ChatFormatting.DARK_AQUA));
            wrapped.add(head.getVisualOrderText());
            wrapped.addAll(font.split(Component.literal(q.text()), inner));
        }
        int textH = wrapped.size() * (font.lineHeight + 1);
        int optCount = q == null ? 0 : q.options().size();
        int stripH = questionPage() ? CELL + 6 : 0;
        int bodyH = textH + 8 + optCount * (BTN_H + GAP) + (optCount > 0 ? 6 : 0) + stripH + BTN_H;
        panelH = PAD + font.lineHeight + 8 + bodyH + PAD;
        left = (width - W) / 2;
        top = Math.max(4, (height - panelH) / 2);
        textY = top + PAD + font.lineHeight + 8;
        int y = textY + textH + 8;

        if (q != null) {
            boolean review = stage() == ClientboundExamPayload.RESULT;
            int correct = review && current < data.correct().size() ? data.correct().get(current) : -1;
            int mine = review ? (current < data.given().size() ? data.given().get(current) : -1) : answers[current];
            for (int k = 0; k < q.options().size(); k++) {
                final int idx = k;
                String full = q.options().get(k);
                String label = (char) ('A' + k) + ")  " + full;
                String shown = font.width(label) > inner - 8 ? font.plainSubstrByWidth(label, inner - 14) + "..." : label;
                MutableComponent msg = Component.literal(shown);
                if (review) {
                    if (k == correct) {
                        msg = Component.literal("✔ " + shown).withStyle(ChatFormatting.GREEN);
                    } else if (k == mine) {
                        msg = Component.literal("✖ " + shown).withStyle(ChatFormatting.RED);
                    } else {
                        msg = msg.withStyle(ChatFormatting.GRAY);
                    }
                } else if (k == mine) {
                    msg = Component.literal("▶ " + shown).withStyle(ChatFormatting.YELLOW);
                }
                Button b = Button.builder(msg, btn -> {
                    if (!review) {
                        answers[current] = answers[current] == idx ? -1 : idx;
                        confirmHandIn = false;
                        rebuildWidgets();
                    }
                }).bounds(left + PAD, y, inner, BTN_H).build();
                if (!shown.equals(label)) {
                    b.setTooltip(Tooltip.create(Component.literal(full)));
                }
                addRenderableWidget(b);
                y += BTN_H + GAP;
            }
            y += 6;
            // Progress strip: one cell per question (click to jump).
            int n = data.questions().size();
            int stripW = n * (CELL + 2) - 2;
            int sx = left + (W - stripW) / 2;
            for (int i = 0; i < n; i++) {
                final int qi = i;
                addRenderableWidget(Button.builder(cellLabel(i), btn -> {
                    current = qi;
                    rebuildWidgets();
                }).bounds(sx + i * (CELL + 2), y, CELL, CELL).build());
            }
            y += CELL + 6;
        }

        // Bottom row.
        int half = (inner - GAP) / 2;
        switch (stage()) {
            case ClientboundExamPayload.OFFER, ClientboundExamPayload.OFFER_BLOCKED -> {
                int n = more() ? 3 : 2;
                int w = (inner - (n - 1) * GAP) / n;
                int x = left + PAD;
                if (stage() == ClientboundExamPayload.OFFER) {
                    addRenderableWidget(Button.builder(Component.translatable("exam.academycraft.start").withStyle(ChatFormatting.GREEN),
                            b -> send(ServerboundExamActionPayload.START)).bounds(x, y, w, BTN_H).build());
                } else {
                    addRenderableWidget(Button.builder(Component.translatable("exam.academycraft.start"), b -> {
                    }).bounds(x, y, w, BTN_H).build()).active = false;
                }
                x += w + GAP;
                if (more()) {
                    addRenderableWidget(Button.builder(Component.translatable("exam.academycraft.other_exam"),
                            b -> send(ServerboundExamActionPayload.NEXT)).bounds(x, y, w, BTN_H).build());
                    x += w + GAP;
                }
                addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(x, y, w, BTN_H).build());
            }
            case ClientboundExamPayload.EXAM -> {
                int third = (inner - 2 * GAP) / 3;
                addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                    current = Math.max(0, current - 1);
                    rebuildWidgets();
                }).bounds(left + PAD, y, 20, BTN_H).build()).active = current > 0;
                addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                    current = Math.min(answers.length - 1, current + 1);
                    rebuildWidgets();
                }).bounds(left + PAD + 22, y, 20, BTN_H).build()).active = current < answers.length - 1;
                long blank = Arrays.stream(answers).filter(a -> a < 0).count();
                Component handIn = confirmHandIn
                        ? Component.translatable("exam.academycraft.hand_in_confirm", blank).withStyle(ChatFormatting.GOLD)
                        : Component.translatable("exam.academycraft.hand_in").withStyle(ChatFormatting.GREEN);
                addRenderableWidget(Button.builder(handIn, b -> {
                    if (blank > 0 && !confirmHandIn) {
                        confirmHandIn = true;
                        rebuildWidgets();
                        return;
                    }
                    send(ServerboundExamActionPayload.SUBMIT);
                }).bounds(left + PAD + 44, y, inner - 44 - third - GAP, BTN_H).build());
                Component giveUp = confirmGiveUp
                        ? Component.translatable("exam.academycraft.give_up_confirm").withStyle(ChatFormatting.RED)
                        : Component.translatable("exam.academycraft.give_up");
                addRenderableWidget(Button.builder(giveUp, b -> {
                    if (!confirmGiveUp) {
                        confirmGiveUp = true;
                        rebuildWidgets();
                        return;
                    }
                    send(ServerboundExamActionPayload.CANCEL);
                    onClose();
                }).bounds(left + W - PAD - third, y, third, BTN_H).build());
            }
            default -> {
                if (questionPage()) {
                    addRenderableWidget(Button.builder(Component.literal("<"), b -> {
                        current = Math.max(0, current - 1);
                        rebuildWidgets();
                    }).bounds(left + PAD, y, 20, BTN_H).build()).active = current > 0;
                    addRenderableWidget(Button.builder(Component.literal(">"), b -> {
                        current = Math.min(data.questions().size() - 1, current + 1);
                        rebuildWidgets();
                    }).bounds(left + PAD + 22, y, 20, BTN_H).build()).active = current < data.questions().size() - 1;
                }
                int x0 = questionPage() ? left + PAD + 44 : left + PAD;
                addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                        .bounds(x0, y, left + W - PAD - x0, BTN_H).build());
            }
        }
    }

    private Component cellLabel(int i) {
        String s = Integer.toString(i + 1);
        ChatFormatting color;
        if (stage() == ClientboundExamPayload.RESULT) {
            int given = i < data.given().size() ? data.given().get(i) : -1;
            int correct = i < data.correct().size() ? data.correct().get(i) : -2;
            color = given == correct ? ChatFormatting.GREEN : ChatFormatting.RED;
        } else {
            color = answers[i] >= 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY;
        }
        MutableComponent c = Component.literal(s).withStyle(color);
        return i == current ? c.withStyle(ChatFormatting.UNDERLINE) : c;
    }

    private void send(int action) {
        List<Integer> list = new ArrayList<>();
        for (int a : answers) {
            list.add(a);
        }
        PacketDistributor.sendToServer(new ServerboundExamActionPayload(action, list));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        g.fill(left - 1, top - 1, left + W + 1, top + panelH + 1, BORDER);
        g.fill(left, top, left + W, top + panelH, BG);
        g.drawString(font, title, left + PAD, top + PAD, TITLE, false);
        g.fill(left + PAD, top + PAD + font.lineHeight + 3, left + W - PAD, top + PAD + font.lineHeight + 4, 0x804FA3C7);
        int y = textY;
        for (FormattedCharSequence line : wrapped) {
            g.drawString(font, line, left + PAD, y, TEXT, false);
            y += font.lineHeight + 1;
        }
        if (stage() == ClientboundExamPayload.EXAM) {
            long done = Arrays.stream(answers).filter(a -> a >= 0).count();
            Component c = Component.translatable("exam.academycraft.answered", done, answers.length);
            g.drawString(font, c, left + W - PAD - font.width(c), top + PAD, DIM, false);
        }
    }

    /** Escape can't forfeit a running exam by accident (Give up does, with a confirmation). */
    @Override
    public boolean shouldCloseOnEsc() {
        return stage() != ClientboundExamPayload.EXAM;
    }

    @Override
    public void onClose() {
        if (stage() == ClientboundExamPayload.OFFER || stage() == ClientboundExamPayload.OFFER_BLOCKED) {
            send(ServerboundExamActionPayload.CANCEL);
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
