package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.DimensionalRing;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import static karashokleo.dimensional_ring.client.DRStorageLayout.*;

public final class DRStorageUI
{
    public static final int ICON_SIZE = 12;
    public static final int LOGO = 0;
    public static final int ORDER = 3;
    public static final int RESIZE = 5;
    public static final int LINK = 6;
    public static final int THEME = 9;
    public static final int POWER = 13;
    public static final int FILTER_MODE = 15;
    public static final int FEED_MODE = 17;
    public static final int EXTRAS_MODE = 21;
    public static final int DESTINATION = 27;
    public static final int CLEAR = 31;
    public static final int CAPTURE = 32;
    private static final int ICON_COUNT = 35;
    private static final Identifier ICONS = DimensionalRing.id("textures/gui/icons.png");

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
}
