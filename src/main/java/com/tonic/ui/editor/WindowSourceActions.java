package com.tonic.ui.editor;

import com.tonic.model.Symbol;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.ui.MainFrame;

final class WindowSourceActions implements SourceActions
{
    private final MainFrame window;

    WindowSourceActions(MainFrame window)
    {
        this.window = window;
    }

    @Override
    public void run(ClassEntryModel classEntry)
    {
        window.getProgramRuns().run(classEntry);
    }

    @Override
    public void analyze()
    {
        window.getCommands().run(window.getMainCommands().getAnalyzeCode());
    }

    @Override
    public void open(Symbol symbol)
    {
        window.getNavigation().open(symbol);
    }

    @Override
    public void goToImplementation(Symbol symbol)
    {
        window.getHierarchyActions().goToImplementation(symbol);
    }

    @Override
    public void showHierarchy(Symbol symbol)
    {
        window.getHierarchyActions().showTypes(symbol.getClassName());
    }

    @Override
    public void toggleTrace(Symbol symbol)
    {
        window.getLiveTools().getTraceActions().toggle(symbol);
    }

    @Override
    public void rename(ClassEntryModel classEntry)
    {
        window.getRenameActions().renameClass(classEntry);
    }

    @Override
    public void rename(MethodEntryModel method)
    {
        window.getRenameActions().renameMethod(method);
    }

    @Override
    public void rename(FieldEntryModel field)
    {
        window.getRenameActions().renameField(field);
    }
}
