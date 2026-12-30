package com.example.tokenvault;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import javax.crypto.Mac;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class KeyRing {
    private final KeyStore store;
    private final char[] password;
    private final int active;

    public KeyRing(@Value("${vault.keystore.path}") String path,
                   @Value("${vault.keystore.password}") String password,
                   @Value("${vault.keystore.active-version}") int active)
            throws GeneralSecurityException, IOException {
        this.password = password.toCharArray();
        this.active = active;
        this.store = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(Path.of(path))) {
            store.load(in, this.password);
        }
        sign("startup check"); // fail at startup if the active key is missing
    }

    public String sign(String data) {
        return sign(active, data);
    }

    // Old values carry their version, so they still verify after rotation
    public boolean matches(String data, String stored) {
        int version = Integer.parseInt(stored.substring(1, stored.indexOf(':')));
        return MessageDigest.isEqual(sign(version, data).getBytes(), stored.getBytes());
    }

    private String sign(int version, String data) {
        try {
            Key key = store.getKey("hmac-v" + version, password);
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return "v" + version + ":" +
                HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Key unavailable: version " + version, e);
        }
    }
}