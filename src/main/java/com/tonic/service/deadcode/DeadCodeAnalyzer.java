package com.tonic.service.deadcode;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.LibraryOverrides;
import com.tonic.util.AccessFlags;
import com.tonic.yabr.analysis.common.MethodReference;
import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.FieldEntry;
import com.tonic.yabr.parser.MethodEntry;

import java.util.List;
import java.util.function.Consumer;

/** Whole-project reachability analysis that finds dead classes, methods and fields; what can go leaves the rest linking and running, but members reached by reflection alone are not seen. */
public final class DeadCodeAnalyzer
{

    private final ProjectModel project;
    private final DeadCodeConfig config;
    private final LibraryOverrides libraryOverrides;
    private Consumer<String> progress = m ->
    {
    };

    /**
     * Creates an analyzer over a project.
     *
     * @param project the project to analyze
     * @param config the entry-point, keep and skip settings
     */
    public DeadCodeAnalyzer(ProjectModel project, DeadCodeConfig config)
    {
        this.project = project;
        this.config = config;
        this.libraryOverrides = new LibraryOverrides(project);
    }

    /**
     * Sets the listener told of each analysis phase; it is called on the analysis thread.
     *
     * @param listener receives each phase's description, or null for none
     */
    public void setProgressListener(Consumer<String> listener)
    {
        this.progress = listener != null ? listener : m ->
        {
        };
    }

    /**
     * Runs the analysis; builds the call graph and the cross-references, so call it off the EDT.
     *
     * @return the dead classes, methods and fields found
     */
    public DeadCodeReport analyze()
    {
        progress.accept("Building call graph...");
        project.callGraph();
        progress.accept("Building cross-references...");
        project.xrefDatabase();

        progress.accept("Finding dead code...");
        LiveCode live = new LiveCode(project);
        for (ClassEntryModel entry : project.getUserClasses())
        {
            markEntryPoints(live, entry.getClassFile());
        }
        live.follow();

        DeadCodeReport report = new DeadCodeReport();
        for (ClassEntryModel entry : project.getUserClasses())
        {
            if (!config.skipClasses().contains(entry.getClassName()))
            {
                addDead(report, live, entry.getClassFile());
            }
        }
        return report;
    }

    private void markEntryPoints(LiveCode live, ClassFile classFile)
    {
        boolean leftAlone = config.skipClasses().contains(classFile.getClassName());
        if (leftAlone)
        {
            live.mark(classFile.getClassName());
        }
        for (MethodEntry method : classFile.getMethods())
        {
            if (leftAlone || isEntryPoint(classFile.getClassName(), method))
            {
                live.mark(method);
            }
        }
    }

    private boolean isEntryPoint(String owner, MethodEntry method)
    {
        String name = method.getName();
        String descriptor = method.getDesc();
        return name.equals("<clinit>")
                || (name.equals("main") && descriptor.equals("([Ljava/lang/String;)V") && AccessFlags.isStatic(method.getAccess()))
                || (config.isPublicAsEntryPoints() && AccessFlags.isPublic(method.getAccess()))
                || config.keeps(owner, name, descriptor)
                || libraryOverrides.overridesLibrary(owner, name, descriptor);
    }

    private void addDead(DeadCodeReport report, LiveCode live, ClassFile classFile)
    {
        String owner = classFile.getClassName();
        if (!live.isLive(owner))
        {
            report.getDeadClasses().add(DeadItem.ofClass(owner));
            return;
        }
        for (MethodEntry method : classFile.getMethods())
        {
            if (!live.isLive(method))
            {
                report.getDeadMethods().add(DeadItem.ofMethod(owner, method.getName(), method.getDesc()));
            }
        }
        for (FieldEntry field : classFile.getFields())
        {
            List<MethodReference> writers = live.writersOf(field);
            boolean needed = live.isRead(field) || isInlinableConstant(field) || config.keeps(owner, field.getName(), field.getDesc()) || writers.stream().anyMatch(writer -> config.skipClasses().contains(writer.getOwner()));
            if (!needed)
            {
                report.getDeadFields().add(DeadItem.ofField(owner, field.getName(), field.getDesc(), writers));
            }
        }
    }

    private static boolean isInlinableConstant(FieldEntry field)
    {
        String descriptor = field.getDesc();
        return AccessFlags.isStatic(field.getAccess()) && AccessFlags.isFinal(field.getAccess()) && (descriptor.length() == 1 || descriptor.equals("Ljava/lang/String;"));
    }
}
