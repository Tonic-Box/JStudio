package com.tonic.live.agent;

import com.tonic.live.protocol.AccessToken;
import com.tonic.live.protocol.LiveProtocol;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** The entry points of JStudio's agent, which connects back to the JStudio that loaded it. Its arguments are port=N and, unless an environment variable holds it, token=T. */
public final class JavaAgent
{

    private JavaAgent()
    {
    }

    /**
     * Starts the agent named on the command line; the program goes on without it when this fails.
     *
     * @param args the agent's arguments
     * @param instrumentation the JVM's instrumentation
     */
    public static void premain(String args, Instrumentation instrumentation)
    {
        try
        {
            start(args, instrumentation);
        }
        catch (IOException | RuntimeException e)
        {
            System.err.println("[JStudio] The live agent was not started: " + e);
        }
    }

    /**
     * Starts the agent loaded into a running JVM.
     *
     * @param args the agent's arguments
     * @param instrumentation the JVM's instrumentation
     * @throws IOException if JStudio cannot be reached
     */
    public static void agentmain(String args, Instrumentation instrumentation) throws IOException
    {
        start(args, instrumentation);
    }

    private static void start(String args, Instrumentation instrumentation) throws IOException
    {
        Map<String, String> options = new HashMap<>();
        for (String option : args.split(","))
        {
            String[] parts = option.split("=", 2);
            options.put(parts[0], parts[1]);
        }
        AccessToken token = new AccessToken(options.getOrDefault("token", System.getenv(LiveProtocol.TOKEN_VARIABLE)));
        openModules(instrumentation);
        AgentConnection.open(Integer.parseInt(options.get("port")), token, instrumentation);
    }

    private static void openModules(Instrumentation instrumentation)
    {
        Set<Module> agent = Set.of(JavaAgent.class.getModule());
        for (Module module : ModuleLayer.boot().modules())
        {
            Map<String, Set<Module>> opened = new HashMap<>();
            module.getPackages().forEach(name -> opened.put(name, agent));
            if (instrumentation.isModifiableModule(module))
            {
                instrumentation.redefineModule(module, Set.of(), Map.of(), opened, Set.of(), Map.of());
            }
        }
    }
}
