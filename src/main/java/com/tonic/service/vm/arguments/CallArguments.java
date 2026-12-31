package com.tonic.service.vm.arguments;

import com.tonic.service.vm.VmInstance;
import com.tonic.service.vm.VmSupport;
import com.tonic.service.vm.VmValueConverter;
import com.tonic.util.DescriptorParser;
import com.tonic.yabr.parser.MethodEntry;
import lombok.Getter;

/** A method and what to call it with, not tied to a VM yet. */
@Getter
public final class CallArguments
{

    private final MethodEntry method;
    private final Object receiver;
    private final Object[] values;

    /**
     * Creates the arguments of a call.
     *
     * @param method the method
     * @param receiver the object to call it on or a description of how to make it, null for a static method
     * @param values a value or description for each parameter
     * @throws IllegalArgumentException if an instance method has no receiver or a static one has
     */
    public CallArguments(MethodEntry method, Object receiver, Object... values)
    {
        if (VmSupport.isStatic(method) != (receiver == null))
        {
            throw new IllegalArgumentException(method.getName() + (receiver == null ? " is called on an object, which is missing" : " is static and takes no object"));
        }
        this.method = method;
        this.receiver = receiver;
        this.values = values;
    }

    /**
     * Makes the values in a VM, which runs the constructors and static methods the descriptions name.
     *
     * @param machine the VM
     * @return the VM values, the receiver first for an instance method
     * @throws IllegalArgumentException if a value cannot be passed as its type
     * @throws IllegalStateException if a constructor or static method fails
     */
    public Object[] toVm(VmInstance machine)
    {
        VmValueConverter converter = machine.getConverter();
        Object self = receiver == null ? null : converter.toVm(receiver, "L" + method.getOwnerName() + ";");
        Object[] parameters = converter.toVmAll(values, DescriptorParser.parameterDescriptors(method.getDesc()));
        return receiver == null ? parameters : VmValueConverter.withReceiver(self, parameters);
    }
}
