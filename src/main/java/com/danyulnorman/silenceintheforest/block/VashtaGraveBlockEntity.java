package com.danyulnorman.silenceintheforest.block;

import com.danyulnorman.silenceintheforest.SifBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

public class VashtaGraveBlockEntity extends BlockEntity {

    private static final int CAPACITY = 54;

    private NonNullList<ItemStack> items = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);

    public VashtaGraveBlockEntity(BlockPos pos, BlockState state) {
        super(SifBlocks.VASHTA_GRAVE_ENTITY, pos, state);
    }

    public void setContents(List<ItemStack> stacks) {
        for (int i = 0; i < stacks.size() && i < CAPACITY; i++) {
            items.set(i, stacks.get(i));
        }
        setChanged();
    }

    public NonNullList<ItemStack> getStoredItems() {
        return items;
    }

    @Override
    protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        ContainerHelper.saveAllItems(tag, items);
    }

    @Override
    public void load(CompoundTag tag) {
        super.load(tag);
        items = NonNullList.withSize(CAPACITY, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(tag, items);
    }
}
