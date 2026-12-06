package karashokleo.dimensional_ring.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class DRStoragePreferences
{
    private static final int[] ROWS = {3, 6, 9};

    private final Path path;
    private int size = 1;
    public DRStorageSort sort = DRStorageSort.NAME;
    public DRStorageTheme theme = DRStorageTheme.PURPLE;
    public boolean reverse;
    public boolean link = true;

    private DRStoragePreferences(Path path)
    {
        this.path = path;
    }

    public static DRStoragePreferences read(Path path)
    {
        var prefs = new DRStoragePreferences(path);
        var p = new Properties();
        try (var stream = Files.newInputStream(path))
        {
            p.load(stream);
            prefs.theme = DRStorageTheme.fromKey(p.getProperty("theme"));
            prefs.size = Math.floorMod(Integer.parseInt(p.getProperty("size", "1")), ROWS.length);
            prefs.sort = DRStorageSort.fromIndex(Integer.parseInt(p.getProperty("sort", "0")));
            prefs.reverse = Boolean.parseBoolean(p.getProperty("reverse", "false"));
            prefs.link = Boolean.parseBoolean(p.getProperty("link", "true"));
        } catch (IOException | IllegalArgumentException ignored)
        {
        }
        return prefs;
    }

    public int rows()
    {
        return ROWS[size];
    }

    public void cycleSize()
    {
        size = (size + 1) % ROWS.length;
    }

    public void save()
    {
        var p = new Properties();
        p.setProperty("size", Integer.toString(size));
        p.setProperty("sort", Integer.toString(sort.ordinal()));
        p.setProperty("reverse", Boolean.toString(reverse));
        p.setProperty("link", Boolean.toString(link));
        p.setProperty("theme", theme.key());
        try
        {
            Files.createDirectories(path.getParent());
            try (var stream = Files.newOutputStream(path))
            {
                p.store(stream, "Dimensional Ring display preferences");
            }
        } catch (IOException ignored)
        {
        }
    }
}
