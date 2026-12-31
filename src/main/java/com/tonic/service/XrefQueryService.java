package com.tonic.service;

import com.tonic.yabr.analysis.xref.Xref;
import com.tonic.yabr.analysis.xref.XrefDatabase;
import com.tonic.event.events.FindUsagesEvent;
import com.tonic.model.ProjectModel;

import java.util.ArrayList;
import java.util.List;

/** Finds the usages of a class or member in the user's classes, so that Find Usages and the usage counts agree. */
public final class XrefQueryService
{

    private XrefQueryService()
    {
    }

    /**
     * Lists the references to a class, method or field made from methods of user classes; a class query leaves out references to its members.
     *
     * @param project the project
     * @param database its references
     * @param targetType whether the target is a class, method or field
     * @param className the target class's internal name, with slashes
     * @param memberName the method or field name; unused for a class
     * @param memberDescriptor the method or field descriptor; unused for a class
     * @return the references
     */
    public static List<Xref> getUsages(ProjectModel project, XrefDatabase database, FindUsagesEvent.TargetType targetType, String className, String memberName, String memberDescriptor)
    {
        List<Xref> results;
        switch (targetType)
        {
            case METHOD:
                results = database.getRefsToMethod(className, memberName, memberDescriptor);
                break;
            case FIELD:
                results = database.getRefsToField(className, memberName, memberDescriptor);
                break;
            case CLASS:
            default:
                results = database.getRefsToClass(className);
                break;
        }

        boolean classQuery = targetType == FindUsagesEvent.TargetType.CLASS;
        List<Xref> filtered = new ArrayList<>();
        for (Xref xref : results)
        {
            if (!project.isUserClass(xref.getSourceClass()) || xref.getSourceMethod() == null)
            {
                continue;
            }
            if (classQuery && xref.getTargetMember() != null)
            {
                continue;
            }
            filtered.add(xref);
        }
        return filtered;
    }
}
