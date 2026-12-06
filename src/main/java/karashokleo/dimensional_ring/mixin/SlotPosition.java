package karashokleo.dimensional_ring.mixin;

import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Slot.class)
public interface SlotPosition
{
    @Mutable
    @Accessor("x")
    void ringMoveX(int x);

    @Mutable
    @Accessor("y")
    void ringMoveY(int y);
}
