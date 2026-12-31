package com.tonic.ui.editor.llvm;

import com.tonic.model.ClassEntryModel;
import com.tonic.ui.editor.view.AbstractTextView;
import com.tonic.ui.editor.view.CodeColors;
import com.tonic.ui.editor.view.ClassListing;
import com.tonic.ui.theme.SyntaxColors;
import com.tonic.yabr.analysis.ssa.SSA;
import org.fife.ui.rsyntaxtextarea.SyntaxScheme;

import java.awt.BorderLayout;

/** The editor view that shows a class lowered to textual LLVM IR; a method that cannot be lowered says why instead. */
public class LLVMView extends AbstractTextView
{

    private static final String SYNTAX_STYLE = "text/llvm";

    static
    {
        registerSyntax(SYNTAX_STYLE, LlvmTokenMaker.class);
    }

    private final ClassEntryModel classEntry;

    /**
     * Creates the view; the LLVM IR is generated on refresh.
     *
     * @param classEntry the class to show
     */
    public LLVMView(ClassEntryModel classEntry)
    {
        super(SYNTAX_STYLE);
        colorTokens(textArea.getSyntaxScheme());
        this.classEntry = classEntry;
        add(loadingOverlay.over(scrollPane), BorderLayout.CENTER);
    }

    private static void colorTokens(SyntaxScheme scheme)
    {
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_COMMENT, SyntaxColors.getJavaComment());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_STRING, SyntaxColors.getJavaString());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_NUMBER, SyntaxColors.getJavaNumber());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_LOCAL, SyntaxColors.getIrSsaValue());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_GLOBAL, SyntaxColors.getIrInvoke());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_CONTROL, SyntaxColors.getIrControl());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_OPCODE, SyntaxColors.getIrBinaryOp());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_TYPE, SyntaxColors.getIrType());
        CodeColors.set(scheme, LlvmTokenMaker.TOKEN_PREDICATE, SyntaxColors.getIrOperator());
    }

    @Override
    protected void startLoading()
    {
        loadText("Lowering to LLVM IR...", load ->
        {
            SSA ssa = new SSA(classEntry.getClassFile().getConstPool());
            return ClassListing.of(classEntry, ";", load, method -> new LLVMFormatter(method, ssa).format());
        });
    }
}
