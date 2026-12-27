package ru.syncmod.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(Hud.class)
public abstract class SidebarMixin {
    @Shadow private void displayScoreboardSidebar(GuiGraphicsExtractor graphics, Objective objective) {
        throw new AssertionError();
    }

    @Unique
    private static int syncmod$height(Objective objective) {
        return 9 * (int) objective.getScoreboard().listPlayerScores(objective).stream()
                .filter(row -> !row.isHidden()).limit(15).count();
    }

    @Redirect(method = "extractScoreboardSidebar", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;displayScoreboardSidebar(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/world/scores/Objective;)V"))
    private void syncmod$both(Hud hud, GuiGraphicsExtractor g, Objective first) {
        Objective second = first.getScoreboard().getObjective("syncpvp");
        if (!"syncpve".equals(first.getName()) || second == null) {
            displayScoreboardSidebar(g, first);
            return;
        }
        int upper = syncmod$height(first), lower = syncmod$height(second);
        int total = upper + lower + 28;
        float scale = Math.min(1f, (g.guiHeight() - 70f) / total);
        int center = g.guiHeight() / 2;
        int top = center - total / 2;
        var pose = g.pose();
        pose.pushMatrix();
        try {
            pose.translate(g.guiWidth(), center);
            pose.scale(scale);
            pose.translate(-g.guiWidth(), -center);
            // Нижняя граница ванильной таблицы — центр экрана плюс треть высоты строк.
            int offset = top + 11 + upper - center - upper / 3;
            pose.translate(0, offset);
            displayScoreboardSidebar(g, first);
            pose.translate(0, top + total - center - lower / 3 - offset);
            displayScoreboardSidebar(g, second);
        } finally {
            pose.popMatrix();
        }
    }
}
