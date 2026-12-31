package com.tonic.ui.script;

import com.tonic.model.ClassEntryModel;
import com.tonic.model.MethodEntryModel;
import com.tonic.model.ProjectModel;
import com.tonic.script.run.ScriptTarget;
import com.tonic.ui.core.component.FilterableComboBox;
import com.tonic.ui.core.component.ThemedJPanel;
import com.tonic.ui.core.component.WrapLayout;
import com.tonic.ui.core.constants.UIConstants;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.JComboBox;
import javax.swing.JLabel;

/** Lets the user pick the code a script's handlers are called for. */
final class ScriptTargetPicker extends ThemedJPanel
{

    private final JComboBox<Scope> scopeChoice = new JComboBox<>(Scope.values());
    private final FilterableComboBox<ClassEntryModel> classChoice = new FilterableComboBox<>(ClassEntryModel::getClassName);
    private final FilterableComboBox<MethodEntryModel> methodChoice = new FilterableComboBox<>(MethodEntryModel::getDisplaySignature);
    private transient ClassEntryModel listed;

    /** How much code is meant. */
    private enum Scope
    {
        METHOD("One Method"),
        CLASS("One Class"),
        PROJECT("All Classes");

        private final String label;

        Scope(String label)
        {
            this.label = label;
        }

        @Override
        public String toString()
        {
            return label;
        }
    }

    ScriptTargetPicker()
    {
        super(BackgroundStyle.SECONDARY, new WrapLayout(FlowLayout.LEFT, UIConstants.SPACING_SMALL, UIConstants.SPACING_TINY));

        classChoice.setPreferredSize(new Dimension(320, classChoice.getPreferredSize().height));
        methodChoice.setPreferredSize(new Dimension(260, methodChoice.getPreferredSize().height));
        scopeChoice.addActionListener(event -> enableChoices());
        classChoice.addActionListener(event -> listMethods());
        add(new JLabel("Changes in:"));
        add(scopeChoice);
        add(classChoice);
        add(methodChoice);
        enableChoices();
    }

    private void enableChoices()
    {
        classChoice.setEnabled(scopeChoice.getSelectedItem() != Scope.PROJECT);
        methodChoice.setEnabled(scopeChoice.getSelectedItem() == Scope.METHOD);
    }

    private void listMethods()
    {
        ClassEntryModel chosen = classChoice.getChosen();
        if (!classChoice.isFiltering() && chosen != listed)
        {
            listed = chosen;
            methodChoice.setAllItems(chosen == null ? List.of() : chosen.getMethods().stream().filter(method -> method.getMethodEntry().getCodeAttribute() != null).collect(Collectors.toList()));
        }
    }

    /**
     * Offers the classes of a project, and keeps the chosen class and method where they are still there.
     *
     * @param project the project, or null for none
     */
    void setProject(ProjectModel project)
    {
        ClassEntryModel chosenClass = classChoice.getChosen();
        MethodEntryModel chosenMethod = methodChoice.getChosen();
        List<ClassEntryModel> classes = project == null ? List.of() : project.getAllClasses();
        classes = classes.stream().sorted(Comparator.comparing(ClassEntryModel::getClassName)).collect(Collectors.toList());
        listed = null;
        classChoice.setAllItems(classes);
        ClassEntryModel again = project == null || chosenClass == null ? null : project.getClass(chosenClass.getClassName());
        if (again != null)
        {
            choose(again, chosenMethod);
        }
        listMethods();
    }

    private void choose(String name, String descriptor)
    {
        MethodEntryModel method = listed == null ? null : listed.getMethod(name, descriptor);
        if (method != null && method.getMethodEntry().getCodeAttribute() != null)
        {
            methodChoice.setSelectedItem(method);
        }
    }

    /**
     * Chooses the class and method the user looks at.
     *
     * @param type the class
     * @param method the method, or null to choose none in particular
     */
    void choose(ClassEntryModel type, MethodEntryModel method)
    {
        classChoice.setSelectedItem(type);
        listMethods();
        if (method != null)
        {
            choose(method.getName(), method.getDescriptor());
        }
    }

    /**
     * Gives what is chosen.
     *
     * @return the target, or null when a class or method is asked for and none is chosen
     */
    ScriptTarget getTarget()
    {
        Object scope = scopeChoice.getSelectedItem();
        if (scope == Scope.PROJECT)
        {
            return ScriptTarget.everything();
        }
        if (scope == Scope.CLASS)
        {
            return classChoice.getChosen() == null ? null : ScriptTarget.of(classChoice.getChosen());
        }
        return methodChoice.getChosen() == null ? null : ScriptTarget.of(methodChoice.getChosen());
    }
}
