package com.tonic.ui.editor.ast;

import com.tonic.ui.theme.Icons;
import com.tonic.ui.theme.JStudioTheme;
import com.tonic.ui.theme.SyntaxColors;
import com.tonic.util.Html;

import javax.swing.Icon;
import javax.swing.JTree;
import javax.swing.tree.DefaultMutableTreeNode;
import javax.swing.tree.DefaultTreeCellRenderer;
import java.awt.Component;

/** The AST tree's cell renderer; draws each node with its icon and theme colours. */
public class ASTTreeCellRenderer extends DefaultTreeCellRenderer
{

    /** Creates a transparent renderer. */
    public ASTTreeCellRenderer()
    {
        setOpaque(false);
    }

    @Override
    public Component getTreeCellRendererComponent(JTree tree, Object value, boolean selected, boolean expanded, boolean leaf, int row, boolean hasFocus)
    {
        super.getTreeCellRendererComponent(tree, value, selected, expanded, leaf, row, hasFocus);

        setBackgroundNonSelectionColor(JStudioTheme.getBgTertiary());
        setBackgroundSelectionColor(JStudioTheme.getSelection());
        setTextNonSelectionColor(JStudioTheme.getTextPrimary());
        setTextSelectionColor(JStudioTheme.getTextPrimary());
        setBorderSelectionColor(null);

        if (value instanceof ASTTreeNode)
        {
            ASTTreeNode node = (ASTTreeNode) value;
            setText(formatASTNode(node));
            Icon icon = node.getIcon();
            if (icon != null)
            {
                setIcon(icon);
            }
        }
        else if (value instanceof MethodRootNode)
        {
            MethodRootNode method = (MethodRootNode) value;
            setText(formatMethodNode(method));
            setIcon(method.getIcon());
        }
        else if (value instanceof DefaultMutableTreeNode)
        {
            DefaultMutableTreeNode node = (DefaultMutableTreeNode) value;
            Object userObject = node.getUserObject();
            if (userObject instanceof String)
            {
                setText(formatClassRoot((String) userObject));
                setIcon(Icons.getIcon("class", 14));
            }
        }

        return this;
    }

    private String formatASTNode(ASTTreeNode node)
    {
        StringBuilder html = new StringBuilder("<html>");

        String propName = node.getPropertyName();
        if (propName != null && !propName.isEmpty())
        {
            html.append("<font color='").append(Html.color(SyntaxColors.getIrValue())).append("'>");
            html.append(Html.escape(propName));
            html.append("</font>: ");
        }

        html.append("<b><font color='").append(Html.color(SyntaxColors.getJavaKeyword())).append("'>");
        html.append(Html.escape(node.getNodeTypeName()));
        html.append("</font></b>");

        String details = node.getNodeDetails();
        if (details != null && !details.isEmpty())
        {
            html.append("<font color='").append(Html.color(SyntaxColors.getJavaString())).append("'>");
            html.append("(").append(Html.escape(details)).append(")");
            html.append("</font>");
        }

        String type = node.getTypeAnnotation();
        if (type != null && !type.isEmpty())
        {
            html.append(" <font color='").append(Html.color(SyntaxColors.getJavaType())).append("'>");
            html.append(": ").append(Html.escape(type));
            html.append("</font>");
        }

        html.append("</html>");
        return html.toString();
    }

    private String formatMethodNode(MethodRootNode method)
    {
        StringBuilder html = new StringBuilder("<html>");
        html.append("<b><font color='").append(Html.color(JStudioTheme.getAccent())).append("'>");
        html.append(Html.escape(method.getDisplayText()));
        html.append("</font></b>");

        if (!method.hasBody())
        {
            html.append(" <font color='").append(Html.color(JStudioTheme.getTextSecondary())).append("'>");
            html.append("(no body)");
            html.append("</font>");
        }

        html.append("</html>");
        return html.toString();
    }

    private String formatClassRoot(String className)
    {
        return "<html>" + "<b><font color='" + Html.color(SyntaxColors.getJavaType()) + "'>" +
                Html.escape(className) +
                "</font></b>" +
                "</html>";
    }
}
