package karashokleo.dimensional_ring.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.function.IntSupplier;

public final class DRStorageRailButton extends ButtonWidget
{
    private static final int SIZE = DRStorageLayout.CELL - 1;
    private static final int GAP = 4;

    private final IntSupplier glyph;
    private final boolean numeric;

    private DRStorageRailButton(int x, int y, int index, IntSupplier glyph, Runnable action, boolean numeric)
    {
        super(x + 4, y + DRStorageLayout.LOGO_Y + DRStorageUI.ICON_SIZE + GAP + index * (SIZE + GAP), SIZE, SIZE, Text.empty(), ignored -> action.run(), DEFAULT_NARRATION_SUPPLIER);
        this.glyph = glyph;
        this.numeric = numeric;
    }

    public static DRStorageRailButton icon(int x, int y, int index, IntSupplier glyph, Runnable action)
    {
        return new DRStorageRailButton(x, y, index, glyph, action, false);
    }

    public static DRStorageRailButton number(int x, int y, int index, IntSupplier value, Runnable action)
    {
        return new DRStorageRailButton(x, y, index, value, action, true);
    }

    public void describe(Text label)
    {
        setMessage(label);
        setTooltip(Tooltip.of(label));
    }

    @Override
    protected void renderButton(DrawContext d, int mx, int my, float delta)
    {
        var theme = DRStorageClient.PREFERENCES.theme;
        boolean hovered = isHovered();
        DRStorageUI.card(d, getX(), getY(), SIZE, SIZE, hovered ? theme.hover : theme.button, hovered ? theme.accent : theme.edge);
        int tint = hovered ? theme.accent : theme.muted;
        if (numeric)
        {
            var font = MinecraftClient.getInstance().textRenderer;
            d.drawCenteredTextWithShadow(font, Integer.toString(glyph.getAsInt()), getX() + SIZE / 2, getY() + (SIZE - font.fontHeight + 1) / 2, tint);
        } else
        {
            DRStorageUI.icon(d, glyph.getAsInt(), getX() + 2, getY() + 2, tint);
        }
    }
}
