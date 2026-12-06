package karashokleo.dimensional_ring.client;

import java.util.Locale;

public enum DRStorageTheme
{
    PURPLE(0xc4a7fa), BLUE(0x86b7ff), CYAN(0x6ddad7), GREEN(0x8bdca2), GOLD(0xf3d887), ORANGE(0xf6af7b), RED(0xf4939d), PINK(0xf6a6d2), GRAY(0xbac5d4);

    public static final int TITLE = 0xfff1eef6;
    private static final DRStorageTheme[] PALETTES = values();
    public final int accent;
    public final int panel;
    public final int rail;
    public final int inset;
    public final int grid;
    public final int edge;
    public final int muted;
    public final int button;
    public final int hover;
    public final int result;
    public final int resultEdge;
    public final int scrollbar;

    private DRStorageTheme(int rgb)
    {
        accent = 0xff000000 | rgb;
        panel = blend(0x171923, rgb, 8);
        rail = blend(0x11141e, rgb, 6);
        inset = blend(0x0e121b, rgb, 6);
        grid = blend(0x1e2432, rgb, 19);
        edge = blend(0x252939, rgb, 24);
        muted = blend(0xa6adbd, rgb, 22);
        button = blend(0x1b202c, rgb, 12);
        hover = blend(0x1b202c, rgb, 30);
        result = blend(0x131822, rgb, 17);
        resultEdge = blend(0x252939, rgb, 51);
        scrollbar = blend(0x252939, rgb, 65);
    }

    public String key()
    {
        return name().toLowerCase(Locale.ROOT);
    }

    public DRStorageTheme next()
    {
        return PALETTES[(ordinal() + 1) % PALETTES.length];
    }

    public static DRStorageTheme fromKey(String key)
    {
        for (var theme : PALETTES)
        {
            if (theme.key().equals(key))
            {
                return theme;
            }
        }
        return PURPLE;
    }

    private static int blend(int base, int tint, int percent)
    {
        int color = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8)
        {
            int a = (base >> shift) & 255, b = (tint >> shift) & 255;
            color |= ((a * (100 - percent) + b * percent + 50) / 100) << shift;
        }
        return color;
    }
}
