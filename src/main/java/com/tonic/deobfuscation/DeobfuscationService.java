package com.tonic.deobfuscation;

import com.tonic.yabr.parser.ClassFile;
import com.tonic.yabr.parser.MethodEntry;
import com.tonic.deobfuscation.model.DecryptorCandidate;
import com.tonic.deobfuscation.model.DeobfuscationResult;
import com.tonic.model.ProjectModel;
import com.tonic.service.ProjectService;
import com.tonic.service.vm.VmInstance;
import com.tonic.service.vm.VmLimits;
import com.tonic.service.vm.VmRun;
import com.tonic.service.vm.VmValueConverter;
import com.tonic.util.DescriptorParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The shared string-decryption service: runs suspected decryptor methods in the bytecode emulator over the current project, each call in a fresh VM. */
public class DeobfuscationService
{

    private static final VmLimits LIMITS = new VmLimits(100, 1_000_000);
    private static final DeobfuscationService INSTANCE = new DeobfuscationService();

    private DeobfuscationService()
    {
    }

    /** @return the shared service */
    public static DeobfuscationService getInstance()
    {
        return INSTANCE;
    }

    /**
     * Runs a decryptor in a fresh VM with arguments converted to its parameter types.
     *
     * @param decryptor the static decryptor method
     * @param args the arguments as host values; arrays may be Object arrays of their elements
     * @return the string it returned, a byte or char array return decoded as text, or null when it returned null
     * @throws IllegalStateException if no project is loaded, or the decryptor fails or returns something other than a string or byte or char array
     * @throws IllegalArgumentException if an argument cannot be passed as its parameter type
     */
    public String executeDecryptor(MethodEntry decryptor, Object... args)
    {
        ProjectModel project = ProjectService.getInstance().getCurrentProject();
        if (project == null)
        {
            throw new IllegalStateException("No project loaded");
        }

        VmInstance machine = new VmInstance(project.getClassPool(), LIMITS, true);
        VmValueConverter converter = machine.getConverter();
        VmRun run = machine.execute(decryptor, null, converter.toVmAll(args, DescriptorParser.parameterDescriptors(decryptor.getDesc())));
        if (!run.isSuccess())
        {
            throw new IllegalStateException("Decryptor failed: " + run.getFailure());
        }

        Object returned = converter.toHost(run.getReturnValue());
        if (returned == null || returned instanceof String)
        {
            return (String) returned;
        }
        if (returned instanceof byte[])
        {
            return new String((byte[]) returned, StandardCharsets.UTF_8);
        }
        if (returned instanceof char[])
        {
            return new String((char[]) returned);
        }
        throw new IllegalStateException("Decryptor returned " + returned + ", not a string");
    }

    /**
     * Decrypts every call a class makes to a decryptor, running the decryptor with each call site's constant arguments.
     *
     * @param classFile the class whose calls are decrypted
     * @param decryptor the decryptor to look for and run
     * @return one result per call site, a failure where the arguments are not constants or the run fails; never throws for a single site
     */
    public List<DeobfuscationResult> decryptCallSites(ClassFile classFile, DecryptorCandidate decryptor)
    {
        MethodEntry method = decryptor.getMethod();
        List<DeobfuscationResult> results = new ArrayList<>();
        for (CallSites.CallSite site : CallSites.find(classFile, method.getOwnerName(), method.getName(), method.getDesc()))
        {
            results.add(decrypt(classFile, site, decryptor));
        }
        return results;
    }

    /**
     * Decrypts one call site by running the decryptor with its constant arguments.
     *
     * @param classFile the class holding the call
     * @param site the call site
     * @param decryptor the decryptor the site calls
     * @return a success result with the decrypted text and timing, or a failure result with the reason; never throws
     */
    public DeobfuscationResult decrypt(ClassFile classFile, CallSites.CallSite site, DecryptorCandidate decryptor)
    {
        DeobfuscationResult result = DeobfuscationResult.forCallSite(classFile.getClassName(), site);
        if (!site.isResolved())
        {
            result.setErrorMessage("Arguments are not constants: " + site.getUnresolvedReason());
            return result;
        }
        long startTime = System.currentTimeMillis();
        try
        {
            String decrypted = executeDecryptor(decryptor.getMethod(), site.getArguments());
            if (decrypted == null)
            {
                result.setErrorMessage("Decryptor returned null");
                return result;
            }
            result.setDecryptedValue(decrypted);
            result.setDecryptorUsed(decryptor.getMethod());
            result.setSuccess(true);
            result.setExecutionTimeMs(System.currentTimeMillis() - startTime);
        }
        catch (RuntimeException e)
        {
            result.setErrorMessage(e.getMessage());
        }
        return result;
    }
}
