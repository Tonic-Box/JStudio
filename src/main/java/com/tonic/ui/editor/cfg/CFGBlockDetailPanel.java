package com.tonic.ui.editor.cfg;

import com.tonic.yabr.analysis.instruction.Instruction;
import com.tonic.yabr.analysis.ssa.cfg.IRBlock;
import com.tonic.yabr.analysis.ssa.ir.IRInstruction;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.editor.bytecode.BytecodeTokenMaker;
import com.tonic.ui.editor.ir.IRTokenMaker;
import com.tonic.ui.editor.view.CodeArea;
import com.tonic.ui.editor.view.CodeColors;
import com.tonic.ui.theme.JStudioTheme;

import org.fife.ui.rsyntaxtextarea.AbstractTokenMakerFactory;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.TokenMakerFactory;
import org.fife.ui.rtextarea.RTextScrollPane;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import java.awt.BorderLayout;
import java.awt.Font;

/** The panel showing a selected control flow block's bytecode or IR. */
public class CFGBlockDetailPanel extends ThemedJPanel
{

    private static final String SYNTAX_STYLE_BYTECODE = "text/bytecode";
    private static final String SYNTAX_STYLE_IR = "text/ir";

    static
    {
        AbstractTokenMakerFactory atmf = (AbstractTokenMakerFactory) TokenMakerFactory.getDefaultInstance();
        atmf.putMapping(SYNTAX_STYLE_BYTECODE, "com.tonic.ui.editor.bytecode.BytecodeTokenMaker");
        atmf.putMapping(SYNTAX_STYLE_IR, "com.tonic.ui.editor.ir.IRTokenMaker");
    }

    private final RSyntaxTextArea textArea;
    private final JLabel headerLabel;

    private boolean currentShowIR = false;

    /** Creates an empty panel. */
    public CFGBlockDetailPanel()
    {
        super(BackgroundStyle.TERTIARY, new BorderLayout());

        headerLabel = new JLabel();
        headerLabel.setFont(JStudioTheme.getUIFont(12).deriveFont(Font.BOLD));
        headerLabel.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(headerLabel, BorderLayout.NORTH);

        textArea = new CodeArea();
        textArea.setSyntaxEditingStyle(SYNTAX_STYLE_BYTECODE);
        textArea.setEditable(false);
        textArea.setAntiAliasingEnabled(true);
        textArea.setFont(JStudioTheme.getCodeFont(12));
        textArea.setCodeFoldingEnabled(false);
        textArea.setBracketMatchingEnabled(false);
        CodeColors.apply(textArea);
        BytecodeTokenMaker.color(textArea.getSyntaxScheme());

        RTextScrollPane scrollPane = new RTextScrollPane(textArea);
        scrollPane.setLineNumbersEnabled(true);
        scrollPane.setBorder(BorderFactory.createEmptyBorder());
        CodeColors.apply(scrollPane);

        add(scrollPane, BorderLayout.CENTER);
    }

    /**
     * Shows a block's header and its bytecode or IR, whichever the vertex was built for.
     *
     * @param vertex the selected block vertex
     */
    public void showBlock(CFGBlockVertex vertex)
    {
        CFGBlock block = vertex.getBlock();
        boolean showIR = vertex.isShowIR();

        headerLabel.setText(String.format("Block %d (offset: %d - %d)", block.getId(), block.getStartOffset(), block.getEndOffset()));

        if (showIR != currentShowIR)
        {
            currentShowIR = showIR;
            textArea.setSyntaxEditingStyle(showIR ? SYNTAX_STYLE_IR : SYNTAX_STYLE_BYTECODE);
            if (showIR)
            {
                IRTokenMaker.color(textArea.getSyntaxScheme());
            }
            else
            {
                BytecodeTokenMaker.color(textArea.getSyntaxScheme());
            }
        }

        String content;
        if (showIR)
        {
            content = generateIRContent(vertex);
        }
        else
        {
            content = generateBytecodeContent(vertex);
        }

        textArea.setText(content);
        textArea.setCaretPosition(0);
    }

    private String generateBytecodeContent(CFGBlockVertex vertex)
    {
        StringBuilder sb = new StringBuilder();
        CFGBlock block = vertex.getBlock();

        if (block.isExceptionHandler())
        {
            sb.append("// Exception handler: catch (").append(block.getHandlerType()).append(")\n\n");
        }

        if (block.getStartOffset() == 0)
        {
            sb.append("// Entry block\n\n");
        }

        for (Instruction instr : block.getInstructions())
        {
            sb.append(String.format("%04d: %s\n", instr.getOffset(), instr));
        }

        return sb.toString();
    }

    private String generateIRContent(CFGBlockVertex vertex)
    {
        StringBuilder sb = new StringBuilder();
        CFGBlock block = vertex.getBlock();

        if (block.isExceptionHandler())
        {
            sb.append("// Exception handler: catch (").append(block.getHandlerType()).append(")\n\n");
        }

        if (block.getStartOffset() == 0)
        {
            sb.append("// Entry block\n\n");
        }

        IRBlock irBlock = vertex.getIrBlock();
        if (irBlock == null)
        {
            sb.append("// No IR available for this block\n");
            return sb.toString();
        }

        sb.append("BLOCK ").append(irBlock.getId()).append(":\n");

        for (IRInstruction phi : irBlock.getPhiInstructions())
        {
            sb.append("  ").append(phi.toString()).append("\n");
        }

        for (IRInstruction instr : irBlock.getInstructions())
        {
            sb.append("  ").append(instr.toString()).append("\n");
        }

        return sb.toString();
    }
}
