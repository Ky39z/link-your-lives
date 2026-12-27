package ru.syncmod;

public enum LootOption {
    SPREAD("Призыв свиты в 5–10 блоках"),
    NO_MINION_LOOT("Свита без дропа и опыта"),
    BONUS_XP("Опыт ведьмы: 160 вместо 55"),
    KEEP_XP("Сохранить опыт невиновным"),
    NO_DESPAWN("Вещи после смерти не исчезают"),
    OWNER_ONLY("Вещи после смерти только владельцу");

    static final int FIRST_CODE = 400;
    final String label;
    private boolean enabled = true;

    LootOption(String label) {
        this.label = label;
    }

    public boolean enabled() {
        return enabled;
    }

    static void apply(int code, int value) {
        int index = code - FIRST_CODE;
        if (index >= 0 && index < values().length) values()[index].enabled = value == 1;
    }
}
