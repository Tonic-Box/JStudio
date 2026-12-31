package com.tonic.ui.editor.ast;

import com.tonic.yabr.analysis.source.ast.ASTPrinter;
import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.analysis.source.decompile.BodyNormalizer;
import com.tonic.yabr.analysis.source.decompile.DecompilerConfig;
import com.tonic.model.ClassEntryModel;
import com.tonic.ui.core.component.BigTree;
import com.tonic.ui.core.component.Load;
import com.tonic.ui.editor.view.AbstractTextView;
import com.tonic.ui.editor.view.CodeColors;
import com.tonic.ui.editor.view.ClassListing;
import com.tonic.ui.theme.*;

import lombok.Getter;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.SyntaxScheme;
import org.fife.ui.rsyntaxtextarea.Token;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

/** The AST view of a class: each method is recovered to source AST and shown as a text dump or a browsable tree. */
public class ASTView extends AbstractTextView
{

    private static final String SYNTAX_STYLE = "text/ast";
    private static final String TEXT_VIEW = "TEXT";
    private static final String TREE_VIEW = "TREE";

    static
    {
        registerSyntax(SYNTAX_STYLE, ASTTokenMaker.class);
    }

    private final ClassEntryModel classEntry;

    private final BigTree astTree;

    private final JPanel contentPanel;
    private final CardLayout cardLayout;

    private final JButton expandAll = new JButton("Expand All");
    private final JButton collapseAll = new JButton("Collapse All");

    @Getter
    private boolean showingTreeView = false;

    /**
     * Creates the view, starting on the text dump; content loads on refresh.
     *
     * @param classEntry the class to show
     */
    public ASTView(ClassEntryModel classEntry)
    {
        super(SYNTAX_STYLE);
        colorTokens(textArea.getSyntaxScheme());
        this.classEntry = classEntry;

        add(createToolbar(), BorderLayout.NORTH);

        astTree = new BigTree(new ASTTreeModel(classEntry.getClassName(), List.of()));
        astTree.setCellRenderer(new ASTTreeCellRenderer());
        astTree.setBackground(JStudioTheme.getBgTertiary());
        astTree.setRowHeight(20);
        astTree.setRootVisible(true);
        astTree.setShowsRootHandles(true);

        JScrollPane treeScrollPane = new JScrollPane(astTree);
        treeScrollPane.setBorder(BorderFactory.createEmptyBorder());

        cardLayout = new CardLayout();
        contentPanel = new JPanel(cardLayout);
        contentPanel.add(scrollPane, TEXT_VIEW);
        contentPanel.add(treeScrollPane, TREE_VIEW);

        add(loadingOverlay.over(contentPanel), BorderLayout.CENTER);

        updateToolbarState();
    }

    private JToolBar createToolbar()
    {
        JToolBar tb = new JToolBar();
        tb.setFloatable(false);
        tb.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, JStudioTheme.getBorder()));

        ButtonGroup viewGroup = new ButtonGroup();

        JToggleButton textBtn = new JToggleButton("Text");
        style(textBtn);
        textBtn.setSelected(true);
        textBtn.addActionListener(e -> switchToView(TEXT_VIEW));
        viewGroup.add(textBtn);
        tb.add(textBtn);

        JToggleButton treeBtn = new JToggleButton("Tree");
        style(treeBtn);
        treeBtn.addActionListener(e -> switchToView(TREE_VIEW));
        viewGroup.add(treeBtn);
        tb.add(treeBtn);

        tb.addSeparator();

        style(expandAll);
        expandAll.addActionListener(e -> astTree.expandAll());
        tb.add(expandAll);

        style(collapseAll);
        collapseAll.addActionListener(e -> astTree.collapseAll());
        tb.add(collapseAll);

        return tb;
    }

    private static void style(AbstractButton btn)
    {
        btn.setFocusPainted(false);
        btn.setBackground(JStudioTheme.getBgSecondary());
        btn.setForeground(JStudioTheme.getTextPrimary());
        btn.setBorder(ThemeStyles.themedInputBorder(4, 8, 4, 8));
        btn.setFont(JStudioTheme.getCodeFont(11));
    }

    private void switchToView(String viewName)
    {
        showingTreeView = TREE_VIEW.equals(viewName);
        cardLayout.show(contentPanel, viewName);
        updateToolbarState();
    }

    private void updateToolbarState()
    {
        expandAll.setEnabled(showingTreeView);
        collapseAll.setEnabled(showingTreeView);
    }

    private static void colorTokens(SyntaxScheme scheme)
    {
        CodeColors.set(scheme, Token.OPERATOR, JStudioTheme.getTextSecondary());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_COMMENT, JStudioTheme.getTextSecondary());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_DIVIDER, JStudioTheme.getAccentSecondary());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_HEADER, JStudioTheme.getAccent());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_NODE, SyntaxColors.getJavaKeyword());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_EXPR_NODE, SyntaxColors.getJavaMethod());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_TYPE_NODE, SyntaxColors.getJavaType());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_LABEL, SyntaxColors.getIrValue());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_STRING, SyntaxColors.getJavaString());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_NUMBER, SyntaxColors.getJavaNumber());
        CodeColors.set(scheme, ASTTokenMaker.TOKEN_KEYWORD, SyntaxColors.getJavaKeyword());
        CodeColors.set(scheme, Token.LITERAL_CHAR, SyntaxColors.getJavaString());
    }

    @Override
    protected void startLoading()
    {
        load("Decompiling to AST...", this::recover, recovered ->
        {
            showDocument(recovered.document);
            astTree.show(recovered.tree, node -> false);
        });
    }

    private Recovered recover(Load load)
    {
        BodyNormalizer source = new BodyNormalizer(classEntry.getClassFile(), DecompilerConfig.defaults());
        List<ASTTreeModel.MethodASTEntry> bodies = new ArrayList<>();
        String text = ClassListing.of(classEntry, "//", load, method ->
        {
            BlockStmt body = method.getCodeAttribute() == null ? null : source.recover(method);
            bodies.add(new ASTTreeModel.MethodASTEntry(method, body));
            return "\n" + (body == null ? ClassListing.NO_CODE : ASTPrinter.format(body));
        });
        return new Recovered(createDocument(text), new ASTTreeModel(classEntry.getClassName(), bodies));
    }

    @Override
    public void setFontSize(int size)
    {
        textArea.setFont(JStudioTheme.getCodeFont(size));
        astTree.setRowHeight(size + 8);
    }

    /** The syntax trees of a class, as text and as a tree. */
    private static final class Recovered
    {

        private final RSyntaxDocument document;
        private final ASTTreeModel tree;

        private Recovered(RSyntaxDocument document, ASTTreeModel tree)
        {
            this.document = document;
            this.tree = tree;
        }
    }
}
