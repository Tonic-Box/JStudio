package com.tonic.ui.editor.source;

import com.tonic.event.EventBus;
import com.tonic.event.events.FindUsagesEvent;
import com.tonic.event.events.StatusMessageEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.LineSpan;
import com.tonic.model.MemberLines;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.service.XrefQueryService;
import com.tonic.yabr.analysis.xref.XrefDatabase;
import com.tonic.util.Settings;
import com.tonic.ui.core.component.LatestLoad;
import org.fife.ui.rsyntaxtextarea.RSyntaxTextArea;

import java.awt.Cursor;
import java.awt.Graphics2D;
import java.awt.event.InputEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

final class UsageLensController
{

    private final RSyntaxTextArea textArea;
    private final ClassEntryModel classEntry;
    private final Supplier<ShownSource> shownSource;
    private final Supplier<ProjectModel> projectModel;
    private final UsageLensOverlay lensOverlay = new UsageLensOverlay();
    private boolean enabled = Settings.getInstance().isUsageLensEnabled();
    private final LatestLoad counting = new LatestLoad();

    UsageLensController(RSyntaxTextArea textArea, ClassEntryModel classEntry, Supplier<ShownSource> shownSource, Supplier<ProjectModel> projectModel)
    {
        this.textArea = textArea;
        this.classEntry = classEntry;
        this.shownSource = shownSource;
        this.projectModel = projectModel;
        installMouseHandling();
    }

    void paint(Graphics2D g)
    {
        lensOverlay.paint(g, textArea);
    }

    void clear()
    {
        lensOverlay.clear();
    }

    void setEnabled(boolean enabled)
    {
        this.enabled = enabled;
        scheduleUpdate();
    }

    void scheduleUpdate()
    {
        ShownSource source = shownSource.get();
        ProjectModel project = projectModel.get();
        if (!enabled || source == null || project == null)
        {
            counting.cancel();
            lensOverlay.clear();
            textArea.repaint();
            return;
        }
        counting.run(load -> UsageLens.compute(source.getText().split("\n", -1), countUsages(project, source.getLines(), load::isCancelled)), entries ->
        {
            if (shownSource.get() == source)
            {
                lensOverlay.setEntries(entries);
                textArea.repaint();
            }
        });
    }

    private List<UsageLens.LensTarget> countUsages(ProjectModel project, MemberLines lines, BooleanSupplier outdated)
    {
        if (!project.isXrefDatabaseReady())
        {
            EventBus.getInstance().post(new StatusMessageEvent(this, "Building cross-reference database..."));
            project.xrefDatabase();
            EventBus.getInstance().post(new StatusMessageEvent(this, "Cross-reference database ready."));
        }
        XrefDatabase database = project.xrefDatabase();
        List<UsageLens.LensTarget> targets = new ArrayList<>();
        if (lines.getDeclaration() != null)
        {
            addTarget(project, database, FindUsagesEvent.TargetType.CLASS, classEntry.getClassName(), null, lines.getDeclaration(), targets);
        }
        for (MethodEntryModel method : classEntry.getMethods())
        {
            if (outdated.getAsBoolean())
            {
                throw new CancellationException();
            }
            addTarget(project, database, FindUsagesEvent.TargetType.METHOD, method.getName(), method.getDescriptor(), lines.getMethods().get(method.getName() + method.getDescriptor()), targets);
        }
        for (FieldEntryModel field : classEntry.getFields())
        {
            addTarget(project, database, FindUsagesEvent.TargetType.FIELD, field.getName(), field.getDescriptor(), lines.getFields().get(field.getName() + field.getDescriptor()), targets);
        }
        return targets;
    }

    private void addTarget(ProjectModel project, XrefDatabase database, FindUsagesEvent.TargetType type, String name, String descriptor, LineSpan span, List<UsageLens.LensTarget> targets)
    {
        if (span != null)
        {
            String member = type == FindUsagesEvent.TargetType.CLASS ? null : name;
            targets.add(new UsageLens.LensTarget(type, name, descriptor, span, XrefQueryService.getUsages(project, database, type, classEntry.getClassName(), member, descriptor).size()));
        }
    }

    private void postFindUsages(UsageLens.LensEntry lens)
    {
        String className = classEntry.getClassName();
        switch (lens.targetType)
        {
            case METHOD:
                EventBus.getInstance().post(FindUsagesEvent.forMethod(this, className, lens.memberName, lens.memberDescriptor));
                break;
            case FIELD:
                EventBus.getInstance().post(FindUsagesEvent.forField(this, className, lens.memberName, lens.memberDescriptor));
                break;
            case CLASS:
                EventBus.getInstance().post(FindUsagesEvent.forClass(this, className));
                break;
        }
    }

    private void installMouseHandling()
    {
        textArea.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getButton() != MouseEvent.BUTTON1 || e.getClickCount() != 1
                        || (e.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0)
                {
                    return;
                }
                UsageLens.LensEntry lens = lensOverlay.hitTest(e.getPoint());
                if (lens != null)
                {
                    postFindUsages(lens);
                }
            }
        });
        textArea.addMouseMotionListener(new MouseAdapter()
        {
            @Override
            public void mouseMoved(MouseEvent e)
            {
                if ((e.getModifiersEx() & InputEvent.CTRL_DOWN_MASK) != 0)
                {
                    return;
                }
                boolean overLens = lensOverlay.hitTest(e.getPoint()) != null;
                textArea.setCursor(Cursor.getPredefinedCursor(overLens ? Cursor.HAND_CURSOR : Cursor.TEXT_CURSOR));
            }
        });
    }
}
