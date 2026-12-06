package karashokleo.dimensional_ring.client;

import karashokleo.dimensional_ring.DimensionalRing;
import karashokleo.dimensional_ring.compat.PolymorphSupport;
import karashokleo.dimensional_ring.content.DRStorageMenu;
import karashokleo.dimensional_ring.content.DRToolMenu;
import karashokleo.dimensional_ring.init.DRNetwork;
import karashokleo.dimensional_ring.init.DRScreenHandlers;
import karashokleo.dimensional_ring.mixin.HandledBounds;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.screen.ingame.HandledScreens;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;

public final class DRStorageClient implements ClientModInitializer
{
    public static final DRStoragePreferences PREFERENCES = DRStoragePreferences.read(FabricLoader.getInstance().getConfigDir().resolve("dimensional_ring-client.properties"));
    public static KeyBinding openKey;

    @Override
    public void onInitializeClient()
    {
        HandledScreens.register(DRScreenHandlers.MENU, DRStorageScreen::new);
        HandledScreens.register(DRScreenHandlers.TOOL_MENU, DRToolScreen::new);
        PolymorphSupport.initClient();
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.dimensional_ring.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.dimensional_ring"));
        ClientTickEvents.END_CLIENT_TICK.register(mc ->
        {
            while (openKey.wasPressed())
            {
                if (mc.player != null && mc.currentScreen == null)
                {
                    send(DRNetwork.OPEN, PacketByteBufs.create());
                }
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(
            DRNetwork.STOCK,
            (c, h, b, sender) ->
            {
                int sync = b.readVarInt();
                boolean start = b.readBoolean();
                int unknown = b.readVarInt();
                boolean done = b.readBoolean();
                var rows = new ArrayList<DRStorageMenu.Stock>();
                while (b.readBoolean())
                {
                    int row = b.readVarInt();
                    var stack = new ItemStack(b.readRegistryValue(Registries.ITEM));
                    stack.setNbt(b.readNbt());
                    rows.add(new DRStorageMenu.Stock(row, stack, b.readVarLong(), b.readVarLong(), b.readVarLong()));
                }
                c.execute(() ->
                {
                    if (c.player != null && c.player.currentScreenHandler instanceof DRStorageMenu menu && menu.syncId == sync)
                    {
                        var screen = DRStorageScreen.forMenu(menu);
                        if (screen != null)
                        {
                            screen.updateStock(start, done, rows, unknown);
                        }
                    }
                });
            }
        );
        ClientPlayNetworking.registerGlobalReceiver(
            DRNetwork.TOOL_STATE,
            (client, h, buf, sender) ->
            {
                int syncId = buf.readVarInt();
                var state = buf.readNbt();
                client.execute(() ->
                {
                    if (client.player != null && client.player.currentScreenHandler instanceof DRToolMenu menu && menu.syncId == syncId)
                    {
                        menu.update(state);
                        if (client.currentScreen instanceof DRToolScreen screen && screen.getScreenHandler() == menu)
                        {
                            screen.updateControls();
                        }
                    }
                });
            }
        );
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) ->
        {
            if (screen instanceof HandledScreen<?> handled && DRScreenHandlers.container(handled.getScreenHandler()))
            {
                var bounds = (HandledBounds) handled;
                var button = ButtonWidget.builder(
                    DimensionalRing.text("deposit"),
                    b ->
                    {
                        var buf = PacketByteBufs.create();
                        buf.writeVarInt(handled.getScreenHandler().syncId);
                        send(DRNetwork.DEPOSIT, buf);
                    }
                ).dimensions(bounds.ringX() + bounds.ringWidth() - 86, Math.max(1, bounds.ringY() - 19), 86, 18).build();
                button.visible = mc.player != null && DimensionalRing.canAccessStorage(mc.player);
                Screens.getButtons(screen).add(button);
                ScreenEvents.afterTick(screen).register(s -> button.visible = mc.player != null && DimensionalRing.canAccessStorage(mc.player));
            }
        });
    }

    public static void click(int sync, int id, DRStorageMenu.Action action, int button)
    {
        var b = PacketByteBufs.create();
        b.writeVarInt(sync);
        b.writeVarInt(id);
        b.writeByte(action.ordinal());
        b.writeByte(button);
        send(DRNetwork.CLICK, b);
    }

    public static void send(Identifier id, PacketByteBuf b)
    {
        if (ClientPlayNetworking.canSend(id))
        {
            ClientPlayNetworking.send(id, b);
        } else
        {
            b.release();
        }
    }
}
