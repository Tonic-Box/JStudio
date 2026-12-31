package com.tonic.script.groovy;

import com.tonic.script.engine.ScriptException;
import com.tonic.script.engine.ScriptObject;
import com.tonic.script.engine.ScriptValue;
import groovy.lang.GroovyInterceptable;
import groovy.lang.MetaClass;
import groovy.lang.MissingMethodException;
import java.util.AbstractMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import org.codehaus.groovy.runtime.InvokerHelper;

/** A helper's object as Groovy sees it: a map of its members, whose functions can be called and go before those Groovy gives every map. */
public final class GroovyObjectView extends AbstractMap<String, Object> implements GroovyInterceptable
{

    @Getter
    private final ScriptObject object;
    private MetaClass metaClass = InvokerHelper.getMetaClass(GroovyObjectView.class);

    GroovyObjectView(ScriptObject object)
    {
        this.object = object;
    }

    @Override
    public Object invokeMethod(String name, Object arguments)
    {
        Object[] given = InvokerHelper.asArray(arguments);
        ScriptValue function = object.get(name);
        if (function.isFunction())
        {
            return GroovyValues.toGroovy(function.asFunction().call(GroovyValues.toScript(given)));
        }
        try
        {
            return metaClass.invokeMethod(this, name, given);
        }
        catch (MissingMethodException e)
        {
            if (e.getType() == GroovyObjectView.class && name.equals(e.getMethod()))
            {
                throw new ScriptException(this + " has no function '" + name + "'");
            }
            throw e;
        }
    }

    @Override
    public Object getProperty(String name)
    {
        return get(name);
    }

    @Override
    public void setProperty(String name, Object value)
    {
        put(name, value);
    }

    @Override
    public Object get(Object name)
    {
        return GroovyValues.toGroovy(object.get(String.valueOf(name)));
    }

    @Override
    public boolean containsKey(Object name)
    {
        return object.has(String.valueOf(name));
    }

    @Override
    public Object put(String name, Object value)
    {
        Object before = get(name);
        object.set(name, GroovyValues.toScript(value));
        return before;
    }

    @Override
    public Set<Entry<String, Object>> entrySet()
    {
        Map<String, Object> members = new LinkedHashMap<>();
        object.names().stream().filter(name -> !object.get(name).isFunction()).forEach(name -> members.put(name, get(name)));
        return members.entrySet();
    }

    @Override
    public MetaClass getMetaClass()
    {
        return metaClass;
    }

    @Override
    public void setMetaClass(MetaClass metaClass)
    {
        this.metaClass = metaClass;
    }

    @Override
    public String toString()
    {
        return ScriptValue.of(object).asString();
    }

    @Override
    public boolean equals(Object other)
    {
        if (!(other instanceof GroovyObjectView))
        {
            return super.equals(other);
        }
        ScriptObject compared = ((GroovyObjectView) other).object;
        return object == compared || object.getOrigin() != null && object.getOrigin().equals(compared.getOrigin()) || object.getOrigin() == null && compared.getOrigin() == null && super.equals(other);
    }

    @Override
    public int hashCode()
    {
        return object.getOrigin() != null ? object.getOrigin().hashCode() : super.hashCode();
    }
}
