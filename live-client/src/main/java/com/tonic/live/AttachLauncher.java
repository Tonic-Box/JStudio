package com.tonic.live;

import com.sun.tools.attach.VirtualMachine;
import com.sun.tools.attach.VirtualMachineDescriptor;
import lombok.Getter;

import java.util.ArrayList;
import java.util.List;

/** Discovers local JVMs and loads agents into them through the Attach API; on JDK 21 and later dynamic loading prints a warning but is still allowed. */
public final class AttachLauncher
{

    private AttachLauncher()
    {
    }

    /** A locally attachable JVM. */
    @Getter
    public static final class JvmProcess
    {
        private final String id;
        private final String displayName;

        /**
         * Creates a process entry.
         *
         * @param id the process id
         * @param displayName the JVM's display name
         */
        public JvmProcess(String id, String displayName)
        {
            this.id = id;
            this.displayName = displayName;
        }

        @Override
        public String toString()
        {
            return id + "  " + displayName;
        }
    }

    /**
     * Lists the JVMs attachable on this machine.
     *
     * @return the processes, with "(unknown)" for a missing display name
     */
    public static List<JvmProcess> listJvms()
    {
        List<JvmProcess> result = new ArrayList<>();
        for (VirtualMachineDescriptor vmd : VirtualMachine.list())
        {
            String name = vmd.displayName();
            result.add(new JvmProcess(vmd.id(), name == null || name.isEmpty() ? "(unknown)" : name));
        }
        return result;
    }

    /**
     * Loads the agent into a running JVM, where it goes on after this returns.
     *
     * @param pid the target process id
     * @param agentJarPath the agent jar's path
     * @param arguments the agent's arguments
     * @throws Exception if the JVM cannot be reached or refuses the agent
     */
    public static void loadAgent(String pid, String agentJarPath, String arguments) throws Exception
    {
        VirtualMachine vm = VirtualMachine.attach(pid);
        try
        {
            vm.loadAgent(agentJarPath, arguments);
        }
        finally
        {
            vm.detach();
        }
    }
}
