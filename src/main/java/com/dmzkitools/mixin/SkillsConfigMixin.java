package com.dmzkitools.mixin;

import com.dragonminez.common.config.SkillsConfig;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Automatically extends DragonMineZ's "kicontrol" skill from max level 1 to max level 5
 * (+4 extra levels) so players can invest in Ki Control to reduce Ki Tool drain by 17.5% per level.
 */
@Mixin(value = SkillsConfig.class, remap = false)
public abstract class SkillsConfigMixin {

    @Shadow
    @Final
    private Map<String, SkillsConfig.SkillCosts> skills;

    @Unique
    private static final int[] EXTRA_KI_CONTROL_COSTS = {4000, 5500, 7500, 10000};

    @Unique
    private void dmzkitools$ensureKiControlLevels() {
        if (this.skills == null) {
            return;
        }
        SkillsConfig.SkillCosts kiControl = this.skills.get("kicontrol");
        if (kiControl == null) {
            return;
        }
        List<Integer> costs = kiControl.getCosts();
        if (costs == null || costs.size() >= 5) {
            return;
        }
        List<Integer> expanded = new ArrayList<>(costs);
        int baseCost = expanded.isEmpty() ? 3000 : expanded.get(0);
        if (expanded.isEmpty()) {
            expanded.add(baseCost);
        }
        while (expanded.size() < 5) {
            int idx = expanded.size() - 1;
            expanded.add(EXTRA_KI_CONTROL_COSTS[Math.min(idx, EXTRA_KI_CONTROL_COSTS.length - 1)]);
        }
        kiControl.setCosts(expanded);
    }

    @Inject(method = "getSkills", at = @At("HEAD"))
    private void dmzkitools$onGetSkills(CallbackInfoReturnable<Map<String, SkillsConfig.SkillCosts>> cir) {
        dmzkitools$ensureKiControlLevels();
    }

    @Inject(method = "getSkillCosts", at = @At("HEAD"))
    private void dmzkitools$onGetSkillCosts(String skillName, CallbackInfoReturnable<SkillsConfig.SkillCosts> cir) {
        if ("kicontrol".equalsIgnoreCase(skillName)) {
            dmzkitools$ensureKiControlLevels();
        }
    }
}
