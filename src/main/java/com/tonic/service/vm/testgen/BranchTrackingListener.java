package com.tonic.service.vm.testgen;

import com.tonic.service.vm.RunListener;
import com.tonic.yabr.parser.MethodEntry;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** Records the branches one run takes in the classes of interest, the first hundred times each is reached, so that loops do not flood the path. */
final class BranchTrackingListener implements RunListener
{

    private static final int MAX_LOOP_ITERATIONS = 100;

    private static final int FIRST_COMPARE_BRANCH = 0x99;
    private static final int GOTO = 0xA7;
    private static final int TABLESWITCH = 0xAA;
    private static final int LOOKUPSWITCH = 0xAB;
    private static final int IFNULL = 0xC6;
    private static final int IFNONNULL = 0xC7;
    private static final int GOTO_W = 0xC8;

    private final Predicate<String> observed;
    private final List<BranchDecision> branchPath = new ArrayList<>();
    private final Map<String, Integer> branchVisitCounts = new HashMap<>();

    private MethodEntry pendingMethod;
    private int pendingBranchPC;
    private MethodEntry lastMethod;
    private byte[] lastCode;

    /** The predicate is given internal class names. */
    BranchTrackingListener(Predicate<String> observed)
    {
        this.observed = observed;
    }

    /** One branch decision: the method, the branch instruction's pc, and the pc execution actually continued at. */
    private static final class BranchDecision
    {
        private final String methodKey;
        private final int branchPC;
        private final int targetPC;

        BranchDecision(String methodKey, int branchPC, int targetPC)
        {
            this.methodKey = methodKey;
            this.branchPC = branchPC;
            this.targetPC = targetPC;
        }

        @Override
        public String toString()
        {
            return methodKey + "@" + branchPC + "->" + targetPC;
        }
    }

    @Override
    public boolean observesInstructions()
    {
        return true;
    }

    @Override
    public void onInstruction(MethodEntry method, int offset, int depth)
    {
        if (pendingMethod == method)
        {
            branchPath.add(new BranchDecision(keyOf(method), pendingBranchPC, offset));
        }
        pendingMethod = null;

        if (method != lastMethod)
        {
            lastMethod = method;
            lastCode = observed.test(method.getOwnerName()) ? method.getCodeAttribute().getCode() : null;
        }
        if (lastCode != null && isBranch(lastCode[offset] & 0xFF) && branchVisitCounts.merge(keyOf(method) + "@" + offset, 1, Integer::sum) <= MAX_LOOP_ITERATIONS)
        {
            pendingMethod = method;
            pendingBranchPC = offset;
        }
    }

    private static String keyOf(MethodEntry method)
    {
        return method.getOwnerName() + "." + method.getName() + method.getDesc();
    }

    private static boolean isBranch(int opcode)
    {
        return opcode >= FIRST_COMPARE_BRANCH && opcode <= GOTO
                || opcode == TABLESWITCH || opcode == LOOKUPSWITCH
                || opcode == IFNULL || opcode == IFNONNULL || opcode == GOTO_W;
    }

    private long countBranchPoints()
    {
        return branchPath.stream().map(decision -> decision.methodKey + "@" + decision.branchPC).distinct().count();
    }

    /**
     * Builds a signature identifying the path taken.
     *
     * @return the decisions joined with a bar, a 16-hex-digit hash when that exceeds 200 characters, or NO_BRANCHES when none were recorded
     */
    public String getPathSignature()
    {
        if (branchPath.isEmpty())
        {
            return "NO_BRANCHES";
        }

        StringBuilder sb = new StringBuilder();
        for (BranchDecision decision : branchPath)
        {
            if (sb.length() > 0) sb.append("|");
            sb.append(decision.toString());
        }

        if (sb.length() > 200)
        {
            return computeHash(sb.toString());
        }

        return sb.toString();
    }

    private String computeHash(String input)
    {
        try
        {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest)
            {
                hex.append(String.format("%02x", b));
            }
            return hex.substring(0, 16);
        }
        catch (Exception e)
        {
            return String.valueOf(input.hashCode());
        }
    }

    /**
     * Describes the recorded path for display.
     *
     * @return the branch point and decision counts, with per-method counts when three or fewer methods branched, or "No branches taken"
     */
    public String getSummary()
    {
        if (branchPath.isEmpty())
        {
            return "No branches taken";
        }

        long uniquePoints = countBranchPoints();
        int totalDecisions = branchPath.size();

        Map<String, Integer> methodBranches = new HashMap<>();
        for (BranchDecision decision : branchPath)
        {
            String method = decision.methodKey;
            int lastDot = method.lastIndexOf('.');
            int parenIdx = method.indexOf('(');
            if (lastDot >= 0 && parenIdx > lastDot)
            {
                method = method.substring(lastDot + 1, parenIdx);
            }
            methodBranches.merge(method, 1, Integer::sum);
        }

        StringBuilder sb = new StringBuilder();
        sb.append(uniquePoints).append(" branch points, ");
        sb.append(totalDecisions).append(" decisions");

        if (methodBranches.size() <= 3)
        {
            sb.append(" (");
            boolean first = true;
            for (Map.Entry<String, Integer> entry : methodBranches.entrySet())
            {
                if (!first) sb.append(", ");
                sb.append(entry.getKey()).append(":").append(entry.getValue());
                first = false;
            }
            sb.append(")");
        }

        return sb.toString();
    }
}
