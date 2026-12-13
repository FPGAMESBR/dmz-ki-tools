package com.dmzkitools.mixin;

import com.dmzkitools.KiToolType;
import com.dragonminez.client.gui.radial.nodes.KiWeaponsNode;
import com.dragonminez.common.config.CombatConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

/**
 * Filters utility Ki Tools (pickaxe, axe, shovel, hoe) out of DragonMineZ's "Ki Weapons"
 * radial tab so they appear exclusively in their own dedicated "Ki Tools" tab.
 */
@Mixin(value = KiWeaponsNode.class, remap = false)
public abstract class KiWeaponsNodeMixin {

    @Redirect(
            method = "buildChildren",
            at = @At(
                    value = "INVOKE",
                    target = "Lcom/dragonminez/common/config/CombatConfig;getKiWeaponTypes()Ljava/util/List;"
            )
    )
    private List<String> dmzkitools$filterToolsOutOfWeapons(CombatConfig config) {
        List<String> all = config.getKiWeaponTypes();
        if (all == null || all.isEmpty()) {
            return all;
        }
        List<String> weaponsOnly = new ArrayList<>(all.size());
        for (String type : all) {
            if (KiToolType.fromId(type) == null) {
                weaponsOnly.add(type);
            }
        }
        return weaponsOnly;
    }
}
