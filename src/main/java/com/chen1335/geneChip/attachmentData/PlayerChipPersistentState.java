package com.chen1335.geneChip.attachmentData;

import com.chen1335.geneChip.API.object.RegisterTypes;
import com.chen1335.geneChip.chip.Chip;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.util.INBTSerializable;
import org.jetbrains.annotations.UnknownNullability;

import java.util.HashMap;
import java.util.Map;

/**
 * 芯片跨登录需要保留的运行状态（例如光合作用的充能层数）。
 * <p>
 * 与 {@link PlayerRunTimeData} 的区别：这里只保存明确需要「退出再进入也保留」的状态，
 * 动作/战斗类瞬时状态（翻滚、飞踢、连击窗口等）不入这里；
 * 死亡后不会复制（{@code copyOnDeath} 未开启），死亡会清空这些状态。
 */
public class PlayerChipPersistentState implements INBTSerializable<CompoundTag> {
    private final Map<ResourceLocation, CompoundTag> states = new HashMap<>();

    public CompoundTag getState(Chip chip) {
        ResourceLocation key = RegisterTypes.CHIP.getKey(chip);
        if (key == null) {
            return null;
        }
        CompoundTag tag = states.get(key);
        return tag == null ? null : tag.copy();
    }

    /**
     * 写入某颗芯片的状态；传 null 或空标签时删除该芯片的存档状态。
     */
    public void putState(Chip chip, CompoundTag state) {
        ResourceLocation key = RegisterTypes.CHIP.getKey(chip);
        if (key == null) {
            return;
        }
        if (state == null || state.isEmpty()) {
            states.remove(key);
            return;
        }
        states.put(key, state.copy());
    }

    public void removeState(Chip chip) {
        ResourceLocation key = RegisterTypes.CHIP.getKey(chip);
        if (key != null) {
            states.remove(key);
        }
    }

    @Override
    public @UnknownNullability CompoundTag serializeNBT(HolderLookup.Provider provider) {
        CompoundTag root = new CompoundTag();
        states.forEach((id, tag) -> root.put(id.toString(), tag.copy()));
        return root;
    }

    @Override
    public void deserializeNBT(HolderLookup.Provider provider, CompoundTag nbt) {
        states.clear();
        for (String key : nbt.getAllKeys()) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            if (id != null) {
                states.put(id, nbt.getCompound(key).copy());
            }
        }
    }
}
