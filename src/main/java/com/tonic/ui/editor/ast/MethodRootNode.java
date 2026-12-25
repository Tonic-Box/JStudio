package com.tonic.ui.editor.ast;

import com.tonic.yabr.analysis.source.ast.stmt.BlockStmt;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.ui.theme.Icons;
import lombok.Getter;

import javax.swing.Icon;
import javax.swing.tree.DefaultMutableTreeNode;

/** The tree node for one method; its only child is the method's recovered body, if any. */
public class MethodRootNode extends DefaultMutableTreeNode
{

    @Getter
    private final String methodName;
    @Getter
    private final String methodDesc;
    private final int accessFlags;
    @Getter
    private final BlockStmt body;

    /**
     * Creates the node, adding the body as a child when present.
     *
     * @param method the method
     * @param body the recovered body, or null when it could not be recovered
     */
    public MethodRootNode(MethodEntry method, BlockStmt body)
    {
        super(method.getName() + method.getDesc());
        this.methodName = method.getName();
        this.methodDesc = method.getDesc();
        this.accessFlags = method.getAccess();
        this.body = body;

        if (body != null)
        {
            add(ASTTreeNode.createNodeFor(body, null));
        }
    }

    /**
     * Tells whether the method's body was recovered.
     *
     * @return true when a body is present
     */
    public boolean hasBody()
    {
        return body != null;
    }

    /**
     * Builds the label from the access modifiers, name and a Java-style rendering of the descriptor.
     *
     * @return the label text
     */
    public String getDisplayText()
    {
        return formatAccessFlags() +
                methodName +
                formatMethodDesc();
    }

    private String formatAccessFlags()
    {
        StringBuilder sb = new StringBuilder();
        if ((accessFlags & 0x0001) != 0) sb.append("public ");
        if ((accessFlags & 0x0002) != 0) sb.append("private ");
        if ((accessFlags & 0x0004) != 0) sb.append("protected ");
        if ((accessFlags & 0x0008) != 0) sb.append("static ");
        if ((accessFlags & 0x0010) != 0) sb.append("final ");
        if ((accessFlags & 0x0020) != 0) sb.append("synchronized ");
        if ((accessFlags & 0x0100) != 0) sb.append("native ");
        if ((accessFlags & 0x0400) != 0) sb.append("abstract ");
        return sb.toString();
    }

    private String formatMethodDesc()
    {
        String desc = methodDesc;
        StringBuilder sb = new StringBuilder("(");

        int idx = 1;
        int argCount = 0;
        while (desc.charAt(idx) != ')')
        {
            if (argCount > 0) sb.append(", ");
            idx = appendType(desc, idx, sb);
            argCount++;
        }
        sb.append(")");

        idx++;
        sb.append(" : ");
        appendType(desc, idx, sb);

        return sb.toString();
    }

    private int appendType(String desc, int idx, StringBuilder sb)
    {
        int arrayDim = 0;
        while (desc.charAt(idx) == '[')
        {
            arrayDim++;
            idx++;
        }

        char c = desc.charAt(idx);
        switch (c)
        {
            case 'B':
                sb.append("byte");
                idx++;
                break;
            case 'C':
                sb.append("char");
                idx++;
                break;
            case 'D':
                sb.append("double");
                idx++;
                break;
            case 'F':
                sb.append("float");
                idx++;
                break;
            case 'I':
                sb.append("int");
                idx++;
                break;
            case 'J':
                sb.append("long");
                idx++;
                break;
            case 'S':
                sb.append("short");
                idx++;
                break;
            case 'Z':
                sb.append("boolean");
                idx++;
                break;
            case 'V':
                sb.append("void");
                idx++;
                break;
            case 'L':
                int end = desc.indexOf(';', idx);
                String className = desc.substring(idx + 1, end);
                int lastSlash = className.lastIndexOf('/');
                sb.append(lastSlash >= 0 ? className.substring(lastSlash + 1) : className);
                idx = end + 1;
                break;
            default:
                sb.append("?");
                idx++;
        }

        sb.append("[]".repeat(Math.max(0, arrayDim)));

        return idx;
    }

    /**
     * Picks the method icon for the visibility.
     *
     * @return the private, protected, public or package method icon
     */
    public Icon getIcon()
    {
        if ((accessFlags & 0x0002) != 0)
        {
            return Icons.getIcon("method_private", 14);
        }
        if ((accessFlags & 0x0004) != 0)
        {
            return Icons.getIcon("method_protected", 14);
        }
        if ((accessFlags & 0x0001) != 0)
        {
            return Icons.getIcon("method_public", 14);
        }
        return Icons.getIcon("method_package", 14);
    }

    @Override
    public String toString()
    {
        return getDisplayText();
    }
}
