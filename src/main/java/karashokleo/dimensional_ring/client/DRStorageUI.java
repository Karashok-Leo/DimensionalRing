package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.Locale;

import static karashokleo.dimensional_ring.client.DRStorageLayout.*;

public final class DRStorageUI
{
    public static final int ICON_SIZE = 12;
    public static final int LOGO = 0;
    public static final int SORT = 1;
    public static final int ORDER = 6;
    public static final int RESIZE = 8;
    public static final int LINK = 9;
    public static final int THEME = 11;

    public static final int POWER = 12;
    public static final int CLEAR = 14;

    public static final int FILTER_MODE = 15;
    public static final int DESTINATION = 17;
    public static final int FEED_MODE = 21;
    public static final int EXTRAS_MODE = 25;
    public static final int CAPTURE = 27;
    private static final int ICON_COUNT = 28;
    private static final Identifier ICONS = DimensionalRing.id("textures/gui/icons.png");
    private static final int COUNT_BASE = 1000;
    private static final String[] COUNT_SUFFIXES = {"K", "M", "B", "T", "Qa", "Qi"};

    private DRStorageUI()
    {
    }

    public static void icon(DrawContext d, int index, int x, int y, int tint)
    {
        d.setShaderColor(((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, 1);
        d.drawTexture(ICONS, x, y, index * ICON_SIZE, 0, ICON_SIZE, ICON_SIZE, ICON_SIZE * ICON_COUNT, ICON_SIZE);
        d.setShaderColor(1, 1, 1, 1);
    }

    public static Text hint(String key, Object... args)
    {
        return DimensionalRing.text(key, args).formatted(Formatting.GRAY);
    }

    public static void pixel(DrawContext draw, int x, int y, int width, int height, int color)
    {
        draw.fill(x, y, x + width, y + height, color);
    }

    public static void panel(DrawContext draw, int x, int y, int width, int height, DRStorageTheme theme)
    {
        card(draw, x, y, width, height, theme.panel, theme.edge);
        pixel(draw, x + 1, y + 1, RAIL_EDGE - 1, height - 2, theme.rail);
        pixel(draw, x + RAIL_EDGE, y, 1, height, theme.edge);
        icon(draw, LOGO, x + LOGO_X, y + LOGO_Y, theme.accent);
    }

    public static void card(DrawContext draw, int x, int y, int width, int height, int fill, int edge)
    {
        pixel(draw, x + 1, y + 1, width - 2, height - 2, fill);
        pixel(draw, x + 1, y, width - 2, 1, edge);
        pixel(draw, x + 1, y + height - 1, width - 2, 1, edge);
        pixel(draw, x, y + 1, 1, height - 2, edge);
        pixel(draw, x + width - 1, y + 1, 1, height - 2, edge);
    }

    public static void slotGrid(DrawContext d, int x, int y, int cols, int rows, DRStorageTheme theme)
    {
        pixel(d, x, y, gridSize(cols), gridSize(rows), theme.grid);
        for (int row = 0; row < rows; row++)
        {
            for (int col = 0; col < cols; col++)
            {
                pixel(d, x + col * CELL + 1, y + row * CELL + 1, CELL - 1, CELL - 1, theme.inset);
            }
        }
    }

    public static void stockSlot(DrawContext d, TextRenderer font, Slot slot, DRStorageMenu.Stock row, int background)
    {
        pixel(d, slot.x, slot.y, CELL - 1, CELL - 1, background);
        if (row == null)
        {
            return;
        }
        d.drawItem(row.item(), slot.x, slot.y);
        if (row.count() != 1)
        {
            var matrices = d.getMatrices();
            matrices.push();
            matrices.translate(slot.x + 15, slot.y + 9, 200);
            matrices.scale(.75f, .75f, 1);
            String count = compact(row.count());
            d.drawTextWithShadow(font, count, -font.getWidth(count), 0, 0xffffff);
            matrices.pop();
        }
    }

    private static String compact(long count)
    {
        if (count < COUNT_BASE)
        {
            return Long.toString(count);
        }
        long unit = COUNT_BASE;
        int i = 0;
        while (i < COUNT_SUFFIXES.length - 1 && count / unit >= COUNT_BASE)
        {
            unit *= COUNT_BASE;
            i++;
        }
        long whole = count / unit;
        String value = whole < 10 ? String.format(Locale.ROOT, "%.1f", (double) count / unit) : Long.toString(whole);
        return value + COUNT_SUFFIXES[i];
    }
}
