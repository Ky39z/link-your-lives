package ru.syncmod;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class MenuScreen extends Screen {
    private static final String[] NAMES = {
            "Общий прыжок*", "Общее приседание*", "Общее HP", "Общие эффекты",
            "Рокировка", "Прыжок", "Тьма в Энде", "Пиглины", "Ведьма", "Эндермит", "Запреты", "Головокружение", "Яркость и F3"};
    private static final int[] LEFT = {0, 1, 2, 3, 6, 12};
    private static final int[] TIMED = {4, 5, 7, 8, 9, 10, 11}; // порядок совпадает с периодами
    private static final String[] FIELDS = {"Минимум", "Чаще всего", "Максимум"};

    private static final String[] EXTRA = {"Штук на игрока", "Обманка, %", "Поворот от, °", "Поворот до, °", "F3 темнота, %"};

    /** Какой период сейчас редактируется, -1 = главное меню. */
    public static int editing = -1;
    private static final int LOOT_PAGE = -2;
    /** Открыт экран зелий ведьмы. */
    public static boolean potions;
    private static final String[] POTION_NAMES = {"Замедление", "Усталость", "Отравление", "Урон", "Слабость"};
    private final List<Integer> values;

    public MenuScreen(List<Integer> values) {
        super(Component.literal("Испытания"));
        this.values = new ArrayList<>(values);
    }

    private void button(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(x, y, w, 20).build());
    }

    private static void send(int code, int delta) {
        ClientPlayNetworking.send(new Payloads.Action(code, delta));
    }

    private void toggle(int i, int x, int y) {
        button(NAMES[i] + ": " + (values.get(i) == 1 ? "ВКЛ" : "ВЫКЛ"), x, y, 140, () -> send(i, 0));
    }

    @Override
    protected void init() {
        int top = height / 2 - 80;
        if (editing == LOOT_PAGE) {
            LootOption[] options = LootOption.values();
            int base = values.size() - POTION_NAMES.length * 3 - options.length;
            for (LootOption option : options) {
                boolean enabled = values.get(base + option.ordinal()) == 1;
                button(option.label + (enabled ? ": ВКЛ" : ": ВЫКЛ"),
                        width / 2 - 150, top + option.ordinal() * 24, 300,
                        () -> send(LootOption.FIRST_CODE + option.ordinal(), enabled ? 0 : 1));
            }
            button("Назад", width / 2 - 70, top + 152, 140, () -> {
                editing = -1;
                rebuildWidgets();
            });
            return;
        }
        if (editing < 0) {
            int x = width / 2 - 154;
            for (int row = 0; row < LEFT.length; row++) toggle(LEFT[row], x, top + row * 22);
            for (int row = 0; row < TIMED.length; row++) {
                int slot = row;
                toggle(TIMED[row], x + 146, top + row * 22);
                button("⏱", x + 288, top + row * 22, 20, () -> {
                    editing = slot;
                    rebuildWidgets();
                });
            }
            // сила затемнения при F3
            int dark = values.get(NAMES.length + TIMED.length * 3 + Events.F3_DARK);
            button("-10", x, top + 132, 26, () -> send(200 + Events.F3_DARK, -10));
            button("F3 темно: " + dark + "%", x + 28, top + 132, 84, () -> { });
            button("+10", x + 114, top + 132, 26, () -> send(200 + Events.F3_DARK, 10));
            button("Дроп и опыт", x, top + 158, 140, () -> {
                editing = LOOT_PAGE;
                rebuildWidgets();
            });
            button("Готово", x + 146, top + 158, 162, this::onClose);
            return;
        }
        if (potions) {
            potionScreen(top);
            return;
        }
        int x = width / 2 - 140;
        button(NAMES[TIMED[editing]] + ": период в секундах", x, top, 280, () -> { });
        int[] steps = {-10, -1, 1, 10};
        for (int field = 0; field < 3; field++) {
            int y = top + 26 + field * 22;
            int code = 100 + editing * 3 + field;
            button(FIELDS[field] + ": " + values.get(NAMES.length + editing * 3 + field), x + 70, y, 140, () -> { });
            for (int k = 0; k < 4; k++) {
                int step = steps[k];
                button((step > 0 ? "+" : "") + step, x + (k < 2 ? k * 35 : 212 + (k - 2) * 35), y, 33,
                        () -> send(code, step));
            }
        }
        int[] extras = editing == Events.SWAP ? new int[]{Events.FAKE}
                : editing == Events.MITE_T ? new int[]{Events.MITES}
                : editing == Events.DIZZY ? new int[]{Events.TURN_MIN, Events.TURN_MAX}
                : new int[0];
        for (int row = 0; row < extras.length; row++) {
            int y = top + 92 + row * 22;
            int code = 200 + extras[row];
            button(EXTRA[extras[row]] + ": " + values.get(NAMES.length + TIMED.length * 3 + extras[row]),
                    x + 70, y, 140, () -> { });
            for (int k = 0; k < 4; k++) {
                int step = steps[k];
                button((step > 0 ? "+" : "") + step, x + (k < 2 ? k * 35 : 212 + (k - 2) * 35), y, 33,
                        () -> send(code, step));
            }
        }
        int back = top + 100 + extras.length * 22;
        if (editing == Events.SWAP) {
            boolean screen = values.get(NAMES.length + TIMED.length * 3 + Events.SWAP_SCREEN) == 1;
            button("Оповещение: " + (screen ? "На экране" : "Только в чате"), x + 30, top + 114, 220,
                    () -> send(200 + Events.SWAP_SCREEN, screen ? -1 : 1));
            back = top + 136;
        }
        // звуки, которые можно выключить
        int sound = editing == Events.BRUTE ? Events.BELL
                : editing == Events.WITCH_T ? Events.WITCH_BELL
                : editing == Events.JUMP ? Events.JUMP_SOUND : -1;
        if (sound >= 0) {
            boolean enabled = values.get(NAMES.length + TIMED.length * 3 + sound) == 1;
            String name = sound == Events.JUMP_SOUND ? "Звук прыжка: " : "Колокол: ";
            button(name + (enabled ? "ВКЛ" : "ВЫКЛ"), x + 40, top + 92, 200,
                    () -> send(200 + sound, enabled ? -1 : 1));
            back = top + 122;
        }
        if (editing == Events.BRUTE || editing == Events.WITCH_T) {
            int setting = editing == Events.BRUTE ? Events.BRUTE_BAR : Events.WITCH_BAR;
            boolean enabled = values.get(NAMES.length + TIMED.length * 3 + setting) == 1;
            button("Босс-бар: " + (enabled ? "ВКЛ" : "ВЫКЛ"), x + 40, top + 114, 200,
                    () -> send(200 + setting, enabled ? -1 : 1));
            back = top + 136;
        }
        if (editing == Events.RULE) {
            String[] labels = {"Один и тот же подряд: ", "Одинаковый у всех: "};
            int[] settings = {Events.RULE_SELF, Events.RULE_SAME};
            for (int i = 0; i < settings.length; i++) {
                int code = 200 + settings[i];
                boolean allowed = values.get(NAMES.length + TIMED.length * 3 + settings[i]) == 1;
                button(labels[i] + (allowed ? "МОЖНО" : "НЕЛЬЗЯ"), x + 30, back, 220,
                        () -> send(code, allowed ? -1 : 1));
                back += 22;
            }
        }
        if (editing == Events.WITCH_T) {
            button("Зелья ведьмы", x + 40, back, 200, () -> {
                potions = true;
                rebuildWidgets();
            });
            back += 22;
        }
        button("Назад", width / 2 - 70, back, 140, () -> {
            editing = -1;
            rebuildWidgets();
        });
    }

    private void potionScreen(int top) {
        int x = width / 2 - 154;
        int base = values.size() - POTION_NAMES.length * 3;
        for (int i = 0; i < POTION_NAMES.length; i++) {
            int y = top + i * 22;
            int index = base + i * 3;
            int code = 300 + i * 3;
            boolean on = values.get(index) == 1;
            button(POTION_NAMES[i] + ": " + (on ? "ДА" : "НЕТ"), x, y, 104, () -> {
                values.set(index, on ? 0 : 1);
                send(code, on ? 0 : 1);
                rebuildWidgets();
            });
            Slider time = new Slider(x + 108, y, 108, "Сек: ", index + 1, code + 1, 120);
            time.active = i != 3; // урон мгновенный
            addRenderableWidget(time);
            addRenderableWidget(new Slider(x + 220, y, 88, "Сила: ", index + 2, code + 2, i == 3 ? 2 : 5));
        }
        button("Назад", width / 2 - 70, top + 118, 140, () -> {
            potions = false;
            rebuildWidgets();
        });
    }

    /** Ползунок от 1 до max. */
    private class Slider extends AbstractSliderButton {
        private final String label;
        private final int index, code, max;

        Slider(int x, int y, int w, String label, int index, int code, int max) {
            super(x, y, w, 20, Component.empty(), (values.get(index) - 1) / (double) (max - 1));
            this.label = label;
            this.index = index;
            this.code = code;
            this.max = max;
            updateMessage();
        }

        private int number() {
            return 1 + (int) Math.round(value * (max - 1));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + number()));
        }

        @Override
        protected void applyValue() {
            if (values.get(index) == number()) return;
            values.set(index, number());
            send(code, number());
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false; // чтобы сервер не вставал на паузу и принимал нажатия
    }
}
