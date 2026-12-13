package com.dmzkitools.mixin;

import com.dmzkitools.client.radial.KiToolsNode;
import com.dragonminez.client.gui.radial.RadialNode;
import com.dragonminez.client.gui.radial.nodes.ActionsNode;
import com.dragonminez.client.gui.radial.nodes.KiWeaponsNode;
import com.dragonminez.common.stats.StatsData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

/**
 * Inserts our dedicated "Ki Tools" category node into DragonMineZ's Actions radial menu
 * right next to "Ki Weapons".
 */
@Mixin(value = ActionsNode.class, remap = false)
public abstract class ActionsNodeMixin {

    @Inject(method = "buildChildren", at = @At("RETURN"))
    private void dmzkitools$addKiToolsCategory(StatsData data, CallbackInfoReturnable<List<RadialNode>> cir) {
        List<RadialNode> children = cir.getReturnValue();
        if (children == null) {
            return;
        }
        int insertIdx = children.size();
        for (int i = 0; i < children.size(); i++) {
            if (children.get(i) instanceof KiWeaponsNode) {
                insertIdx = i + 1;
                break;
            }
        }
        children.add(insertIdx, new KiToolsNode());
    }
}
