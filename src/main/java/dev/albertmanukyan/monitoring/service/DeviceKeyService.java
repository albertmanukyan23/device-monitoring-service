package dev.albertmanukyan.monitoring.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import org.springframework.stereotype.Service;

@Service
public class DeviceKeyService {

	// the prefix makes a leaked key recognisable in logs or source code
	public static final String KEY_PREFIX = "dmk_";
	private static final int KEY_BYTES = 32;
	private static final String HASH_ALGORITHM = "SHA-256";

	private final SecureRandom secureRandom = new SecureRandom();

	public String generateKey() {
		byte[] randomBytes = new byte[KEY_BYTES];
		secureRandom.nextBytes(randomBytes);
		return KEY_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
	}

	// a fast hash is enough for a 256-bit random key; slow hashes like BCrypt exist for guessable passwords
	public String hash(String key) {
		return HexFormat.of().formatHex(sha256().digest(key.getBytes(StandardCharsets.UTF_8)));
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance(HASH_ALGORITHM);
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException(HASH_ALGORITHM + " is required by every Java runtime", exception);
		}
	}

}
