package com.tonic.ui.analysis;

import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.event.events.MethodSelectedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;

/** Opens the method a result was found in. */
public final class MethodLink
{

    private MethodLink()
    {
    }

    /**
     * Opens a method's class and goes to the method; does nothing when the project does not have the class.
     *
     * @param source the panel the result is shown in
     * @param project the project
     * @param className the internal name of the class, with slashes
     * @param methodName the method's name
     * @param descriptor the method's descriptor
     */
    public static void open(Object source, ProjectModel project, String className, String methodName, String descriptor)
    {
        ClassEntryModel owner = project.getClass(className);
        if (owner == null)
        {
            return;
        }
        EventBus.getInstance().post(new ClassSelectedEvent(source, owner));
        MethodEntryModel method = owner.getMethod(methodName, descriptor);
        if (method != null)
        {
            EventBus.getInstance().post(new MethodSelectedEvent(source, method));
        }
    }
}
