package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.compat.RecipeViewerSupport;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import karashokleo.dimensional_ring.mixin.SlotPosition;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.ScreenRect;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.util.math.Rect2i;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

import java.lang.ref.WeakReference;
import java.math.BigInteger;
import java.text.Collator;
import java.text.NumberFormat;
import java.util.*;
import java.util.stream.Collectors;

import static karashokleo.dimensional_ring.DimensionalRing.text;
import static karashokleo.dimensional_ring.client.DRStorageClient.PREFERENCES;
import static karashokleo.dimensional_ring.client.DRStorageLayout.*;
import static karashokleo.dimensional_ring.client.DRStorageUI.*;
import static karashokleo.dimensional_ring.content.DRStorageMenu.CRAFTING_WIDTH;

public final class DRStorageScreen extends HandledScreen<DRStorageMenu>
{
    private static WeakReference<DRStorageScreen> last = new WeakReference<>(null);

    public static DRStorageScreen forMenu(DRStorageMenu menu)
    {
        var screen = last.get();
        return screen != null && screen.handler == menu ? screen : null;
    }

    private static final int SEARCH_INSET = 6;
    private static final int MIN_SEARCH_WIDTH = 56;
    private static final List<Text> SEARCH_HELP = List.of(
        text("search"),
        hint("search_mod"),
        hint("search_id"),
        hint("search_tag"),
        hint("search_tooltip"),
        hint("search_nbt"),
        hint("search_durability"),
        Text.empty(),
        hint("search_focus"),
        hint("search_clear")
    );

    private final Map<Integer, DRStorageSearch.Document> docs = new HashMap<>();
    private final List<DRStorageMenu.Stock> incoming = new ArrayList<>();
    private final List<DRStorageMenu.Stock> visible = new ArrayList<>();
    private List<DRStorageMenu.Stock> stock = List.of();
    private boolean sortPending;
    private String query = "";
    private Text headerTitle;
    private ScreenRect searchArea;
    private BigInteger storedAmount = BigInteger.ZERO;
    private boolean stockReady;
    private DRStorageLayout layout;
    private int scroll;
    private int hoverCell = -1;
    private int unknown;
    private int pressedButton = -1;
    private boolean quickTaking;
    private TextFieldWidget search;
    private DRStorageRailButton sortButton;
    private DRStorageRailButton orderButton;
    private DRStorageRailButton sizeButton;
    private DRStorageRailButton linkButton;
    private DRStorageRailButton themeButton;
    private Collator collator;
    private NumberFormat stockNumbers;

    public DRStorageScreen(DRStorageMenu m, PlayerInventory inv, Text title)
    {
        super(m, inv, title);
    }

    @Override
    protected void init()
    {
        last = new WeakReference<>(this);
        var locale = Locale.forLanguageTag(client.getLanguageManager().getLanguage().replace('_', '-'));
        collator = Collator.getInstance(locale);
        stockNumbers = NumberFormat.getIntegerInstance(locale);
        layout = DRStorageLayout.fit(width, PREFERENCES.rows());
        backgroundWidth = layout.width();
        backgroundHeight = layout.height();
        moveSlots();
        super.init();
        createSearchField();
        sortButton = addDrawableChild(DRStorageRailButton.icon(
            x,
            y,
            0,
            () -> SORT + PREFERENCES.sort.ordinal(),
            () ->
            {
                PREFERENCES.sort = PREFERENCES.sort.next();
                saveControls();
                refresh();
            }
        ));
        orderButton = addDrawableChild(DRStorageRailButton.icon(
            x,
            y,
            1,
            () -> ORDER + (PREFERENCES.reverse ? 1 : 0),
            () ->
            {
                PREFERENCES.reverse = !PREFERENCES.reverse;
                saveControls();
                refresh();
            }
        ));
        sizeButton = addDrawableChild(DRStorageRailButton.icon(
            x,
            y,
            2,
            () -> RESIZE,
            () ->
            {
                PREFERENCES.cycleSize();
                PREFERENCES.save();
                clearChildren();
                init();
            }
        ));
        linkButton = null;
        if (RecipeViewerSupport.hasSearch())
        {
            linkButton = addDrawableChild(DRStorageRailButton.icon(
                x,
                y,
                3,
                () -> LINK + (PREFERENCES.link ? 1 : 0),
                () ->
                {
                    PREFERENCES.link = !PREFERENCES.link;
                    saveControls();
                    if (PREFERENCES.link)
                    {
                        RecipeViewerSupport.syncSearch(query);
                    }
                }
            ));
        }
        themeButton = addDrawableChild(DRStorageRailButton.icon(
            x,
            y,
            linkButton == null ? 3 : 4,
            () -> THEME,
            () ->
            {
                PREFERENCES.theme = PREFERENCES.theme.next();
                saveControls();
            }
        ));
        updateControls();
        confineScroll();
    }

    private void createSearchField()
    {
        int titleWidth = backgroundWidth - LEFT - RIGHT - GAP - MIN_SEARCH_WIDTH;
        headerTitle = title;
        if (textRenderer.getWidth(title) > titleWidth)
        {
            String ellipsis = "…";
            headerTitle = Text.literal(textRenderer.trimToWidth(title.getString(), titleWidth - textRenderer.getWidth(ellipsis)) + ellipsis);
        }
        int left = LEFT + textRenderer.getWidth(headerTitle) + GAP;
        searchArea = new ScreenRect(x + left, y + HEADER_Y, backgroundWidth - RIGHT - left, HEADER_HEIGHT);
        search = addDrawableChild(new TextFieldWidget(textRenderer, searchArea.getLeft() + SEARCH_INSET, searchArea.getTop() + 5, searchArea.width() - 2 * SEARCH_INSET, 11, text("search")));
        search.setDrawsBackground(false);
        search.setEditableColor(DRStorageTheme.TITLE);
        search.setMaxLength(160);
        search.setText(query);
        search.setChangedListener(value ->
        {
            query = value;
            scroll = 0;
            refresh();
            if (PREFERENCES.link)
            {
                RecipeViewerSupport.syncSearch(value);
            }
        });
    }

    private void moveSlots()
    {
        // 直接追加虚拟槽，跳过 addSlot 的同步登记。
        handler.slots.removeIf(slot -> slot instanceof DRStorageSlot);
        for (int i = 0; i < layout.columns() * layout.rows(); i++)
        {
            handler.slots.add(new DRStorageSlot(layout, i, this::quickTakeStack));
        }
        moveSlot(DRStorageMenu.RESULT, layout.craftingX() + CELL, layout.resultY());
        moveGrid(DRStorageMenu.CRAFTING, CRAFTING_WIDTH, CRAFTING_WIDTH, layout.craftingX(), layout.craftingY());
        moveGrid(DRStorageMenu.BACKPACK, INVENTORY_COLUMNS, 3, LEFT, layout.inventoryY());
        moveGrid(DRStorageMenu.HOTBAR, INVENTORY_COLUMNS, 1, LEFT, layout.hotbarY());
    }

    private void moveGrid(int first, int columns, int rows, int left, int top)
    {
        for (int i = 0; i < columns * rows; i++)
        {
            moveSlot(first + i, left + (i % columns) * CELL, top + (i / columns) * CELL);
        }
    }

    private void moveSlot(int index, int x, int y)
    {
        var pos = (SlotPosition) handler.getSlot(index);
        pos.ringMoveX(x + 1);
        pos.ringMoveY(y + 1);
    }

    private void saveControls()
    {
        PREFERENCES.save();
        updateControls();
    }

    private void updateControls()
    {
        sortButton.describe(text("sort_hint", text("sort." + PREFERENCES.sort.ordinal())));
        orderButton.describe(text(PREFERENCES.reverse ? "reverse_on" : "reverse_off"));
        sizeButton.describe(text("resize", layout.rows()));
        if (linkButton != null)
        {
            linkButton.describe(text(PREFERENCES.link ? "viewer_search_on" : "viewer_search_off"));
        }
        themeButton.describe(text("theme", text("theme." + PREFERENCES.theme.key())));
        search.setPlaceholder(text("search_hint").styled(style -> style.withColor(PREFERENCES.theme.muted & 0xffffff)));
    }

    public void updateStock(boolean start, boolean done, List<DRStorageMenu.Stock> next, int unknown)
    {
        if (start)
        {
            incoming.clear();
        }
        incoming.addAll(next);
        if (done)
        {
            stock = List.copyOf(incoming);
            incoming.clear();
            this.unknown = unknown;
            storedAmount = BigInteger.ZERO;
            for (var row : stock)
            {
                storedAmount = storedAmount.add(BigInteger.valueOf(row.count()));
            }
            stockReady = true;
            docs.keySet().retainAll(stock.stream().map(DRStorageMenu.Stock::id).collect(Collectors.toSet()));
            if (hasShiftDown() && !visible.isEmpty())
            {
                updateInPlace();
            } else
            {
                refresh();
            }
        }
    }

    private void updateInPlace()
    {
        // 物品取空后再存入可能更换 ID，按物品变体保留原位置。
        Map<ItemVariant, DRStorageMenu.Stock> remaining = new LinkedHashMap<>();
        for (DRStorageMenu.Stock row : stock)
        {
            remaining.put(ItemVariant.of(row.item()), row);
        }
        visible.replaceAll(
            old ->
            {
                DRStorageMenu.Stock row = remaining.remove(ItemVariant.of(old.item()));
                return row != null ? row : new DRStorageMenu.Stock(old.id(), old.item(), 0, old.addedAt(), old.updatedAt());
            }
        );
        appendMatching(remaining.values());
        sortPending = true;
    }

    private void appendMatching(Collection<DRStorageMenu.Stock> rows)
    {
        var filter = new DRStorageSearch(query);
        for (DRStorageMenu.Stock row : rows)
        {
            if (filter.matches(docs.computeIfAbsent(row.id(), id -> new DRStorageSearch.Document(row.item()))))
            {
                visible.add(row);
            }
        }
    }

    private void refresh()
    {
        sortPending = false;
        visible.clear();
        appendMatching(stock);
        Comparator<DRStorageMenu.Stock> byName = Comparator.comparing(r -> docs.get(r.id()).name(), collator);
        var sorting = PREFERENCES.sort.order(byName);
        if (PREFERENCES.reverse)
        {
            sorting = sorting.reversed();
        }
        visible.sort(sorting.thenComparingInt(DRStorageMenu.Stock::id));
        confineScroll();
    }

    public List<DRStorageMenu.Stock> stock()
    {
        return stock;
    }

    public ScreenRect searchArea()
    {
        return searchArea;
    }

    public boolean isOverSearch(double mx, double my)
    {
        return searchArea != null && mx >= searchArea.getLeft() && mx < searchArea.getRight() && my >= searchArea.getTop() && my < searchArea.getBottom();
    }

    private void focusSearch(boolean focused)
    {
        setFocused(focused ? search : null);
        search.setFocused(focused);
    }

    public void filterFromViewer(ItemStack stack)
    {
        if (search != null && !stack.isEmpty())
        {
            search.setText("*" + Registries.ITEM.getId(stack.getItem()));
        }
    }

    public Rect2i ringCellAt(int mx, int my)
    {
        int c = cell(mx, my);
        if (c < 0)
        {
            return new Rect2i(mx, my, 0, 0);
        }
        return new Rect2i(x + layout.cellX(c), y + layout.cellY(c), gridSize(1), gridSize(1));
    }

    public ItemStack ringIngredientAt(int mx, int my)
    {
        var entry = row(cell(mx, my));
        return entry == null ? ItemStack.EMPTY : entry.item();
    }

    private int maxScroll()
    {
        return Math.max(0, (visible.size() + layout.columns() - 1) / layout.columns() - layout.rows());
    }

    private void confineScroll()
    {
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private int cell(double mx, double my)
    {
        return layout.cellAt(mx - x, my - y);
    }

    private DRStorageMenu.Stock row(int cell)
    {
        int index = layout.columns() * scroll + cell;
        return cell < 0 || index >= visible.size() ? null : visible.get(index);
    }

    private ItemStack quickTakeStack(int cell)
    {
        // Mouse Tweaks 通过槽内物品判断滚轮操作的目标。
        DRStorageMenu.Stock entry = quickTaking ? row(cell) : null;
        return entry == null || entry.count() == 0 ? ItemStack.EMPTY : entry.item();
    }

    @Override
    protected void drawBackground(DrawContext d, float delta, int mx, int my)
    {
        hoverCell = cell(mx, my);
        var theme = PREFERENCES.theme;
        pixel(d, x + 2, y + 3, backgroundWidth, backgroundHeight, 0x84090e15);
        panel(d, x, y, backgroundWidth, backgroundHeight, theme);
        card(d, searchArea.getLeft(), searchArea.getTop(), searchArea.width(), searchArea.height(), theme.inset, search.isFocused() ? theme.accent : theme.edge);
        pixel(d, x + LEFT, y + STOCK_Y, gridSize(layout.columns()), gridSize(layout.rows()), theme.grid);
        drawScrollbar(d);
        drawLowerSection(d);
    }

    @Override
    protected boolean isPointOverSlot(Slot slot, double mx, double my)
    {
        // 仓库格宽 17 像素，原版 18 像素的命中范围会与相邻格重叠。
        return slot instanceof DRStorageSlot ? cell(mx, my) == slot.getIndex() : super.isPointOverSlot(slot, mx, my);
    }

    @Override
    protected void drawSlot(DrawContext d, Slot slot)
    {
        if (!(slot instanceof DRStorageSlot))
        {
            super.drawSlot(d, slot);
            return;
        }
        int cell = slot.getIndex();
        DRStorageTheme theme = PREFERENCES.theme;
        stockSlot(d, textRenderer, slot, row(cell), cell == hoverCell ? theme.hover : theme.inset);
    }

    private void drawScrollbar(DrawContext d)
    {
        var theme = PREFERENCES.theme;
        int maxScroll = maxScroll();
        int sx = x + layout.scrollbarX(), sh = gridSize(layout.rows());
        pixel(d, sx, y + STOCK_Y, SCROLL_WIDTH, sh, theme.inset);
        if (maxScroll > 0)
        {
            int span = Math.max(9, sh * layout.rows() / (layout.rows() + maxScroll));
            int handle = y + STOCK_Y + (sh - span) * scroll / maxScroll;
            pixel(d, sx + 2, handle, SCROLL_WIDTH - 4, span, theme.scrollbar);
        }
    }

    private void drawLowerSection(DrawContext d)
    {
        var theme = PREFERENCES.theme;
        sectionDivider(d, layout.inventoryDivider(), theme.edge);
        if (layout.sideBySide())
        {
            int divider = layout.inventoryDivider();
            pixel(d, x + LOWER_EDGE, y + divider, 1, backgroundHeight - divider, theme.edge);
        } else
        {
            sectionDivider(d, layout.craftingDivider(), theme.edge);
        }
        drawSlotGrid(d, handler.getSlot(DRStorageMenu.BACKPACK), INVENTORY_COLUMNS, 3);
        drawSlotGrid(d, handler.getSlot(DRStorageMenu.HOTBAR), INVENTORY_COLUMNS, 1);
        drawSlotGrid(d, handler.getSlot(DRStorageMenu.CRAFTING), CRAFTING_WIDTH, CRAFTING_WIDTH);
        var out = handler.getSlot(DRStorageMenu.RESULT);
        card(d, x + out.x - 1, y + out.y - 1, gridSize(1), gridSize(1), theme.result, theme.resultEdge);
    }

    private void sectionDivider(DrawContext d, int lineY, int color)
    {
        pixel(d, x + RAIL_EDGE, y + lineY, backgroundWidth - RAIL_EDGE, 1, color);
    }

    private void drawSlotGrid(DrawContext d, Slot first, int cols, int rows)
    {
        slotGrid(d, x + first.x - 1, y + first.y - 1, cols, rows, PREFERENCES.theme);
    }

    @Override
    protected void drawForeground(DrawContext d, int mx, int my)
    {
        d.drawText(textRenderer, headerTitle, LEFT, HEADER_Y + (HEADER_HEIGHT - textRenderer.fontHeight) / 2, DRStorageTheme.TITLE, false);
        d.drawText(textRenderer, playerInventoryTitle, LEFT, layout.inventoryDivider() + SECTION_TITLE_Y, DRStorageTheme.TITLE, false);
        d.drawText(textRenderer, text("crafting"), layout.craftingX(), layout.craftingDivider() + SECTION_TITLE_Y, DRStorageTheme.TITLE, false);
    }

    @Override
    public void render(DrawContext d, int mx, int my, float delta)
    {
        if (sortPending && !hasShiftDown())
        {
            refresh();
        }
        renderBackground(d);
        super.render(d, mx, my, delta);
        if (focusedSlot instanceof DRStorageSlot)
        {
            DRStorageMenu.Stock row = row(hoverCell);
            if (row != null && handler.getCursorStack().isEmpty())
            {
                d.drawTooltip(textRenderer, getTooltipFromItem(row.item()), row.item().getTooltipData(), mx, my);
            }
            return;
        }
        drawMouseoverTooltip(d, mx, my);
        if (mx >= x + LOGO_X && mx < x + LOGO_X + ICON_SIZE && my >= y + LOGO_Y && my < y + LOGO_Y + ICON_SIZE)
        {
            var info = new ArrayList<Text>();
            info.add(title);
            if (stockReady)
            {
                info.add(hint("stock_total", stockNumbers.format(storedAmount)));
                info.add(hint("stock_count", stockNumbers.format(stock.size())));
                if (unknown > 0)
                {
                    info.add(text("stock_unresolved", stockNumbers.format(unknown)));
                }
            } else
            {
                info.add(text("stock_loading"));
            }
            d.drawTooltip(textRenderer, info, Optional.empty(), mx, my);
            return;
        }
        if (isOverSearch(mx, my) && !search.isFocused())
        {
            d.drawTooltip(textRenderer, SEARCH_HELP, Optional.empty(), mx, my);
        }
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount)
    {
        if (cell(mx, my) >= 0 || layout.isOnScrollbar(mx - x, my - y))
        {
            scroll -= (int) Math.signum(amount);
            confineScroll();
            return true;
        }
        return super.mouseScrolled(mx, my, amount);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button)
    {
        if (isOverSearch(mx, my))
        {
            if (button == 1)
            {
                pressedButton = button;
                search.setText("");
                return true;
            }
            if (button == 0 && !search.isMouseOver(mx, my))
            {
                pressedButton = button;
                focusSearch(true);
                return true;
            }
        } else if (search.isFocused())
        {
            focusSearch(false);
        }

        int cell = cell(mx, my);
        if (cell >= 0)
        {
            pressedButton = button;
            if (button == 0 || button == 1)
            {
                if (!handler.getCursorStack().isEmpty())
                {
                    DRStorageClient.click(handler.syncId, 0, DRStorageMenu.Action.DEPOSIT, button);
                } else
                {
                    boolean shift = hasShiftDown();
                    quickTaking = shift && button == 0;
                    DRStorageMenu.Action action = quickTaking ? DRStorageMenu.Action.QUICK_TAKE : DRStorageMenu.Action.TAKE;
                    click(cell, action, shift && button == 1 ? 2 : button);
                }
            } else if (button == 2 || client.options.pickItemKey.matchesMouse(button))
            {
                click(cell, DRStorageMenu.Action.CLONE, 0);
            }
            return true;
        }
        if (button == 0 && layout.isOnScrollbar(mx - x, my - y))
        {
            pressedButton = button;
            scroll = (int) Math.round(maxScroll() * (my - y - STOCK_Y) / (layout.rows() * CELL));
            confineScroll();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected void onMouseClick(Slot slot, int slotId, int button, SlotActionType action)
    {
        if (slot instanceof DRStorageSlot)
        {
            if (quickTaking && action == SlotActionType.QUICK_MOVE && button == 0)
            {
                click(slot.getIndex(), DRStorageMenu.Action.QUICK_TAKE, 0);
            }
            return;
        }
        // 仓库起拖期间，忽略 Mouse Tweaks 对背包的拖动和滚轮模拟点击。
        if (!quickTaking)
        {
            super.onMouseClick(slot, slotId, button, action);
        }
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy)
    {
        return pressedButton == button || super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button)
    {
        if (pressedButton != button)
        {
            return super.mouseReleased(mx, my, button);
        }
        pressedButton = -1;
        quickTaking = false;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers)
    {
        if (key == GLFW.GLFW_KEY_ESCAPE)
        {
            close();
            return true;
        }
        if (search.isFocused())
        {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)
            {
                focusSearch(false);
                return true;
            }
            return search.keyPressed(key, scan, modifiers) || key != GLFW.GLFW_KEY_TAB;
        }
        if (DRStorageClient.openKey.matchesKey(key, scan) || key == GLFW.GLFW_KEY_B || key == GLFW.GLFW_KEY_E)
        {
            close();
            return true;
        }
        if (key == GLFW.GLFW_KEY_F && hasControlDown())
        {
            focusSearch(true);
            return true;
        }
        if (hoverCell >= 0)
        {
            if (client.options.dropKey.matchesKey(key, scan))
            {
                click(hoverCell, DRStorageMenu.Action.DROP, hasControlDown() ? 1 : 0);
                return true;
            }
            if (client.options.swapHandsKey.matchesKey(key, scan))
            {
                click(hoverCell, DRStorageMenu.Action.HOTBAR_TAKE, PlayerInventory.OFF_HAND_SLOT);
                return true;
            }
            for (int i = 0; i < INVENTORY_COLUMNS; i++)
            {
                if (client.options.hotbarKeys[i].matchesKey(key, scan))
                {
                    click(hoverCell, DRStorageMenu.Action.HOTBAR_TAKE, i);
                    return true;
                }
            }
        }
        return super.keyPressed(key, scan, modifiers);
    }

    private void click(int cell, DRStorageMenu.Action action, int button)
    {
        var row = row(cell);
        if (row != null && row.count() > 0)
        {
            DRStorageClient.click(handler.syncId, row.id(), action, button);
        }
    }
}
