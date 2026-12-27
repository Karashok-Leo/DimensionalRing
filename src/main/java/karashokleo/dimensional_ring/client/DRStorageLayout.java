package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.content.DRStorageMenu;
import net.minecraft.entity.player.PlayerInventory;

public record DRStorageLayout(int columns, int rows, int width, int height, int inventoryDivider, int inventoryY, int craftingDivider, int craftingX, int craftingY)
{
    public static final int CELL = 17;
    public static final int GAP = 5;
    public static final int RAIL_EDGE = 23;
    public static final int LEFT = RAIL_EDGE + 1 + GAP;
    public static final int RIGHT = 1 + GAP;
    public static final int HEADER_Y = 1 + GAP;
    public static final int HEADER_HEIGHT = 18;
    public static final int STOCK_Y = HEADER_Y + HEADER_HEIGHT + GAP;
    public static final int SECTION_TITLE_Y = 1 + GAP;
    public static final int SCROLL_WIDTH = 7;
    public static final int INVENTORY_COLUMNS = PlayerInventory.getHotbarSize();
    public static final int LOWER_EDGE = LEFT + gridSize(INVENTORY_COLUMNS) + GAP;
    public static final int LOGO_X = (RAIL_EDGE - DRStorageUI.ICON_SIZE + 1) / 2;
    // 图标顶部的透明留白比左侧多 1 像素。
    public static final int LOGO_Y = LOGO_X - 1;
    public static final int SECTION_GRID_Y = SECTION_TITLE_Y + 9 + GAP;
    private static final int LOWER_HEIGHT = gridSize(3) + GAP + gridSize(1);
    private static final int GRID_OVERHEAD = LEFT + 1 + GAP + SCROLL_WIDTH + RIGHT;
    private static final int CRAFTING_GRID_SIZE = gridSize(DRStorageMenu.CRAFTING_WIDTH);
    private static final int SIDE_BY_SIDE_WIDTH = LOWER_EDGE + 1 + GAP + CRAFTING_GRID_SIZE + RIGHT;

    public static DRStorageLayout fit(int screenWidth, int rows)
    {
        int budget = screenWidth - 4;
        int columns = Math.max(INVENTORY_COLUMNS, Math.min(12, (budget - GRID_OVERHEAD) / CELL));
        int width = columns * CELL + GRID_OVERHEAD;
        int inventoryDivider = STOCK_Y + gridSize(rows) + GAP;
        int inventoryY = inventoryDivider + SECTION_GRID_Y;
        boolean sideBySide = width >= SIDE_BY_SIDE_WIDTH;
        int craftingDivider = sideBySide ? inventoryDivider : inventoryY + LOWER_HEIGHT + GAP;
        int craftingY = craftingDivider + SECTION_GRID_Y;
        int left = 1 + (sideBySide ? LOWER_EDGE : RAIL_EDGE);
        int craftingX = left + (width - 1 - left - CRAFTING_GRID_SIZE) / 2;
        int height = craftingY + LOWER_HEIGHT + RIGHT;
        return new DRStorageLayout(columns, rows, width, height, inventoryDivider, inventoryY, craftingDivider, craftingX, craftingY);
    }

    public static int gridSize(int cells)
    {
        return cells * CELL + 1;
    }

    public boolean sideBySide()
    {
        return craftingDivider == inventoryDivider;
    }

    public int hotbarY()
    {
        return inventoryY + gridSize(3) + GAP;
    }

    public int resultY()
    {
        return craftingY + CRAFTING_GRID_SIZE + GAP;
    }

    public int scrollbarX()
    {
        return LEFT + gridSize(columns) + GAP;
    }

    public boolean isOnScrollbar(double x, double y)
    {
        int left = scrollbarX();
        return x >= left && x < left + SCROLL_WIDTH && y >= STOCK_Y && y < STOCK_Y + gridSize(rows);
    }

    public int cellAt(double x, double y)
    {
        double gx = x - LEFT, gy = y - STOCK_Y;
        if (gx < 0 || gx >= gridSize(columns) || gy < 0 || gy >= gridSize(rows))
        {
            return -1;
        }
        return Math.min((int) gy / CELL, rows - 1) * columns + Math.min((int) gx / CELL, columns - 1);
    }

    public int cellX(int index)
    {
        return LEFT + index % columns * CELL;
    }

    public int cellY(int index)
    {
        return STOCK_Y + index / columns * CELL;
    }
}
