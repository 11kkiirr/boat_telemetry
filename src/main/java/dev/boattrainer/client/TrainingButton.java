package dev.boattrainer.client;

import java.util.List;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/** A quiet, high-contrast button that retains vanilla keyboard and narration behavior. */
final class TrainingButton extends Button {
    private final List<FormattedCharSequence> labelLines;
    TrainingButton(String label, int x, int y, int width, Runnable action) {
        super(x, y, width, 20, Component.literal(label), b -> action.run(), DEFAULT_NARRATION);
        labelLines = Minecraft.getInstance().font.split(getMessage(), width - 8);
        if (Minecraft.getInstance().font.width(label) > width - 8) setTooltip(Tooltip.create(getMessage()));
    }
    @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        boolean highlighted = isHoveredOrFocused();
        g.fill(getX(), getY(), getX() + getWidth(), getY() + getHeight(), highlighted ? 0xFF254256 : 0xFF17283A);
        g.outline(getX(), getY(), getWidth(), getHeight(), highlighted ? 0xFF51D9ED : 0xFF2C4055);
        var font = Minecraft.getInstance().font;
        int color = active ? 0xFFDCEAF7 : 0xFF657D94;
        if (labelLines.size() == 2) {
            for (int i = 0; i < labelLines.size(); i++)
                g.centeredText(font, labelLines.get(i), getX() + getWidth() / 2, getY() + 1 + i * font.lineHeight, color);
        } else {
            String label = font.plainSubstrByWidth(getMessage().getString(), getWidth() - 8);
            g.centeredText(font, label, getX() + getWidth() / 2, getY() + 6, color);
        }
    }
}
