package com.tonic.ui.navigator;

import com.tonic.model.MemberName;
import com.tonic.model.Symbol;
import com.tonic.util.Failures;
import com.tonic.service.ConsoleLogService;
import com.tonic.ui.MainFrame;
import com.tonic.ui.core.util.JvmDescriptorFormatter;
import com.tonic.ui.editor.ViewMode;
import com.tonic.service.live.LiveAttachService;
import com.tonic.event.EventBus;
import com.tonic.event.events.ClassSelectedEvent;
import com.tonic.event.events.FindUsagesEvent;
import com.tonic.event.events.ResourceSelectedEvent;
import com.tonic.model.ClassEntryModel;
import com.tonic.model.FieldEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ResourceEntryModel;
import com.tonic.plugin.api.ui.NavigatorAction;
import com.tonic.plugin.api.ui.NavigatorActionProvider;
import com.tonic.plugin.api.ui.NavigatorContext;
import com.tonic.ui.live.trace.TraceActions;
import com.tonic.ui.theme.JStudioTheme;

import javax.swing.BorderFactory;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

final class NavigatorContextMenuFactory
{

    private final Component eventSource;
    private final MainFrame mainFrame;
    private final NavigatorActions actions;
    private final List<NavigatorActionProvider> actionProviders;

    NavigatorContextMenuFactory(Component eventSource, MainFrame mainFrame, NavigatorActions actions, List<NavigatorActionProvider> actionProviders)
    {
        this.eventSource = eventSource;
        this.mainFrame = mainFrame;
        this.actions = actions;
        this.actionProviders = actionProviders;
    }

    JPopupMenu buildFor(Object node)
    {
        JPopupMenu menu = new JPopupMenu();
        styleMenu(menu);

        if (node instanceof NavigatorNode.MethodNode)
        {
            buildMethodMenu(menu, (NavigatorNode.MethodNode) node);
        }
        else if (node instanceof NavigatorNode.FieldNode)
        {
            buildFieldMenu(menu, (NavigatorNode.FieldNode) node);
        }
        else if (node instanceof NavigatorNode.ClassNode)
        {
            buildClassMenu(menu, (NavigatorNode.ClassNode) node);
        }
        else if (node instanceof NavigatorNode.PackageNode)
        {
            buildPackageMenu(menu, (NavigatorNode.PackageNode) node);
        }
        else if (node instanceof NavigatorNode.ProjectNode)
        {
            buildProjectMenu(menu);
        }
        else if (node instanceof NavigatorNode.ResourceFolderNode)
        {
            buildResourceFolderMenu(menu, (NavigatorNode.ResourceFolderNode) node);
        }
        else if (node instanceof NavigatorNode.ResourcesRootNode)
        {
            buildResourcesRootMenu(menu);
        }
        else if (node instanceof NavigatorNode.ResourceNode)
        {
            buildResourceMenu(menu, (NavigatorNode.ResourceNode) node);
        }

        appendPluginActions(menu, node);

        return menu;
    }

    private void appendPluginActions(JPopupMenu menu, Object node)
    {
        if (actionProviders.isEmpty())
        {
            return;
        }
        NavigatorContext context = buildNavigatorContext(node);
        List<NavigatorAction> actions = new ArrayList<>();
        for (NavigatorActionProvider provider : actionProviders)
        {
            try
            {
                List<NavigatorAction> contributed = provider.actionsFor(context);
                if (contributed != null)
                {
                    actions.addAll(contributed);
                }
            }
            catch (RuntimeException e)
            {
                ConsoleLogService.getInstance().error("A plugin's navigator actions failed: " + Failures.describe(e));
            }
        }
        if (actions.isEmpty())
        {
            return;
        }
        if (menu.getComponentCount() > 0)
        {
            menu.addSeparator();
        }
        for (NavigatorAction action : actions)
        {
            addMenuItem(menu, action.label(), action.action());
        }
    }

    private NavigatorContext buildNavigatorContext(Object node)
    {
        final ClassEntryModel cls = node instanceof NavigatorNode.ClassNode
                ? ((NavigatorNode.ClassNode) node).getClassEntry() : null;
        final MethodEntryModel method = node instanceof NavigatorNode.MethodNode
                ? ((NavigatorNode.MethodNode) node).getMethodEntry() : null;
        final FieldEntryModel field = node instanceof NavigatorNode.FieldNode
                ? ((NavigatorNode.FieldNode) node).getFieldEntry() : null;
        final ResourceEntryModel resource = node instanceof NavigatorNode.ResourceNode
                ? ((NavigatorNode.ResourceNode) node).getResource() : null;
        return new NavigatorContext()
        {
            @Override
            public Optional<ClassEntryModel> selectedClass()
            {
                return Optional.ofNullable(cls);
            }

            @Override
            public Optional<MethodEntryModel> selectedMethod()
            {
                return Optional.ofNullable(method);
            }

            @Override
            public Optional<FieldEntryModel> selectedField()
            {
                return Optional.ofNullable(field);
            }

            @Override
            public Optional<ResourceEntryModel> selectedResource()
            {
                return Optional.ofNullable(resource);
            }
        };
    }

    private void buildMethodMenu(JPopupMenu menu, NavigatorNode.MethodNode node)
    {
        MethodEntryModel method = node.getMethodEntry();

        Symbol symbol = Symbol.of(new MemberName(method.getOwner().getClassName(), method.getName(), method.getDescriptor()));
        addMenuItem(menu, "Find Usages", () -> EventBus.getInstance().post(FindUsagesEvent.forMethod(eventSource, method.getOwner().getClassName(), method.getName(), method.getDescriptor())));
        addMenuItem(menu, "Go to Implementation", () -> mainFrame.getHierarchyActions().goToImplementation(symbol));
        addMenuItem(menu, "Go to Super Method", () -> mainFrame.getHierarchyActions().goToSuper(symbol));

        menu.addSeparator();

        addMenuItem(menu, "Execute Method...", () -> mainFrame.getVmCommands().execute(method, false));
        addMenuItem(menu, "Debug Method...", () -> mainFrame.getVmCommands().execute(method, true));

        addMenuItem(menu, "Fuzz & Generate Tests...", () -> actions.openFuzzTestDialog(method));
        if (method.hasCode() || method.isAbstract())
        {
            addTraceItem(menu, symbol, method.isAbstract() ? "Trace Implementations" : "Trace Method");
        }

        menu.addSeparator();

        addMenuItem(menu, "Rename Method...", () -> mainFrame.getRenameActions().renameMethod(method));

        menu.addSeparator();

        addMenuItem(menu, "Copy Signature", () ->
        {
            String ownerSimple = JvmDescriptorFormatter.getSimpleClassName(method.getOwner().getClassName());
            String sig = ownerSimple + "." + method.getName()
                    + JvmDescriptorFormatter.formatDescriptorParams(method.getDescriptor());
            copyToClipboard(sig);
        });

        addMenuItem(menu, "Copy Descriptor", () -> copyToClipboard(method.getDescriptor()));

        addMenuItem(menu, "Copy Full Reference", () ->
        {
            String fullRef = method.getOwner().getClassName() + "." + method.getName() + method.getDescriptor();
            copyToClipboard(fullRef);
        });
    }

    private void addTraceItem(JPopupMenu menu, Symbol symbol, String name)
    {
        if (LiveAttachService.getInstance().isAttached())
        {
            TraceActions traces = mainFrame.getLiveTools().getTraceActions();
            addMenuItem(menu, traces.isTraced(symbol) ? "Stop Tracing" : name, () -> traces.toggle(symbol));
        }
    }

    private void buildFieldMenu(JPopupMenu menu, NavigatorNode.FieldNode node)
    {
        FieldEntryModel field = node.getFieldEntry();

        addMenuItem(menu, "Go to Field", () ->
        {
            EventBus.getInstance().post(new ClassSelectedEvent(eventSource, field.getOwner()));
            SwingUtilities.invokeLater(() ->
            {
                mainFrame.getEditorPanel().setViewMode(ViewMode.SOURCE);
                mainFrame.getEditorPanel().scrollToField(field);
            });
        });

        addMenuItem(menu, "Find Usages", () -> EventBus.getInstance().post(FindUsagesEvent.forField(eventSource, field.getOwner().getClassName(), field.getName(), field.getDescriptor())));

        menu.addSeparator();

        addMenuItem(menu, "Rename Field...", () -> mainFrame.getRenameActions().renameField(field));

        menu.addSeparator();

        addMenuItem(menu, "Copy Name", () -> copyToClipboard(field.getName()));

        addMenuItem(menu, "Copy Full Name", () ->
        {
            String ownerSimple = JvmDescriptorFormatter.getSimpleClassName(field.getOwner().getClassName());
            copyToClipboard(ownerSimple + "." + field.getName());
        });

        addMenuItem(menu, "Copy Descriptor", () -> copyToClipboard(field.getDescriptor()));
    }

    private void buildClassMenu(JPopupMenu menu, NavigatorNode.ClassNode node)
    {
        ClassEntryModel classEntry = node.getClassEntry();

        addMenuItem(menu, "Open in Editor", () -> EventBus.getInstance().post(new ClassSelectedEvent(eventSource, classEntry)));

        if (classEntry.hasMainMethod() && !LiveAttachService.getInstance().isAttached())
        {
            addMenuItem(menu, "Run " + classEntry.getSimpleName() + ".main()", () -> mainFrame.getProgramRuns().run(classEntry));
        }

        addMenuItem(menu, "Find Usages", () -> EventBus.getInstance().post(FindUsagesEvent.forClass(eventSource, classEntry.getClassName())));
        addMenuItem(menu, "Type Hierarchy", () -> mainFrame.getHierarchyActions().showTypes(classEntry.getClassName()));
        addTraceItem(menu, Symbol.of(classEntry.getClassName()), "Trace All Methods");

        menu.addSeparator();

        addMenuItem(menu, "Rename Class...", () -> mainFrame.getRenameActions().renameClass(classEntry));

        addMenuItem(menu, "Delete", () -> actions.deleteClass(classEntry));

        menu.addSeparator();

        addMenuItem(menu, "Export Class...", () -> mainFrame.getClassExports().exportClass(classEntry));

        menu.addSeparator();

        addMenuItem(menu, "Copy Class Name", () -> copyToClipboard(classEntry.getClassName().replace('/', '.')));

        addMenuItem(menu, "Copy Internal Name", () -> copyToClipboard(classEntry.getClassName()));

        addMenuItem(menu, "Copy Simple Name", () -> copyToClipboard(classEntry.getSimpleName()));
    }

    private void buildPackageMenu(JPopupMenu menu, NavigatorNode.PackageNode node)
    {
        addMenuItem(menu, "Add New Class...", () -> actions.showNewClassDialog(node.getPackageName()));
    }

    private void buildProjectMenu(JPopupMenu menu)
    {
        addMenuItem(menu, "Add New Class...", () -> actions.showNewClassDialog(""));
    }

    private void buildResourceFolderMenu(JPopupMenu menu, NavigatorNode.ResourceFolderNode node)
    {
        addMenuItem(menu, "New Empty File...", () -> actions.showNewResourceFileDialog(node.getFolderPath()));
        addMenuItem(menu, "Import File...", () -> actions.showImportResourceDialog(node.getFolderPath()));
    }

    private void buildResourcesRootMenu(JPopupMenu menu)
    {
        addMenuItem(menu, "New Empty File...", () -> actions.showNewResourceFileDialog(""));
        addMenuItem(menu, "Import File...", () -> actions.showImportResourceDialog(""));
    }

    private void buildResourceMenu(JPopupMenu menu, NavigatorNode.ResourceNode node)
    {
        ResourceEntryModel resource = node.getResource();
        addMenuItem(menu, "Open", () -> EventBus.getInstance().post(new ResourceSelectedEvent(eventSource, resource)));
        menu.addSeparator();
        addMenuItem(menu, "Delete", () -> actions.deleteResource(resource));
    }

    private void styleMenu(JPopupMenu menu)
    {
        menu.setBackground(JStudioTheme.getBgSecondary());
        menu.setBorder(BorderFactory.createLineBorder(JStudioTheme.getBorder()));
    }

    private void addMenuItem(JPopupMenu menu, String text, Runnable action)
    {
        JMenuItem item = new JMenuItem(text);
        item.addActionListener(e -> action.run());
        menu.add(item);
    }

    private void copyToClipboard(String text)
    {
        StringSelection selection = new StringSelection(text);
        Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, null);
    }
}
