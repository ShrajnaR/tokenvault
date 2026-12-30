import java.nio.file.*;
import java.security.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

public class Agent {
    public static void main(String[] args) throws Exception {
        Path file = Path.of("agent.key");
        if (args[0].equals("keygen")) {
            KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
            Files.write(file, pair.getPrivate().getEncoded());
            System.out.println(Base64.getEncoder().encodeToString(pair.getPublic().getEncoded()));
        } else {
            PrivateKey key = KeyFactory.getInstance("Ed25519")
                .generatePrivate(new PKCS8EncodedKeySpec(Files.readAllBytes(file)));
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(key);
            signer.update(args[1].getBytes("UTF-8"));
            System.out.println(Base64.getEncoder().encodeToString(signer.sign()));
        }
    }
}