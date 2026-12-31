package com.tonic.ui;

import com.tonic.model.ClassEntryModel;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class NavigationHistory
{

    private List<ClassEntryModel> entries = new ArrayList<>();
    private int index = -1;

    void push(ClassEntryModel classEntry)
    {
        if (index < entries.size() - 1)
        {
            entries = new ArrayList<>(entries.subList(0, index + 1));
        }
        entries.add(classEntry);
        index = entries.size() - 1;
    }

    ClassEntryModel back()
    {
        if (index > 0)
        {
            index--;
            return entries.get(index);
        }
        return null;
    }

    ClassEntryModel forward()
    {
        if (index < entries.size() - 1)
        {
            index++;
            return entries.get(index);
        }
        return null;
    }

    void remove(Set<String> classNames)
    {
        ClassEntryModel current = index >= 0 ? entries.get(index) : null;
        entries.removeIf(entry -> classNames.contains(entry.getClassName()));
        index = current == null ? -1 : Math.max(entries.lastIndexOf(current), entries.isEmpty() ? -1 : Math.min(index, entries.size() - 1));
    }

    void clear()
    {
        entries.clear();
        index = -1;
    }
}
