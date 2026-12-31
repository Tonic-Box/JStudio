package com.tonic.service.vm;

import com.tonic.util.Settings;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;

/** How far a run in a VM may go before it is stopped. */
@Getter
@EqualsAndHashCode
@AllArgsConstructor
public final class VmLimits
{

    private final int callDepth;
    private final long instructions;

    /**
     * Reads the limits the user chose.
     *
     * @return the saved limits
     */
    public static VmLimits saved()
    {
        Settings settings = Settings.getInstance();
        return new VmLimits(settings.getVmCallDepth(), settings.getVmInstructions());
    }

    /** Makes these the limits of every VM that is created from now on. */
    public void save()
    {
        Settings.getInstance().setVmCallDepth(callDepth);
        Settings.getInstance().setVmInstructions(instructions);
    }
}
