package karashokleo.dimensional_ring.mixin;

import net.minecraft.client.gui.screen.ingame.HandledScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(HandledScreen.class)
public interface HandledBounds
{
    @Accessor("x")
    int ringX();

    @Accessor("y")
    int ringY();

    @Accessor("backgroundWidth")
    int ringWidth();
}
