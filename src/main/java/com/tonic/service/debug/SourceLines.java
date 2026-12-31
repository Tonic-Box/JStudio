package com.tonic.service.debug;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ClassSource;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberLines;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.ClassSources;

import java.util.NavigableMap;

/** Finds the source lines of code without a window that shows them. */
public final class SourceLines
{
    private SourceLines()
    {
    }

    /**
     * Finds the lines of a method, for which its class is decompiled unless it was before.
     *
     * @param project the project
     * @param place an instruction of the method
     * @return the lines, or null when the project has no source of the method
     */
    public static StatementLines around(ProjectModel project, CodePlace place)
    {
        MemberName name = place.getMethod();
        ClassEntryModel owner = project.isUserClass(name.getOwner()) ? project.getClass(name.getOwner()) : null;
        MethodEntryModel method = owner == null ? null : owner.getMethod(name.getName(), name.getDescriptor());
        if (method == null || method.getMethodEntry().getCodeAttribute() == null)
        {
            return null;
        }
        MemberLines lines = linesIn(project, owner);
        NavigableMap<Integer, Integer> code = lines.getCode().get(name.getName() + name.getDescriptor());
        return code == null || code.isEmpty() ? null : new StatementLines(method.getMethodEntry(), code);
    }

    private static MemberLines linesIn(ProjectModel project, ClassEntryModel owner)
    {
        for (ClassEntryModel around = owner; around != null; around = project.getClass(around.getEnclosingClassName()))
        {
            ClassSource written = around.getSource();
            MemberLines lines = written == null ? null : written.getLines().of(around.getClassName(), owner.getClassName());
            if (lines != null)
            {
                return lines;
            }
        }
        return ClassSources.of(owner).getLines();
    }
}
