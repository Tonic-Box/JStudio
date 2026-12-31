package com.tonic.ui.editor.cfg;

import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** A block of a control flow graph as it is shown: with its bytecode, or with its IR. */
@Getter
@RequiredArgsConstructor
public final class CFGBlockVertex
{

    private final CFGBlock block;
    private final boolean showIR;

    /** The IR of the block, or null when it is not shown or the block has none. */
    private final IRBlock irBlock;
}
