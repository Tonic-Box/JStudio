package com.tonic.ui.core.component;

import com.tonic.ui.core.constants.UIConstants;
import com.tonic.ui.theme.JStudioTheme;

import java.awt.Dimension;
import javax.swing.JTable;
import javax.swing.table.TableModel;

/** A table without a grid, in the code font and with the standard row height. */
public class ThemedJTable extends JTable
{

    /**
     * Creates a table.
     *
     * @param model the rows
     */
    public ThemedJTable(TableModel model)
    {
        super(model);
        setRowHeight(UIConstants.TABLE_ROW_HEIGHT);
        setShowGrid(false);
        setIntercellSpacing(new Dimension(0, 0));
        setFillsViewportHeight(true);
        setFont(JStudioTheme.getCodeFont(UIConstants.FONT_SIZE_CODE));
        getTableHeader().setFont(JStudioTheme.getUIFont(UIConstants.FONT_SIZE_CODE));
    }
}
