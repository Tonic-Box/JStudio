package com.tonic.ui.editor.view;

import java.awt.Font;
import java.awt.FontMetrics;
import java.util.IdentityHashMap;
import java.util.Map;
import org.fife.ui.rsyntaxtextarea.RSyntaxDocument;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextAreaUI;
import org.fife.ui.rsyntaxtextarea.SyntaxView;
import org.fife.ui.rtextarea.RTextAreaUI;

import javax.swing.text.Document;
import javax.swing.text.Element;
import javax.swing.text.View;

/** A text area that shows a document made by TextDocuments without measuring all of its lines on the event thread first, and that keeps its font when the look and feel changes. */
public class CodeArea extends RSyntaxTextArea
{

    private transient Map<FontMetrics, FontMetrics> measured;

    @Override
    public void setFont(Font font)
    {
        measured = null;
        super.setFont(font);
    }

    @Override
    public FontMetrics getFontMetricsForTokenType(int type)
    {
        FontMetrics metrics = super.getFontMetricsForTokenType(type);
        if (metrics == null)
        {
            return null;
        }
        if (measured == null)
        {
            measured = new IdentityHashMap<>();
        }
        return measured.computeIfAbsent(metrics, CachedFontMetrics::new);
    }

    @Override
    protected RTextAreaUI createRTextAreaUI()
    {
        return new RSyntaxTextAreaUI(this)
        {
            @Override
            protected void installDefaults()
            {
                Font chosen = getFont();
                super.installDefaults();
                if (chosen != null)
                {
                    setFont(chosen);
                }
            }

            @Override
            public View create(Element element)
            {
                String widest = TextDocuments.widestLineOf(element.getDocument());
                return widest == null || getLineWrap() ? super.create(element) : new MeasuredView(element, widest);
            }
        };
    }

    /** Takes its width from the one line that is known to be the widest. */
    private static final class MeasuredView extends SyntaxView
    {

        private final RSyntaxDocument widest;
        private boolean measuring;

        private MeasuredView(Element element, String widestLine)
        {
            super(element);
            widest = TextDocuments.create(widestLine, ((RSyntaxDocument) element.getDocument()).getSyntaxStyle());
        }

        @Override
        public void setParent(View parent)
        {
            super.setParent(parent);
            if (parent != null)
            {
                measuring = true;
                getPreferredSpan(X_AXIS);
                measuring = false;
            }
        }

        @Override
        public Document getDocument()
        {
            return measuring ? widest : super.getDocument();
        }

        @Override
        public Element getElement()
        {
            return measuring ? widest.getDefaultRootElement() : super.getElement();
        }
    }
}
