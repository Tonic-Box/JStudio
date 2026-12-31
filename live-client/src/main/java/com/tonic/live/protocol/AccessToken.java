package com.tonic.live.protocol;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;

/** A random secret that JStudio hands to the agent as it loads it. Each side shows the other one half of it, so neither talks to a stranger on the same port. */
public final class AccessToken
{

    private static final int HALF = 32;

    private final String text;

    /**
     * Creates the token from its text.
     *
     * @param text the text JStudio passed on
     * @throws IllegalArgumentException if it cannot be a token
     */
    public AccessToken(String text)
    {
        if (text == null || text.length() != 2 * HALF)
        {
            throw new IllegalArgumentException("Not an access token");
        }
        this.text = text;
    }

    /** @return a new random token */
    public static AccessToken random()
    {
        String digits = new BigInteger(8 * HALF, new SecureRandom()).toString(16);
        return new AccessToken("0".repeat(2 * HALF - digits.length()) + digits);
    }

    /** @return the half the agent shows */
    public String getAgentHalf()
    {
        return text.substring(0, HALF);
    }

    /** @return the half JStudio shows */
    public String getStudioHalf()
    {
        return text.substring(HALF);
    }

    /**
     * Compares a half in a time that does not depend on where it differs.
     *
     * @param expected the half as it should be
     * @param shown the half as it was shown
     * @return true if they are the same
     */
    public static boolean matches(String expected, String shown)
    {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), shown.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public String toString()
    {
        return text;
    }
}
