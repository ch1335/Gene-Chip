package com.chen1335.geneChip.chip;

import com.chen1335.geneChip.API.GeneChipAPI;
import com.chen1335.geneChip.API.object.GCAttachmentTypes;
import com.chen1335.geneChip.attachmentData.PlayerChipData;
import com.chen1335.geneChip.attachmentData.PlayerChipPersistentState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/**
 * 芯片「跨登录状态」的统一存取入口。
 * <p>
 * 使用方式：
 * <ul>
 *   <li>芯片覆写 {@link Chip#savePersistentState(Player, ChipInstance)} 返回要保存的 NBT；
 *       状态发生变化时调用 {@link #saveChip(Player, Chip, ChipInstance)} 立即写回（防崩溃丢失）；</li>
 *   <li>登录时由 {@link #restoreAll(Player)} 恢复（在芯片 {@code onEquipped} 之后，
 *       恢复时要自行重新应用属性修饰符）；</li>
 *   <li>登出 / 服务器关闭前由 {@link #saveAll(Player)} 快照当前所有已装备芯片的状态；</li>
 *   <li>真正卸下芯片时（不是登出）由 {@link #clearChip(Player, Chip)} 清空。</li>
 * </ul>
 */
public final class ChipStateManager {
    private ChipStateManager() {
    }

    private static PlayerChipPersistentState state(Player player) {
        return player.getData(GCAttachmentTypes.PLAYER_CHIP_PERSISTENT_STATE);
    }

    /** 快照当前已装备的全部芯片状态（登出 / 停服时调用，必须在 onUnEquipped 重置运行时状态之前）。 */
    public static void saveAll(Player player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        PlayerChipData data = GeneChipAPI.getPlayerChipData(player);
        PlayerChipPersistentState state = state(player);
        data.getSlotInfos().getCurrent().forEach((chip, instance) -> {
            state.putState(chip, chip.savePersistentState(player, instance));
        });
    }

    /** 立即把某颗芯片当前状态写回存档附件。 */
    public static void saveChip(Player player, Chip chip, ChipInstance<?> instance) {
        if (player == null || player.level().isClientSide || chip == null) {
            return;
        }
        state(player).putState(chip, chip.savePersistentState(player, instance));
    }

    /** 登录后恢复所有当前已装备芯片的状态。 */
    public static void restoreAll(Player player) {
        if (player == null || player.level().isClientSide) {
            return;
        }
        PlayerChipData data = GeneChipAPI.getPlayerChipData(player);
        PlayerChipPersistentState state = state(player);
        data.getSlotInfos().getCurrent().forEach((chip, instance) -> {
            CompoundTag saved = state.getState(chip);
            if (saved != null) {
                chip.loadPersistentState(player, instance, saved);
            }
        });
    }

    /** 清理某颗芯片的持久化状态（真正卸下芯片时调用）。 */
    public static void clearChip(Player player, Chip chip) {
        if (player == null || player.level().isClientSide || chip == null) {
            return;
        }
        state(player).removeState(chip);
    }
}
