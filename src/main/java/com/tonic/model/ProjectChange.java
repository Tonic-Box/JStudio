package com.tonic.model;

import lombok.Getter;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** What was done to a project's classes and resources since the last time it was asked, with classes given by their internal names after the change. */
@Getter
public final class ProjectChange
{

    private final Set<String> addedClasses;
    private final Set<String> changedClasses;

    /** The classes that were not touched themselves but show one that was inside their source. */
    private final Set<String> enclosingClasses;
    private final Set<String> removedClasses;

    /** What the renamed classes and members are called now. */
    private final Renames renames;
    private final Set<String> addedResources;
    private final Set<String> removedResources;

    /** Whether any class may have changed, as after a rename that reaches every reference. */
    private final boolean everyClass;

    private ProjectChange(Recorder recorder)
    {
        this.addedClasses = Collections.unmodifiableSet(new LinkedHashSet<>(recorder.addedClasses));
        this.changedClasses = Collections.unmodifiableSet(new LinkedHashSet<>(recorder.changedClasses));
        this.enclosingClasses = Collections.unmodifiableSet(new LinkedHashSet<>(recorder.enclosingClasses));
        this.removedClasses = Collections.unmodifiableSet(new LinkedHashSet<>(recorder.removedClasses));
        this.renames = recorder.renames;
        this.addedResources = Collections.unmodifiableSet(new LinkedHashSet<>(recorder.addedResources));
        this.removedResources = Collections.unmodifiableSet(new LinkedHashSet<>(recorder.removedResources));
        this.everyClass = recorder.everyClass;
    }

    /**
     * Reports whether nothing was changed.
     *
     * @return true when no class or resource was touched
     */
    public boolean isEmpty()
    {
        return !everyClass && addedClasses.isEmpty() && changedClasses.isEmpty() && removedClasses.isEmpty() && renames.isEmpty() && addedResources.isEmpty() && removedResources.isEmpty();
    }

    /**
     * Reports whether a class may read differently now, because it was changed itself, shows a changed class inside its source or may refer to one that is gone or named differently.
     *
     * @param className the internal name the class has now
     * @return true when the class has to be shown again
     */
    public boolean affects(String className)
    {
        return everyClass || !removedClasses.isEmpty() || !renames.isEmpty() || changedClasses.contains(className) || enclosingClasses.contains(className);
    }

    static final class Recorder
    {

        private final Set<String> addedClasses = new LinkedHashSet<>();
        private final Set<String> changedClasses = new LinkedHashSet<>();
        private final Set<String> enclosingClasses = new LinkedHashSet<>();
        private final Set<String> removedClasses = new LinkedHashSet<>();
        private Renames renames = Renames.NONE;

        /** The name each renamed class had at the start, by the one it has now. */
        private Map<String, String> originalNames = Map.of();
        private final Set<String> addedResources = new LinkedHashSet<>();
        private final Set<String> removedResources = new LinkedHashSet<>();
        private boolean everyClass;

        synchronized void classAdded(String name)
        {
            if (removedClasses.remove(name))
            {
                changedClasses.add(name);
                return;
            }
            addedClasses.add(name);
        }

        synchronized void classChanged(String name)
        {
            if (!addedClasses.contains(name))
            {
                changedClasses.add(name);
            }
        }

        synchronized void enclosingClassAffected(String name)
        {
            enclosingClasses.add(name);
        }

        synchronized void classRemoved(String name)
        {
            changedClasses.remove(name);
            if (addedClasses.remove(name))
            {
                return;
            }
            removedClasses.add(originalNames.getOrDefault(name, name));
        }

        synchronized void renamed(Renames since)
        {
            follow(addedClasses, since);
            follow(changedClasses, since);
            since.getClasses().values().forEach(this::classChanged);
            renames = renames.then(since);
            originalNames = renames.reversed().getClasses();
        }

        private static void follow(Set<String> names, Renames since)
        {
            List<String> now = names.stream().map(since::classAfter).collect(Collectors.toList());
            names.clear();
            names.addAll(now);
        }

        synchronized void everyClassChanged()
        {
            everyClass = true;
        }

        synchronized void resourceAdded(String path)
        {
            addedResources.add(path);
        }

        synchronized void resourceRemoved(String path)
        {
            if (!addedResources.remove(path))
            {
                removedResources.add(path);
            }
        }

        synchronized ProjectChange take()
        {
            ProjectChange change = new ProjectChange(this);
            addedClasses.clear();
            changedClasses.clear();
            enclosingClasses.clear();
            removedClasses.clear();
            renames = Renames.NONE;
            originalNames = Map.of();
            addedResources.clear();
            removedResources.clear();
            everyClass = false;
            return change;
        }
    }
}
