package com.dmzkitools.mixin;

import com.dragonminez.common.config.CombatConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Automatically registers Pickaxe, Axe, Shovel, and Hoe in DragonMineZ's CombatConfig
 * on both client and server if not already defined in combat.json (plug-and-play install).
 */
@Mixin(value = CombatConfig.class, remap = false)
public abstract class CombatConfigMixin {

    @Shadow
    private Map<String, CombatConfig.KiWeaponConfig> kiWeaponsConfig;

    @Unique
    private void dmzkitools$ensureRegistered() {
        if (this.kiWeaponsConfig == null) {
            this.kiWeaponsConfig = new LinkedHashMap<>();
        }
        this.kiWeaponsConfig.putIfAbsent("pickaxe",
                new CombatConfig.KiWeaponConfig(0.0, 0.15, 0.0, 0.04, -2.6, "#FFFFFF", "dragonminez:axe"));
        this.kiWeaponsConfig.putIfAbsent("axe",
                new CombatConfig.KiWeaponConfig(0.0, 0.30, 0.0, 0.06, -2.9, "#FFFFFF", "dragonminez:axe"));
        this.kiWeaponsConfig.putIfAbsent("shovel",
                new CombatConfig.KiWeaponConfig(0.0, 0.12, 0.0, 0.035, -2.5, "#FFFFFF", "dragonminez:sword"));
        this.kiWeaponsConfig.putIfAbsent("hoe",
                new CombatConfig.KiWeaponConfig(0.0, 0.12, 0.0, 0.035, -2.2, "#FFFFFF", "dragonminez:scythe"));
    }

    @Inject(method = "getKiWeaponsConfig", at = @At("HEAD"))
    private void dmzkitools$onGetMap(CallbackInfoReturnable<Map<String, CombatConfig.KiWeaponConfig>> cir) {
        dmzkitools$ensureRegistered();
    }

    @Inject(method = "getKiWeaponTypes", at = @At("HEAD"))
    private void dmzkitools$onGetTypes(CallbackInfoReturnable<List<String>> cir) {
        dmzkitools$ensureRegistered();
    }

    @Inject(method = "getKiWeaponConfig", at = @At("HEAD"))
    private void dmzkitools$onGetSingle(String type, CallbackInfoReturnable<CombatConfig.KiWeaponConfig> cir) {
        dmzkitools$ensureRegistered();
    }
}
