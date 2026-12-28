package com.aesoltec.AfroWebServ;

import java.io.*;
import java.security.SecureRandom;
import java.util.Arrays;
import javax.crypto.*;
import javax.crypto.spec.*;

/** AES-256-GCM, clé dérivée du mot de passe (PBKDF2) : restaurable sur un autre téléphone. */
class Vault {
    private static final byte[] MAGIC = {'A', 'W', 'S', '1'};

    static boolean encrypted(byte[] data) {
        return data.length > 48 && Arrays.equals(Arrays.copyOf(data, 4), MAGIC);
    }

    private static Cipher cipher(int mode, String password, byte[] salt, byte[] iv) throws Exception {
        byte[] key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(new PBEKeySpec(password.toCharArray(), salt, 210000, 256)).getEncoded();
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(mode, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        return c;
    }

    static byte[] seal(byte[] plain, String password) throws Exception {
        byte[] salt = new byte[16], iv = new byte[12];
        SecureRandom random = new SecureRandom();
        random.nextBytes(salt);
        random.nextBytes(iv);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(MAGIC);
        out.write(salt);
        out.write(iv);
        out.write(cipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(plain));
        return out.toByteArray();
    }

    static byte[] open(byte[] data, String password) throws Exception {
        return cipher(Cipher.DECRYPT_MODE, password, Arrays.copyOfRange(data, 4, 20), Arrays.copyOfRange(data, 20, 32))
                .doFinal(data, 32, data.length - 32);
    }
}
