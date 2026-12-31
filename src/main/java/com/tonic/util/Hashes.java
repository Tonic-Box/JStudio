package com.tonic.util;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** SHA-256 digests written as lower-case hexadecimal text. */
public final class Hashes
{

    private Hashes()
    {
    }

    /** @return a new, empty SHA-256 digest */
    public static MessageDigest newDigest()
    {
        try
        {
            return MessageDigest.getInstance("SHA-256");
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    /**
     * Hashes bytes.
     *
     * @param bytes the bytes
     * @return the digest as hexadecimal text
     */
    public static String of(byte[] bytes)
    {
        return toHex(newDigest().digest(bytes));
    }

    /**
     * Writes bytes as hexadecimal text.
     *
     * @param bytes the bytes
     * @return two lower-case digits for each byte
     */
    public static String toHex(byte[] bytes)
    {
        StringBuilder text = new StringBuilder(bytes.length * 2);
        for (byte value : bytes)
        {
            text.append(Character.forDigit((value >> 4) & 0xF, 16)).append(Character.forDigit(value & 0xF, 16));
        }
        return text.toString();
    }
}
