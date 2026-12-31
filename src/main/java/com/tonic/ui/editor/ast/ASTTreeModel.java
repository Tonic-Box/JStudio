package com.tonic.ui.editor.ast;

import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.parser.MethodEntry;

import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeModel;
import java.util.List;

/** The tree model behind the AST view: one child per method under a root named for the class. */
public class ASTTreeModel extends DefaultTreeModel
{

    /**
     * Creates the tree with one node per method.
     *
     * @param className the label for the root
     * @param methods the methods to show, in order
     */
    public ASTTreeModel(String className, List<MethodASTEntry> methods)
    {
        super(createRoot(className, methods));
    }

    private static DefaultMutableTreeNode createRoot(String className, List<MethodASTEntry> methods)
    {
        DefaultMutableTreeNode root = new DefaultMutableTreeNode(className);
        for (MethodASTEntry entry : methods)
        {
            root.add(new MethodRootNode(entry.method(), entry.body()));
        }
        return root;
    }

    /** A method paired with its recovered body, the input to the tree. */
    public static class MethodASTEntry
    {
        private final MethodEntry method;
        private final BlockStmt body;

        /**
         * Creates an entry.
         *
         * @param method the method
         * @param body the recovered body, or null when it could not be recovered
         */
        public MethodASTEntry(MethodEntry method, BlockStmt body)
        {
            this.method = method;
            this.body = body;
        }

        /** @return the method */
        public MethodEntry method()
        {
            return method;
        }

        /** @return the recovered body, or null when it could not be recovered */
        public BlockStmt body()
        {
            return body;
        }
    }
}
