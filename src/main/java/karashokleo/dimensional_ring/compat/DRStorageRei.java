package karashokleo.dimensional_ring.compat;

import dev.architectury.event.CompoundEventResult;
import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.client.DRStorageScreen;
import me.shedaniel.rei.api.client.REIRuntime;
import me.shedaniel.rei.api.client.gui.drag.DraggableStack;
import me.shedaniel.rei.api.client.gui.drag.DraggableStackVisitor;
import me.shedaniel.rei.api.client.gui.drag.DraggedAcceptorResult;
import me.shedaniel.rei.api.client.gui.drag.DraggingContext;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.screen.ScreenRegistry;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandler;
import me.shedaniel.rei.api.client.registry.transfer.TransferHandlerRegistry;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.item.ItemStack;

public final class DRStorageRei implements REIClientPlugin
{
    @Override
    public void registerTransferHandlers(TransferHandlerRegistry registry)
    {
        registry.register(new TransferHandler()
        {
            @Override
            public double getPriority()
            {
                return 100;
            }

            @Override
            public Result handle(Context ctx)
            {
                if (!(ctx.getContainerScreen() instanceof DRStorageScreen s))
                {
                    return Result.createNotApplicable();
                }
                var recipe = ctx.getDisplay().getDisplayLocation().map(RecipeViewerSupport::lookup).orElse(null);
                if (recipe == null)
                {
                    return Result.createNotApplicable();
                }
                if (!RecipeViewerSupport.ready(s, recipe))
                {
                    return Result.createFailed(DimensionalRing.text("missing")).blocksFurtherHandling(false);
                }
                if (ctx.isActuallyCrafting())
                {
                    RecipeViewerSupport.fill(s, recipe);
                }
                return Result.createSuccessful().blocksFurtherHandling(true);
            }
        });
    }

    @Override
    public void registerScreens(ScreenRegistry registry)
    {
        RecipeViewerSupport.registerSearch(
            "rei",
            query ->
            {
                var field = REIRuntime.getInstance().getSearchTextField();
                if (field != null)
                {
                    field.setText(query);
                }
            }
        );
        registry.registerDraggableStackVisitor(new DraggableStackVisitor<DRStorageScreen>()
        {
            @Override
            public <S extends Screen> boolean isHandingScreen(S s)
            {
                return s instanceof DRStorageScreen;
            }

            @Override
            public DraggedAcceptorResult acceptDraggedStack(DraggingContext<DRStorageScreen> context, DraggableStack dragged)
            {
                var point = context.getCurrentPosition();
                if (point == null || !context.getScreen().isOverSearch(point.x, point.y) || !(dragged.getStack().getValue() instanceof ItemStack stack))
                {
                    return DraggedAcceptorResult.PASS;
                }
                context.getScreen().filterFromViewer(stack);
                return DraggedAcceptorResult.CONSUMED;
            }
        });
        registry.registerFocusedStack((screen, mouse) ->
        {
            if (screen instanceof DRStorageScreen ring)
            {
                var stack = ring.ringIngredientAt(mouse.x, mouse.y);
                if (!stack.isEmpty())
                {
                    return CompoundEventResult.interruptTrue(EntryStacks.of(stack));
                }
            }
            return CompoundEventResult.pass();
        });
    }
}
