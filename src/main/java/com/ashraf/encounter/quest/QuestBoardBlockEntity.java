package com.ashraf.encounter.quest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Which quests a board shows (D120): its board id, {@code encounter:default} unless an operator set another. */
public final class QuestBoardBlockEntity extends BlockEntity {
    private String board = QuestDef.DEFAULT_BOARD;

    public QuestBoardBlockEntity(BlockPos pos, BlockState state) {
        super(QuestBlocks.QUEST_BOARD_BE.get(), pos, state);
    }

    public String board() { return board; }

    public void setBoard(String id) {
        board = ResourceLocation.tryParse(id) == null ? QuestDef.DEFAULT_BOARD : id;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putString("Board", board);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains("Board")) setBoard(tag.getString("Board"));
    }
}
