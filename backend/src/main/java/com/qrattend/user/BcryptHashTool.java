package com.qrattend.user;

import org.springframework.security.crypto.bcrypt.BCrypt;

public class BcryptHashTool {

    public static void main(String[] args) {
        String password = args.length > 0 ? args[0] : "123456";
        String hash = hash(password);
        System.out.println("Password: " + password);
        System.out.println("BCrypt Hash: " + hash);
    }

    public static String hash(String plainText) {
        return BCrypt.hashpw(plainText, BCrypt.gensalt(10));
    }

    public static boolean matches(String plainText, String hash) {
        return BCrypt.checkpw(plainText, hash);
    }
}
