package com.dmzkitools.client.radial;

import com.dmzkitools.DmzKiToolsMod;
import com.dmzkitools.KiToolType;
import com.dragonminez.client.gui.radial.RadialNode;
import com.dragonminez.client.gui.radial.nodes.CategoryNode;
import com.dragonminez.common.stats.StatsData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

/**
 * Dedicated "Ki Tools" category node in DragonMineZ's Actions radial menu,
 * keeping utility tools (Pickaxe, Axe, Shovel, Hoe) cleanly separated from combat Ki Weapons.
 */
public class KiToolsNode extends CategoryNode {
    public KiToolsNode() {
        super(
                Component.translatable("gui.dmzkitools.radial.kitools"),
                ResourceLocation.fromNamespaceAndPath(DmzKiToolsMod.MOD_ID, "textures/gui/radial/kitools.png")
        );
    }

    @Override
    public boolean visible(StatsData data) {
        if (data == null) {
            return false;
        }
        return data.getSkills().hasSkill("kimanipulation")
                && data.getSkills().hasSkill("kicontrol");
    }

    @Override
    protected List<RadialNode> buildChildren(StatsData data) {
        List<RadialNode> list = new ArrayList<>(KiToolType.values().length);
        for (KiToolType tool : KiToolType.values()) {
            list.add(new KiToolNode(tool.getId()));
        }
        return list;
    }
}
