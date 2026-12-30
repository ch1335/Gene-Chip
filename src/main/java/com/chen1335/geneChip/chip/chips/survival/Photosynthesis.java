package com.chen1335.geneChip.chip.chips.survival;
import com.chen1335.geneChip.chip.chipConfig.JsValueCalculator;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import com.chen1335.geneChip.API.GeneChipAPI;
import com.chen1335.geneChip.GeneChip;
import com.chen1335.geneChip.attachmentData.PlayerRunTimeData;
import com.chen1335.geneChip.chip.Chip;
import com.chen1335.geneChip.chip.ChipExperience;
import com.chen1335.geneChip.chip.ChipInstance;
import com.chen1335.geneChip.chip.ChipStateManager;
import com.chen1335.geneChip.chip.ChipType;
import com.chen1335.geneChip.compat.worldfactor.WorldFactorSynergy;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;

public class Photosynthesis extends Chip {
    public final JsValueCalculator stackExp = expValue("stack_exp", "3");
    public final JsValueCalculator passiveExp = expValue("passive_exp", "4");
    /** 每层提供的移速加成（0.01 = 每层 +1%）。 */
    public final JsValueCalculator speedPerStack = new JsValueCalculator("0.01", true);
    /** 每 30 秒恢复的饱和度（点）。 */
    public final JsValueCalculator saturationRecovery = new JsValueCalculator("1");

    private static final ResourceLocation SPEED_ID = GeneChip.id("photosynthesis_speed");
    private static final int BASE_INTERVAL = 30 * 20;
    private static final int BASE_MAX_STACKS = 5;

    public Photosynthesis() {
        super(makeTexture("photosynthesis"));
        registerConfigValue("speed_per_stack", speedPerStack);
        registerConfigValue("saturation_recovery", saturationRecovery);
    }

    @Override
    public ChipType getType() {
        return ChipType.SURVIVAL;
    }

    private static int currentInterval() {
        if (WorldFactorSynergy.isRaysOfSunlight()) {
            return BASE_INTERVAL / 3;
        }
        if (WorldFactorSynergy.isFineWeather()) {
            return BASE_INTERVAL / 2;
        }
        return BASE_INTERVAL;
    }

    private static int currentMaxStacks() {
        // 阳光裂隙联动：上限 8 层
        return WorldFactorSynergy.isRaysOfSunlight() ? 8 : BASE_MAX_STACKS;
    }

    @Override
    public void tick(Player player, ChipInstance<?> instance) {
        if (player.level().isClientSide) return;
        if (!(player instanceof net.minecraft.server.level.ServerPlayer serverPlayer)) return;
        PlayerRunTimeData playerRunTimeData = GeneChipAPI.getPlayerRunTimeData(player);
        int lvl = instance.getLvl();

        int interval = currentInterval();
        int maxStacks = currentMaxStacks();

        playerRunTimeData.photosynthesisInterval = interval;
        playerRunTimeData.photosynthesisMaxStacks = maxStacks;
        playerRunTimeData.photosynthesisCharging = isUnderDirectSunlight(player);
        playerRunTimeData.photosynthesisTimer++;

        boolean stateChanged = false;
        if (playerRunTimeData.photosynthesisTimer >= interval) {
            playerRunTimeData.photosynthesisTimer = 0;
            stateChanged = true;

            if (playerRunTimeData.photosynthesisCharging) {
                if (playerRunTimeData.photosynthesisStacks < maxStacks) {
                    playerRunTimeData.photosynthesisStacks++;
                    updateMovementSpeed(player, playerRunTimeData.photosynthesisStacks, lvl);
                    // 光合作用经验：获得光照充能层 +3
                    ChipExperience.grant(serverPlayer, this, "stack_exp");
                }
            } else {
                if (playerRunTimeData.photosynthesisStacks > 0) {
                    playerRunTimeData.photosynthesisStacks--;
                    updateMovementSpeed(player, playerRunTimeData.photosynthesisStacks, lvl);
                }
            }

            // 有充能层数时恢复饱和度
            if (playerRunTimeData.photosynthesisStacks > 0) {
                FoodData foodData = player.getFoodData();
                float recovery = saturationRecovery.getValue(lvl);
                foodData.setSaturation(Math.min(foodData.getSaturationLevel() + recovery, foodData.getFoodLevel()));
            }
        }
        if (stateChanged) {
            // 立即写回跨登录状态，避免异常退出时丢失层数/充能进度
            ChipStateManager.saveChip(serverPlayer, this, instance);
        }

        // 光合作用经验：白天户外持续充能每分钟 +4
        if (playerRunTimeData.photosynthesisCharging) {
            ChipExperience.grantPassive(serverPlayer, this, "passive_exp");
        }
    }

    private boolean isUnderDirectSunlight(Player player) {
        return player.level().isDay()
                && player.level().canSeeSky(player.blockPosition())
                && !player.level().isRaining()
                && !player.level().isThundering();
    }

    private void updateMovementSpeed(Player player, int stacks, int lvl) {
        AttributeInstance attributeInstance = player.getAttributes().getInstance(Attributes.MOVEMENT_SPEED);
        if (attributeInstance != null) {
            attributeInstance.removeModifier(SPEED_ID);
            if (stacks > 0) {
                double speedBonus = stacks * speedPerStack.getValue(lvl);
                attributeInstance.addTransientModifier(new AttributeModifier(SPEED_ID, speedBonus, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }
    }

    @Override
    public void onUnEquipped(Player player, ChipInstance<?> instance) {
        PlayerRunTimeData playerRunTimeData = GeneChipAPI.getPlayerRunTimeData(player);
        playerRunTimeData.photosynthesisStacks = 0;
        playerRunTimeData.photosynthesisTimer = 0;
        playerRunTimeData.photosynthesisCharging = false;

        AttributeInstance attributeInstance = player.getAttributes().getInstance(Attributes.MOVEMENT_SPEED);
        if (attributeInstance != null) {
            attributeInstance.removeModifier(SPEED_ID);
        }
    }

    @Override
    public CompoundTag savePersistentState(Player player, ChipInstance<?> instance) {
        PlayerRunTimeData data = GeneChipAPI.getPlayerRunTimeData(player);
        if (data.photosynthesisStacks <= 0 && data.photosynthesisTimer <= 0) {
            return null;
        }
        CompoundTag tag = new CompoundTag();
        tag.putInt("stacks", data.photosynthesisStacks);
        tag.putInt("timer", data.photosynthesisTimer);
        return tag;
    }

    @Override
    public void loadPersistentState(Player player, ChipInstance<?> instance, CompoundTag state) {
        if (player.level().isClientSide) {
            return;
        }
        PlayerRunTimeData data = GeneChipAPI.getPlayerRunTimeData(player);
        int maxStacks = currentMaxStacks();
        int stacks = Mth.clamp(state.getInt("stacks"), 0, maxStacks);
        int interval = currentInterval();
        int timer = Mth.clamp(state.getInt("timer"), 0, interval - 1);

        data.photosynthesisStacks = stacks;
        data.photosynthesisTimer = timer;
        data.photosynthesisMaxStacks = maxStacks;
        data.photosynthesisInterval = interval;
        // 重新应用移速修饰符（登录后实体的 transient modifier 是空的）
        updateMovementSpeed(player, stacks, instance.getLvl());
    }

    @Override
    public Component detailDesc(int lvl) {
        return detailedDesc(speedPerStack.getArgValue(lvl), saturationRecovery.getArgValue(lvl));
    }
}
