package com.tonic.service.debug;

import com.tonic.event.EventBus;
import com.tonic.event.events.BreakpointsChangedEvent;
import com.tonic.model.Breakpoint;
import com.tonic.model.BreakpointStore;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.CodePlace;
import com.tonic.model.MemberName;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectChange;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectDatabaseService;
import com.tonic.yabr.analysis.CodeWriter;
import com.tonic.yabr.analysis.instruction.Instruction;
import lombok.Getter;

import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/** The breakpoints of the open project. They are saved with it, move with the code they are in and hold for every debugged program. */
public final class BreakpointService
{
    private static final BreakpointService INSTANCE = new BreakpointService();

    /** Whether programs run past every breakpoint for now. */
    @Getter
    private volatile boolean muted;

    private BreakpointService()
    {
    }

    /**
     * Returns the shared instance.
     *
     * @return the service
     */
    public static BreakpointService getInstance()
    {
        return INSTANCE;
    }

    private static BreakpointStore store()
    {
        return ProjectDatabaseService.getInstance().hasDatabase() ? ProjectDatabaseService.getInstance().getDatabase().getBreakpoints() : null;
    }

    /**
     * Lists the breakpoints.
     *
     * @return the breakpoints in the order they were set
     */
    public List<Breakpoint> getAll()
    {
        BreakpointStore store = store();
        return store == null ? List.of() : store.getAll();
    }

    /**
     * Lists the instructions where a program stops now.
     *
     * @return the places of the enabled breakpoints, or none while they are muted
     */
    public List<CodePlace> getActive()
    {
        return muted ? List.of() : getAll().stream().filter(Breakpoint::isEnabled).map(Breakpoint::getPlace).collect(Collectors.toList());
    }

    /**
     * Finds the breakpoint at an instruction.
     *
     * @param place the instruction
     * @return its breakpoint, or null when there is none
     */
    public Breakpoint get(CodePlace place)
    {
        BreakpointStore store = store();
        return store == null ? null : store.get(place);
    }

    /**
     * Sets a breakpoint at an instruction, or removes the one that is there.
     *
     * @param place the instruction
     */
    public void toggle(CodePlace place)
    {
        change(store ->
        {
            if (store.get(place) == null)
            {
                store.put(new Breakpoint(place, true));
            }
            else
            {
                store.remove(place);
            }
        });
    }

    /**
     * Turns a breakpoint on or off.
     *
     * @param place the instruction it is at
     * @param enabled whether programs stop there
     */
    public void setEnabled(CodePlace place, boolean enabled)
    {
        change(store ->
        {
            if (store.get(place) != null)
            {
                store.put(new Breakpoint(place, enabled));
            }
        });
    }

    /**
     * Removes a breakpoint.
     *
     * @param place the instruction it is at
     */
    public void remove(CodePlace place)
    {
        change(store -> store.remove(place));
    }

    /** Removes every breakpoint. */
    public void clear()
    {
        change(store -> store.setAll(List.of()));
    }

    private void change(Consumer<BreakpointStore> change)
    {
        BreakpointStore store = store();
        if (store == null)
        {
            return;
        }
        List<Breakpoint> before = store.getAll();
        change.accept(store);
        if (!store.getAll().equals(before))
        {
            ProjectDatabaseService.getInstance().markDirty();
            announce();
        }
    }

    /**
     * Lets programs run past every breakpoint, or stop at them again.
     *
     * @param value whether to ignore the breakpoints
     */
    public void setMuted(boolean value)
    {
        muted = value;
        announce();
    }

    private void announce()
    {
        DebugService.getInstance().breakpointsChanged();
        EventBus.getInstance().post(new BreakpointsChangedEvent(this));
    }

    /**
     * Keeps the breakpoints of edited classes at an instruction. Renames are followed by the project file itself.
     *
     * @param project the edited project
     * @param change what was edited
     */
    public void follow(ProjectModel project, ProjectChange change)
    {
        BreakpointStore store = store();
        if (store == null)
        {
            return;
        }
        if (store.move(place -> isEdited(change, place) ? nearest(project, place) : place) || !change.getRenames().isEmpty())
        {
            announce();
        }
    }

    private static boolean isEdited(ProjectChange change, CodePlace place)
    {
        String owner = place.getMethod().getOwner();
        return change.isEveryClass() || change.getChangedClasses().contains(owner) || change.getRemovedClasses().contains(owner);
    }

    private static CodePlace nearest(ProjectModel project, CodePlace place)
    {
        MemberName name = place.getMethod();
        ClassEntryModel owner = project.getClass(name.getOwner());
        MethodEntryModel method = owner == null ? null : owner.getMethod(name.getName(), name.getDescriptor());
        if (method == null || method.getMethodEntry().getCodeAttribute() == null)
        {
            return null;
        }
        int offset = 0;
        for (Instruction instruction : new CodeWriter(method.getMethodEntry()).getInstructionList())
        {
            if (instruction.getOffset() <= place.getOffset())
            {
                offset = instruction.getOffset();
            }
        }
        return new CodePlace(name, offset);
    }
}
