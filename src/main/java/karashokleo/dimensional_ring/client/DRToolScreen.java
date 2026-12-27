package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.content.DRToolMenu;
import karashokleo.dimensional_ring.init.DRNetwork;
import karashokleo.dimensional_ring.mixin.SlotPosition;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static karashokleo.dimensional_ring.DimensionalRing.text;
import static karashokleo.dimensional_ring.client.DRStorageLayout.*;
import static karashokleo.dimensional_ring.client.DRStorageUI.*;

public final class DRToolScreen extends HandledScreen<DRToolMenu>
{
    private static final int INVENTORY_HEIGHT = gridSize(5) + 2 * GAP;

    private final List<Cell> cells = new ArrayList<>();
    private final int dividerY;
    private DRStorageRailButton toggle;
    private DRStorageRailButton mode;
    private DRStorageRailButton range;
    private DRStorageRailButton destination;

    public DRToolScreen(DRToolMenu menu, PlayerInventory inventory, Text title)
    {
        super(menu, inventory, title);
        boolean template = menu.kind == DRToolMenu.Kind.REFILLER;
        int filterHeight = template ? INVENTORY_HEIGHT : gridSize(menu.kind.slots / INVENTORY_COLUMNS);
        dividerY = SECTION_GRID_Y + filterHeight + GAP;
        for (int i = 0; i < menu.kind.slots; i++)
        {
            int left = LEFT + (template ? inventoryX(i) : i % INVENTORY_COLUMNS * CELL);
            int top = template ? inventoryY(i) : i / INVENTORY_COLUMNS * CELL;
            cells.add(new Cell(i, left, SECTION_GRID_Y + top));
        }
        for (int i = 0; i < DRToolMenu.INVENTORY_SIZE; i++)
        {
            var pos = (SlotPosition) menu.getSlot(i);
            pos.ringMoveX(LEFT + inventoryX(i) + 1);
            pos.ringMoveY(dividerY + SECTION_GRID_Y + inventoryY(i) + 1);
        }
        backgroundWidth = LEFT + gridSize(INVENTORY_COLUMNS) + RIGHT;
        backgroundHeight = dividerY + SECTION_GRID_Y + INVENTORY_HEIGHT + RIGHT;
    }

    @Override
    protected void init()
    {
        super.init();
        createRail();
        updateControls();
    }

    private void createRail()
    {
        toggle = addDrawableChild(DRStorageRailButton.icon(x, y, 0, () -> POWER + (handler.state().enabled() ? 1 : 0), () -> send(DRToolMenu.Edit.TOGGLE)));
        int modeBase = switch (handler.kind)
        {
            case MAGNET -> FILTER_MODE;
            case FEEDER -> FEED_MODE;
            case REFILLER -> EXTRAS_MODE;
        };
        mode = addDrawableChild(DRStorageRailButton.icon(x, y, 1, () -> modeBase + handler.state().mode(), () -> send(DRToolMenu.Edit.MODE)));
        int row = 2;
        if (handler.kind == DRToolMenu.Kind.MAGNET)
        {
            range = addDrawableChild(DRStorageRailButton.number(x, y, row++, () -> handler.state().range(), () -> send(DRToolMenu.Edit.RANGE)));
            destination = addDrawableChild(DRStorageRailButton.icon(x, y, row++, () -> DESTINATION + handler.state().destination().ordinal(), () -> send(DRToolMenu.Edit.DESTINATION)));
        } else if (handler.kind == DRToolMenu.Kind.REFILLER)
        {
            addDrawableChild(DRStorageRailButton.icon(x, y, row++, () -> CAPTURE, () -> send(DRToolMenu.Edit.CAPTURE))).describe(text("device_capture"));
        }
        addDrawableChild(DRStorageRailButton.icon(x, y, row, () -> CLEAR, () -> send(DRToolMenu.Edit.CLEAR))).describe(text("device_clear"));
    }

    private static int inventoryX(int index)
    {
        if (index >= PlayerInventory.MAIN_SIZE && index < PlayerInventory.OFF_HAND_SLOT)
        {
            return (PlayerInventory.OFF_HAND_SLOT - 1 - index) * CELL;
        }
        return index % INVENTORY_COLUMNS * CELL;
    }

    private static int inventoryY(int index)
    {
        if (index < INVENTORY_COLUMNS)
        {
            return 3 * CELL + GAP;
        }
        if (index < PlayerInventory.MAIN_SIZE)
        {
            return (index / INVENTORY_COLUMNS - 1) * CELL;
        }
        return 4 * CELL + 2 * GAP;
    }

    public void updateControls()
    {
        var state = handler.state();
        toggle.describe(text(state.enabled() ? "device_switch_on" : "device_switch_off"));
        String prefix = switch (handler.kind)
        {
            case MAGNET -> "filter.";
            case FEEDER -> "food.";
            case REFILLER -> "extras.";
        };
        mode.describe(text(prefix + state.mode()));
        if (handler.kind == DRToolMenu.Kind.MAGNET)
        {
            range.describe(state.range() == 0 ? text("range.0") : text("range.value", state.range()));
            destination.describe(text("destination." + state.destination().ordinal()));
        }
    }

    private void send(DRToolMenu.Edit edit)
    {
        send(edit, -1);
    }

    private void send(DRToolMenu.Edit edit, int index)
    {
        var buf = PacketByteBufs.create();
        buf.writeVarInt(handler.syncId);
        buf.writeByte(edit.ordinal());
        buf.writeVarInt(index);
        DRStorageClient.send(DRNetwork.TOOL_EDIT, buf);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button)
    {
        var cell = cellAt(mx, my);
        if (cell == null || (button != 0 && button != 1))
        {
            return super.mouseClicked(mx, my, button);
        }
        boolean remove = button == 1 || handler.getCursorStack().isEmpty();
        send(remove ? DRToolMenu.Edit.REMOVE : DRToolMenu.Edit.SET, cell.index);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount)
    {
        var cell = cellAt(mx, my);
        if (amount != 0 && cell != null && handler.kind == DRToolMenu.Kind.REFILLER)
        {
            send(amount > 0 ? DRToolMenu.Edit.INCREASE : DRToolMenu.Edit.DECREASE, cell.index);
            return true;
        }
        return super.mouseScrolled(mx, my, amount);
    }

    private record Cell(int index, int x, int y)
    {
    }

    private Cell cellAt(double mx, double my)
    {
        for (var c : cells)
        {
            if (mx >= x + c.x && mx < x + c.x + CELL && my >= y + c.y && my < y + c.y + CELL)
            {
                return c;
            }
        }
        return null;
    }

    @Override
    protected void drawBackground(DrawContext d, float delta, int mx, int my)
    {
        var theme = DRStorageClient.PREFERENCES.theme;
        var hovered = cellAt(mx, my);
        panel(d, x, y, backgroundWidth, backgroundHeight, theme);
        pixel(d, x + RAIL_EDGE, y + dividerY, backgroundWidth - RAIL_EDGE, 1, theme.edge);
        for (var c : cells)
        {
            int left = x + c.x, top = y + c.y;
            pixel(d, left, top, CELL + 1, CELL + 1, theme.grid);
            pixel(d, left + 1, top + 1, CELL - 1, CELL - 1, c == hovered ? theme.hover : theme.inset);
        }
        for (var slot : handler.slots)
        {
            pixel(d, x + slot.x - 1, y + slot.y - 1, CELL + 1, CELL + 1, theme.grid);
            pixel(d, x + slot.x, y + slot.y, CELL - 1, CELL - 1, theme.inset);
        }
        for (var c : cells)
        {
            var stack = handler.state().items().get(c.index);
            int left = x + c.x + 1, top = y + c.y + 1;
            if (!stack.isEmpty())
            {
                d.drawItem(stack, left, top);
                d.drawItemInSlot(textRenderer, stack, left, top);
            } else if (handler.kind == DRToolMenu.Kind.REFILLER && c.index >= PlayerInventory.MAIN_SIZE)
            {
                var background = handler.getSlot(c.index).getBackgroundSprite();
                if (background != null)
                {
                    var sprite = client.getSpriteAtlas(background.getFirst()).apply(background.getSecond());
                    d.drawSprite(left, top, 0, CELL - 1, CELL - 1, sprite);
                }
            }
        }
    }

    @Override
    protected void drawForeground(DrawContext d, int mx, int my)
    {
        String key = switch (handler.kind)
        {
            case MAGNET -> "device_filter";
            case FEEDER -> "device_food";
            case REFILLER -> "device_template";
        };
        d.drawText(textRenderer, text(key), LEFT, SECTION_TITLE_Y, DRStorageTheme.TITLE, false);
        d.drawText(textRenderer, playerInventoryTitle, LEFT, dividerY + SECTION_TITLE_Y, DRStorageTheme.TITLE, false);
    }

    @Override
    public void render(DrawContext d, int mx, int my, float delta)
    {
        renderBackground(d);
        super.render(d, mx, my, delta);
        if (!handler.getCursorStack().isEmpty())
        {
            return;
        }
        drawMouseoverTooltip(d, mx, my);
        if (mx >= x + LOGO_X && mx < x + LOGO_X + ICON_SIZE && my >= y + LOGO_Y && my < y + LOGO_Y + ICON_SIZE)
        {
            d.drawTooltip(textRenderer, toolHelp(), Optional.empty(), mx, my);
            return;
        }
        var cell = cellAt(mx, my);
        if (cell == null)
        {
            return;
        }
        var item = handler.state().items().get(cell.index);
        if (item.isEmpty())
        {
            return;
        }
        var tooltip = new ArrayList<>(getTooltipFromItem(item));
        if (handler.kind == DRToolMenu.Kind.FEEDER)
        {
            tooltip.add(text("device_priority", cell.index + 1));
        } else if (handler.kind == DRToolMenu.Kind.REFILLER)
        {
            tooltip.add(text("device_amount", item.getCount()));
            tooltip.add(hint("device_adjust"));
        }
        tooltip.add(hint("device_remove"));
        d.drawTooltip(textRenderer, tooltip, item.getTooltipData(), mx, my);
    }

    private List<Text> toolHelp()
    {
        return switch (handler.kind)
        {
            case MAGNET -> List.of(title, hint("device_add_filter"), hint("device_remove"));
            case FEEDER -> List.of(title, hint("device_add_food"), hint("device_remove"), hint("device_food_order"));
            case REFILLER -> List.of(title, hint("device_set_target"), hint("device_adjust"), hint("device_remove"));
        };
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers)
    {
        if (key == GLFW.GLFW_KEY_ESCAPE || client.options.inventoryKey.matchesKey(key, scan))
        {
            close();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
