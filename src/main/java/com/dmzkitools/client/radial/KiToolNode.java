package com.dmzkitools.client.radial;

import com.dmzkitools.DmzKiToolsMod;
import com.dragonminez.client.gui.radial.nodes.KiWeaponNode;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.resources.ResourceLocation;

/**
 * Radial menu leaf node for an individual Ki Tool (Pickaxe, Axe, Shovel, Hoe)
 * with its own custom tintable 16x16 icon matching the player's aura color.
 */
public class KiToolNode extends KiWeaponNode {
    private final ResourceLocation toolIcon;

    public KiToolNode(String type) {
        super(type);
        this.toolIcon = ResourceLocation.fromNamespaceAndPath(
                DmzKiToolsMod.MOD_ID,
                "textures/gui/radial/" + type.toLowerCase() + ".png"
        );
    }

    @Override
    public ResourceLocation icon(StatsData data) {
        return toolIcon;
    }
}
