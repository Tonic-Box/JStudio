package com.tonic.service.vm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tonic.yabr.parser.ClassPool;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Runs ArrayList in the VM against a class pool that includes the JDK. */
class VmJdkClassTest
{

    @Test
    @DisplayName("ArrayList is initialized, constructed and used from its own bytecode")
    void arrayListRuns()
    {
        VmInstance machine = new VmInstance(new ClassPool(), new VmLimits(100, 1_000_000), true);
        Object list = machine.getVm().newObject("java/util/ArrayList");

        VmRun constructed = machine.execute(machine.requireMethod("java/util/ArrayList", "<init>", "()V"), null, list);
        assertTrue(constructed.isSuccess(), constructed.getFailure());
        machine.execute(machine.requireMethod("java/util/ArrayList", "add", "(Ljava/lang/Object;)Z"), null, list, machine.getVm().newString("x"));

        assertEquals(1, machine.execute(machine.requireMethod("java/util/ArrayList", "size", "()I"), null, list).getReturnValue());
    }
}
